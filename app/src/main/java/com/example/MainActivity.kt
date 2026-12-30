package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.GridOverlayMode
import com.example.model.AppDestination
import com.example.ui.components.LaunchSplashOverlay
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.LinkScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.RpTetherTheme
import com.example.ui.theme.TallyCrimson
import com.example.viewmodel.CameraViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveMonitorMode()
        viewModel.scanUsbBus()
        setContent {
            RpTetherTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val prefs by viewModel.preferences.collectAsStateWithLifecycle()

                DisposableEffect(prefs.keepScreenAwake) {
                    if (prefs.keepScreenAwake) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                DisposableEffect(prefs.highBrightnessBoost) {
                    val lp = window.attributes
                    lp.screenBrightness = if (prefs.highBrightnessBoost) {
                        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                    } else {
                        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                    window.attributes = lp
                    onDispose {
                        val reset = window.attributes
                        reset.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = reset
                    }
                }

                LaunchedEffect(prefs.verticalMode) {
                    requestedOrientation = if (prefs.verticalMode) {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                }

                var showLaunchSplash by rememberSaveable { mutableStateOf(true) }
                Box(modifier = Modifier.fillMaxSize()) {
                    RpTetherAppShell(
                        viewModel = viewModel,
                        uiState = uiState,
                        prefs = prefs,
                    )
                    LaunchSplashOverlay(
                        visible = showLaunchSplash,
                        onFinished = { showLaunchSplash = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) configureImmersiveMonitorMode()
    }

    private fun configureImmersiveMonitorMode() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            (event?.repeatCount ?: 0) == 0 &&
            viewModel.triggerHardwareShutterOrRecord()
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.scanUsbBus()
        viewModel.connectFirstCompatible()
    }
}

@Composable
private fun RpTetherAppShell(
    viewModel: CameraViewModel,
    uiState: com.example.model.CameraUiState,
    prefs: com.example.data.MonitorPreferences,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.onUiCapturePermissionGranted(result.resultCode, data)
        } else {
            viewModel.onUiCapturePermissionDenied()
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Recording proceeds cleanly even if notification permission is declined */ }

    LaunchedEffect(prefs.proxyIncludeUi) {
        if (prefs.proxyIncludeUi &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val hdmiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val cameraGranted = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        viewModel.onHdmiPermissionsResult(cameraGranted)
    }

    LaunchedEffect(uiState.hdmiPermissionPromptTick) {
        if (uiState.hdmiPermissionPromptTick > 0) {
            val perms = buildList {
                add(Manifest.permission.CAMERA)
                if (prefs.hdmiRecordAudio) add(Manifest.permission.RECORD_AUDIO)
            }.toTypedArray()
            hdmiPermissionLauncher.launch(perms)
        }
    }

    LaunchedEffect(uiState.uiRecordPromptTick) {
        if (uiState.uiRecordPromptTick > 0) {
            val mpm = context.getSystemService(MediaProjectionManager::class.java)
            if (mpm != null) {
                mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
            } else {
                viewModel.onUiCapturePermissionDenied()
            }
        }
    }

    var currentDest by rememberSaveable { mutableStateOf(AppDestination.MONITOR) }
    LaunchedEffect(currentDest) {
        viewModel.setActiveDestination(currentDest)
    }
    val showNavChrome = !(currentDest == AppDestination.MONITOR && uiState.cleanHudMode)
    val isVertical = prefs.verticalMode

    BackHandler(enabled = currentDest != AppDestination.MONITOR) {
        currentDest = AppDestination.MONITOR
    }

    val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
        Box(
            modifier = contentMod
                .background(MatteObsidian),
        ) {
            when (currentDest) {
                AppDestination.MONITOR -> MonitorScreen(
                    uiState = uiState,
                    preferences = prefs,
                    onScanUsb = viewModel::scanUsbBus,
                    onConnectFirst = viewModel::connectFirstCompatible,
                    onOpenLinkScreen = { currentDest = AppDestination.LINK },
                    onToggleLiveView = viewModel::toggleLiveView,
                    onRestartLiveView = viewModel::restartLiveView,
                    onSelectDial = viewModel::selectDial,
                    onSelectQuickTab = viewModel::selectQuickSettingsTab,
                    onSelectDialMode = viewModel::selectDialMode,
                    onCalibrateDialAsManual = viewModel::calibrateDialAsManual,
                    onToggleDialDirection = viewModel::toggleDialDirection,
                    onSwitchCameraMode = viewModel::switchCameraMode,
                    onSetProxyBitrateMbps = viewModel::setProxyBitrateMbps,
                    onSetProxyBakeLut = viewModel::setProxyBakeLut,
                    onSetGyroLogEnabled = viewModel::setGyroLogEnabled,
                    onSetAperture = viewModel::setAperture,
                    onSetShutter = viewModel::setShutter,
                    onSetIso = viewModel::setIso,
                    onSetEv = viewModel::setExposureComp,
                    onSetWb = viewModel::setWhiteBalance,
                    onSetColorTemp = viewModel::setColorTemp,
                    onSetWbShiftAb = viewModel::setWbShiftAb,
                    onSetWbShiftGm = viewModel::setWbShiftGm,
                    onSetPictureStyle = viewModel::setPictureStyle,
                    onSetColorSpace = viewModel::setColorSpace,
                    onSetImageFormat = viewModel::setImageFormat,
                    onSetMovieParam = viewModel::setMovieParam,
                    onSetMovieSound = viewModel::setMovieSound,
                    onSetAspectRatio = viewModel::setAspectRatio,
                    onSetHighIsoNr = viewModel::setHighIsoNr,
                    onSetAutoPowerOff = viewModel::setAutoPowerOff,
                    onSetDofPreview = viewModel::setDofPreview,
                    onSetDrive = viewModel::setDriveMode,
                    onSetMetering = viewModel::setMeteringMode,
                    onSetAfMode = viewModel::setAfMode,
                    onSetEvfAfMode = viewModel::setEvfAfMode,
                    onSetMovieServoAf = viewModel::setMovieServoAf,
                    onSetContinuousAf = viewModel::setContinuousAf,
                    onDriveLens = viewModel::driveLens,
                    onFocusWheelDelta = viewModel::onFocusWheelDelta,
                    onFocusWheelRelease = viewModel::onFocusWheelRelease,
                    onFocusHoldStart = viewModel::onFocusHoldStart,
                    onFocusHoldStop = viewModel::onFocusHoldStop,
                    onSetFocusNearLimit = viewModel::setFocusNearLimit,
                    onSetFocusFarLimit = viewModel::setFocusFarLimit,
                    onClearFocusLimits = viewModel::clearFocusLimits,
                    onSetFocusWheelSpeed = viewModel::setFocusWheelSpeed,
                    onToggleManualFocusLock = viewModel::toggleManualFocusLock,
                    onResyncSettings = viewModel::resyncAllSettings,
                    onUnlockCameraControls = viewModel::unlockCameraControls,
                    onOpenRecordedClips = {
                        viewModel.setGallerySource(com.example.model.GallerySource.RECORDED)
                        currentDest = AppDestination.GALLERY
                    },
                    onLiveViewTap = viewModel::onLiveViewTap,
                    onCycleZoom = viewModel::cycleLiveViewZoom,
                    onPreviewPan = viewModel::updatePreviewPan,
                    onToggleHalfPress = viewModel::toggleHalfPress,
                    onCaptureShutter = viewModel::captureShutter,
                    onToggleVideoRecord = viewModel::toggleVideoRecord,
                    onSetProxyEnabled = viewModel::setProxyEnabled,
                    onSetProxyIncludeUi = viewModel::setProxyIncludeUi,
                    onCycleGrid = {
                        val next = GridOverlayMode.entries[(prefs.gridMode.ordinal + 1) % GridOverlayMode.entries.size]
                        viewModel.setGridMode(next)
                    },
                    onCycleScope = viewModel::cycleScopeMode,
                    onSetScopeMode = viewModel::setScopeMode,
                    onCycleScopeSize = viewModel::cycleScopeSize,
                    onSetScopeSize = viewModel::setScopeSize,
                    onTogglePeaking = { viewModel.setShowFocusPeaking(!prefs.showFocusPeaking) },
                    onToggleZebra = { viewModel.setShowZebra(!prefs.showZebra) },
                    onSetZebraIre = viewModel::setZebraIreThreshold,
                    onSelectLut = viewModel::setSelectedLutId,
                    onSetLutIntensity = viewModel::setLutIntensity,
                    onToggleLutSplit = { viewModel.setLutSplitCompare(!prefs.lutSplitCompare) },
                    onSetLutSplitPos = viewModel::setLutSplitPosition,
                    onImportLutUri = viewModel::importCubeLutFromUri,
                    onDeleteCustomLut = viewModel::deleteCustomLut,
                    onToggleFalseColor = { viewModel.setShowFalseColor(!prefs.showFalseColor) },
                    onToggleBlueOnly = { viewModel.setShowBlueOnly(!prefs.showBlueOnly) },
                    onToggleSafeZones = { viewModel.setShowSafeZones(!prefs.showSafeZones) },
                    onSetAspectMatte = viewModel::setAspectMatte,
                    onCycleAspectMatte = viewModel::cycleAspectMatte,
                    onSetMatteOpacity = viewModel::setMatteOpacity,
                    onSetDesqueeze = viewModel::setAnamorphicDesqueeze,
                    onCycleDesqueeze = viewModel::cycleAnamorphicDesqueeze,
                    onSetFlipMode = viewModel::setFlipMode,
                    onToggleCleanHud = viewModel::toggleCleanHudMode,
                    onToggleSettingsLock = viewModel::toggleSettingsLock,
                    onToggleVerticalMode = viewModel::toggleVerticalMode,
                    onCycleVerticalRotation = viewModel::cycleVerticalPreviewRotation,
                    onToggleBrightnessBoost = viewModel::toggleHighBrightnessBoost,
                    onQuickToggleVideoSource = viewModel::quickToggleVideoSource,
                )
                AppDestination.GALLERY -> GalleryScreen(
                    uiState = uiState,
                    onSelectSource = viewModel::setGallerySource,
                    onRefreshSd = viewModel::loadCardGallery,
                    onRefreshLocal = viewModel::loadLocalMedia,
                    onSelectFilter = viewModel::setGalleryFilter,
                    onSelectItem = viewModel::selectGalleryItem,
                    onSelectLocalItem = viewModel::selectLocalMedia,
                    onDownloadItem = viewModel::downloadGalleryItem,
                    onOpenLinkScreen = { currentDest = AppDestination.LINK },
                )
                AppDestination.TIMER -> TimerScreen(
                    uiState = uiState,
                    onUpdateConfig = viewModel::updateIntervalometer,
                    onStart = viewModel::startIntervalometer,
                    onStop = viewModel::stopIntervalometer,
                )
                AppDestination.LINK -> LinkScreen(
                    uiState = uiState,
                    preferences = prefs,
                    onScanUsb = viewModel::scanUsbBus,
                    onConnectDevice = viewModel::connectDevice,
                    onDisconnect = viewModel::disconnectCamera,
                    onSetAutoSave = viewModel::setAutoSaveCaptures,
                    onSetKeepAwake = viewModel::setKeepScreenAwake,
                    onSetLevelLine = viewModel::setShowLevelLine,
                    onSetFpsCap = viewModel::setLiveViewFpsCap,
                    onSetProxyEnabled = viewModel::setProxyEnabled,
                    onSetProxyIncludeUi = viewModel::setProxyIncludeUi,
                    onSetProxyBakeLut = viewModel::setProxyBakeLut,
                    onSetProxyBakeDesqueeze = viewModel::setProxyBakeDesqueeze,
                    onSetProxyBitrateMbps = viewModel::setProxyBitrateMbps,
                    onSetGyroLogEnabled = viewModel::setGyroLogEnabled,
                    onSetHighBrightnessBoost = viewModel::setHighBrightnessBoost,
                    onSetVolumeShutterEnabled = viewModel::setVolumeShutterEnabled,
                    onSetVideoSourceMode = viewModel::setVideoSourceMode,
                    onScanExternalCameras = viewModel::scanExternalCameras,
                    onSelectHdmiCamera = viewModel::selectHdmiCamera,
                    onSetHdmiCodec = viewModel::setHdmiCodec,
                    onSetHdmiTargetFps = viewModel::setHdmiTargetFps,
                    onSetHdmiRecordAudio = viewModel::setHdmiRecordAudio,
                    onToggleHdmiPreview = viewModel::toggleHdmiPreview,
                    onSetUsbControlOnlyMode = viewModel::setUsbControlOnlyMode,
                    onSetSyncCameraSdRec = viewModel::setSyncCameraSdRec,
                    onClearLogs = viewModel::clearLogs,
                )
            }

            // Minimal floating toast banner near top edge
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 42.dp, start = 16.dp, end = 16.dp),
            ) {
                val message = uiState.statusBanner ?: ""
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ControlHousing.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, HairlineBorder),
                    onClick = viewModel::dismissBanner,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelMedium,
                        color = OpticalWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }

    if (isVertical) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            mainContent(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            if (showNavChrome) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .height(50.dp),
                    color = DeckSurface,
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            Column(
                                modifier = Modifier
                                    .testTag("rail_${dest.name.lowercase()}")
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) TallyCrimson.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable { currentDest = dest },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                DestinationIcon(dest, selected)
                                Text(
                                    text = when (dest) {
                                        AppDestination.MONITOR -> "MON"
                                        AppDestination.GALLERY -> "SD"
                                        AppDestination.TIMER -> "TMR"
                                        AppDestination.LINK -> "USB"
                                    },
                                    fontSize = 8.sp,
                                    color = if (selected) OpticalWhite else EtchedSilver.copy(alpha = 0.72f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            if (showNavChrome) {
                Surface(
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight(),
                    color = DeckSurface,
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            Column(
                                modifier = Modifier
                                    .testTag("rail_${dest.name.lowercase()}")
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) TallyCrimson.copy(alpha = 0.22f) else Color.Transparent)
                                    .clickable { currentDest = dest },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                DestinationIcon(dest, selected)
                                Text(
                                    text = when (dest) {
                                        AppDestination.MONITOR -> "MON"
                                        AppDestination.GALLERY -> "SD"
                                        AppDestination.TIMER -> "TMR"
                                        AppDestination.LINK -> "USB"
                                    },
                                    fontSize = 8.sp,
                                    color = if (selected) OpticalWhite else EtchedSilver.copy(alpha = 0.72f),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            mainContent(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun DestinationIcon(dest: AppDestination, selected: Boolean) {
    val icon = when (dest) {
        AppDestination.MONITOR -> if (selected) Icons.Rounded.Videocam else Icons.Outlined.Videocam
        AppDestination.GALLERY -> if (selected) Icons.Rounded.PhotoLibrary else Icons.Outlined.PhotoLibrary
        AppDestination.TIMER -> if (selected) Icons.Rounded.Timer else Icons.Outlined.Timer
        AppDestination.LINK -> if (selected) Icons.Rounded.Usb else Icons.Outlined.Usb
    }
    Icon(
        imageVector = icon,
        contentDescription = dest.label,
        tint = if (selected) OpticalWhite else EtchedSilver,
        modifier = Modifier.size(19.dp),
    )
}
