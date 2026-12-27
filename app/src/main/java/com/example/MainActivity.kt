package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.GridOverlayMode
import com.example.model.AppDestination
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.LinkScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.ControlHousing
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

                RpTetherAppShell(
                    viewModel = viewModel,
                    uiState = uiState,
                    prefs = prefs,
                )
            }
        }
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
    var currentDest by rememberSaveable { mutableStateOf(AppDestination.MONITOR) }
    val hdmiPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants[android.Manifest.permission.CAMERA] == true) {
            viewModel.scanHdmiDevices()
            viewModel.toggleHdmiPreview()
        } else {
            viewModel.onHdmiPermissionDenied()
        }
    }

    BackHandler(enabled = currentDest != AppDestination.MONITOR) {
        currentDest = AppDestination.MONITOR
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MatteObsidian),
    ) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MatteObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = AnodizedSurface,
                        tonalElevation = 0.dp,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = { DestinationIcon(dest, selected) },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OpticalWhite,
                                    selectedTextColor = OpticalWhite,
                                    unselectedIconColor = EtchedSilver,
                                    unselectedTextColor = EtchedSilver,
                                    indicatorColor = TallyCrimson.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = AnodizedSurface,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = dest == currentDest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = { DestinationIcon(dest, selected) },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = OpticalWhite,
                                    selectedTextColor = OpticalWhite,
                                    unselectedIconColor = EtchedSilver,
                                    unselectedTextColor = EtchedSilver,
                                    indicatorColor = TallyCrimson.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentDest) {
                        AppDestination.MONITOR -> MonitorScreen(
                            uiState = uiState,
                            preferences = prefs,
                            onScanUsb = viewModel::scanUsbBus,
                            onConnectFirst = viewModel::connectFirstCompatible,
                            onOpenLinkScreen = { currentDest = AppDestination.LINK },
                            onToggleLiveView = viewModel::toggleLiveView,
                            onSelectDial = viewModel::selectDial,
                            onSetAperture = viewModel::setAperture,
                            onSetShutter = viewModel::setShutter,
                            onSetIso = viewModel::setIso,
                            onSetEv = viewModel::setExposureComp,
                            onSetWb = viewModel::setWhiteBalance,
                            onSetDrive = viewModel::setDriveMode,
                            onSetMetering = viewModel::setMeteringMode,
                            onSetAfMode = viewModel::setAfMode,
                            onDriveLens = viewModel::driveLens,
                            onLiveViewTap = viewModel::onLiveViewTap,
                            onCycleZoom = viewModel::cycleLiveViewZoom,
                            onToggleHalfPress = viewModel::toggleHalfPress,
                            onCaptureShutter = viewModel::captureShutter,
                            onToggleVideoRecord = viewModel::toggleVideoRecord,
                            onToggleProxyRecord = viewModel::toggleProxyRecording,
                            onCycleGrid = {
                                val next = GridOverlayMode.entries[(prefs.gridMode.ordinal + 1) % GridOverlayMode.entries.size]
                                viewModel.setGridMode(next)
                            },
                            onCycleScope = viewModel::cycleScopeMode,
                            onSetScopeMode = viewModel::setScopeMode,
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
                            onSetMatteOpacity = viewModel::setMatteOpacity,
                            onSetDesqueeze = viewModel::setAnamorphicDesqueeze,
                            onCycleDesqueeze = viewModel::cycleAnamorphicDesqueeze,
                            onSetFlipMode = viewModel::setFlipMode,
                            onToggleCleanHud = viewModel::toggleCleanHudMode,
                        )
                        AppDestination.GALLERY -> GalleryScreen(
                            uiState = uiState,
                            onRefresh = viewModel::loadCardGallery,
                            onSelectFilter = viewModel::setGalleryFilter,
                            onSelectItem = viewModel::selectGalleryItem,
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
                            onSetProxyBakeLut = viewModel::setProxyBakeLut,
                            onSetProxyBakeDesqueeze = viewModel::setProxyBakeDesqueeze,
                            onSetProxyBitrateMbps = viewModel::setProxyBitrateMbps,
                            onSetVideoSourceMode = viewModel::setVideoSourceMode,
                            onScanHdmiDevices = viewModel::scanHdmiDevices,
                            onSelectHdmiCamera = viewModel::setHdmiCamera,
                            onSetHdmiCodec = viewModel::setHdmiCodec,
                            onSetHdmiRecordAudio = viewModel::setHdmiRecordAudio,
                            onSetHdmiSyncCameraSdRec = viewModel::setHdmiSyncCameraSdRec,
                            onSetUsbControlOnlyMode = viewModel::setUsbControlOnlyMode,
                            onToggleHdmiPreview = {
                                if (!viewModel.hasHdmiCameraPermission()) {
                                    hdmiPermissionLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission.CAMERA,
                                            android.Manifest.permission.RECORD_AUDIO,
                                        ),
                                    )
                                } else {
                                    viewModel.toggleHdmiPreview()
                                }
                            },
                            onClearLogs = viewModel::clearLogs,
                        )
                    }

                    // Transient status banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.statusBanner != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 54.dp, start = 16.dp, end = 16.dp),
                    ) {
                        val message = uiState.statusBanner ?: ""
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ControlHousing,
                            border = BorderStroke(1.dp, HairlineBorder),
                            onClick = viewModel::dismissBanner,
                            modifier = Modifier.fillMaxWidth(0.9f),
                        ) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.labelMedium,
                                color = OpticalWhite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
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
    Icon(imageVector = icon, contentDescription = dest.label)
}
