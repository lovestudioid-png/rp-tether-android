package com.example.viewmodel

import android.app.Application
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AndroidExternalCodec
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaScopes
import com.example.cinema.ExternalCameraInfo
import com.example.cinema.HdmiUvcCaptureService
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ProxyMp4Recorder
import com.example.cinema.ProxyRecordingConfig
import com.example.cinema.ProxyVideoMath
import com.example.cinema.ScopeMode
import com.example.cinema.VideoSourceMode
import com.example.data.GridOverlayMode
import com.example.data.MonitorPreferences
import com.example.data.MonitorPreferencesRepository
import com.example.model.ActiveDial
import com.example.model.CameraGalleryItem
import com.example.model.CameraParameters
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.model.GalleryFilter
import com.example.model.LogEntry
import com.example.usb.CanonCameraController
import com.example.usb.CanonEosConstants
import com.example.usb.CanonUsbTransport
import com.example.usb.DetectedUsbDevice
import com.example.usb.FrameAnalyzer
import com.example.usb.MediaStoreSaver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = MonitorPreferencesRepository(application)
    val preferences: StateFlow<MonitorPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MonitorPreferences(),
    )

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val logSeq = AtomicLong(1)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val transport = CanonUsbTransport(application) { message -> appendLog(message) }
    private val controller = CanonCameraController(transport) { message -> appendLog(message) }
    private val proxyRecorder = ProxyMp4Recorder(application) { message -> appendLog(message) }
    private val hdmiService = HdmiUvcCaptureService(application) { message -> appendLog(message) }
    private val isHdmiFrameBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var hdmiAnalysisTick = 0
    private var hdmiTimerJob: Job? = null

    private var liveViewJob: Job? = null
    private var eventPollJob: Job? = null
    private var intervalometerJob: Job? = null
    private var bannerClearJob: Job? = null
    private var thumbnailJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var proxyTimerJob: Job? = null

    init {
        transport.register(
            onPermission = { device, granted ->
                if (granted) {
                    connectToRawDevice(device)
                } else {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.Error("USB permission denied by Android."),
                            statusBanner = "USB permission required to control Canon EOS RP",
                        )
                    }
                }
            },
            onDetached = {
                stopSessionLoops()
                val keepHdmi = preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE && hdmiService.isPreviewing
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.Disconnected,
                        liveViewActive = if (keepHdmi) it.liveViewActive else false,
                        liveViewBitmap = if (keepHdmi) it.liveViewBitmap else null,
                        displayBitmap = if (keepHdmi) it.displayBitmap else null,
                        overlayMaskBitmap = if (keepHdmi) it.overlayMaskBitmap else null,
                        scopeBitmap = if (keepHdmi) it.scopeBitmap else null,
                        liveViewFps = if (keepHdmi) it.liveViewFps else 0f,
                        isRecordingVideo = false,
                        recordingElapsedSec = 0,
                        isHalfPressed = false,
                        activeDial = ActiveDial.NONE,
                        statusBanner = if (keepHdmi) "USB-C detached (HDMI capture active)" else "Camera disconnected from USB-C",
                    )
                }
            },
        )
        viewModelScope.launch {
            transport.detectedDevices.collect { devices ->
                _uiState.update { it.copy(detectedDevices = devices) }
            }
        }
        viewModelScope.launch {
            hdmiService.status.collect { st ->
                _uiState.update { ui ->
                    ui.copy(
                        hdmiCaptureActive = st.isPreviewing,
                        hdmiRecordingActive = st.isRecording,
                        hdmiError = st.lastError,
                    )
                }
            }
        }
        reloadAvailableLuts()
        scanHdmiDevices()
        appendLog("RP Tether USB Host initialized (Canon EOS RP VID 0x04A9 / PID 0x32DA)")
    }

    override fun onCleared() {
        stopSessionLoops()
        hdmiTimerJob?.cancel()
        hdmiService.release()
        intervalometerJob?.cancel()
        viewModelScope.launch {
            controller.closeEosSession()
            transport.close()
        }
        transport.unregister()
        super.onCleared()
    }

    fun scanUsbBus() {
        val found = transport.refreshDevices()
        appendLog("Scanned USB-C bus: ${found.size} device(s) detected")
        val canon = found.firstOrNull { it.isEosRp } ?: found.firstOrNull { it.isCanon }
        if (canon != null) {
            showBanner("Detected ${canon.productName} (${canon.vidHex}:${canon.pidHex})")
        } else if (found.isEmpty()) {
            showBanner("No USB-C camera detected — check cable & camera power")
        }
    }

    fun connectDevice(deviceInfo: DetectedUsbDevice) {
        val raw = transport.findRawDevice(deviceInfo.deviceName)
        if (raw == null) {
            scanUsbBus()
            showBanner("Device no longer attached. Please reconnect USB-C cable.")
            return
        }
        if (transport.hasPermission(raw)) {
            connectToRawDevice(raw)
        } else {
            _uiState.update {
                it.copy(connectionStatus = ConnectionStatus.PermissionPending(deviceInfo.productName))
            }
            transport.requestPermission(raw)
        }
    }

    fun connectFirstCompatible() {
        val devices = transport.refreshDevices()
        val target = devices.firstOrNull { it.isEosRp }
            ?: devices.firstOrNull { it.isCanon }
            ?: devices.firstOrNull { it.isPtpCompatible }
        if (target == null) {
            showBanner("No PTP camera found on USB-C bus")
            return
        }
        connectDevice(target)
    }

    private fun connectToRawDevice(device: UsbDevice) {
        viewModelScope.launch {
            val label = device.productName ?: "Canon EOS RP"
            _uiState.update { it.copy(connectionStatus = ConnectionStatus.Connecting(label)) }

            val opened = transport.openDevice(device)
            if (!opened) {
                _uiState.update {
                    it.copy(connectionStatus = ConnectionStatus.Error("Unable to open PTP USB interface on $label."))
                }
                return@launch
            }

            val sessionResult = controller.openEosSession()
            sessionResult.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.Connected(
                            model = info?.model?.ifBlank { label } ?: label,
                            manufacturer = info?.manufacturer?.ifBlank { "Canon Inc." } ?: "Canon Inc.",
                            firmware = info?.deviceVersion?.ifBlank { "--" } ?: "--",
                            serialNumber = info?.serialNumber ?: "",
                        ),
                        statusBanner = "Connected to ${info?.model ?: label}",
                    )
                }
                startEventPolling()
                val hdmiControlOnly = preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE &&
                    preferences.value.usbControlOnlyMode
                if (hdmiControlOnly) {
                    appendLog("USB-C connected in Control-Only mode (USB EVF paused for clean HDMI)")
                    showBanner("USB-C Control-Only active")
                } else {
                    setLiveView(true)
                }
            }.onFailure { err ->
                transport.close()
                _uiState.update {
                    it.copy(connectionStatus = ConnectionStatus.Error(err.message ?: "PTP session error"))
                }
            }
        }
    }

    fun disconnectCamera() {
        viewModelScope.launch {
            stopSessionLoops()
            controller.closeEosSession()
            transport.close()
            val keepHdmi = preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE && hdmiService.isPreviewing
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Disconnected,
                    liveViewActive = if (keepHdmi) it.liveViewActive else false,
                    liveViewBitmap = if (keepHdmi) it.liveViewBitmap else null,
                    displayBitmap = if (keepHdmi) it.displayBitmap else null,
                    overlayMaskBitmap = if (keepHdmi) it.overlayMaskBitmap else null,
                    scopeBitmap = if (keepHdmi) it.scopeBitmap else null,
                    liveViewFps = if (keepHdmi) it.liveViewFps else 0f,
                    isRecordingVideo = false,
                    recordingElapsedSec = 0,
                    activeDial = ActiveDial.NONE,
                    statusBanner = if (keepHdmi) "USB-C disconnected (HDMI still active)" else "Disconnected safely",
                )
            }
        }
    }

    fun toggleLiveView() {
        if (preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE) {
            toggleHdmiPreview()
            return
        }
        if (!_uiState.value.isConnected) return
        setLiveView(!_uiState.value.liveViewActive)
    }

    private fun setLiveView(enable: Boolean) {
        if (enable) {
            _uiState.update { it.copy(liveViewActive = true) }
            startLiveViewLoop()
        } else {
            liveViewJob?.cancel()
            liveViewJob = null
            _uiState.update {
                it.copy(
                    liveViewActive = false,
                    liveViewFps = 0f,
                    overlayMaskBitmap = null,
                )
            }
            viewModelScope.launch { controller.setLiveViewEnabled(false) }
        }
    }

    private fun startLiveViewLoop() {
        liveViewJob?.cancel()
        liveViewJob = viewModelScope.launch {
            controller.setLiveViewEnabled(true)
            var frameCount = 0
            var windowStart = System.currentTimeMillis()
            var analysisTick = 0

            while (isActive && _uiState.value.isConnected && _uiState.value.liveViewActive) {
                val loopStart = System.currentTimeMillis()
                val packet = controller.fetchLiveViewFrame()
                if (packet != null) {
                    frameCount++
                    analysisTick++
                    val elapsed = packet.timestampMs - windowStart
                    val fps = if (elapsed >= 1000L) {
                        val computed = (frameCount * 1000f) / elapsed
                        frameCount = 0
                        windowStart = packet.timestampMs
                        computed
                    } else {
                        _uiState.value.liveViewFps
                    }

                    val prefs = preferences.value
                    val baseFrame = packet.bitmap
                    val gradedFrame = when {
                        prefs.showFalseColor -> CinemaScopes.renderFalseColor(baseFrame)
                        prefs.showBlueOnly -> CinemaScopes.renderBlueOnly(baseFrame)
                        prefs.selectedLutId != LutEngine.LUT_NONE_ID -> {
                            val cube = LutEngine.resolveLut(getApplication(), prefs.selectedLutId)
                            if (cube != null) {
                                LutEngine.applyLut(
                                    source = baseFrame,
                                    lut = cube,
                                    intensity = prefs.lutIntensity,
                                    splitCompare = prefs.lutSplitCompare,
                                    splitPosition = _uiState.value.lutSplitPosition,
                                )
                            } else {
                                baseFrame
                            }
                        }
                        else -> baseFrame
                    }

                    val hist = if (prefs.scopeMode == ScopeMode.HISTOGRAM && analysisTick % 2 == 0) {
                        FrameAnalyzer.analyze(baseFrame)
                    } else {
                        _uiState.value.histogram
                    }
                    val scopeBmp = if (prefs.scopeMode != ScopeMode.NONE && prefs.scopeMode != ScopeMode.HISTOGRAM && analysisTick % 2 == 0) {
                        when (prefs.scopeMode) {
                            ScopeMode.WAVEFORM -> CinemaScopes.renderWaveform(baseFrame)
                            ScopeMode.PARADE -> CinemaScopes.renderParade(baseFrame)
                            ScopeMode.VECTORSCOPE -> CinemaScopes.renderVectorscope(baseFrame)
                            else -> null
                        }
                    } else if (prefs.scopeMode == ScopeMode.NONE || prefs.scopeMode == ScopeMode.HISTOGRAM) {
                        null
                    } else {
                        _uiState.value.scopeBitmap
                    }

                    val overlay = if ((prefs.showFocusPeaking || prefs.showZebra) && !prefs.showFalseColor && analysisTick % 2 == 0) {
                        FrameAnalyzer.buildOverlayMask(
                            source = baseFrame,
                            focusPeaking = prefs.showFocusPeaking,
                            zebra = prefs.showZebra,
                            zebraIreThreshold = prefs.zebraIreThreshold,
                        )
                    } else if ((!prefs.showFocusPeaking && !prefs.showZebra) || prefs.showFalseColor) {
                        null
                    } else {
                        _uiState.value.overlayMaskBitmap
                    }

                    // Feed live frame into hardware H.264 proxy recorder if active
                    // Never bake False Color / Blue-Only calibration overlays into proxy MP4
                    var proxyFrames = _uiState.value.proxyFrameCount
                    if (proxyRecorder.isRecording) {
                        val frameForProxy = if (prefs.proxyBakeLut && !prefs.showFalseColor && !prefs.showBlueOnly) {
                            gradedFrame
                        } else {
                            baseFrame
                        }
                        proxyFrames = proxyRecorder.encodeFrame(
                            bitmap = frameForProxy,
                            flipScaleX = prefs.flipMode.scaleX,
                            flipScaleY = prefs.flipMode.scaleY,
                        )
                    }

                    _uiState.update {
                        it.copy(
                            liveViewBitmap = baseFrame,
                            displayBitmap = gradedFrame,
                            overlayMaskBitmap = overlay,
                            scopeBitmap = scopeBmp,
                            histogram = hist,
                            proxyFrameCount = proxyFrames,
                            liveViewFps = fps,
                            liveViewFrameSizeKb = packet.jpegSizeBytes / 1024,
                        )
                    }
                }
                val targetDelayMs = (1000L / preferences.value.liveViewFpsCap.coerceIn(10, 30))
                val spent = System.currentTimeMillis() - loopStart
                delay((targetDelayMs - spent).coerceAtLeast(16L))
            }
        }
    }

    private fun startEventPolling() {
        eventPollJob?.cancel()
        eventPollJob = viewModelScope.launch {
            var keepAliveTick = 0
            while (isActive && _uiState.value.isConnected) {
                val batch = controller.pollEvents()
                if (batch != null) {
                    applyEventBatch(batch)
                    if (batch.addedObjects.isNotEmpty() && preferences.value.autoSaveCaptures) {
                        batch.addedObjects
                            .filter { it.objectFormat == CanonEosConstants.OF_EXIF_JPEG }
                            .forEach { added ->
                                val bytes = controller.fetchFullObject(added.handle)
                                if (bytes != null) {
                                    val savedUri = MediaStoreSaver.saveJpeg(
                                        getApplication(),
                                        bytes,
                                        added.filename,
                                    )
                                    controller.acknowledgeTransfer(added.handle)
                                    if (savedUri != null) {
                                        showBanner("Saved ${added.filename} to Pictures/RP Tether")
                                        appendLog("Auto-saved ${added.filename}")
                                    }
                                }
                            }
                    }
                }
                keepAliveTick++
                if (keepAliveTick >= 20) {
                    keepAliveTick = 0
                    controller.keepAlive()
                }
                delay(350L)
            }
        }
    }

    private fun applyEventBatch(batch: com.example.usb.PtpProtocol.EosEventBatch) {
        _uiState.update { state ->
            var p = state.params
            for (u in batch.propertyUpdates) {
                p = when (u.propertyCode) {
                    CanonEosConstants.DPC_EOS_APERTURE -> p.copy(apertureCode = u.value)
                    CanonEosConstants.DPC_EOS_SHUTTER_SPEED -> p.copy(shutterCode = u.value)
                    CanonEosConstants.DPC_EOS_ISO -> p.copy(isoCode = u.value)
                    CanonEosConstants.DPC_EOS_EXPOSURE_COMP -> p.copy(evCode = u.value)
                    CanonEosConstants.DPC_EOS_WHITE_BALANCE -> p.copy(whiteBalanceCode = u.value)
                    CanonEosConstants.DPC_EOS_DRIVE_MODE -> p.copy(driveModeCode = u.value)
                    CanonEosConstants.DPC_EOS_METERING_MODE -> p.copy(meteringModeCode = u.value)
                    CanonEosConstants.DPC_EOS_AF_MODE -> p.copy(afModeCode = u.value)
                    CanonEosConstants.DPC_EOS_SHOOTING_MODE -> p.copy(shootingModeCode = u.value)
                    CanonEosConstants.DPC_EOS_BATTERY_LEVEL -> p.copy(batteryPercent = u.value.coerceIn(0, 100))
                    CanonEosConstants.DPC_EOS_AVAILABLE_SHOTS -> p.copy(availableShots = u.value.coerceAtLeast(0))
                    else -> p
                }
            }
            batch.availableValues.forEach { (prop, list) ->
                p = when (prop) {
                    CanonEosConstants.DPC_EOS_APERTURE -> p.copy(availableApertures = list)
                    CanonEosConstants.DPC_EOS_SHUTTER_SPEED -> p.copy(availableShutters = list)
                    CanonEosConstants.DPC_EOS_ISO -> p.copy(availableIsos = list)
                    else -> p
                }
            }
            state.copy(
                params = p,
                afConfirmed = batch.afSuccess ?: state.afConfirmed,
            )
        }
    }

    private fun stopSessionLoops() {
        liveViewJob?.cancel()
        liveViewJob = null
        eventPollJob?.cancel()
        eventPollJob = null
        thumbnailJob?.cancel()
        thumbnailJob = null
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        if (proxyRecorder.isRecording) {
            proxyTimerJob?.cancel()
            proxyTimerJob = null
            viewModelScope.launch {
                val saved = proxyRecorder.stop()
                _uiState.update {
                    it.copy(
                        isRecordingProxy = false,
                        proxyElapsedSec = 0,
                        lastProxyRecording = saved ?: it.lastProxyRecording,
                    )
                }
            }
        }
    }

    fun selectDial(dial: ActiveDial) {
        _uiState.update {
            it.copy(activeDial = if (it.activeDial == dial) ActiveDial.NONE else dial)
        }
    }

    fun setAperture(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_APERTURE, code) { it.copy(apertureCode = code) }
    fun setShutter(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_SHUTTER_SPEED, code) { it.copy(shutterCode = code) }
    fun setIso(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_ISO, code) { it.copy(isoCode = code) }
    fun setExposureComp(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_EXPOSURE_COMP, code) { it.copy(evCode = code) }
    fun setWhiteBalance(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_WHITE_BALANCE, code) { it.copy(whiteBalanceCode = code) }
    fun setDriveMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_DRIVE_MODE, code) { it.copy(driveModeCode = code) }
    fun setMeteringMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_METERING_MODE, code) { it.copy(meteringModeCode = code) }
    fun setAfMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_AF_MODE, code) { it.copy(afModeCode = code) }

    private fun writeProperty(
        propCode: Int,
        value: Int,
        optimisticUpdate: (CameraParameters) -> CameraParameters,
    ) {
        if (!_uiState.value.isConnected) {
            showBanner("Connect Canon EOS RP via USB-C to adjust settings")
            return
        }
        viewModelScope.launch {
            val ok = controller.setProperty(propCode, value)
            if (ok) {
                _uiState.update { it.copy(params = optimisticUpdate(it.params)) }
            } else {
                showBanner("Camera rejected setting in current mode dial position")
            }
        }
    }

    fun onLiveViewTap(normalizedX: Float, normalizedY: Float) {
        _uiState.update {
            it.copy(
                afReticleX = normalizedX.coerceIn(0.05f, 0.95f),
                afReticleY = normalizedY.coerceIn(0.05f, 0.95f),
                afConfirmed = null,
            )
        }
        if (!_uiState.value.isConnected) return
        viewModelScope.launch {
            controller.setLiveViewAfPosition(normalizedX, normalizedY)
            val afOk = controller.doAutoFocus()
            _uiState.update { it.copy(afConfirmed = afOk) }
        }
    }

    fun cycleLiveViewZoom() {
        val next = when (_uiState.value.liveViewZoom) {
            1 -> 5
            5 -> 10
            else -> 1
        }
        _uiState.update { it.copy(liveViewZoom = next) }
        if (_uiState.value.isConnected) {
            viewModelScope.launch { controller.setLiveViewZoom(next) }
        }
    }

    fun driveLens(stepCode: Int) {
        if (!_uiState.value.isConnected) return
        viewModelScope.launch { controller.driveLens(stepCode) }
    }

    fun toggleHalfPress() {
        if (!_uiState.value.isConnected) return
        val next = !_uiState.value.isHalfPressed
        _uiState.update { it.copy(isHalfPressed = next, afConfirmed = if (next) null else it.afConfirmed) }
        viewModelScope.launch {
            val ok = controller.halfPressShutter(next)
            if (next) _uiState.update { it.copy(afConfirmed = ok) }
        }
    }

    fun captureShutter() {
        if (!_uiState.value.isConnected) {
            showBanner("Connect Canon EOS RP via USB-C to capture")
            return
        }
        if (_uiState.value.isCapturing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true) }
            val ok = controller.triggerShutter()
            _uiState.update {
                it.copy(
                    isCapturing = false,
                    isHalfPressed = false,
                    shutterFlashTick = if (ok) it.shutterFlashTick + 1 else it.shutterFlashTick,
                )
            }
            if (!ok) showBanner("Shutter release blocked — check focus lock or card")
        }
    }

    fun toggleVideoRecord() {
        if (preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE) {
            toggleHdmiRecording()
            return
        }
        if (!_uiState.value.isConnected) {
            showBanner("Connect Canon EOS RP via USB-C to record video")
            return
        }
        val next = !_uiState.value.isRecordingVideo
        viewModelScope.launch {
            val ok = controller.setMovieRecording(next)
            if (ok) {
                _uiState.update { it.copy(isRecordingVideo = next, recordingElapsedSec = if (next) 0 else it.recordingElapsedSec) }
                if (next) startRecordingTimer() else stopRecordingTimer()
            } else {
                showBanner("Switch camera dial to Movie mode to record")
            }
        }
    }

    private fun startRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isRecordingVideo) {
                delay(1000L)
                _uiState.update { it.copy(recordingElapsedSec = it.recordingElapsedSec + 1) }
            }
        }
    }

    private fun stopRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
    }

    // Gallery
    fun loadCardGallery() {
        if (!_uiState.value.isConnected) return
        thumbnailJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(galleryLoading = true) }
            val items = controller.fetchCardMedia(maxItems = 60)
            _uiState.update { it.copy(galleryItems = items, galleryLoading = false) }
            thumbnailJob = launch {
                for (item in items) {
                    if (!isActive || !_uiState.value.isConnected) break
                    val thumb = controller.fetchThumbnail(item.objectHandle) ?: continue
                    _uiState.update { state ->
                        state.copy(
                            galleryItems = state.galleryItems.map {
                                if (it.objectHandle == item.objectHandle) it.copy(thumbnail = thumb) else it
                            },
                            selectedGalleryItem = state.selectedGalleryItem?.let { sel ->
                                if (sel.objectHandle == item.objectHandle) sel.copy(thumbnail = thumb) else sel
                            },
                        )
                    }
                }
            }
        }
    }

    fun setGalleryFilter(filter: GalleryFilter) {
        _uiState.update { it.copy(galleryFilter = filter) }
    }

    fun selectGalleryItem(item: CameraGalleryItem?) {
        _uiState.update { it.copy(selectedGalleryItem = item) }
    }

    fun downloadGalleryItem(item: CameraGalleryItem) {
        if (!_uiState.value.isConnected) return
        viewModelScope.launch {
            updateGalleryItem(item.objectHandle) { it.copy(isDownloading = true) }
            val bytes = controller.fetchFullObject(item.objectHandle)
            val saved = if (bytes != null) {
                MediaStoreSaver.saveJpeg(getApplication(), bytes, item.filename) != null
            } else {
                false
            }
            updateGalleryItem(item.objectHandle) { it.copy(isDownloading = false, savedToDevice = saved) }
            showBanner(
                if (saved) "Saved ${item.filename} to Pictures/RP Tether"
                else "Unable to save ${item.filename}",
            )
        }
    }

    private fun updateGalleryItem(handle: Int, transform: (CameraGalleryItem) -> CameraGalleryItem) {
        _uiState.update { state ->
            state.copy(
                galleryItems = state.galleryItems.map { if (it.objectHandle == handle) transform(it) else it },
                selectedGalleryItem = state.selectedGalleryItem?.let {
                    if (it.objectHandle == handle) transform(it) else it
                },
            )
        }
    }

    // Intervalometer
    fun updateIntervalometer(transform: (com.example.model.IntervalometerState) -> com.example.model.IntervalometerState) {
        _uiState.update { it.copy(intervalometer = transform(it.intervalometer)) }
    }

    fun startIntervalometer() {
        if (!_uiState.value.isConnected) {
            showBanner("Connect Canon EOS RP via USB-C to start intervalometer")
            return
        }
        val config = _uiState.value.intervalometer
        if (config.isRunning) return
        intervalometerJob?.cancel()
        intervalometerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    intervalometer = it.intervalometer.copy(
                        isRunning = true,
                        currentShot = 0,
                        countdownSec = config.initialDelaySec,
                        phaseLabel = "Initial delay",
                    )
                )
            }
            for (sec in config.initialDelaySec downTo 1) {
                if (!isActive || !_uiState.value.isConnected) break
                _uiState.update { it.copy(intervalometer = it.intervalometer.copy(countdownSec = sec)) }
                delay(1000L)
            }

            val baseEvIndex = CanonEosConstants.EXPOSURE_COMP_OPTIONS
                .indexOfFirst { it.code == (_uiState.value.params.evCode and 0xFF) }
                .takeIf { it >= 0 } ?: 9
            val evSteps = (config.bracketStepEv * 3f).roundToInt().coerceIn(1, 9)

            for (shot in 1..config.totalShots) {
                if (!isActive || !_uiState.value.isConnected) break
                _uiState.update {
                    it.copy(
                        intervalometer = it.intervalometer.copy(
                            currentShot = shot,
                            countdownSec = 0,
                            phaseLabel = if (config.bulbEnabled) "Exposing (Bulb)" else "Capturing",
                        )
                    )
                }

                if (config.bracketingEnabled) {
                    val offsets = listOf(-evSteps, 0, evSteps)
                    for (offset in offsets) {
                        if (!isActive || !_uiState.value.isConnected) break
                        val idx = (baseEvIndex + offset).coerceIn(0, CanonEosConstants.EXPOSURE_COMP_OPTIONS.lastIndex)
                        controller.setProperty(
                            CanonEosConstants.DPC_EOS_EXPOSURE_COMP,
                            CanonEosConstants.EXPOSURE_COMP_OPTIONS[idx].code,
                        )
                        delay(120L)
                        controller.triggerShutter(if (config.bulbEnabled) config.bulbDurationSec * 1000L else 0L)
                        delay(250L)
                    }
                    // Restore base EV
                    controller.setProperty(
                        CanonEosConstants.DPC_EOS_EXPOSURE_COMP,
                        CanonEosConstants.EXPOSURE_COMP_OPTIONS[baseEvIndex].code,
                    )
                } else {
                    val ok = controller.triggerShutter(
                        bulbHoldMs = if (config.bulbEnabled) config.bulbDurationSec * 1000L else 0L
                    )
                    if (ok) {
                        _uiState.update { it.copy(shutterFlashTick = it.shutterFlashTick + 1) }
                    }
                }

                if (shot < config.totalShots) {
                    _uiState.update { it.copy(intervalometer = it.intervalometer.copy(phaseLabel = "Waiting interval")) }
                    for (sec in config.intervalSec downTo 1) {
                        if (!isActive || !_uiState.value.isConnected) break
                        _uiState.update { it.copy(intervalometer = it.intervalometer.copy(countdownSec = sec)) }
                        delay(1000L)
                    }
                }
            }

            _uiState.update {
                it.copy(
                    intervalometer = it.intervalometer.copy(
                        isRunning = false,
                        countdownSec = 0,
                        phaseLabel = "Complete",
                    )
                )
            }
            showBanner("Interval sequence finished")
        }
    }

    fun stopIntervalometer() {
        intervalometerJob?.cancel()
        intervalometerJob = null
        _uiState.update {
            it.copy(
                intervalometer = it.intervalometer.copy(
                    isRunning = false,
                    countdownSec = 0,
                    phaseLabel = "Stopped",
                )
            )
        }
    }

    // Preferences & Cinema Controls
    fun setGridMode(mode: GridOverlayMode) = viewModelScope.launch { prefsRepo.setGridMode(mode) }
    fun setShowHistogram(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowHistogram(enabled) }
    fun setShowFocusPeaking(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowFocusPeaking(enabled) }
    fun setShowZebra(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowZebra(enabled) }
    fun setZebraIreThreshold(ire: Int) = viewModelScope.launch { prefsRepo.setZebraIreThreshold(ire) }
    fun setShowLevelLine(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowLevelLine(enabled) }
    fun setAutoSaveCaptures(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoSaveCaptures(enabled) }
    fun setKeepScreenAwake(enabled: Boolean) = viewModelScope.launch { prefsRepo.setKeepScreenAwake(enabled) }
    fun setLiveViewFpsCap(fps: Int) = viewModelScope.launch { prefsRepo.setLiveViewFpsCap(fps) }
    fun setScopeMode(mode: ScopeMode) = viewModelScope.launch { prefsRepo.setScopeMode(mode) }
    fun cycleScopeMode() {
        val next = ScopeMode.entries[(preferences.value.scopeMode.ordinal + 1) % ScopeMode.entries.size]
        setScopeMode(next)
    }
    fun setSelectedLutId(id: String) = viewModelScope.launch {
        prefsRepo.setSelectedLutId(id)
        if (id != LutEngine.LUT_NONE_ID) {
            appendLog("LUT active: ${_uiState.value.availableLuts.find { it.id == id }?.name ?: id}")
        }
    }
    fun setLutIntensity(intensity: Float) = viewModelScope.launch { prefsRepo.setLutIntensity(intensity) }
    fun setLutSplitCompare(enabled: Boolean) = viewModelScope.launch { prefsRepo.setLutSplitCompare(enabled) }
    fun setLutSplitPosition(pos: Float) {
        _uiState.update { it.copy(lutSplitPosition = pos.coerceIn(0.1f, 0.9f)) }
    }
    fun setShowFalseColor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowFalseColor(enabled) }
    fun setShowBlueOnly(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowBlueOnly(enabled) }
    fun setAspectMatte(matte: AspectMatte) = viewModelScope.launch { prefsRepo.setAspectMatte(matte) }
    fun setMatteOpacity(opacity: Float) = viewModelScope.launch { prefsRepo.setMatteOpacity(opacity) }
    fun setShowSafeZones(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowSafeZones(enabled) }
    fun setAnamorphicDesqueeze(mode: AnamorphicDesqueeze) = viewModelScope.launch { prefsRepo.setAnamorphicDesqueeze(mode) }
    fun cycleAnamorphicDesqueeze() {
        val next = AnamorphicDesqueeze.entries[(preferences.value.anamorphicDesqueeze.ordinal + 1) % AnamorphicDesqueeze.entries.size]
        setAnamorphicDesqueeze(next)
        appendLog("Anamorphic de-squeeze: ${next.label} (${next.aspectLabel(1.5f)})")
    }
    fun setFlipMode(mode: ImageFlipMode) = viewModelScope.launch { prefsRepo.setFlipMode(mode) }
    fun setProxyBakeLut(enabled: Boolean) = viewModelScope.launch { prefsRepo.setProxyBakeLut(enabled) }
    fun setProxyBakeDesqueeze(enabled: Boolean) = viewModelScope.launch { prefsRepo.setProxyBakeDesqueeze(enabled) }
    fun setProxyBitrateMbps(mbps: Int) = viewModelScope.launch { prefsRepo.setProxyBitrateMbps(mbps) }
    fun toggleCleanHudMode() {
        _uiState.update { it.copy(cleanHudMode = !it.cleanHudMode) }
    }

    fun toggleProxyRecording() {
        if (proxyRecorder.isRecording) {
            stopProxyRecording()
            return
        }
        val state = _uiState.value
        if (!state.isConnected) {
            showBanner("Connect Canon EOS RP via USB-C to record proxy MP4")
            return
        }
        val srcBitmap = state.liveViewBitmap
        if (srcBitmap == null) {
            showBanner("Start Live View before recording a mobile proxy")
            return
        }
        val prefs = preferences.value
        val desqueeze = if (prefs.proxyBakeDesqueeze) prefs.anamorphicDesqueeze.factor else 1.0f
        val (encW, encH) = ProxyVideoMath.computeEncoderDimensions(
            srcWidth = srcBitmap.width,
            srcHeight = srcBitmap.height,
            desqueezeFactor = desqueeze,
            maxLongEdge = 1280,
        )
        val activeLutName = if (prefs.proxyBakeLut && prefs.selectedLutId != LutEngine.LUT_NONE_ID) {
            state.availableLuts.find { it.id == prefs.selectedLutId }?.name
        } else {
            null
        }
        val config = ProxyRecordingConfig(
            width = encW,
            height = encH,
            bitrateMbps = prefs.proxyBitrateMbps,
            fpsHint = prefs.liveViewFpsCap.coerceIn(10, 30),
            bakeLut = prefs.proxyBakeLut,
            bakeDesqueeze = prefs.proxyBakeDesqueeze,
            lutLabel = activeLutName,
        )
        viewModelScope.launch {
            val res = proxyRecorder.start(config)
            res.onSuccess { filename ->
                _uiState.update {
                    it.copy(
                        isRecordingProxy = true,
                        proxyElapsedSec = 0,
                        proxyFrameCount = 0,
                        statusBanner = "Recording proxy MP4 (${encW}x${encH})",
                    )
                }
                startProxyTimer()
                appendLog("Saving mobile proxy to Movies/RP Tether/$filename")
            }.onFailure { err ->
                showBanner("Proxy encoder error: ${err.message ?: "Unsupported device codec"}")
            }
        }
    }

    private fun stopProxyRecording() {
        proxyTimerJob?.cancel()
        proxyTimerJob = null
        viewModelScope.launch {
            val saved = proxyRecorder.stop()
            _uiState.update {
                it.copy(
                    isRecordingProxy = false,
                    proxyElapsedSec = 0,
                    lastProxyRecording = saved ?: it.lastProxyRecording,
                )
            }
            if (saved != null) {
                showBanner("Saved proxy: ${saved.filename} (${saved.sizeLabel})")
            } else {
                showBanner("Proxy stopped (no frames recorded)")
            }
        }
    }

    private fun startProxyTimer() {
        proxyTimerJob?.cancel()
        proxyTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isRecordingProxy) {
                delay(1000L)
                _uiState.update { it.copy(proxyElapsedSec = it.proxyElapsedSec + 1) }
            }
        }
    }

    fun reloadAvailableLuts() {
        val custom = LutEngine.loadCustomLuts(getApplication())
        _uiState.update { it.copy(availableLuts = LutEngine.BUILT_IN_LUTS + custom) }
    }

    fun importCubeLutFromUri(uri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            var displayName = "ImportedLUT.cube"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.let { displayName = it }
                }
            }
            val result = try {
                resolver.openInputStream(uri)?.use { stream ->
                    LutEngine.importCubeFile(getApplication(), displayName, stream)
                } ?: Result.failure(IllegalStateException("Unable to read selected file"))
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { lut ->
                reloadAvailableLuts()
                prefsRepo.setSelectedLutId(lut.id)
                appendLog("Imported 3D LUT: ${lut.name}")
                showBanner("Imported & applied LUT: ${lut.name}")
            }.onFailure { err ->
                appendLog("LUT import failed: ${err.message}")
                showBanner("Invalid .cube file: ${err.message ?: "Parse error"}")
            }
        }
    }

    fun deleteCustomLut(id: String) {
        val removed = LutEngine.deleteCustomLut(getApplication(), id)
        if (removed) {
            if (preferences.value.selectedLutId == id) {
                setSelectedLutId(LutEngine.LUT_NONE_ID)
            }
            reloadAvailableLuts()
            showBanner("Deleted custom LUT")
        }
    }

    // HDMI/UVC Capture Card & USB-C Control-Only (v2)

    fun hasHdmiCameraPermission(): Boolean = hdmiService.hasCameraPermission()

    fun onHdmiPermissionDenied() {
        showBanner("Camera permission required for HDMI/UVC capture card")
        appendLog("HDMI/UVC permission denied")
    }

    fun scanHdmiDevices() {
        val found = hdmiService.discoverExternalCameras()
        _uiState.update { it.copy(hdmiDevices = found) }
        val prefsNow = preferences.value
        if (prefsNow.hdmiCameraId.isBlank() && found.isNotEmpty()) {
            val preferred = found.firstOrNull { it.isExternal } ?: found.first()
            viewModelScope.launch { prefsRepo.setHdmiCameraId(preferred.id) }
        }
        appendLog("HDMI/UVC scan: ${found.size} camera(s), ${found.count { it.isExternal }} external")
    }

    fun setVideoSourceMode(mode: VideoSourceMode) {
        viewModelScope.launch {
            val prev = preferences.value.videoSourceMode
            prefsRepo.setVideoSourceMode(mode)
            if (prev == mode) return@launch
            if (mode == VideoSourceMode.HDMI_CAPTURE) {
                if (preferences.value.usbControlOnlyMode) {
                    stopUsbLiveViewOnly()
                }
                scanHdmiDevices()
                showBanner("HDMI Capture mode active — tap Start Preview in USB Link")
            } else {
                hdmiTimerJob?.cancel()
                hdmiTimerJob = null
                hdmiService.stopAll()
                _uiState.update {
                    it.copy(
                        liveViewActive = false,
                        hdmiCaptureActive = false,
                        hdmiRecordingActive = false,
                        hdmiRecordingElapsedSec = 0,
                    )
                }
                if (_uiState.value.isConnected) {
                    setLiveView(true)
                }
                showBanner("Switched back to USB Live View")
            }
        }
    }

    fun setHdmiCamera(camera: ExternalCameraInfo) {
        viewModelScope.launch {
            prefsRepo.setHdmiCameraId(camera.id)
            if (hdmiService.isPreviewing && !hdmiService.isRecording) {
                startHdmiPreview(camera.id)
            }
        }
    }

    fun setHdmiCodec(codec: AndroidExternalCodec) = viewModelScope.launch { prefsRepo.setHdmiCodec(codec) }
    fun setHdmiRecordAudio(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHdmiRecordAudio(enabled) }
    fun setHdmiSyncCameraSdRec(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHdmiSyncCameraSdRec(enabled) }

    fun setUsbControlOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setUsbControlOnlyMode(enabled)
            if (enabled && preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE) {
                stopUsbLiveViewOnly()
                showBanner("USB-C Control-Only enabled (EVF paused)")
            }
        }
    }

    fun toggleHdmiPreview() {
        if (hdmiService.isRecording) {
            toggleHdmiRecording()
            return
        }
        if (hdmiService.isPreviewing) {
            hdmiService.stopAll()
            _uiState.update { it.copy(liveViewActive = false, liveViewFps = 0f) }
            showBanner("HDMI preview stopped")
        } else {
            val targetId = preferences.value.hdmiCameraId.ifBlank {
                _uiState.value.hdmiDevices.firstOrNull { it.isExternal }?.id
                    ?: _uiState.value.hdmiDevices.firstOrNull()?.id.orEmpty()
            }
            if (targetId.isBlank()) {
                scanHdmiDevices()
                showBanner("No external HDMI/UVC capture card found")
                return
            }
            startHdmiPreview(targetId)
        }
    }

    private fun startHdmiPreview(cameraId: String) {
        viewModelScope.launch {
            if (preferences.value.usbControlOnlyMode) {
                stopUsbLiveViewOnly()
            }
            val ok = hdmiService.startPreview(
                cameraId = cameraId,
                recordAudio = preferences.value.hdmiRecordAudio,
            ) { bmp, fps -> onHdmiPreviewFrame(bmp, fps) }
            if (ok) {
                _uiState.update { it.copy(liveViewActive = true) }
                showBanner("HDMI preview active ($cameraId)")
            } else {
                showBanner(hdmiService.status.value.lastError ?: "Failed to open HDMI capture device")
            }
        }
    }

    private fun toggleHdmiRecording() {
        val prefs = preferences.value
        val state = _uiState.value
        if (hdmiService.isRecording || state.hdmiRecordingActive) {
            hdmiTimerJob?.cancel()
            hdmiTimerJob = null
            if (state.isRecordingVideo) {
                viewModelScope.launch {
                    controller.setMovieRecording(false)
                    stopRecordingTimer()
                    _uiState.update { it.copy(isRecordingVideo = false) }
                }
            }
            val saved = hdmiService.stopRecording()
            _uiState.update {
                it.copy(
                    hdmiRecordingActive = false,
                    hdmiRecordingElapsedSec = 0,
                    hdmiLastRecording = saved ?: it.hdmiLastRecording,
                )
            }
            if (saved != null) {
                showBanner("Saved ${saved.codec.shortLabel}: ${saved.filename}")
            } else {
                showBanner("HDMI recording stopped")
            }
            return
        }

        if (!hdmiService.isPreviewing) {
            showBanner("Start HDMI capture preview first")
            return
        }
        val started = hdmiService.startRecording(
            codec = prefs.hdmiCodec,
            recordAudio = prefs.hdmiRecordAudio,
        )
        if (!started) {
            showBanner("Failed to start HDMI recording")
            return
        }
        _uiState.update { it.copy(hdmiRecordingActive = true, hdmiRecordingElapsedSec = 0) }
        hdmiTimerJob?.cancel()
        hdmiTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.hdmiRecordingActive) {
                delay(1000L)
                _uiState.update { it.copy(hdmiRecordingElapsedSec = it.hdmiRecordingElapsedSec + 1) }
            }
        }
        if (prefs.hdmiSyncCameraSdRec && state.isConnected) {
            viewModelScope.launch {
                val sdOk = controller.setMovieRecording(true)
                if (sdOk) {
                    _uiState.update { it.copy(isRecordingVideo = true, recordingElapsedSec = 0) }
                    startRecordingTimer()
                    showBanner("Recording HDMI [${prefs.hdmiCodec.shortLabel}] + Camera SD")
                } else {
                    appendLog("Camera SD sync skipped — switch dial to Movie")
                    showBanner("Recording HDMI [${prefs.hdmiCodec.shortLabel}]")
                }
            }
        } else {
            showBanner("Recording HDMI master [${prefs.hdmiCodec.shortLabel}]")
        }
    }

    private suspend fun stopUsbLiveViewOnly() {
        liveViewJob?.cancel()
        liveViewJob = null
        if (_uiState.value.isConnected) {
            controller.setLiveViewEnabled(false)
            appendLog("USB-C EVF stopped — keeping USB-C strictly for camera control")
        }
    }

    private fun onHdmiPreviewFrame(baseFrame: android.graphics.Bitmap, fps: Float) {
        if (!isHdmiFrameBusy.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                hdmiAnalysisTick++
                val prefs = preferences.value
                val graded = when {
                    prefs.showFalseColor -> CinemaScopes.renderFalseColor(baseFrame)
                    prefs.showBlueOnly -> CinemaScopes.renderBlueOnly(baseFrame)
                    prefs.selectedLutId != LutEngine.LUT_NONE_ID -> {
                        val cube = LutEngine.resolveLut(getApplication(), prefs.selectedLutId)
                        if (cube != null) {
                            LutEngine.applyLut(
                                source = baseFrame,
                                lut = cube,
                                intensity = prefs.lutIntensity,
                                splitCompare = prefs.lutSplitCompare,
                                splitPosition = _uiState.value.lutSplitPosition,
                            )
                        } else baseFrame
                    }
                    else -> baseFrame
                }
                val tick = hdmiAnalysisTick
                val hist = if (prefs.scopeMode == ScopeMode.HISTOGRAM && tick % 3 == 0) {
                    FrameAnalyzer.analyze(baseFrame)
                } else _uiState.value.histogram
                val scopeBmp = if (prefs.scopeMode != ScopeMode.NONE && prefs.scopeMode != ScopeMode.HISTOGRAM && tick % 3 == 0) {
                    when (prefs.scopeMode) {
                        ScopeMode.WAVEFORM -> CinemaScopes.renderWaveform(baseFrame)
                        ScopeMode.PARADE -> CinemaScopes.renderParade(baseFrame)
                        ScopeMode.VECTORSCOPE -> CinemaScopes.renderVectorscope(baseFrame)
                        else -> null
                    }
                } else if (prefs.scopeMode == ScopeMode.NONE || prefs.scopeMode == ScopeMode.HISTOGRAM) null
                else _uiState.value.scopeBitmap
                val overlay = if ((prefs.showFocusPeaking || prefs.showZebra) && !prefs.showFalseColor && tick % 3 == 0) {
                    FrameAnalyzer.buildOverlayMask(
                        source = baseFrame,
                        focusPeaking = prefs.showFocusPeaking,
                        zebra = prefs.showZebra,
                        zebraIreThreshold = prefs.zebraIreThreshold,
                    )
                } else if ((!prefs.showFocusPeaking && !prefs.showZebra) || prefs.showFalseColor) null
                else _uiState.value.overlayMaskBitmap

                _uiState.update {
                    it.copy(
                        liveViewActive = true,
                        liveViewBitmap = baseFrame,
                        displayBitmap = graded,
                        overlayMaskBitmap = overlay,
                        scopeBitmap = scopeBmp,
                        histogram = hist,
                        liveViewFps = fps,
                    )
                }
            } finally {
                isHdmiFrameBusy.set(false)
            }
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(protocolLogs = emptyList()) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun showBanner(message: String) {
        bannerClearJob?.cancel()
        _uiState.update { it.copy(statusBanner = message) }
        bannerClearJob = viewModelScope.launch {
            delay(3600L)
            _uiState.update { if (it.statusBanner == message) it.copy(statusBanner = null) else it }
        }
    }

    private fun appendLog(message: String) {
        val entry = LogEntry(
            id = logSeq.getAndIncrement(),
            timestamp = timeFmt.format(Date()),
            message = message,
        )
        _uiState.update { state ->
            state.copy(protocolLogs = (listOf(entry) + state.protocolLogs).take(120))
        }
    }
}
