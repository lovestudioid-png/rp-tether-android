package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AndroidExternalCodec
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaScopes
import com.example.cinema.GyroflowLogger
import com.example.cinema.HdmiUvcCaptureService
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ProxyMp4Recorder
import com.example.cinema.ProxyRecordingConfig
import com.example.cinema.ProxyVideoMath
import com.example.cinema.ScopeMode
import com.example.cinema.ScopeSize
import com.example.cinema.UiScreenRecordService
import com.example.cinema.VideoSourceMode
import com.example.data.GridOverlayMode
import com.example.data.MonitorPreferences
import com.example.data.MonitorPreferencesRepository
import com.example.model.ActiveDial
import com.example.model.AppDestination
import com.example.model.CameraGalleryItem
import com.example.model.CameraParameters
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.model.GalleryFilter
import com.example.model.GallerySource
import com.example.model.LocalMediaItem
import com.example.model.LogEntry
import com.example.model.MediaKind
import com.example.model.QuickSettingsTab
import com.example.usb.CanonCameraController
import com.example.usb.CanonCameraProfiles
import com.example.usb.CanonEosConstants
import com.example.usb.CanonRuntimeCapabilities
import com.example.usb.CanonUsbTransport
import com.example.usb.DetectedUsbDevice
import com.example.usb.EosRpCapabilities
import com.example.usb.EosRpDialMode
import com.example.usb.EosRpDialTracker
import com.example.usb.FocusRangeState
import com.example.usb.FocusWheelMath
import com.example.usb.FocusWheelSpeed
import com.example.usb.FrameAnalyzer
import com.example.usb.MediaStoreSaver
import com.example.usb.PtpProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt
import kotlin.math.sign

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
    private val gyroLogger = GyroflowLogger(application) { message -> appendLog(message) }
    private val hdmiCapture = HdmiUvcCaptureService(application) { message -> appendLog(message) }
    private val dialTracker = EosRpDialTracker()
    private val dialMapLoaded = AtomicBoolean(false)
    @Volatile
    private var lastCameraRecordState: Int = -1
    @Volatile
    private var lastDialWheelMode: EosRpDialMode? = null
    private val lastRawPropDumpByCode = java.util.concurrent.ConcurrentHashMap<Int, String>()
    private val lastRawAvailDumpByCode = java.util.concurrent.ConcurrentHashMap<Int, String>()
    @Volatile
    private var pendingHdmiStart: Boolean = false

    private val isAfBusy = AtomicBoolean(false)
    private val isShutterBusy = AtomicBoolean(false)
    private val isGalleryBusy = AtomicBoolean(false)
    private val isPropertyBusy = AtomicBoolean(false)
    private val propertyWriteMutex = Mutex()
    private val pendingFocusNotches = java.util.concurrent.atomic.AtomicInteger(0)
    private var focusDriveJob: Job? = null
    private var focusHoldJob: Job? = null
    private var mfAfSyncJob: Job? = null
    @Volatile
    private var lastFocusLimitHapticMs: Long = 0L
    @Volatile
    private var lastAfDisabledBannerMs: Long = 0L
    @Volatile
    private var autoEnabledPeakingForMf: Boolean = false
    @Volatile
    private var pausedServoAfForMf: Boolean = false
    @Volatile
    private var pausedContinuousAfForMf: Boolean = false
    @Volatile
    private var lastServoAfValue: Int? = null
    @Volatile
    private var lastContinuousAfValue: Int? = null
    @Volatile
    private var activeDestination: AppDestination = AppDestination.MONITOR
    @Volatile
    private var hwZoomSupportedForMode: Boolean? = null
    @Volatile
    private var liveIntensityOverride: Float? = null

    private var liveViewJob: Job? = null
    private var eventPollJob: Job? = null
    private var intervalometerJob: Job? = null
    private var bannerClearJob: Job? = null
    private var thumbnailJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var proxyTimerJob: Job? = null
    private var gyroTimerJob: Job? = null
    private var hdmiTimerJob: Job? = null
    private var hdmiFrameJob: Job? = null
    private var afJob: Job? = null
    private var reprocessJob: Job? = null

    init {
        transport.register(
            onPermission = { device, granted ->
                if (granted) {
                    connectToRawDevice(device)
                } else {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.Error("USB permission denied by Android."),
                            statusBanner = "USB permission required to control Canon camera",
                        )
                    }
                }
            },
            onDetached = {
                stopSessionLoops()
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.Disconnected,
                        liveViewActive = false,
                        liveViewBitmap = null,
                        displayBitmap = null,
                        overlayMaskBitmap = null,
                        scopeBitmap = null,
                        liveViewFps = 0f,
                        liveViewZoom = 1,
                        hardwareZoomActive = false,
                        previewPanX = 0f,
                        previewPanY = 0f,
                        isRecordingVideo = false,
                        recordingElapsedSec = 0,
                        isHalfPressed = false,
                        activeDial = ActiveDial.NONE,
                        focusRange = FocusRangeState(),
                        statusBanner = "Camera disconnected from USB-C",
                    )
                }
            },
        )
        viewModelScope.launch {
            transport.detectedDevices.collect { devices ->
                _uiState.update { it.copy(detectedDevices = devices) }
            }
        }
        // Reprocess the current displayed frame instantaneously whenever any look/scope/overlay changes
        viewModelScope.launch {
            preferences
                .map { p ->
                    listOf(
                        p.selectedLutId,
                        p.lutIntensity,
                        p.lutSplitCompare,
                        p.showFalseColor,
                        p.showBlueOnly,
                        p.showFocusPeaking,
                        p.showZebra,
                        p.zebraIreThreshold,
                        p.scopeMode,
                    )
                }
                .distinctUntilChanged()
                .collect {
                    reprocessCurrentFrame()
                }
        }
        viewModelScope.launch {
            preferences
                .map { it.dialCodeMapEncoded to it.dialCodeMapsEncoded }
                .distinctUntilChanged()
                .collect { (legacyEncoded, byModelEncoded) ->
                    if (dialMapLoaded.compareAndSet(false, true)) {
                        val activeId = _uiState.value.activeProfile.id
                        val byModel = MonitorPreferencesRepository.decodeDialMaps(byModelEncoded)
                        val seed = byModel[activeId] ?: if (activeId == "eos_rp") legacyEncoded else ""
                        if (seed.isNotBlank()) {
                            dialTracker.loadPersistedMap(seed)
                            appendLog("Loaded ${dialTracker.learnedCodesSnapshot().size} learned dial code(s)")
                        }
                    }
                }
        }
        viewModelScope.launch {
            var lastTick = 0
            var wasRecording = false
            UiScreenRecordService.state.collect { svc ->
                val justStopped = wasRecording && !svc.isRecording
                wasRecording = svc.isRecording
                _uiState.update { st ->
                    val feedActive = proxyRecorder.isRecording
                    st.copy(
                        isRecordingUiProxy = svc.isRecording,
                        isRecordingProxy = svc.isRecording || feedActive,
                        proxyElapsedSec = if (svc.isRecording) svc.elapsedSec else if (feedActive) st.proxyElapsedSec else 0,
                        proxyActualFps = if (svc.isRecording) ProxyVideoMath.TARGET_CFR_FPS.toFloat() else st.proxyActualFps,
                        lastProxyRecording = svc.lastResult ?: st.lastProxyRecording,
                    )
                }
                if (justStopped && gyroLogger.isLogging && !_uiState.value.isRecordingVideo && !proxyRecorder.isRecording) {
                    stopGyroLogging(announce = true)
                }
                if (svc.resultTick > lastTick) {
                    lastTick = svc.resultTick
                    val saved = svc.lastResult
                    val err = svc.lastError
                    if (err != null) {
                        appendLog("UI recording: $err")
                        showBanner(err)
                    } else if (saved != null) {
                        appendLog("Saved full-UI tutorial MP4: ${saved.filename} (${saved.width}x${saved.height}, ${saved.sizeLabel})")
                        loadLocalMedia()
                        showBanner("Saved tutorial: ${saved.filename} (${saved.durationSec}s • ${saved.sizeLabel})")
                    }
                }
            }
        }
        viewModelScope.launch {
            var lastErrorTick = 0
            var wasHdmiRecording = false
            hdmiCapture.status.collect { st ->
                val startedRec = !wasHdmiRecording && st.isRecording
                val stoppedRec = wasHdmiRecording && !st.isRecording
                wasHdmiRecording = st.isRecording
                if (startedRec) {
                    startHdmiTimer()
                    val wantGyro = preferences.value.gyroLogEnabled && gyroLogger.hasGyroSensor
                    if (wantGyro && !gyroLogger.isLogging) startGyroLoggingInternal("HDMI")
                    val audioTag = when {
                        st.hasUsbAudioInput && preferences.value.hdmiRecordAudio -> "USB Audio"
                        preferences.value.hdmiRecordAudio -> "Phone Mic"
                        else -> "Video only"
                    }
                    showBanner("Recording HDMI ${st.negotiatedBitrateMbps}M/${st.targetFps}p ($audioTag)")
                } else if (stoppedRec) {
                    hdmiTimerJob?.cancel()
                    hdmiTimerJob = null
                }
                if (st.errorTick > lastErrorTick && st.lastError != null) {
                    lastErrorTick = st.errorTick
                    showBanner(st.lastError)
                }
                _uiState.update { ui ->
                    ui.copy(
                        hdmiPreviewActive = st.isPreviewing,
                        isRecordingHdmi = st.isRecording,
                        isStartingHdmiRec = st.isStartingRecording,
                        hdmiFps = st.previewFps,
                        hdmiWidth = st.width,
                        hdmiHeight = st.height,
                        hdmiNegotiatedBitrateMbps = st.negotiatedBitrateMbps,
                        hasUsbAudioInput = st.hasUsbAudioInput,
                        usbAudioLabel = st.usbAudioLabel,
                    )
                }
            }
        }
        hdmiCapture.registerHotplugCallback { cams ->
            val prevExt = _uiState.value.availableExternalCameras.count { it.isExternal }
            val newExt = cams.count { it.isExternal }
            val storage = hdmiCapture.queryStorageStatus(
                codec = preferences.value.hdmiCodec,
                hasAudio = preferences.value.hdmiRecordAudio,
            )
            _uiState.update { it.copy(availableExternalCameras = cams, storageStatus = storage) }
            if (newExt > prevExt) {
                showBanner("HDMI/UVC capture card connected — tap HDMI RDY on Monitor")
            } else if (newExt < prevExt) {
                showBanner("HDMI/UVC capture card disconnected")
            }
        }
        val initCams = hdmiCapture.discoverExternalCameras()
        val initStorage = hdmiCapture.queryStorageStatus(
            codec = preferences.value.hdmiCodec,
            hasAudio = preferences.value.hdmiRecordAudio,
        )
        _uiState.update {
            it.copy(
                availableExternalCameras = initCams,
                storageStatus = initStorage,
                gyroSensorAvailable = gyroLogger.hasGyroSensor,
            )
        }
        reloadAvailableLuts()
        appendLog(
            "USB Host initialized (${CanonCameraProfiles.ALL_PROFILES.size} Canon EOS profiles + live PTP detection) • " +
                "Phone IMU gyro=${if (gyroLogger.hasGyroSensor) "ready" else "missing"}"
        )
    }

    fun setActiveDestination(destination: AppDestination) {
        activeDestination = destination
        val p = preferences.value
        if (destination == AppDestination.MONITOR && _uiState.value.isConnected && _uiState.value.liveViewActive &&
            !p.usbControlOnlyMode && p.videoSourceMode != VideoSourceMode.HDMI_CAPTURE
        ) {
            if (liveViewJob?.isActive != true) {
                startLiveViewLoop()
            }
        }
    }

    override fun onCleared() {
        stopSessionLoops()
        hdmiTimerJob?.cancel()
        hdmiFrameJob?.cancel()
        hdmiCapture.release()
        intervalometerJob?.cancel()
        afJob?.cancel()
        reprocessJob?.cancel()
        transport.close()
        transport.unregister()
        super.onCleared()
    }

    fun scanUsbBus() {
        val found = transport.refreshDevices()
        appendLog("Scanned USB-C bus: ${found.size} device(s) detected")
        val canon = found.firstOrNull { it.isKnownCanonModel }
            ?: found.firstOrNull { it.isCanon }
            ?: found.firstOrNull { it.isPtpCompatible }
        if (canon != null) {
            showBanner("Detected ${canon.detectedProfile.shortBadge} (${canon.vidHex}:${canon.pidHex})")
        } else if (found.isEmpty()) {
            showBanner("No USB camera detected — check cable & camera power")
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
        val target = devices.firstOrNull { it.isKnownCanonModel }
            ?: devices.firstOrNull { it.isCanon }
            ?: devices.firstOrNull { it.isPtpCompatible }
        if (target == null) {
            showBanner("No PTP camera found on USB bus")
            return
        }
        connectDevice(target)
    }

    private fun connectToRawDevice(device: UsbDevice) {
        viewModelScope.launch {
            val usbProfile = CanonCameraProfiles.detectByUsb(
                vendorId = device.vendorId,
                productId = device.productId,
                productName = device.productName,
            )
            val label = device.productName ?: usbProfile.displayName
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Connecting(label),
                    activeProfile = usbProfile,
                    runtimeCapabilities = CanonRuntimeCapabilities(usbProfile),
                )
            }

            val opened = transport.openDevice(device)
            if (!opened) {
                val msg = "Unable to open PTP USB interface on $label."
                _uiState.update { it.copy(connectionStatus = ConnectionStatus.Error(msg)) }
                showBanner(msg)
                return@launch
            }

            val sessionResult = controller.openEosSession()
            sessionResult.onSuccess { info ->
                val detectedProfile = CanonCameraProfiles.detect(
                    vendorId = device.vendorId,
                    productId = device.productId,
                    usbProductName = device.productName,
                    ptpModelName = info?.model,
                )
                val runtimeCaps = CanonCameraProfiles.refineWithDeviceInfo(detectedProfile, info)
                controller.configureCapabilities(runtimeCaps)
                dialTracker.setDialRing(detectedProfile.dialSequence)

                // Load this camera model's learned 0xD105 dial code map (isolated per model)
                val prefsNow = preferences.value
                val mapsByModel = MonitorPreferencesRepository.decodeDialMaps(prefsNow.dialCodeMapsEncoded)
                val savedMap = mapsByModel[detectedProfile.id]
                    ?: if (detectedProfile.id == CanonCameraProfiles.EOS_RP.id) prefsNow.dialCodeMapEncoded else ""
                dialTracker.loadPersistedMap(savedMap)
                dialMapLoaded.set(true)

                // Reset tracker to M anchor on connect
                dialTracker.resetToManual(bindCurrentRawCode = false)

                val displayModel = info?.model?.ifBlank { detectedProfile.displayName } ?: detectedProfile.displayName
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.Connected(
                            model = displayModel,
                            manufacturer = info?.manufacturer?.ifBlank { "Canon Inc." } ?: "Canon Inc.",
                            firmware = info?.deviceVersion?.ifBlank { "--" } ?: "--",
                            serialNumber = info?.serialNumber ?: "",
                            profile = detectedProfile,
                            runtimeCaps = runtimeCaps,
                        ),
                        activeProfile = detectedProfile,
                        runtimeCapabilities = runtimeCaps,
                        params = it.params.copy(
                            dialMode = EosRpDialMode.M,
                            dialDirectionCw = true,
                            isMovieStandby = false,
                        ),
                        quickSettingsTab = QuickSettingsTab.PHOTO,
                        statusBanner = "Auto-tuned for ${detectedProfile.shortBadge} • ${runtimeCaps.recommendedLiveViewFps}fps",
                    )
                }
                // Auto-optimize Live View FPS cap to the camera's recommended safe USB throughput
                prefsRepo.setLiveViewFpsCap(runtimeCaps.recommendedLiveViewFps)
                appendLog("Profile matched: ${detectedProfile.displayName} (${detectedProfile.family.label}) • ${runtimeCaps.optimizationSummary}")
                if (detectedProfile.limitationNote.isNotBlank()) {
                    appendLog("Model notes: ${detectedProfile.limitationNote}")
                }
                if (savedMap.isNotBlank()) {
                    appendLog("Loaded ${dialTracker.learnedCodesSnapshot().size} learned dial code(s) for ${detectedProfile.shortBadge}")
                }
                hwZoomSupportedForMode = null
                // Immediately apply initial property dump & available ranges buffered during session open
                controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                startEventPolling()
                val p = preferences.value
                if (!p.usbControlOnlyMode && p.videoSourceMode != VideoSourceMode.HDMI_CAPTURE) {
                    setLiveView(true)
                } else {
                    appendLog("USB-C Control-Only / HDMI mode active — USB Live View polling paused")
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
            _uiState.update {
                it.copy(
                    connectionStatus = ConnectionStatus.Disconnected,
                    liveViewActive = false,
                    liveViewBitmap = null,
                    displayBitmap = null,
                    overlayMaskBitmap = null,
                    scopeBitmap = null,
                    liveViewFps = 0f,
                    liveViewZoom = 1,
                    hardwareZoomActive = false,
                    previewPanX = 0f,
                    previewPanY = 0f,
                    isRecordingVideo = false,
                    recordingElapsedSec = 0,
                    activeDial = ActiveDial.NONE,
                    focusRange = FocusRangeState(),
                    statusBanner = "Disconnected safely",
                )
            }
        }
    }

    fun toggleLiveView() {
        if (!_uiState.value.isConnected) return
        setLiveView(!_uiState.value.liveViewActive)
    }

    fun restartLiveView() {
        if (!_uiState.value.isConnected) return
        _uiState.update { it.copy(liveViewActive = true) }
        appendLog("Restarting Live View stream...")
        startLiveViewLoop()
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
            viewModelScope.launch {
                propertyWriteMutex.withLock {
                    isPropertyBusy.set(true)
                    try {
                        delay(25L)
                        controller.setLiveViewEnabled(false)
                    } finally {
                        isPropertyBusy.set(false)
                    }
                }
            }
        }
    }

    private suspend fun processFrame(
        baseFrame: android.graphics.Bitmap,
        prefs: MonitorPreferences,
        includeAnalysis: Boolean,
    ): ProcessedFrame {
        val lutMaxSide = 480
        val effectiveIntensity = liveIntensityOverride ?: prefs.lutIntensity
        val gradedFrame = when {
            prefs.showFalseColor -> CinemaScopes.renderFalseColor(baseFrame)
            prefs.showBlueOnly -> CinemaScopes.renderBlueOnly(baseFrame)
            prefs.selectedLutId != LutEngine.LUT_NONE_ID -> {
                val cube = LutEngine.resolveLut(getApplication(), prefs.selectedLutId)
                if (cube != null) {
                    LutEngine.applyLut(
                        source = baseFrame,
                        lut = cube,
                        intensity = effectiveIntensity,
                        splitCompare = prefs.lutSplitCompare,
                        splitPosition = _uiState.value.lutSplitPosition,
                        maxSide = lutMaxSide,
                    )
                } else {
                    baseFrame
                }
            }
            else -> baseFrame
        }

        val hist = if (prefs.scopeMode == ScopeMode.HISTOGRAM && includeAnalysis) {
            FrameAnalyzer.analyze(baseFrame)
        } else {
            _uiState.value.histogram
        }
        val scopeBmp = when {
            prefs.scopeMode == ScopeMode.NONE || prefs.scopeMode == ScopeMode.HISTOGRAM -> null
            includeAnalysis -> when (prefs.scopeMode) {
                ScopeMode.WAVEFORM -> CinemaScopes.renderWaveform(baseFrame)
                ScopeMode.PARADE -> CinemaScopes.renderParade(baseFrame)
                ScopeMode.VECTORSCOPE -> CinemaScopes.renderVectorscope(baseFrame)
                ScopeMode.NONE, ScopeMode.HISTOGRAM -> null
            }
            else -> _uiState.value.scopeBitmap
        }

        val overlay = when {
            (!prefs.showFocusPeaking && !prefs.showZebra) || prefs.showFalseColor -> null
            includeAnalysis -> FrameAnalyzer.buildOverlayMask(
                source = baseFrame,
                focusPeaking = prefs.showFocusPeaking,
                zebra = prefs.showZebra,
                zebraIreThreshold = prefs.zebraIreThreshold,
            )
            else -> _uiState.value.overlayMaskBitmap
        }

        return ProcessedFrame(gradedFrame, overlay, scopeBmp, hist)
    }

    private data class ProcessedFrame(
        val displayBitmap: android.graphics.Bitmap,
        val overlayMask: android.graphics.Bitmap?,
        val scopeBitmap: android.graphics.Bitmap?,
        val histogram: com.example.usb.HistogramData,
    )

    private fun reprocessCurrentFrame() {
        val base = _uiState.value.liveViewBitmap ?: return
        if (base.isRecycled) return
        reprocessJob?.cancel()
        reprocessJob = viewModelScope.launch {
            try {
                val processed = processFrame(base, preferences.value, includeAnalysis = true)
                _uiState.update { state ->
                    // Avoid overwriting a newer frame if base already changed while computing
                    if (state.liveViewBitmap === base) {
                        state.copy(
                            displayBitmap = processed.displayBitmap,
                            overlayMaskBitmap = processed.overlayMask,
                            scopeBitmap = processed.scopeBitmap,
                            histogram = processed.histogram,
                        )
                    } else {
                        state
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
            }
        }
    }

    private fun startLiveViewLoop() {
        liveViewJob?.cancel()
        liveViewJob = viewModelScope.launch {
            controller.setLiveViewEnabled(true)
            var frameCount = 0
            var windowStart = System.currentTimeMillis()
            var lastFrameMs = System.currentTimeMillis()
            var analysisTick = 0
            var consecutiveErrors = 0

            while (isActive && _uiState.value.isConnected && _uiState.value.liveViewActive) {
                // Yield the USB bus cleanly while Gallery, AF, Shutter, or Property Write holds priority
                if (activeDestination == AppDestination.GALLERY || isAfBusy.get() || isShutterBusy.get() || isGalleryBusy.get() || isPropertyBusy.get()) {
                    delay(65L)
                    lastFrameMs = System.currentTimeMillis()
                    continue
                }

                val loopStart = System.currentTimeMillis()
                try {
                    when (val result = controller.fetchLiveViewFrame()) {
                        is CanonCameraController.LiveViewResult.Frame -> {
                            consecutiveErrors = 0
                            val packet = result.packet
                            lastFrameMs = packet.timestampMs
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
                            val proxyActive = proxyRecorder.isRecording
                            // While recording proxy, throttle software analysis so CPU stays focused on 24fps CFR
                            val runAnalysis = if (proxyActive) {
                                (analysisTick % 4 == 0)
                            } else {
                                (analysisTick % 2 == 0) || _uiState.value.displayBitmap == null
                            }
                            val processed = processFrame(
                                baseFrame = baseFrame,
                                prefs = prefs,
                                includeAnalysis = runAnalysis,
                            )

                            // Lock-free frame handoff to dedicated 24fps CFR proxy pacer loop
                            // Never bake False Color / Blue-Only calibration overlays into proxy MP4
                            if (proxyActive) {
                                val frameForProxy = if (prefs.proxyBakeLut && !prefs.showFalseColor && !prefs.showBlueOnly) {
                                    processed.displayBitmap
                                } else {
                                    baseFrame
                                }
                                proxyRecorder.submitFrame(
                                    bitmap = frameForProxy,
                                    flipScaleX = prefs.flipMode.scaleX,
                                    flipScaleY = prefs.flipMode.scaleY,
                                )
                            }

                            _uiState.update {
                                it.copy(
                                    liveViewBitmap = baseFrame,
                                    displayBitmap = processed.displayBitmap,
                                    overlayMaskBitmap = processed.overlayMask,
                                    scopeBitmap = processed.scopeBitmap,
                                    histogram = processed.histogram,
                                    proxyFrameCount = if (proxyActive) proxyRecorder.currentFrameCount else it.proxyFrameCount,
                                    proxyActualFps = if (proxyActive) proxyRecorder.currentFps else it.proxyActualFps,
                                    liveViewFps = fps,
                                    liveViewFrameSizeKb = packet.jpegSizeBytes / 1024,
                                )
                            }
                        }
                        CanonCameraController.LiveViewResult.Busy -> {
                            delay(45L)
                        }
                        CanonCameraController.LiveViewResult.NotReady -> {
                            delay(70L)
                        }
                        is CanonCameraController.LiveViewResult.Error -> {
                            consecutiveErrors++
                            delay(100L)
                        }
                    }

                    // Watchdog: auto-recover stalled EOS EVF stream without freezing UI
                    val stalledMs = System.currentTimeMillis() - lastFrameMs
                    if (consecutiveErrors >= 6 || stalledMs > 2800L) {
                        appendLog("Live View stalled (${stalledMs}ms) — recovering EVF stream")
                        consecutiveErrors = 0
                        lastFrameMs = System.currentTimeMillis()
                        controller.setLiveViewEnabled(true)
                        delay(120L)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    consecutiveErrors++
                    appendLog("Live View frame warning: ${e.message ?: "decode error"}")
                    delay(120L)
                }

                val targetDelayMs = (1000L / preferences.value.liveViewFpsCap.coerceIn(10, 30))
                val spent = System.currentTimeMillis() - loopStart
                val remainingMs = targetDelayMs - spent
                delay(remainingMs.coerceAtLeast(12L))
            }
        }
    }

    private fun startEventPolling() {
        eventPollJob?.cancel()
        eventPollJob = viewModelScope.launch {
            var keepAliveTick = 0
            while (isActive && _uiState.value.isConnected) {
                if (isAfBusy.get() || isShutterBusy.get() || isGalleryBusy.get() || isPropertyBusy.get()) {
                    delay(200L)
                    continue
                }
                try {
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                    val batch = controller.pollEvents()
                    if (batch != null) {
                        applyEventBatch(batch)
                        val addedList = batch.addedObjects
                        // Drain any follow-up event pages promptly so Canon's queue never backs up into DeviceBusy
                        if (batch.propertyUpdates.isNotEmpty() || batch.availableValues.isNotEmpty()) {
                            controller.drainEventQueue(maxPages = 2)
                            controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                        }
                        if (addedList.isNotEmpty() && preferences.value.autoSaveCaptures && !isShutterBusy.get()) {
                            addedList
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
                    if (keepAliveTick >= 15) {
                        keepAliveTick = 0
                        controller.keepAlive()
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                }
                delay(450L)
            }
        }
    }

    private fun applyBatchToParams(current: CameraParameters, batch: PtpProtocol.EosEventBatch): CameraParameters {
        var p = current
        for (u in batch.propertyUpdates) {
            p = when (u.propertyCode) {
                CanonEosConstants.DPC_EOS_APERTURE -> p.copy(apertureCode = u.value)
                CanonEosConstants.DPC_EOS_SHUTTER_SPEED -> p.copy(shutterCode = u.value)
                CanonEosConstants.DPC_EOS_ISO -> p.copy(isoCode = u.value)
                CanonEosConstants.DPC_EOS_EXPOSURE_COMP -> p.copy(evCode = u.value)
                CanonEosConstants.DPC_EOS_WHITE_BALANCE -> p.copy(whiteBalanceCode = u.value)
                CanonEosConstants.DPC_EOS_COLOR_TEMP,
                CanonEosConstants.DPC_EOS_EVF_COLOR_TEMP -> p.copy(colorTempKelvin = u.value)
                CanonEosConstants.DPC_EOS_WB_SHIFT_AB -> p.copy(wbShiftAb = u.value)
                CanonEosConstants.DPC_EOS_WB_SHIFT_GM -> p.copy(wbShiftGm = u.value)
                CanonEosConstants.DPC_EOS_PICTURE_STYLE -> p.copy(pictureStyleCode = u.value)
                CanonEosConstants.DPC_EOS_COLOR_SPACE -> p.copy(colorSpaceCode = u.value)
                CanonEosConstants.DPC_EOS_IMAGE_FORMAT -> p.copy(imageFormatCode = u.value)
                CanonEosConstants.DPC_EOS_MOVIE_PARAM -> p.copy(movieParamCode = u.value)
                CanonEosConstants.DPC_EOS_MOVIE_SOUND -> p.copy(movieSoundCode = u.value)
                CanonEosConstants.DPC_EOS_ASPECT_RATIO -> p.copy(aspectRatioCode = u.value)
                CanonEosConstants.DPC_EOS_HIGH_ISO_NR -> p.copy(highIsoNrCode = u.value)
                CanonEosConstants.DPC_EOS_AUTO_POWER_OFF -> p.copy(autoPowerOffSec = u.value)
                CanonEosConstants.DPC_EOS_EVF_DOF_PREVIEW -> p.copy(dofPreviewOn = u.value != 0)
                CanonEosConstants.DPC_EOS_DRIVE_MODE -> p.copy(driveModeCode = u.value)
                CanonEosConstants.DPC_EOS_METERING_MODE -> p.copy(meteringModeCode = u.value)
                CanonEosConstants.DPC_EOS_AF_MODE -> p.copy(afModeCode = u.value)
                CanonEosConstants.DPC_EOS_EVF_AF_MODE -> p.copy(evfAfModeCode = u.value)
                CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF -> {
                    lastServoAfValue = u.value
                    p.copy(movieServoAfOn = u.value != 0)
                }
                CanonEosConstants.DPC_EOS_CONTINUOUS_AF -> {
                    lastContinuousAfValue = u.value
                    p.copy(continuousAfOn = u.value != 0)
                }
                CanonEosConstants.DPC_EOS_AE_MODE_DIAL -> {
                    val dialFromCore = EosRpDialTracker.standardCoreMode(u.value)
                    if (dialFromCore != null) {
                        lastDialWheelMode = dialFromCore
                        val beforeMap = dialTracker.exportPersistedMap()
                        val result = dialTracker.onModeEvent(
                            rawCode = u.value,
                            isConfirmedMovie = dialFromCore.isVideo,
                            isConfirmedBulb = dialFromCore == EosRpDialMode.B,
                        )
                        val afterMap = dialTracker.exportPersistedMap()
                        if (afterMap != beforeMap) persistDialCodeMap(afterMap)
                        appendLog(
                            "Dial wheel -> ${result.currentMode.shortLabel} " +
                                "(0xD138=0x${u.value.toString(16).uppercase()}, ${result.source})"
                        )
                        p.copy(
                            shootingModeCode = u.value,
                            dialMode = result.currentMode,
                            dialDirectionCw = result.directionCw,
                            lastModeRawCode = u.value,
                            isMovieStandby = result.currentMode.isVideo,
                        )
                    } else {
                        appendLog("Dial wheel raw 0xD138=0x${u.value.toString(16).uppercase()} (unlisted)")
                        p
                    }
                }
                CanonEosConstants.DPC_EOS_SHOOTING_MODE -> {
                    // Keep C1/C2/C3 label when 0xD138 explicitly identified a custom dial slot
                    val hasDialOverride = batch.propertyUpdates.any { it.propertyCode == CanonEosConstants.DPC_EOS_AE_MODE_DIAL }
                    val wheel = lastDialWheelMode
                    if (!hasDialOverride && wheel in setOf(EosRpDialMode.C1, EosRpDialMode.C2, EosRpDialMode.C3) &&
                        !CanonEosConstants.isVideoShootingMode(u.value)
                    ) {
                        continue
                    }
                    val isMovieFromState = batch.propertyUpdates.any {
                        it.propertyCode == CanonEosConstants.DPC_EOS_RECORD_STATE && (it.value == 3 || it.value == 4)
                    }
                    val batchMovieAvail = batch.availableValues[CanonEosConstants.DPC_EOS_MOVIE_PARAM]
                    val batchDriveAvail = batch.availableValues[CanonEosConstants.DPC_EOS_DRIVE_MODE]
                    val batchImgAvail = batch.availableValues[CanonEosConstants.DPC_EOS_IMAGE_FORMAT]
                    val isMovieByBatchAvail = batchMovieAvail != null && batchMovieAvail.isNotEmpty() &&
                        (batchDriveAvail == null || batchDriveAvail.isEmpty()) &&
                        (batchImgAvail == null || batchImgAvail.isEmpty())
                    val isConfirmedMovie = isMovieFromState || isMovieByBatchAvail || CanonEosConstants.isVideoShootingMode(u.value)
                    val isConfirmedBulb = batch.propertyUpdates.any {
                        it.propertyCode == CanonEosConstants.DPC_EOS_SHUTTER_SPEED && it.value == 0x0C
                    } || (batch.availableValues[CanonEosConstants.DPC_EOS_SHUTTER_SPEED] == listOf(0x0C))

                    val beforeMap = dialTracker.exportPersistedMap()
                    val result = dialTracker.onModeEvent(
                        rawCode = u.value,
                        isConfirmedMovie = isConfirmedMovie,
                        isConfirmedBulb = isConfirmedBulb,
                    )
                    val afterMap = dialTracker.exportPersistedMap()
                    if (afterMap != beforeMap) {
                        persistDialCodeMap(afterMap)
                    }
                    val dirLabel = if (result.directionCw) "CW" else "CCW"
                    appendLog(
                        "Dial ${result.previousMode.shortLabel} -> ${result.currentMode.shortLabel} " +
                            "($dirLabel, 0xD105=0x${u.value.toString(16).uppercase()}, ${result.source})"
                    )
                    p.copy(
                        shootingModeCode = u.value,
                        dialMode = result.currentMode,
                        dialDirectionCw = result.directionCw,
                        lastModeRawCode = u.value,
                        isMovieStandby = result.currentMode.isVideo,
                    )
                }
                CanonEosConstants.DPC_EOS_RECORD_STATE -> {
                    // Canon EOS reports 0 = idle photo/stopped, 3 = movie standby, 4 = recording movie
                    when (u.value) {
                        3, 4 -> {
                            val beforeMap = dialTracker.exportPersistedMap()
                            val result = dialTracker.confirmMovieMode()
                            val afterMap = dialTracker.exportPersistedMap()
                            if (afterMap != beforeMap) persistDialCodeMap(afterMap)
                            p.copy(
                                dialMode = result.currentMode,
                                dialDirectionCw = result.directionCw,
                                isMovieStandby = true,
                            )
                        }
                        else -> p
                    }
                }
                CanonEosConstants.DPC_EOS_BATTERY_LEVEL -> p.copy(batteryPercent = u.value.coerceIn(0, 100))
                CanonEosConstants.DPC_EOS_AVAILABLE_SHOTS -> p.copy(availableShots = u.value.coerceAtLeast(0))
                else -> p
            }
        }
        batch.availableValues.forEach { (prop, list) ->
            if (list.isNotEmpty() && prop in setOf(
                    CanonEosConstants.DPC_EOS_IMAGE_FORMAT,
                    CanonEosConstants.DPC_EOS_MOV_SIZE,
                    CanonEosConstants.DPC_EOS_MOVIE_PARAM,
                    CanonEosConstants.DPC_EOS_MOVIE_PARAM2,
                    CanonEosConstants.DPC_EOS_MOVIE_PARAM3,
                    CanonEosConstants.DPC_EOS_MOVIE_PARAM4,
                    CanonEosConstants.DPC_EOS_HIGH_ISO_NR,
                )
            ) {
                val hexList = list.take(12).joinToString(",") { "0x${it.toString(16).uppercase()}" }
                appendLog("EOS avail 0x${prop.toString(16).uppercase()} (${list.size}): [$hexList]")
            }
            p = when (prop) {
                CanonEosConstants.DPC_EOS_APERTURE -> p.copy(availableApertures = list)
                CanonEosConstants.DPC_EOS_SHUTTER_SPEED -> p.copy(availableShutters = list)
                CanonEosConstants.DPC_EOS_ISO -> p.copy(availableIsos = list)
                CanonEosConstants.DPC_EOS_PICTURE_STYLE -> p.copy(availablePictureStyles = list)
                CanonEosConstants.DPC_EOS_IMAGE_FORMAT -> p.copy(availableImageFormats = list)
                CanonEosConstants.DPC_EOS_MOVIE_PARAM -> p.copy(availableMovieParams = list)
                CanonEosConstants.DPC_EOS_WHITE_BALANCE -> p.copy(availableWhiteBalances = list)
                CanonEosConstants.DPC_EOS_DRIVE_MODE -> p.copy(availableDriveModes = list)
                CanonEosConstants.DPC_EOS_METERING_MODE -> p.copy(availableMeteringModes = list)
                CanonEosConstants.DPC_EOS_AF_MODE -> p.copy(availableAfModes = list)
                CanonEosConstants.DPC_EOS_EVF_AF_MODE -> p.copy(availableEvfAfModes = list)
                CanonEosConstants.DPC_EOS_ASPECT_RATIO -> p.copy(availableAspectRatios = list)
                CanonEosConstants.DPC_EOS_HIGH_ISO_NR -> p.copy(availableHighIsoNrs = list)
                else -> p
            }
        }
        // Heuristic safety net: if the camera advertises Movie params while clearing Photo Drive & Image Format lists,
        // confirm Movie mode on the dial tracker even on EOS RP firmware variants using an unlisted shootingModeCode.
        if (batch.availableValues.containsKey(CanonEosConstants.DPC_EOS_MOVIE_PARAM) ||
            batch.availableValues.containsKey(CanonEosConstants.DPC_EOS_IMAGE_FORMAT)
        ) {
            if (p.availableMovieParams.isNotEmpty() && p.availableDriveModes.isEmpty() && p.availableImageFormats.isEmpty()) {
                val beforeMap = dialTracker.exportPersistedMap()
                val result = dialTracker.confirmMovieMode()
                val afterMap = dialTracker.exportPersistedMap()
                if (afterMap != beforeMap) persistDialCodeMap(afterMap)
                p = p.copy(
                    dialMode = result.currentMode,
                    dialDirectionCw = result.directionCw,
                    isMovieStandby = true,
                )
            } else if (p.availableImageFormats.isNotEmpty() && p.availableMovieParams.isEmpty() && !p.dialMode.isVideo) {
                p = p.copy(isMovieStandby = false)
            }
        }
        batch.movieParam4Options?.let { opts ->
            if (opts.isNotEmpty()) {
                val changed = opts != p.movieParam4Options
                p = p.copy(movieParam4Options = opts)
                if (changed) {
                    val desc = opts.mapIndexed { idx, e -> "[$idx] ${e.label} (${e.summaryHex()})" }.joinToString(" | ")
                    appendLog("EOS 0xD1CD options (${opts.size}): $desc")
                }
                // Re-match current struct against advertised options so active chip highlights accurately
                p.movieParam4Current?.let { cur ->
                    val matched = opts.find { it.matchesSignature(cur) }
                    if (matched != null) {
                        p = p.copy(movieParamCode = matched.optionCode)
                    }
                }
            }
        }
        batch.movieParam4Current?.let { cur ->
            val tail = batch.movieParam4Tail
            val matched = p.movieParam4Options.find { it.matchesSignature(cur) }
            val nextCode = matched?.optionCode ?: cur.optionCode
            val changed = cur != p.movieParam4Current || nextCode != p.movieParamCode
            p = p.copy(
                movieParam4Current = cur,
                movieParam4Tail0 = tail?.getOrElse(0) { p.movieParam4Tail0 } ?: p.movieParam4Tail0,
                movieParam4Tail1 = tail?.getOrElse(1) { p.movieParam4Tail1 } ?: p.movieParam4Tail1,
                movieParamCode = nextCode,
            )
            if (changed) {
                appendLog("EOS 0xD1CD current -> ${matched?.label ?: cur.label} (${cur.summaryHex()})")
            }
        }
        batch.rawPropDumps.forEach { (prop, hex) ->
            val prev = lastRawPropDumpByCode.put(prop, hex)
            if (prev != hex) {
                appendLog("EOS prop 0x${prop.toString(16).uppercase()} raw=$hex")
            }
        }
        batch.rawAvailDumps.forEach { (prop, hex) ->
            val prev = lastRawAvailDumpByCode.put(prop, hex)
            if (prev != hex) {
                appendLog("EOS availRaw 0x${prop.toString(16).uppercase()} $hex")
            }
        }
        return p
    }

    private fun persistDialCodeMap(encoded: String) {
        val profileId = _uiState.value.activeProfile.id
        viewModelScope.launch {
            prefsRepo.setDialCodeMapForProfile(profileId, encoded)
        }
    }

    private fun applyEventBatch(batch: PtpProtocol.EosEventBatch, allowModeRefresh: Boolean = true) {
        val prevAfDisabled = _uiState.value.isAfDisabled
        val prevDial = _uiState.value.params.dialMode
        val prevIsVideo = _uiState.value.params.isVideoMode
        val updatedParams = applyBatchToParams(_uiState.value.params, batch)
        val newIsVideo = updatedParams.isVideoMode
        val modeChanged = updatedParams.dialMode != prevDial || newIsVideo != prevIsVideo

        val recStateEvent = batch.propertyUpdates.lastOrNull { it.propertyCode == CanonEosConstants.DPC_EOS_RECORD_STATE }?.value
        val wasRecordingVideo = _uiState.value.isRecordingVideo
        val nextRecordingVideo = when (recStateEvent) {
            4 -> true
            0, 3 -> false
            else -> wasRecordingVideo
        }

        _uiState.update { state ->
            val nextTab = if (newIsVideo != prevIsVideo) {
                if (newIsVideo) QuickSettingsTab.VIDEO else QuickSettingsTab.PHOTO
            } else {
                val allowed = QuickSettingsTab.tabsFor(newIsVideo)
                if (state.quickSettingsTab in allowed) state.quickSettingsTab else allowed.first()
            }
            state.copy(
                params = updatedParams,
                quickSettingsTab = nextTab,
                afConfirmed = batch.afSuccess ?: state.afConfirmed,
                isRecordingVideo = nextRecordingVideo,
                recordingElapsedSec = if (nextRecordingVideo && !wasRecordingVideo) 0 else state.recordingElapsedSec,
            )
        }

        val nextAfDisabled = _uiState.value.isAfDisabled
        if (nextAfDisabled != prevAfDisabled) {
            syncManualFocusSideEffects(nextAfDisabled)
        }

        // Reflect physical camera AF confirmation in Protocol Log
        batch.afSuccess?.let { locked ->
            appendLog(if (locked) "Camera AF locked" else "Camera AF did not lock")
        }

        // Sync physical camera REC button press (0xD1B8: 4=start, 3/0=stop) with app recording & presets!
        if (recStateEvent != null && recStateEvent != lastCameraRecordState) {
            lastCameraRecordState = recStateEvent
            if (recStateEvent == 4 && !wasRecordingVideo) {
                startRecordingTimer()
                val prefs = preferences.value
                val wantProxy = prefs.proxyEnabled
                val wantUiProxy = wantProxy && prefs.proxyIncludeUi
                val wantGyro = prefs.gyroLogEnabled && gyroLogger.hasGyroSensor
                if (wantUiProxy) {
                    _uiState.update { it.copy(uiRecordPromptTick = it.uiRecordPromptTick + 1) }
                    if (wantGyro && !gyroLogger.isLogging) startGyroLoggingInternal("CAM_REC")
                    showBanner("Camera REC started — tutorial UI capture requested")
                } else {
                    viewModelScope.launch {
                        val proxyOk = if (wantProxy && !proxyRecorder.isRecording) startProxyRecordingInternal() else false
                        val gyroOk = if (wantGyro && !gyroLogger.isLogging) startGyroLoggingInternal("CAM_REC") else false
                        val extras = listOfNotNull(
                            if (proxyOk) "Proxy MP4" else null,
                            if (gyroOk) "Gyro" else null,
                        ).joinToString(" + ")
                        val msg = if (extras.isNotEmpty()) "Camera REC + $extras started" else "Camera REC started"
                        appendLog(msg)
                        showBanner(msg)
                    }
                }
            } else if ((recStateEvent == 3 || recStateEvent == 0) && wasRecordingVideo) {
                stopRecordingTimer()
                val uiRecActive = _uiState.value.isRecordingUiProxy || UiScreenRecordService.state.value.isRecording
                if (uiRecActive) {
                    UiScreenRecordService.stop(getApplication())
                }
                if (proxyRecorder.isRecording) {
                    stopProxyRecording()
                }
                if (gyroLogger.isLogging) {
                    stopGyroLogging(announce = true)
                }
                appendLog("Camera REC stopped")
                showBanner("Camera REC stopped")
            }
        }

        if (modeChanged) {
            // Re-evaluate hardware EVF zoom capability whenever shooting mode changes
            hwZoomSupportedForMode = null
        }

        if (modeChanged && allowModeRefresh && _uiState.value.isConnected) {
            val newModeLabel = updatedParams.shootingModeLabel
            val kindLabel = if (newIsVideo) "Video menu" else "Photo menu"
            appendLog("Mode changed -> $newModeLabel ($kindLabel)")
            showBanner("$newModeLabel • Switched to $kindLabel")
            viewModelScope.launch {
                propertyWriteMutex.withLock {
                    isPropertyBusy.set(true)
                    try {
                        // Allow EOS RP firmware to settle after physical dial turn, then pull new valid ranges
                        delay(200L)
                        controller.unlockCameraUi()
                        if (_uiState.value.liveViewActive) {
                            controller.setLiveViewEnabled(true)
                        }
                        controller.drainEventQueue(maxPages = 3)
                        controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                    } finally {
                        isPropertyBusy.set(false)
                    }
                }
            }
        }
    }

    fun selectDialMode(mode: EosRpDialMode) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val result = dialTracker.assignCurrentMode(mode)
        persistDialCodeMap(dialTracker.exportPersistedMap())
        val rawStr = if (result.rawCode >= 0) "0x${result.rawCode.toString(16).uppercase()}" else "--"
        appendLog("Dial calibrated -> ${mode.shortLabel} (${mode.fullLabel}, 0xD105=$rawStr)")
        _uiState.update { state ->
            val targetTab = if (mode.isVideo) QuickSettingsTab.VIDEO else QuickSettingsTab.PHOTO
            state.copy(
                params = state.params.copy(
                    dialMode = mode,
                    dialDirectionCw = result.directionCw,
                    isMovieStandby = mode.isVideo,
                ),
                quickSettingsTab = if (result.videoToggled) targetTab else {
                    val allowed = QuickSettingsTab.tabsFor(mode.isVideo)
                    if (state.quickSettingsTab in allowed) state.quickSettingsTab else targetTab
                },
            )
        }
        showBanner(
            if (result.rawCode >= 0) "Saved $rawStr = ${mode.shortLabel} (${mode.fullLabel})"
            else "Dial set to ${mode.shortLabel} (${mode.fullLabel})"
        )
    }

    fun calibrateDialAsManual() {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        dialTracker.resetToManual(bindCurrentRawCode = true)
        persistDialCodeMap(dialTracker.exportPersistedMap())
        val rawHex = dialTracker.lastRawCode?.let { "0x${it.toString(16).uppercase()}" }
        appendLog("Dial reset to Photo M${if (rawHex != null) " (0xD105=$rawHex)" else ""}")
        _uiState.update {
            it.copy(
                params = it.params.copy(
                    dialMode = EosRpDialMode.M,
                    dialDirectionCw = true,
                    isMovieStandby = false,
                ),
                quickSettingsTab = QuickSettingsTab.PHOTO,
            )
        }
        showBanner("Dial anchored at Photo M")
    }

    fun toggleDialDirection() {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val next = !dialTracker.directionCw
        dialTracker.setDirectionCw(next)
        _uiState.update {
            it.copy(params = it.params.copy(dialDirectionCw = next))
        }
        showBanner(if (next) "Rotation tracking: Clockwise (M → B → C1)" else "Rotation tracking: Counter-clockwise (M → Av → Tv)")
    }

    fun switchCameraMode(toVideo: Boolean) {
        val state = _uiState.value
        val targetMode = if (toVideo) EosRpDialMode.MOVIE else EosRpDialMode.M
        if (!state.isConnected) {
            dialTracker.assignCurrentMode(targetMode)
            _uiState.update {
                it.copy(
                    params = it.params.copy(
                        shootingModeCode = if (toVideo) 0x14 else 0x03,
                        dialMode = targetMode,
                        isMovieStandby = toVideo,
                    ),
                    quickSettingsTab = if (toVideo) QuickSettingsTab.VIDEO else QuickSettingsTab.PHOTO,
                )
            }
            return
        }
        val caps = state.runtimeCapabilities
        val profile = state.activeProfile
        if (caps.supportsRemoteMovieSwitch) {
            viewModelScope.launch {
                propertyWriteMutex.withLock {
                    isPropertyBusy.set(true)
                    try {
                        val ok = controller.setMovieMode(toVideo)
                        if (ok) {
                            dialTracker.assignCurrentMode(targetMode)
                            _uiState.update {
                                it.copy(
                                    params = it.params.copy(
                                        dialMode = targetMode,
                                        isMovieStandby = toVideo,
                                    ),
                                    quickSettingsTab = if (toVideo) QuickSettingsTab.VIDEO else QuickSettingsTab.PHOTO,
                                )
                            }
                            showBanner("${profile.shortBadge}: Switched to ${if (toVideo) "Movie" else "Photo"} mode")
                        } else {
                            showBanner(if (toVideo) profile.movieDialHint else profile.photoDialHint)
                        }
                        controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                    } finally {
                        isPropertyBusy.set(false)
                    }
                }
            }
        } else {
            showBanner(if (toVideo) profile.movieDialHint else profile.photoDialHint)
        }
    }

    private fun stopSessionLoops() {
        focusDriveJob?.cancel()
        focusDriveJob = null
        focusHoldJob?.cancel()
        focusHoldJob = null
        pendingFocusNotches.set(0)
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
        if (gyroLogger.isLogging) {
            stopGyroLogging(announce = false)
        }
    }

    fun selectDial(dial: ActiveDial) {
        val isSettingsDial = dial == ActiveDial.SHUTTER ||
            dial == ActiveDial.APERTURE ||
            dial == ActiveDial.ISO ||
            dial == ActiveDial.EV ||
            dial == ActiveDial.WB ||
            dial == ActiveDial.FOCUS ||
            dial == ActiveDial.QUICK
        if (_uiState.value.settingsLocked && isSettingsDial) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val prevDisabled = _uiState.value.isAfDisabled
        val nextDial = if (_uiState.value.activeDial == dial) ActiveDial.NONE else dial
        _uiState.update { it.copy(activeDial = nextDial) }
        val nextDisabled = _uiState.value.isAfDisabled
        if (nextDisabled != prevDisabled) {
            syncManualFocusSideEffects(nextDisabled)
        }
    }

    fun selectQuickSettingsTab(tab: QuickSettingsTab) {
        _uiState.update { it.copy(quickSettingsTab = tab) }
    }

    fun setAperture(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_APERTURE, code) { it.copy(apertureCode = code) }
    fun setShutter(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_SHUTTER_SPEED, code) { it.copy(shutterCode = code) }
    fun setIso(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_ISO, code) { it.copy(isoCode = code) }
    fun setExposureComp(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_EXPOSURE_COMP, code) { it.copy(evCode = code) }
    fun setWhiteBalance(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_WHITE_BALANCE, code) { it.copy(whiteBalanceCode = code) }
    fun setColorTemp(kelvin: Int) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val caps = EosRpCapabilities.forParamsAndCaps(_uiState.value.params, _uiState.value.runtimeCapabilities)
        if (!caps.colorTempKelvin.enabled) {
            showBanner(caps.colorTempKelvin.lockReason ?: "Color temp locked on ${_uiState.value.activeProfileBadge}")
            return
        }
        if (!_uiState.value.isConnected) {
            showBanner("Connect your Canon camera via USB to adjust settings")
            return
        }
        // Chain WB preset = Kelvin (0x09) followed by Color Temp inside one mutex lock
        // so the EOS RP never rejects Kelvin writes or interleaves them with EVF polling.
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(25L)
                    val alreadyKelvin = _uiState.value.params.whiteBalanceCode == 0x09
                    var wbReady = alreadyKelvin
                    if (!alreadyKelvin) {
                        var wbRes = controller.setPropertyDetailed(CanonEosConstants.DPC_EOS_WHITE_BALANCE, 0x09)
                        if (!wbRes.ok && wbRes.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                            controller.recoverFromBusy()
                            wbRes = controller.setPropertyDetailed(CanonEosConstants.DPC_EOS_WHITE_BALANCE, 0x09)
                        }
                        if (wbRes.ok) {
                            wbReady = true
                            _uiState.update { it.copy(params = it.params.copy(whiteBalanceCode = 0x09)) }
                            delay(35L)
                        } else {
                            val mode = _uiState.value.params.shootingModeLabel
                            showBanner(CanonEosConstants.describeWriteError(CanonEosConstants.DPC_EOS_WHITE_BALANCE, wbRes.responseCode, mode))
                        }
                    }

                    if (wbReady) {
                        var kRes = controller.setPropertyDetailed(CanonEosConstants.DPC_EOS_COLOR_TEMP, kelvin)
                        if (!kRes.ok && kRes.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                            controller.recoverFromBusy()
                            kRes = controller.setPropertyDetailed(CanonEosConstants.DPC_EOS_COLOR_TEMP, kelvin)
                        }
                        if (kRes.ok) {
                            _uiState.update {
                                it.copy(params = it.params.copy(colorTempKelvin = kelvin, whiteBalanceCode = 0x09))
                            }
                        } else {
                            val mode = _uiState.value.params.shootingModeLabel
                            showBanner(CanonEosConstants.describeWriteError(CanonEosConstants.DPC_EOS_COLOR_TEMP, kRes.responseCode, mode))
                        }
                    }
                    controller.drainEventQueue(maxPages = 2)
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }
    fun setWbShiftAb(shift: Int) = writeProperty(CanonEosConstants.DPC_EOS_WB_SHIFT_AB, shift.coerceIn(-9, 9)) { it.copy(wbShiftAb = shift.coerceIn(-9, 9)) }
    fun setWbShiftGm(shift: Int) = writeProperty(CanonEosConstants.DPC_EOS_WB_SHIFT_GM, shift.coerceIn(-9, 9)) { it.copy(wbShiftGm = shift.coerceIn(-9, 9)) }
    fun setPictureStyle(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_PICTURE_STYLE, code) { it.copy(pictureStyleCode = code) }
    fun setColorSpace(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_COLOR_SPACE, code) { it.copy(colorSpaceCode = code) }
    fun setImageFormat(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_IMAGE_FORMAT, code) { it.copy(imageFormatCode = code) }
    fun setMovieParam(code: Int) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        if (_uiState.value.isRecordingVideo) {
            showBanner("Stop recording before changing video resolution")
            return
        }
        val caps = EosRpCapabilities.forParamsAndCaps(_uiState.value.params, _uiState.value.runtimeCapabilities)
        val rule = caps.ruleForProperty(CanonEosConstants.DPC_EOS_MOVIE_PARAM)
        if (!rule.enabled) {
            showBanner(rule.lockReason ?: "Video resolution locked in ${caps.dialMode.shortLabel}")
            return
        }
        if (!_uiState.value.isConnected) {
            showBanner("Connect your Canon camera via USB to adjust video resolution")
            return
        }
        val paramsSnapshot = _uiState.value.params
        val mp4Entry = paramsSnapshot.movieParam4Options.find { it.optionCode == code }
        if (paramsSnapshot.movieParam4Options.isNotEmpty() || lastRawPropDumpByCode.containsKey(CanonEosConstants.DPC_EOS_MOVIE_PARAM4)) {
            if (mp4Entry == null) {
                showBanner("Select a video format advertised by the camera")
                return
            }
            viewModelScope.launch {
                propertyWriteMutex.withLock {
                    isPropertyBusy.set(true)
                    try {
                        delay(25L)
                        val res = controller.setMovieParam4(
                            entry = mp4Entry,
                            tail0 = paramsSnapshot.movieParam4Tail0,
                            tail1 = paramsSnapshot.movieParam4Tail1,
                        )
                        if (res.ok) {
                            _uiState.update {
                                it.copy(
                                    params = it.params.copy(
                                        movieParamCode = mp4Entry.optionCode,
                                        movieParam4Current = mp4Entry,
                                    )
                                )
                            }
                            showBanner("Video set to ${mp4Entry.label}")
                        } else {
                            val mode = _uiState.value.params.shootingModeLabel
                            if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                                controller.unlockOnly()
                            }
                            showBanner(
                                CanonEosConstants.describeWriteError(
                                    CanonEosConstants.DPC_EOS_MOVIE_PARAM4,
                                    res.responseCode,
                                    mode,
                                )
                            )
                        }
                        controller.drainEventQueue(maxPages = 2)
                        controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                    } finally {
                        isPropertyBusy.set(false)
                    }
                }
            }
            return
        }

        // Legacy DSLR path only (cameras that do NOT use 0xD1CD MovieParam4).
        // Never fall back to scalar writes on 0xD1BB or 0xD1CD (triggers Err 70 on EOS RP).
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(25L)
                    val res = controller.setPropertyDetailed(
                        CanonEosConstants.DPC_EOS_MOVIE_PARAM,
                        code,
                        allowBusyRecovery = true,
                    )
                    if (res.ok) {
                        _uiState.update { it.copy(params = it.params.copy(movieParamCode = code)) }
                        appendLog("Set Video Res/FPS -> ${CanonEosConstants.formatMovieParam(code)}")
                    } else {
                        val mode = _uiState.value.params.shootingModeLabel
                        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                            controller.releaseFocusAndUnlock(releaseHalfPress = false)
                        }
                        showBanner(
                            CanonEosConstants.describeWriteError(
                                CanonEosConstants.DPC_EOS_MOVIE_PARAM,
                                res.responseCode,
                                mode,
                            )
                        )
                    }
                    controller.drainEventQueue(maxPages = 2)
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }
    fun setMovieSound(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_MOVIE_SOUND, code) { it.copy(movieSoundCode = code) }
    fun setAspectRatio(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_ASPECT_RATIO, code) { it.copy(aspectRatioCode = code) }
    fun setHighIsoNr(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_HIGH_ISO_NR, code) { it.copy(highIsoNrCode = code) }
    fun setAutoPowerOff(sec: Int) = writeProperty(CanonEosConstants.DPC_EOS_AUTO_POWER_OFF, sec) { it.copy(autoPowerOffSec = sec) }
    fun setDofPreview(enabled: Boolean) = writeProperty(CanonEosConstants.DPC_EOS_EVF_DOF_PREVIEW, if (enabled) 1 else 0) { it.copy(dofPreviewOn = enabled) }
    fun setDriveMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_DRIVE_MODE, code) { it.copy(driveModeCode = code) }
    fun setMeteringMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_METERING_MODE, code) { it.copy(meteringModeCode = code) }
    fun setAfMode(code: Int) {
        if (_uiState.value.params.isVideoMode) {
            // On Canon EOS RP / R bodies, 0xD108 returns Camera Busy (0x2019) in Movie mode.
            // Use writable 0xD179 (Movie Servo AF) + MF Lock cleanly instead.
            if (code == 0x03) {
                setMovieServoAf(false)
                if (!_uiState.value.manualFocusLock) {
                    toggleManualFocusLock()
                }
            } else {
                if (_uiState.value.manualFocusLock) {
                    _uiState.update { it.copy(manualFocusLock = false) }
                }
                setMovieServoAf(true)
            }
            return
        }
        val prevDisabled = _uiState.value.isAfDisabled
        if (code == 0x03) {
            afJob?.cancel()
            _uiState.update { it.copy(isHalfPressed = false, afConfirmed = null) }
            syncManualFocusSideEffects(true)
        } else if (prevDisabled && !_uiState.value.manualFocusLock && _uiState.value.activeDial != ActiveDial.FOCUS) {
            syncManualFocusSideEffects(false)
        }
        writeProperty(CanonEosConstants.DPC_EOS_AF_MODE, code) { it.copy(afModeCode = code) }
    }

    fun setMovieServoAf(enabled: Boolean) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val target = if (enabled) 1 else 0
        if (!_uiState.value.isConnected) {
            lastServoAfValue = target
            _uiState.update { it.copy(params = it.params.copy(movieServoAfOn = enabled)) }
            return
        }
        pausedServoAfForMf = false
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(20L)
                    var res = controller.setPropertyDetailed(
                        CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF,
                        target,
                        reUnlockAfter = true,
                        allowBusyRecovery = true,
                    )
                    if (!res.ok && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                        controller.recoverFromBusy()
                        res = controller.setPropertyDetailed(
                            CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF,
                            target,
                            reUnlockAfter = true,
                            allowBusyRecovery = true,
                        )
                    }
                    if (res.ok) {
                        lastServoAfValue = target
                        _uiState.update {
                            it.copy(
                                params = it.params.copy(movieServoAfOn = enabled),
                                manualFocusLock = if (enabled) false else it.manualFocusLock,
                            )
                        }
                        appendLog("Movie Servo AF -> ${if (enabled) "ON" else "OFF"} (0xD179=$target)")
                        showBanner(if (enabled) "Movie Servo AF ON" else "Movie Servo AF OFF (MF ready)")
                    } else {
                        val mode = _uiState.value.params.shootingModeLabel
                        showBanner(CanonEosConstants.describeWriteError(CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF, res.responseCode, mode))
                    }
                    controller.drainEventQueue(maxPages = 2)
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    fun setContinuousAf(enabled: Boolean) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val target = if (enabled) 1 else 0
        if (!_uiState.value.isConnected) {
            lastContinuousAfValue = target
            _uiState.update { it.copy(params = it.params.copy(continuousAfOn = enabled)) }
            return
        }
        pausedContinuousAfForMf = false
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(20L)
                    val res = controller.setPropertyDetailed(
                        CanonEosConstants.DPC_EOS_CONTINUOUS_AF,
                        target,
                        reUnlockAfter = true,
                        allowBusyRecovery = true,
                    )
                    if (res.ok) {
                        lastContinuousAfValue = target
                        _uiState.update { it.copy(params = it.params.copy(continuousAfOn = enabled)) }
                        appendLog("Continuous AF -> ${if (enabled) "ON" else "OFF"} (0xD1C9=$target)")
                        showBanner(if (enabled) "Continuous AF ON" else "Continuous AF OFF")
                    } else {
                        val mode = _uiState.value.params.shootingModeLabel
                        showBanner(CanonEosConstants.describeWriteError(CanonEosConstants.DPC_EOS_CONTINUOUS_AF, res.responseCode, mode))
                    }
                    controller.drainEventQueue(maxPages = 2)
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    fun setEvfAfMode(code: Int) = writeProperty(CanonEosConstants.DPC_EOS_EVF_AF_MODE, code) { it.copy(evfAfModeCode = code) }

    fun resyncAllSettings() {
        if (!_uiState.value.isConnected) {
            showBanner("Connect your Canon camera via USB first")
            return
        }
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(40L)
                    controller.recoverFromBusy()
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                    controller.pollEvents()?.let { applyEventBatch(it, allowModeRefresh = false) }
                    showBanner("Recovered & synced camera settings")
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    fun unlockCameraControls() {
        if (!_uiState.value.isConnected) return
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    controller.releaseFocusAndUnlock(releaseHalfPress = true)
                    showBanner("AF released & camera controls unlocked")
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    private fun writeProperty(
        propCode: Int,
        value: Int,
        optimisticUpdate: (CameraParameters) -> CameraParameters,
    ) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        val caps = EosRpCapabilities.forParamsAndCaps(_uiState.value.params, _uiState.value.runtimeCapabilities)
        val rule = caps.ruleForProperty(propCode)
        if (!rule.enabled) {
            showBanner(rule.lockReason ?: "${CanonEosConstants.propertyLabel(propCode)} locked in ${caps.dialMode.shortLabel}")
            return
        }
        if (!_uiState.value.isConnected) {
            showBanner("Connect your Canon camera via USB to adjust settings")
            return
        }
        val isModeLockedAfProp = propCode == CanonEosConstants.DPC_EOS_AF_MODE
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    // Brief yield so an in-flight EVF read releases the USB mutex cleanly before write
                    delay(25L)
                    var res = controller.setPropertyDetailed(
                        propCode,
                        value,
                        allowBusyRecovery = !isModeLockedAfProp,
                    )
                    // One full self-healing recovery pass if firmware is wedged in RC_DEVICE_BUSY
                    // Skip recursive busy storms for 0xD108 (AF Mode) which EOS RP locks via lens AF/MF switch / Movie mode.
                    if (!isModeLockedAfProp && !res.ok && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                        controller.recoverFromBusy()
                        res = controller.setPropertyDetailed(propCode, value, allowBusyRecovery = false)
                    }
                    if (res.ok) {
                        _uiState.update { it.copy(params = optimisticUpdate(it.params)) }
                    } else if (isModeLockedAfProp && res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                        showBanner("AF Mode locked — use the physical lens AF/MF switch or camera menu")
                        controller.releaseFocusAndUnlock(releaseHalfPress = false)
                    } else {
                        val mode = _uiState.value.params.shootingModeLabel
                        if (propCode == CanonEosConstants.DPC_EOS_IMAGE_FORMAT) {
                            val propDump = lastRawPropDumpByCode[propCode] ?: "-"
                            val availDump = lastRawAvailDumpByCode[propCode] ?: "-"
                            appendLog("ImageQuality write failed (code=0x${value.toString(16).uppercase()}): ${res.label}, val=$propDump, av=$availDump")
                        }
                        if (res.responseCode == CanonEosConstants.RC_DEVICE_BUSY) {
                            controller.releaseFocusAndUnlock(releaseHalfPress = false)
                        }
                        showBanner(CanonEosConstants.describeWriteError(propCode, res.responseCode, mode))
                    }
                    controller.drainEventQueue(maxPages = 2)
                    controller.drainPendingEvents().forEach { applyEventBatch(it, allowModeRefresh = false) }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    fun onLiveViewTap(normalizedX: Float, normalizedY: Float) {
        val state = _uiState.value
        if (state.isAfDisabled) {
            val now = System.currentTimeMillis()
            if (now - lastAfDisabledBannerMs > 2500L) {
                lastAfDisabledBannerMs = now
                showBanner("Manual Focus active — Touch AF disabled")
            }
            return
        }
        val nx = normalizedX.coerceIn(0.05f, 0.95f)
        val ny = normalizedY.coerceIn(0.05f, 0.95f)
        _uiState.update {
            it.copy(
                afReticleX = nx,
                afReticleY = ny,
                afConfirmed = null,
            )
        }
        if (!state.isConnected) return
        afJob?.cancel()
        afJob = viewModelScope.launch {
            propertyWriteMutex.withLock {
                isAfBusy.set(true)
                var isRec = _uiState.value.isRecordingVideo
                try {
                    // Brief yield so any in-flight EVF read releases the USB mutex cleanly
                    delay(30L)
                    // Map unflipped screen coordinates back into camera sensor space if monitor is mirrored
                    val flip = preferences.value.flipMode
                    val camNx = if (flip.scaleX < 0f) 1f - nx else nx
                    val camNy = if (flip.scaleY < 0f) 1f - ny else ny
                    isRec = isRec || _uiState.value.isRecordingVideo
                    val posOk = controller.setLiveViewAfPosition(camNx, camNy, isRecording = isRec)
                    val isManualFocus = _uiState.value.params.afModeCode == 0x03
                    val afOk = if (isManualFocus || isRec) {
                        // During active movie recording on EOS RP, Movie Servo AF runs continuously;
                        // sending DoAF (0x9154) or RELEASE_HALF_PRESS locks camera controls as BUSY.
                        if (isRec && !isManualFocus) {
                            appendLog("TouchAF while REC: point moved without DoAF/HalfPress")
                        }
                        posOk
                    } else {
                        delay(100L)
                        controller.doAutoFocus()
                    }
                    if (afOk && !isManualFocus && !isRec) {
                        // Brief settle so focus lock registers before cancelling active Touch-AF lock
                        delay(160L)
                    }
                    _uiState.update { it.copy(afConfirmed = afOk || posOk) }
                    if (!posOk && !afOk) {
                        showBanner("Touch AF not accepted — check lens AF/MF switch or camera AF mode")
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } finally {
                    // CRITICAL: During recording only release UI_LOCK (no AF_CANCEL / RELEASE_OFF).
                    // Outside recording, cancel stuck Touch-AF/half-press lock and unlock body controls.
                    withContext(NonCancellable) {
                        if (isRec || _uiState.value.isRecordingVideo) {
                            controller.unlockOnly()
                        } else {
                            controller.releaseFocusAndUnlock(releaseHalfPress = true)
                        }
                    }
                    isAfBusy.set(false)
                }
            }
        }
    }

    fun cycleLiveViewZoom() {
        val next = when (_uiState.value.liveViewZoom) {
            1 -> 5
            5 -> 10
            else -> 1
        }
        setPreviewZoom(next)
    }

    fun setPreviewZoom(zoomFactor: Int) {
        val target = when {
            zoomFactor >= 10 -> 10
            zoomFactor >= 5 -> 5
            else -> 1
        }
        val state = _uiState.value
        val wasHwActive = state.hardwareZoomActive

        val modeCaps = EosRpCapabilities.forParamsAndCaps(state.params, state.runtimeCapabilities)

        // Fast path: if offline, camera/mode doesn't support HW EVF zoom, or HW zoom already rejected,
        // apply pure smooth digital monitor zoom immediately with zero flash or USB contention.
        if (!state.isConnected || !modeCaps.canUseHardwareEvfZoom || hwZoomSupportedForMode == false) {
            _uiState.update {
                it.copy(
                    liveViewZoom = target,
                    hardwareZoomActive = false,
                    previewPanX = if (target == 1) 0f else it.previewPanX,
                    previewPanY = if (target == 1) 0f else it.previewPanY,
                )
            }
            return
        }

        // Prevent 50x double-zoom glitch: keep hardwareZoomActive untouched until camera responds if it was already active
        if (wasHwActive) {
            _uiState.update { it.copy(liveViewZoom = target) }
        } else {
            _uiState.update {
                it.copy(
                    liveViewZoom = target,
                    previewPanX = if (target == 1) 0f else it.previewPanX,
                    previewPanY = if (target == 1) 0f else it.previewPanY,
                )
            }
        }

        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isPropertyBusy.set(true)
                try {
                    delay(20L)
                    val hwOk = controller.setLiveViewZoom(target, state.afReticleX, state.afReticleY)
                    if (target > 1) {
                        hwZoomSupportedForMode = hwOk
                    }
                    _uiState.update { current ->
                        if (current.liveViewZoom == target) {
                            current.copy(
                                hardwareZoomActive = hwOk && target > 1,
                                previewPanX = if (hwOk || target == 1) 0f else current.previewPanX,
                                previewPanY = if (hwOk || target == 1) 0f else current.previewPanY,
                            )
                        } else {
                            current
                        }
                    }
                } finally {
                    isPropertyBusy.set(false)
                }
            }
        }
    }

    fun updatePreviewPan(deltaNormX: Float, deltaNormY: Float) {
        _uiState.update { state ->
            if (state.liveViewZoom <= 1 || state.hardwareZoomActive) {
                state
            } else {
                state.copy(
                    previewPanX = (state.previewPanX + deltaNormX).coerceIn(-1f, 1f),
                    previewPanY = (state.previewPanY + deltaNormY).coerceIn(-1f, 1f),
                )
            }
        }
    }

    fun setFocusWheelSpeed(speed: FocusWheelSpeed) {
        _uiState.update { it.copy(focusWheelSpeed = speed) }
    }

    fun toggleManualFocusLock() {
        val prevDisabled = _uiState.value.isAfDisabled
        val next = !_uiState.value.manualFocusLock
        if (next) {
            afJob?.cancel()
            _uiState.update { it.copy(manualFocusLock = true, isHalfPressed = false, afConfirmed = null) }
            showBanner("MF Lock ON — AF & Servo AF paused")
        } else {
            _uiState.update { it.copy(manualFocusLock = false) }
            showBanner(if (_uiState.value.params.isManualFocus) "Body is in MF — switch lens/menu to AF" else "MF Lock OFF — AF re-enabled")
        }
        val nextDisabled = _uiState.value.isAfDisabled
        if (nextDisabled != prevDisabled) {
            syncManualFocusSideEffects(nextDisabled)
        }
    }

    /**
     * Automatically engages/releases camera & monitor assists for Manual Focus:
     *  - Auto-enables Focus Peaking on entering MF (restores on exit if user didn't override it).
     *  - Pauses Canon Movie Servo AF (0xD179) & Continuous AF (0xD1C9) so the lens stops
     *    hunting/breathing against manual wheel pulls, and restores them on exit.
     */
    private fun syncManualFocusSideEffects(mfActive: Boolean) {
        if (mfActive) {
            afJob?.cancel()
            _uiState.update { it.copy(isHalfPressed = false, afConfirmed = null) }
            if (!preferences.value.showFocusPeaking) {
                autoEnabledPeakingForMf = true
                viewModelScope.launch { prefsRepo.setShowFocusPeaking(true) }
            }
            if (_uiState.value.isConnected) {
                mfAfSyncJob?.cancel()
                mfAfSyncJob = viewModelScope.launch {
                    propertyWriteMutex.withLock {
                        if (!pausedServoAfForMf && lastServoAfValue != 0) {
                            val r = controller.setPropertyDetailed(
                                CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF,
                                0,
                                reUnlockAfter = true,
                                allowBusyRecovery = false,
                            )
                            if (r.ok) {
                                pausedServoAfForMf = true
                                lastServoAfValue = 0
                                _uiState.update { it.copy(params = it.params.copy(movieServoAfOn = false)) }
                                appendLog("MF: Movie Servo AF paused (0xD179=0)")
                            }
                        }
                        if (!pausedContinuousAfForMf && lastContinuousAfValue == 1) {
                            val r = controller.setPropertyDetailed(
                                CanonEosConstants.DPC_EOS_CONTINUOUS_AF,
                                0,
                                reUnlockAfter = true,
                                allowBusyRecovery = false,
                            )
                            if (r.ok) {
                                pausedContinuousAfForMf = true
                                lastContinuousAfValue = 0
                                _uiState.update { it.copy(params = it.params.copy(continuousAfOn = false)) }
                                appendLog("MF: Continuous AF paused (0xD1C9=0)")
                            }
                        }
                    }
                }
            }
        } else {
            pendingFocusNotches.set(0)
            onFocusHoldStop()
            if (autoEnabledPeakingForMf) {
                autoEnabledPeakingForMf = false
                viewModelScope.launch { prefsRepo.setShowFocusPeaking(false) }
            }
            if (_uiState.value.isConnected && (pausedServoAfForMf || pausedContinuousAfForMf)) {
                val restoreServo = pausedServoAfForMf
                val restoreCont = pausedContinuousAfForMf
                pausedServoAfForMf = false
                pausedContinuousAfForMf = false
                mfAfSyncJob?.cancel()
                mfAfSyncJob = viewModelScope.launch {
                    propertyWriteMutex.withLock {
                        if (restoreServo) {
                            val r = controller.setPropertyDetailed(
                                CanonEosConstants.DPC_EOS_MOVIE_SERVO_AF,
                                1,
                                reUnlockAfter = true,
                                allowBusyRecovery = false,
                            )
                            if (r.ok) {
                                lastServoAfValue = 1
                                _uiState.update { it.copy(params = it.params.copy(movieServoAfOn = true)) }
                                appendLog("AF: Movie Servo AF restored (0xD179=1)")
                            }
                        }
                        if (restoreCont) {
                            val r = controller.setPropertyDetailed(
                                CanonEosConstants.DPC_EOS_CONTINUOUS_AF,
                                1,
                                reUnlockAfter = true,
                                allowBusyRecovery = false,
                            )
                            if (r.ok) {
                                lastContinuousAfValue = 1
                                _uiState.update { it.copy(params = it.params.copy(continuousAfOn = true)) }
                                appendLog("AF: Continuous AF restored (0xD1C9=1)")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun notifyFocusLimitHit(direction: Int, hardwareStop: Boolean = false) {
        val now = System.currentTimeMillis()
        if (now - lastFocusLimitHapticMs >= 450L) {
            lastFocusLimitHapticMs = now
            _uiState.update { it.copy(focusLimitHitTick = it.focusLimitHitTick + 1) }
        }
        val side = if (direction < 0) "NEAR" else "FAR (∞)"
        if (hardwareStop) {
            showBanner("MF hard stop reached ($side)")
            appendLog("MF limit detected from lens ($side)")
        }
    }

    fun setFocusNearLimit() {
        _uiState.update { it.copy(focusRange = it.focusRange.markNearLimitHere()) }
        val r = _uiState.value.focusRange
        val spanNote = if (r.hasCalibratedSpan) " (${r.farLimitSteps!! - r.nearLimitSteps!!} steps)" else ""
        showBanner("MF near limit set$spanNote")
        appendLog("MF near limit marked at pos=${r.positionSteps}$spanNote")
    }

    fun setFocusFarLimit() {
        _uiState.update { it.copy(focusRange = it.focusRange.markFarLimitHere()) }
        val r = _uiState.value.focusRange
        val spanNote = if (r.hasCalibratedSpan) " (${r.farLimitSteps!! - r.nearLimitSteps!!} steps)" else ""
        showBanner("MF far (∞) limit set$spanNote")
        appendLog("MF far limit marked at pos=${r.positionSteps}$spanNote")
    }

    fun clearFocusLimits() {
        _uiState.update { it.copy(focusRange = it.focusRange.clear()) }
        showBanner("MF focus limits cleared")
        appendLog("MF focus limits cleared")
    }

    /**
     * Continuously drives the lens while ▲ ∞ (+1) or ▼ N (-1) is held down.
     * Respects calibrated near/far limits and stops immediately on release or lens end-stop.
     */
    fun onFocusHoldStart(direction: Int) {
        if (direction == 0) return
        val dir = direction.sign
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        if (!_uiState.value.isConnected) return
        pendingFocusNotches.set(0)
        focusHoldJob?.cancel()
        if (!_uiState.value.focusRange.canDrive(dir)) {
            notifyFocusLimitHit(dir)
            return
        }
        focusHoldJob = viewModelScope.launch {
            focusDriveJob?.join()
            while (isActive && _uiState.value.isConnected) {
                val state = _uiState.value
                val remaining = state.focusRange.remainingSteps(dir)
                if (remaining <= 0) {
                    notifyFocusLimitHit(dir)
                    break
                }
                val speed = state.focusWheelSpeed
                val desiredCode = FocusWheelMath.holdStepCodeForSpeed(dir, speed)
                val desiredMag = kotlin.math.abs(FocusWheelMath.stepDeltaForCode(desiredCode)).coerceAtLeast(1)
                val stepSize = desiredMag.coerceAtMost(remaining).coerceIn(1, 3)
                val stepCode = FocusWheelMath.stepCodeFor(dir, stepSize)
                val stepDelta = dir * stepSize

                val rc = controller.driveLensDetailed(stepCode, quiet = true)
                when (rc) {
                    CanonEosConstants.RC_OK -> {
                        _uiState.update { it.copy(focusRange = it.focusRange.applyExecutedSteps(stepDelta)) }
                        if (!_uiState.value.focusRange.canDrive(dir)) {
                            notifyFocusLimitHit(dir)
                            break
                        }
                        delay(speed.holdDelayMs)
                    }
                    CanonEosConstants.RC_DEVICE_BUSY -> {
                        delay(55L)
                    }
                    else -> {
                        _uiState.update { it.copy(focusRange = it.focusRange.markHardwareStop(dir)) }
                        notifyFocusLimitHit(dir, hardwareStop = true)
                        appendLog("MF hold stop (${CanonEosConstants.responseCodeLabel(rc)})")
                        break
                    }
                }
            }
        }
    }

    fun onFocusHoldStop() {
        focusHoldJob?.cancel()
        focusHoldJob = null
    }

    /**
     * Immediately stops queued focus steps when the user lifts their finger off the wheel,
     * eliminating inertia tail / post-drag focus breathing.
     */
    fun onFocusWheelRelease() {
        pendingFocusNotches.set(0)
    }

    /**
     * Accumulates vertical drag notches from VerticalFocusWheelRail and drives the lens
     * sequentially via OC_EOS_DRIVE_LENS. Reversing direction flushes opposing backlog.
     */
    fun onFocusWheelDelta(notches: Int) {
        if (notches == 0) return
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        if (!_uiState.value.isConnected) return
        val dir = notches.sign
        if (!_uiState.value.focusRange.canDrive(dir)) {
            pendingFocusNotches.set(0)
            notifyFocusLimitHit(dir)
            return
        }
        if (focusHoldJob?.isActive == true) {
            onFocusHoldStop()
        }
        pendingFocusNotches.updateAndGet { current ->
            FocusWheelMath.mergePending(current, notches)
        }
        startFocusDriveWorker()
    }

    private fun startFocusDriveWorker() {
        if (focusDriveJob?.isActive == true) return
        focusDriveJob = viewModelScope.launch {
            while (isActive && _uiState.value.isConnected) {
                val pending = pendingFocusNotches.get()
                if (pending == 0) break
                val state = _uiState.value
                val dir = pending.sign
                val remaining = state.focusRange.remainingSteps(dir)
                if (remaining <= 0) {
                    pendingFocusNotches.set(0)
                    notifyFocusLimitHit(dir)
                    break
                }
                val speed = state.focusWheelSpeed
                val decision = FocusWheelMath.nextDriveStep(pending, speed, maxStepAllowed = remaining) ?: break
                val rc = controller.driveLensDetailed(decision.stepCode, quiet = true)
                when (rc) {
                    CanonEosConstants.RC_OK -> {
                        pendingFocusNotches.addAndGet(-decision.consumedNotches)
                        _uiState.update { it.copy(focusRange = it.focusRange.applyExecutedSteps(decision.stepDelta)) }
                        if (!_uiState.value.focusRange.canDrive(dir)) {
                            pendingFocusNotches.set(0)
                            notifyFocusLimitHit(dir)
                            break
                        }
                        delay(18L)
                    }
                    CanonEosConstants.RC_DEVICE_BUSY -> {
                        delay(60L)
                        val retryRc = controller.driveLensDetailed(decision.stepCode, quiet = true)
                        if (retryRc == CanonEosConstants.RC_OK) {
                            pendingFocusNotches.addAndGet(-decision.consumedNotches)
                            _uiState.update { it.copy(focusRange = it.focusRange.applyExecutedSteps(decision.stepDelta)) }
                            if (!_uiState.value.focusRange.canDrive(dir)) {
                                pendingFocusNotches.set(0)
                                notifyFocusLimitHit(dir)
                                break
                            }
                            delay(24L)
                        } else if (retryRc == CanonEosConstants.RC_DEVICE_BUSY) {
                            pendingFocusNotches.set(0)
                            break
                        } else {
                            pendingFocusNotches.set(0)
                            _uiState.update { it.copy(focusRange = it.focusRange.markHardwareStop(dir)) }
                            notifyFocusLimitHit(dir, hardwareStop = true)
                            appendLog("MF wheel stop (${CanonEosConstants.responseCodeLabel(retryRc)})")
                            break
                        }
                    }
                    else -> {
                        pendingFocusNotches.set(0)
                        _uiState.update { it.copy(focusRange = it.focusRange.markHardwareStop(dir)) }
                        notifyFocusLimitHit(dir, hardwareStop = true)
                        appendLog("MF wheel stop (${CanonEosConstants.responseCodeLabel(rc)})")
                        break
                    }
                }
            }
        }
    }

    fun driveLens(stepCode: Int) {
        if (_uiState.value.settingsLocked) {
            showBanner("Settings locked — tap Lock icon to unlock")
            return
        }
        if (!_uiState.value.isConnected) return
        val delta = FocusWheelMath.stepDeltaForCode(stepCode)
        val dir = delta.sign
        if (dir != 0 && !_uiState.value.focusRange.canDrive(dir)) {
            notifyFocusLimitHit(dir)
            return
        }
        // Single-tap nudges take precedence over any queued wheel drag or hold so direction is crisp.
        pendingFocusNotches.set(0)
        onFocusHoldStop()
        viewModelScope.launch {
            focusDriveJob?.join()
            val rc = controller.driveLensDetailed(stepCode, quiet = false)
            when (rc) {
                CanonEosConstants.RC_OK -> if (delta != 0) {
                    _uiState.update { it.copy(focusRange = it.focusRange.applyExecutedSteps(delta)) }
                }
                CanonEosConstants.RC_DEVICE_BUSY -> Unit
                else -> if (dir != 0) {
                    _uiState.update { it.copy(focusRange = it.focusRange.markHardwareStop(dir)) }
                    notifyFocusLimitHit(dir, hardwareStop = true)
                }
            }
        }
    }

    fun toggleHalfPress() {
        val state = _uiState.value
        if (state.isAfDisabled) {
            showBanner("AF disabled in Manual Focus")
            return
        }
        if (!state.isConnected) return
        val next = !state.isHalfPressed
        _uiState.update { it.copy(isHalfPressed = next, afConfirmed = if (next) null else it.afConfirmed) }
        viewModelScope.launch {
            propertyWriteMutex.withLock {
                isAfBusy.set(true)
                try {
                    val ok = controller.halfPressShutter(next)
                    if (next) _uiState.update { it.copy(afConfirmed = ok) }
                } finally {
                    isAfBusy.set(false)
                }
            }
        }
    }

    fun captureShutter() {
        val caps = EosRpCapabilities.forParamsAndCaps(_uiState.value.params, _uiState.value.runtimeCapabilities)
        if (!caps.canCaptureStill) {
            showBanner("Still shutter disabled in Movie mode — ${_uiState.value.activeProfile.photoDialHint}")
            return
        }
        if (!_uiState.value.isConnected) {
            showBanner("Connect your Canon camera via USB to capture")
            return
        }
        if (_uiState.value.isCapturing) return
        viewModelScope.launch {
            isShutterBusy.set(true)
            _uiState.update { it.copy(isCapturing = true) }
            try {
                val ok = controller.triggerShutter()
                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        isHalfPressed = false,
                        shutterFlashTick = if (ok) it.shutterFlashTick + 1 else it.shutterFlashTick,
                    )
                }
                if (!ok) showBanner("Shutter release blocked — check focus lock or card")
            } finally {
                isShutterBusy.set(false)
                _uiState.update { it.copy(isCapturing = false) }
            }
        }
    }

    fun toggleVideoRecord() {
        val state = _uiState.value
        val prefs = preferences.value
        val wantProxy = prefs.proxyEnabled
        val wantUiProxy = wantProxy && prefs.proxyIncludeUi
        val uiRecActive = state.isRecordingUiProxy || UiScreenRecordService.state.value.isRecording
        val hdmiActive = state.isRecordingHdmi || state.isStartingHdmiRec || hdmiCapture.isRecording
        val anyRecording = state.isRecordingVideo || state.isRecordingProxy || proxyRecorder.isRecording || uiRecActive || hdmiActive || gyroLogger.isLogging
        if (anyRecording) {
            viewModelScope.launch {
                if (hdmiActive) {
                    hdmiTimerJob?.cancel()
                    hdmiTimerJob = null
                    val saved = hdmiCapture.stopRecording()
                    val storage = hdmiCapture.queryStorageStatus(prefs.hdmiCodec, prefs.hdmiRecordAudio)
                    _uiState.update {
                        it.copy(
                            isRecordingHdmi = false,
                            isStartingHdmiRec = false,
                            hdmiElapsedSec = 0,
                            storageStatus = storage,
                            lastHdmiRecording = saved ?: it.lastHdmiRecording,
                        )
                    }
                    if (saved != null) {
                        loadLocalMedia()
                        showBanner("Saved HDMI: ${saved.filename} (${saved.bitrateMbps}M/${saved.fps}p, ${saved.durationSec}s)")
                    }
                }
                if (state.isRecordingVideo) {
                    lastCameraRecordState = 3
                    val stopped = controller.setMovieRecording(false)
                    stopRecordingTimer()
                    _uiState.update { it.copy(isRecordingVideo = false) }
                    if (!stopped) appendLog("SD stop command returned warning")
                }
                if (uiRecActive) {
                    UiScreenRecordService.stop(getApplication())
                }
                if (proxyRecorder.isRecording || (state.isRecordingProxy && !uiRecActive)) {
                    stopProxyRecording()
                }
                if (gyroLogger.isLogging || state.isLoggingGyro) {
                    stopGyroLogging(announce = true)
                }
            }
            return
        }

        // v2 HDMI Capture Card External Recording path (works standalone or synced with USB-C camera control)
        val wantHdmi = prefs.videoSourceMode == VideoSourceMode.HDMI_CAPTURE
        if (wantHdmi) {
            if (!hdmiCapture.isPreviewing) {
                showBanner("Tap HDMI source pill to start HDMI preview first")
                return
            }
            val started = hdmiCapture.startRecording(
                codec = prefs.hdmiCodec,
                recordAudio = prefs.hdmiRecordAudio,
                targetFps = prefs.hdmiTargetFps,
            )
            if (started) {
                _uiState.update { it.copy(hdmiElapsedSec = 0) }
                if (prefs.syncCameraSdRec && state.isConnected) {
                    val caps = EosRpCapabilities.forParamsAndCaps(state.params, state.runtimeCapabilities)
                    if (caps.canRecordCameraMovie) {
                        viewModelScope.launch {
                            val sdOk = controller.setMovieRecording(true)
                            if (sdOk) {
                                lastCameraRecordState = 4
                                _uiState.update { it.copy(isRecordingVideo = true, recordingElapsedSec = 0) }
                                startRecordingTimer()
                            } else {
                                showBanner("Camera SD REC rejected — continuing HDMI capture")
                            }
                        }
                    } else {
                        showBanner("Switch camera to Movie for SD sync — continuing HDMI capture")
                    }
                }
            }
            return
        }

        // Allow recording Full App UI tutorials even when the camera is disconnected
        if (!state.isConnected) {
            if (wantUiProxy) {
                _uiState.update { it.copy(uiRecordPromptTick = it.uiRecordPromptTick + 1) }
                showBanner("Approve screen capture to record Full App UI tutorial")
            } else {
                showBanner("Connect your Canon camera via USB to record (or enable Proxy + Full UI)")
            }
            return
        }

        val caps = EosRpCapabilities.forParamsAndCaps(state.params, state.runtimeCapabilities)
        val wantGyro = preferences.value.gyroLogEnabled && gyroLogger.hasGyroSensor

        // Prevent sending rejected Movie Record commands when camera is in a Photo mode
        if (!caps.canRecordCameraMovie) {
            if (!wantProxy) {
                showBanner("${state.activeProfile.movieDialHint} (or turn PRX ON)")
                return
            }
            if (wantUiProxy) {
                _uiState.update { it.copy(uiRecordPromptTick = it.uiRecordPromptTick + 1) }
                showBanner("Approve screen capture to record Full App UI tutorial")
                return
            }
            viewModelScope.launch {
                val proxyOk = startProxyRecordingInternal()
                val gyroOk = if (proxyOk && wantGyro) startGyroLoggingInternal("PROXY") else false
                if (proxyOk) {
                    showBanner(
                        if (gyroOk) "Recording Proxy MP4 + Gyroflow .gcsv"
                        else "Recording phone Proxy MP4 (turn dial to Movie for SD REC)"
                    )
                } else {
                    showBanner("Start Live View to record Proxy MP4")
                }
            }
            return
        }

        // Start SD recording in Movie mode, plus mobile Proxy MP4 (Feed or Full UI) & Gyroflow .gcsv
        viewModelScope.launch {
            val sdOk = controller.setMovieRecording(true)
            if (sdOk) {
                lastCameraRecordState = 4
                _uiState.update { it.copy(isRecordingVideo = true, recordingElapsedSec = 0) }
                startRecordingTimer()
            }
            if (wantUiProxy) {
                _uiState.update { it.copy(uiRecordPromptTick = it.uiRecordPromptTick + 1) }
                if (sdOk && wantGyro) startGyroLoggingInternal("EOSRP")
                showBanner(
                    if (sdOk) "Recording SD — approve screen capture for Full App UI"
                    else "Approve screen capture to record Full App UI"
                )
            } else {
                val proxyOk = if (wantProxy) startProxyRecordingInternal() else false
                val gyroOk = if ((sdOk || proxyOk) && wantGyro) startGyroLoggingInternal("EOSRP") else false
                val gyroSuffix = if (gyroOk) " + Gyro" else ""
                when {
                    sdOk && proxyOk -> showBanner("Recording SD + Proxy MP4$gyroSuffix")
                    sdOk && !wantProxy -> showBanner("Recording to camera SD card$gyroSuffix")
                    !sdOk && proxyOk -> showBanner("Camera REC rejected — recording Proxy MP4$gyroSuffix")
                    !sdOk -> showBanner("Camera could not start recording — check SD card & Movie mode")
                }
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

    // Gallery (SD Card over PTP + App-recorded Proxy Clips & Saved Photos)
    fun setGallerySource(source: GallerySource) {
        _uiState.update { it.copy(gallerySource = source) }
        if (source == GallerySource.RECORDED) {
            loadLocalMedia()
        } else if (_uiState.value.isConnected && _uiState.value.galleryItems.isEmpty() && !_uiState.value.galleryLoading) {
            loadCardGallery()
        }
    }

    fun loadLocalMedia() {
        viewModelScope.launch {
            _uiState.update { it.copy(localMediaLoading = true) }
            val media = MediaStoreSaver.loadAppMedia(getApplication())
            _uiState.update { it.copy(localMediaItems = media, localMediaLoading = false) }
        }
    }

    fun selectLocalMedia(item: LocalMediaItem?) {
        _uiState.update { it.copy(selectedLocalMedia = item) }
    }

    fun loadCardGallery() {
        if (!_uiState.value.isConnected) return
        thumbnailJob?.cancel()
        viewModelScope.launch {
            isGalleryBusy.set(true)
            _uiState.update { it.copy(galleryLoading = true) }
            val items = try {
                controller.fetchCardMedia(maxItems = 60)
            } finally {
                isGalleryBusy.set(false)
            }
            _uiState.update { it.copy(galleryItems = items, galleryLoading = false) }
            thumbnailJob = launch {
                for (item in items) {
                    if (!isActive || !_uiState.value.isConnected || activeDestination != AppDestination.GALLERY) break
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
        if (item == null || !_uiState.value.isConnected) return
        // Auto-load crisp full-resolution preview over PTP for JPEG photos
        if (item.mediaKind == MediaKind.JPEG && item.fullPreview == null && !item.isLoadingPreview) {
            viewModelScope.launch {
                isGalleryBusy.set(true)
                updateGalleryItem(item.objectHandle) { it.copy(isLoadingPreview = true) }
                val bmp = try {
                    val bytes = controller.fetchFullObject(item.objectHandle)
                    if (bytes != null) FrameAnalyzer.decodeJpegScaled(bytes, maxLongEdge = 1600) else null
                } finally {
                    isGalleryBusy.set(false)
                }
                updateGalleryItem(item.objectHandle) {
                    it.copy(
                        fullPreview = bmp ?: it.fullPreview,
                        isLoadingPreview = false,
                    )
                }
            }
        }
    }

    fun downloadGalleryItem(item: CameraGalleryItem) {
        if (!_uiState.value.isConnected) return
        if (item.fileSizeBytes > 480L * 1024L * 1024L) {
            showBanner("File is over 480 MB — copy via SD card reader")
            return
        }
        viewModelScope.launch {
            isGalleryBusy.set(true)
            updateGalleryItem(item.objectHandle) { it.copy(isDownloading = true, downloadProgress = 0) }
            val savedUri: String? = try {
                // Brief yield so any in-flight EVF read exits cleanly before bulk object streaming
                delay(50L)
                MediaStoreSaver.saveStreamedMedia(
                    context = getApplication(),
                    displayName = item.filename,
                    mediaKind = item.mediaKind,
                ) { outStream ->
                    controller.fetchObjectToStream(
                        objectHandle = item.objectHandle,
                        outputStream = outStream,
                        expectedBytes = item.fileSizeBytes,
                        onProgress = { pct ->
                            updateGalleryItem(item.objectHandle) { it.copy(downloadProgress = pct) }
                        },
                    )
                }
            } finally {
                isGalleryBusy.set(false)
            }
            val saved = savedUri != null
            updateGalleryItem(item.objectHandle) {
                it.copy(
                    isDownloading = false,
                    downloadProgress = if (saved) 100 else 0,
                    savedToDevice = saved,
                    localVideoUri = if (item.mediaKind == MediaKind.VIDEO && savedUri != null) savedUri else it.localVideoUri,
                )
            }
            if (saved && item.mediaKind != MediaKind.RAW) loadLocalMedia()
            showBanner(
                when {
                    saved && item.mediaKind == MediaKind.VIDEO -> "Saved ${item.filename} — ready to play"
                    saved && item.mediaKind == MediaKind.RAW -> "Saved ${item.filename} to Download/RP Tether"
                    saved -> "Saved ${item.filename} to Pictures/RP Tether"
                    else -> "Download failed for ${item.filename} — check USB link & retry"
                },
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
            showBanner("Connect your Canon camera via USB to start intervalometer")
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

                isShutterBusy.set(true)
                try {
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
                } finally {
                    isShutterBusy.set(false)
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
    fun setShowFocusPeaking(enabled: Boolean) {
        autoEnabledPeakingForMf = false
        viewModelScope.launch { prefsRepo.setShowFocusPeaking(enabled) }
    }
    fun setShowZebra(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowZebra(enabled) }
    fun setZebraIreThreshold(ire: Int) = viewModelScope.launch { prefsRepo.setZebraIreThreshold(ire) }
    fun setShowLevelLine(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowLevelLine(enabled) }
    fun setAutoSaveCaptures(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoSaveCaptures(enabled) }
    fun setKeepScreenAwake(enabled: Boolean) = viewModelScope.launch { prefsRepo.setKeepScreenAwake(enabled) }
    fun setHighBrightnessBoost(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHighBrightnessBoost(enabled) }
    fun toggleHighBrightnessBoost() {
        val next = !preferences.value.highBrightnessBoost
        setHighBrightnessBoost(next)
        showBanner(if (next) "Outdoor max brightness ON" else "Screen brightness restored")
    }
    fun setVolumeShutterEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVolumeShutterEnabled(enabled) }

    /**
     * Handles hardware volume key presses on the Monitor screen when enabled.
     * Returns true if the press was consumed as a shutter or REC trigger.
     */
    fun triggerHardwareShutterOrRecord(): Boolean {
        if (!preferences.value.volumeShutterEnabled || activeDestination != AppDestination.MONITOR) {
            return false
        }
        val caps = EosRpCapabilities.forParamsAndCaps(_uiState.value.params, _uiState.value.runtimeCapabilities)
        val hdmiReady = preferences.value.videoSourceMode == VideoSourceMode.HDMI_CAPTURE && _uiState.value.hdmiPreviewActive
        if (caps.canRecordCameraMovie || hdmiReady || _uiState.value.isRecordingVideo || _uiState.value.isRecordingProxy || _uiState.value.isRecordingHdmi) {
            toggleVideoRecord()
        } else {
            captureShutter()
        }
        return true
    }

    // ---- v2 HDMI / UVC Capture Card Controls ----

    private fun refreshStorageStatus(
        codec: AndroidExternalCodec = preferences.value.hdmiCodec,
        hasAudio: Boolean = preferences.value.hdmiRecordAudio,
    ) {
        val storage = hdmiCapture.queryStorageStatus(codec, hasAudio)
        _uiState.update { it.copy(storageStatus = storage) }
    }

    fun scanExternalCameras() {
        val cams = hdmiCapture.discoverExternalCameras()
        refreshStorageStatus()
        _uiState.update { it.copy(availableExternalCameras = cams) }
        val extCount = cams.count { it.isExternal }
        appendLog("Scanned Camera2 bus: ${cams.size} camera(s), $extCount external UVC/HDMI")
        showBanner(
            if (extCount > 0) "Found $extCount external HDMI/UVC capture card(s)"
            else "No external HDMI/UVC card detected"
        )
    }

    /**
     * One-tap source toggle from the Monitor HUD pill:
     * - In USB EVF mode: switches to HDMI and immediately starts preview if an external card is present.
     * - In HDMI mode without preview: tries to start preview on the external card (or informs user).
     * - In HDMI mode with active preview (not recording): stops HDMI and returns to USB EVF.
     */
    fun quickToggleVideoSource() {
        if (hdmiCapture.isRecording || _uiState.value.isStartingHdmiRec) {
            showBanner("Stop HDMI recording before switching video source")
            return
        }
        val currentMode = preferences.value.videoSourceMode
        if (currentMode == VideoSourceMode.USB_EVF) {
            val cams = hdmiCapture.discoverExternalCameras()
            _uiState.update { it.copy(availableExternalCameras = cams) }
            val ext = cams.firstOrNull { it.isExternal }
            if (ext == null) {
                showBanner("No HDMI/UVC capture card detected — plug in card or check USB Link")
                return
            }
            viewModelScope.launch { prefsRepo.setVideoSourceMode(VideoSourceMode.HDMI_CAPTURE) }
            if (_uiState.value.liveViewActive) setLiveView(false)
            if (!hdmiCapture.hasCameraPermission()) {
                pendingHdmiStart = true
                _uiState.update { it.copy(hdmiPermissionPromptTick = it.hdmiPermissionPromptTick + 1) }
                showBanner("Grant Camera permission to open ${ext.label}")
                return
            }
            startHdmiPreviewInternal(ext.id, allowBuiltInExplicit = false)
        } else if (!hdmiCapture.isPreviewing) {
            val cams = hdmiCapture.discoverExternalCameras()
            _uiState.update { it.copy(availableExternalCameras = cams) }
            val ext = cams.firstOrNull { it.isExternal }
            if (ext == null) {
                showBanner("No HDMI/UVC capture card detected — switching back to USB EVF")
                viewModelScope.launch { prefsRepo.setVideoSourceMode(VideoSourceMode.USB_EVF) }
                if (_uiState.value.isConnected && !preferences.value.usbControlOnlyMode) setLiveView(true)
                return
            }
            if (!hdmiCapture.hasCameraPermission()) {
                pendingHdmiStart = true
                _uiState.update { it.copy(hdmiPermissionPromptTick = it.hdmiPermissionPromptTick + 1) }
                return
            }
            startHdmiPreviewInternal(ext.id, allowBuiltInExplicit = false)
        } else {
            stopHdmiPreviewInternal()
            viewModelScope.launch { prefsRepo.setVideoSourceMode(VideoSourceMode.USB_EVF) }
            if (_uiState.value.isConnected && !preferences.value.usbControlOnlyMode) {
                setLiveView(true)
            }
            showBanner("Switched back to USB-C Live View")
        }
    }

    fun setVideoSourceMode(mode: VideoSourceMode) = viewModelScope.launch {
        prefsRepo.setVideoSourceMode(mode)
        if (mode == VideoSourceMode.HDMI_CAPTURE) {
            if (_uiState.value.liveViewActive) {
                setLiveView(false)
            }
            scanExternalCameras()
            showBanner("Source: HDMI Capture Card")
        } else {
            if (hdmiCapture.isPreviewing || hdmiCapture.isRecording) {
                stopHdmiPreviewInternal()
            }
            if (_uiState.value.isConnected && !preferences.value.usbControlOnlyMode) {
                setLiveView(true)
            }
            showBanner("Source: USB-C Live View")
        }
    }

    fun selectHdmiCamera(cameraId: String) = viewModelScope.launch {
        prefsRepo.setHdmiCameraId(cameraId)
        if (hdmiCapture.isPreviewing && !hdmiCapture.isRecording) {
            startHdmiPreviewInternal(cameraId, allowBuiltInExplicit = true)
        }
    }

    fun setHdmiCodec(codec: AndroidExternalCodec) = viewModelScope.launch {
        prefsRepo.setHdmiCodec(codec)
        refreshStorageStatus(codec = codec)
        val mbps = hdmiCapture.resolveBitrateBps(codec) / 1_000_000
        showBanner("HDMI codec: ${codec.shortLabel} (phone max ${mbps}M)")
    }

    fun setHdmiTargetFps(fps: Int) = viewModelScope.launch {
        val safe = fps.coerceIn(24, 60)
        prefsRepo.setHdmiTargetFps(safe)
        showBanner("HDMI target FPS: ${safe}p")
        if (hdmiCapture.isPreviewing && !hdmiCapture.isRecording && preferences.value.hdmiCameraId.isNotBlank()) {
            startHdmiPreviewInternal(preferences.value.hdmiCameraId, allowBuiltInExplicit = true)
        }
    }

    fun setHdmiRecordAudio(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setHdmiRecordAudio(enabled)
        refreshStorageStatus(hasAudio = enabled)
    }

    fun setUsbControlOnlyMode(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setUsbControlOnlyMode(enabled)
        if (enabled && _uiState.value.liveViewActive) {
            setLiveView(false)
            showBanner("USB-C Control-Only ON — USB Live View paused")
        } else if (!enabled && _uiState.value.isConnected && preferences.value.videoSourceMode != VideoSourceMode.HDMI_CAPTURE) {
            setLiveView(true)
            showBanner("USB-C Live View resumed")
        } else {
            showBanner(if (enabled) "USB-C Control-Only ON" else "USB-C Control-Only OFF")
        }
    }

    fun setSyncCameraSdRec(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setSyncCameraSdRec(enabled)
        showBanner(if (enabled) "Sync Camera SD REC enabled" else "External HDMI recording only")
    }

    fun toggleHdmiPreview() {
        if (hdmiCapture.isPreviewing || hdmiCapture.isRecording) {
            stopHdmiPreviewInternal()
            showBanner("HDMI capture stopped")
            return
        }
        if (!hdmiCapture.hasCameraPermission()) {
            pendingHdmiStart = true
            _uiState.update { it.copy(hdmiPermissionPromptTick = it.hdmiPermissionPromptTick + 1) }
            showBanner("Grant Camera permission to open HDMI/UVC capture card")
            return
        }
        val preferred = preferences.value.hdmiCameraId
        // Only allow built-in camera when explicitly selected by the user in LinkScreen
        startHdmiPreviewInternal(preferred, allowBuiltInExplicit = preferred.isNotBlank())
    }

    fun onHdmiPermissionsResult(cameraGranted: Boolean) {
        val shouldStart = pendingHdmiStart
        pendingHdmiStart = false
        if (cameraGranted && shouldStart) {
            val preferred = preferences.value.hdmiCameraId
            startHdmiPreviewInternal(preferred, allowBuiltInExplicit = preferred.isNotBlank())
        } else if (!cameraGranted) {
            showBanner("Camera permission denied — cannot open HDMI/UVC device")
        }
    }

    private fun startHdmiPreviewInternal(preferredId: String, allowBuiltInExplicit: Boolean) {
        val cams = hdmiCapture.discoverExternalCameras()
        refreshStorageStatus()
        _uiState.update { it.copy(availableExternalCameras = cams) }
        val target = cams.firstOrNull { it.id == preferredId && (it.isExternal || allowBuiltInExplicit) }
            ?: cams.firstOrNull { it.isExternal }
        if (target == null) {
            showBanner("No external HDMI/UVC capture card detected — plug in your card or tap a built-in camera to test")
            return
        }
        if (_uiState.value.liveViewActive) {
            setLiveView(false)
        }
        val ok = hdmiCapture.startPreview(
            cameraId = target.id,
            targetFps = preferences.value.hdmiTargetFps,
        ) { frame, fps ->
            hdmiFrameJob?.cancel()
            hdmiFrameJob = viewModelScope.launch {
                val processed = processFrame(
                    baseFrame = frame,
                    prefs = preferences.value,
                    includeAnalysis = true,
                )
                _uiState.update {
                    it.copy(
                        liveViewBitmap = frame,
                        displayBitmap = processed.displayBitmap,
                        overlayMaskBitmap = processed.overlayMask,
                        scopeBitmap = processed.scopeBitmap,
                        histogram = processed.histogram,
                        hdmiFps = fps,
                    )
                }
            }
        }
        if (ok) {
            viewModelScope.launch {
                prefsRepo.setHdmiCameraId(target.id)
                prefsRepo.setVideoSourceMode(VideoSourceMode.HDMI_CAPTURE)
            }
            showBanner("Opening ${target.label} (${preferences.value.hdmiTargetFps}p)")
        }
    }

    private fun stopHdmiPreviewInternal() {
        hdmiTimerJob?.cancel()
        hdmiTimerJob = null
        hdmiFrameJob?.cancel()
        hdmiFrameJob = null
        hdmiCapture.stopAll()
        _uiState.update {
            it.copy(
                hdmiPreviewActive = false,
                isRecordingHdmi = false,
                isStartingHdmiRec = false,
                hdmiElapsedSec = 0,
                hdmiFps = 0f,
            )
        }
    }

    private fun startHdmiTimer() {
        hdmiTimerJob?.cancel()
        hdmiTimerJob = viewModelScope.launch {
            while (isActive && _uiState.value.isRecordingHdmi) {
                delay(1000L)
                _uiState.update { it.copy(hdmiElapsedSec = it.hdmiElapsedSec + 1) }
            }
        }
    }
    fun setLiveViewFpsCap(fps: Int) = viewModelScope.launch { prefsRepo.setLiveViewFpsCap(fps) }
    fun setScopeMode(mode: ScopeMode) = viewModelScope.launch { prefsRepo.setScopeMode(mode) }
    fun setScopeSize(size: ScopeSize) = viewModelScope.launch { prefsRepo.setScopeSize(size) }
    fun cycleScopeMode() {
        val next = ScopeMode.entries[(preferences.value.scopeMode.ordinal + 1) % ScopeMode.entries.size]
        setScopeMode(next)
    }
    fun cycleScopeSize() {
        val next = preferences.value.scopeSize.next()
        setScopeSize(next)
        showBanner("Scope size: ${next.label}")
    }
    fun setSelectedLutId(id: String) = viewModelScope.launch {
        liveIntensityOverride = null
        prefsRepo.setSelectedLutId(id)
        if (id != LutEngine.LUT_NONE_ID) {
            appendLog("LUT active: ${_uiState.value.availableLuts.find { it.id == id }?.name ?: id}")
        }
    }
    fun setLutIntensity(intensity: Float) = viewModelScope.launch {
        liveIntensityOverride = intensity.coerceIn(0f, 1f)
        reprocessCurrentFrame()
        prefsRepo.setLutIntensity(intensity)
    }
    fun setLutSplitCompare(enabled: Boolean) = viewModelScope.launch { prefsRepo.setLutSplitCompare(enabled) }
    fun setLutSplitPosition(pos: Float) {
        _uiState.update { it.copy(lutSplitPosition = pos.coerceIn(0.1f, 0.9f)) }
        reprocessCurrentFrame()
    }
    fun setShowFalseColor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowFalseColor(enabled) }
    fun setShowBlueOnly(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowBlueOnly(enabled) }
    fun setAspectMatte(matte: AspectMatte) = viewModelScope.launch { prefsRepo.setAspectMatte(matte) }
    fun cycleAspectMatte() {
        val next = preferences.value.aspectMatte.next()
        setAspectMatte(next)
        appendLog("Aspect ratio guide: ${next.label}")
    }
    fun setMatteOpacity(opacity: Float) = viewModelScope.launch { prefsRepo.setMatteOpacity(opacity) }
    fun setShowSafeZones(enabled: Boolean) = viewModelScope.launch { prefsRepo.setShowSafeZones(enabled) }
    fun setAnamorphicDesqueeze(mode: AnamorphicDesqueeze) = viewModelScope.launch { prefsRepo.setAnamorphicDesqueeze(mode) }
    fun cycleAnamorphicDesqueeze() {
        val next = AnamorphicDesqueeze.entries[(preferences.value.anamorphicDesqueeze.ordinal + 1) % AnamorphicDesqueeze.entries.size]
        setAnamorphicDesqueeze(next)
        appendLog("Anamorphic de-squeeze: ${next.label} (${next.aspectLabel(1.5f)})")
    }
    fun setFlipMode(mode: ImageFlipMode) = viewModelScope.launch { prefsRepo.setFlipMode(mode) }
    fun setProxyEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setProxyEnabled(enabled)
        if (!enabled && (proxyRecorder.isRecording || _uiState.value.isRecordingProxy)) {
            stopProxyRecording()
        } else {
            showBanner(if (enabled) "Proxy MP4 enabled — starts with REC" else "Proxy MP4 disabled")
        }
    }
    fun setProxyBakeLut(enabled: Boolean) = viewModelScope.launch { prefsRepo.setProxyBakeLut(enabled) }
    fun setProxyBakeDesqueeze(enabled: Boolean) = viewModelScope.launch { prefsRepo.setProxyBakeDesqueeze(enabled) }
    fun setProxyBitrateMbps(mbps: Int) = viewModelScope.launch { prefsRepo.setProxyBitrateMbps(mbps) }
    fun setProxyIncludeUi(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setProxyIncludeUi(enabled)
        if (!enabled && UiScreenRecordService.state.value.isRecording) {
            UiScreenRecordService.stop(getApplication())
        }
        showBanner(
            if (enabled) "Proxy source: Full App UI (tutorial mode)"
            else "Proxy source: Clean camera feed only"
        )
    }

    fun onUiCapturePermissionGranted(resultCode: Int, data: Intent) {
        val bitrate = preferences.value.proxyBitrateMbps
        UiScreenRecordService.start(
            context = getApplication(),
            resultCode = resultCode,
            data = data,
            bitrateMbps = bitrate,
            fps = ProxyVideoMath.TARGET_CFR_FPS,
        )
        if (preferences.value.gyroLogEnabled && gyroLogger.hasGyroSensor && !gyroLogger.isLogging) {
            startGyroLoggingInternal("UI_TUT")
        }
        appendLog("Started full-UI tutorial screen recording")
        showBanner("Recording entire app UI (24fps MP4) — tap STOP when done")
    }

    fun onUiCapturePermissionDenied() {
        appendLog("Full-UI tutorial screen capture cancelled by user")
        showBanner("Screen capture cancelled")
    }
    fun setGyroLogEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setGyroLogEnabled(enabled)
        if (!enabled && gyroLogger.isLogging) {
            stopGyroLogging(announce = true)
        } else if (enabled && !gyroLogger.hasGyroSensor) {
            showBanner("This phone has no gyroscope sensor for Gyroflow logging")
        } else {
            showBanner(if (enabled) "Gyroflow .gcsv logging enabled — syncs with REC" else "Gyroflow .gcsv logging disabled")
        }
    }

    private fun startGyroLoggingInternal(clipTag: String?): Boolean {
        val ok = gyroLogger.start(clipTag)
        if (ok) {
            _uiState.update { it.copy(isLoggingGyro = true, gyroSampleCount = 0, gyroCurrentHz = 0f) }
            gyroTimerJob?.cancel()
            gyroTimerJob = viewModelScope.launch {
                while (isActive && _uiState.value.isLoggingGyro) {
                    delay(500L)
                    _uiState.update {
                        it.copy(
                            gyroSampleCount = gyroLogger.currentSampleCount,
                            gyroCurrentHz = gyroLogger.currentHz,
                        )
                    }
                }
            }
        }
        return ok
    }

    private fun stopGyroLogging(announce: Boolean) {
        gyroTimerJob?.cancel()
        gyroTimerJob = null
        viewModelScope.launch {
            val saved = gyroLogger.stop()
            _uiState.update {
                it.copy(
                    isLoggingGyro = false,
                    gyroCurrentHz = 0f,
                    lastGyroLog = saved ?: it.lastGyroLog,
                )
            }
            if (announce && saved != null) {
                showBanner("Saved gyro log: ${saved.filename} (${saved.sampleCount} pts • ${saved.sizeLabel})")
            }
        }
    }

    fun toggleCleanHudMode() {
        _uiState.update { it.copy(cleanHudMode = !it.cleanHudMode) }
    }

    fun toggleSettingsLock() {
        val nextLocked = !_uiState.value.settingsLocked
        _uiState.update { state ->
            val closeSettingsDrawer = nextLocked && state.activeDial in setOf(
                ActiveDial.SHUTTER,
                ActiveDial.APERTURE,
                ActiveDial.ISO,
                ActiveDial.EV,
                ActiveDial.WB,
                ActiveDial.FOCUS,
                ActiveDial.QUICK,
            )
            state.copy(
                settingsLocked = nextLocked,
                activeDial = if (closeSettingsDrawer) ActiveDial.NONE else state.activeDial,
            )
        }
        showBanner(if (nextLocked) "Settings locked — camera controls protected" else "Settings unlocked")
    }

    fun setVerticalMode(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setVerticalMode(enabled)
        showBanner(if (enabled) "Vertical filming mode (9:16)" else "Horizontal filming mode")
    }

    fun toggleVerticalMode() {
        setVerticalMode(!preferences.value.verticalMode)
    }

    fun cycleVerticalPreviewRotation() = viewModelScope.launch {
        val next = when (preferences.value.verticalPreviewRotation) {
            0 -> 90
            90 -> 270
            else -> 0
        }
        prefsRepo.setVerticalPreviewRotation(next)
        showBanner(if (next == 0) "Preview upright (0°)" else "Preview rotated ${next}° (L-bracket)")
    }

    private suspend fun startProxyRecordingInternal(): Boolean {
        if (proxyRecorder.isRecording) return true
        val state = _uiState.value
        val srcBitmap = state.liveViewBitmap
        if (srcBitmap == null) {
            appendLog("Proxy skipped: Live View frame not ready")
            return false
        }
        val prefs = preferences.value
        val desqueeze = if (prefs.proxyBakeDesqueeze) prefs.anamorphicDesqueeze.factor else 1.0f
        val (encW, encH) = ProxyVideoMath.computeEncoderDimensions(
            srcWidth = srcBitmap.width,
            srcHeight = srcBitmap.height,
            desqueezeFactor = desqueeze,
            maxLongEdge = ProxyVideoMath.MAX_PROXY_LONG_EDGE,
        )
        val activeLutName = if (prefs.proxyBakeLut && prefs.selectedLutId != LutEngine.LUT_NONE_ID) {
            state.availableLuts.find { it.id == prefs.selectedLutId }?.name
        } else {
            null
        }
        val config = ProxyRecordingConfig(
            width = encW,
            height = encH,
            bitrateMbps = ProxyVideoMath.clampAdaptiveBitrateMbps(prefs.proxyBitrateMbps),
            fpsHint = ProxyVideoMath.TARGET_CFR_FPS,
            bakeLut = prefs.proxyBakeLut,
            bakeDesqueeze = prefs.proxyBakeDesqueeze,
            lutLabel = activeLutName,
        )
        val initialFrame = if (prefs.proxyBakeLut && !prefs.showFalseColor && !prefs.showBlueOnly) {
            state.displayBitmap ?: srcBitmap
        } else {
            srcBitmap
        }
        val res = proxyRecorder.start(
            config = config,
            initialBitmap = initialFrame,
            initialFlipX = prefs.flipMode.scaleX,
            initialFlipY = prefs.flipMode.scaleY,
        )
        res.onSuccess { filename ->
            _uiState.update {
                it.copy(
                    isRecordingProxy = true,
                    proxyElapsedSec = 0,
                    proxyFrameCount = 0,
                    proxyActualFps = ProxyVideoMath.TARGET_CFR_FPS.toFloat(),
                )
            }
            startProxyTimer()
            appendLog("Saving 24fps CFR proxy to Movies/RP Tether/$filename")
        }.onFailure { err ->
            appendLog("Proxy encoder error: ${err.message ?: "Unsupported device codec"}")
        }
        return res.isSuccess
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
                    proxyActualFps = 0f,
                    lastProxyRecording = saved ?: it.lastProxyRecording,
                )
            }
            if (saved != null) {
                loadLocalMedia()
                showBanner("Saved proxy: ${saved.filename} (${String.format("%.1f", saved.avgFps)}fps • ${saved.sizeLabel})")
            } else {
                showBanner("Proxy stopped (no frames recorded)")
            }
        }
    }

    private fun startProxyTimer() {
        proxyTimerJob?.cancel()
        proxyTimerJob = viewModelScope.launch {
            var tick = 0
            while (isActive && _uiState.value.isRecordingProxy) {
                delay(500L)
                tick++
                _uiState.update {
                    it.copy(
                        proxyElapsedSec = tick / 2,
                        proxyFrameCount = proxyRecorder.currentFrameCount,
                        proxyActualFps = proxyRecorder.currentFps,
                    )
                }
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
            state.copy(protocolLogs = (listOf(entry) + state.protocolLogs).take(200))
        }
    }
}
