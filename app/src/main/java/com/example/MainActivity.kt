package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FocusScreen
import com.example.ui.FocusViewModel
import com.example.ui.screens.ActiveSessionScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LockedInScreen
import com.example.ui.screens.PlaceZoneScreen
import com.example.ui.screens.SessionCompleteScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.ViolationScreen
import com.example.ui.screens.WalletSheet
import com.example.ui.theme.FocusZoneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            FocusZoneTheme {
                FocusZoneApp(
                    onKeepScreenOnChanged = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun FocusZoneApp(
    onKeepScreenOnChanged: (Boolean) -> Unit,
    viewModel: FocusViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val wallet by viewModel.wallet.collectAsStateWithLifecycle()
    val recentSessions by viewModel.recentSessions.collectAsStateWithLifecycle()
    val recentPasses by viewModel.recentPasses.collectAsStateWithLifecycle()
    val telemetry by viewModel.sensorTelemetry.collectAsStateWithLifecycle()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startPlaceZone()
        } else {
            viewModel.logError("Camera permission denied; running without camera feed.")
            viewModel.onCameraUnavailable()
            viewModel.startPlaceZone()
        }
    }

    val keepScreenOn = uiState.screen is FocusScreen.PlaceZone ||
        uiState.screen is FocusScreen.LockedIn ||
        uiState.screen is FocusScreen.ActiveSession ||
        (uiState.screen is FocusScreen.Violation && !(uiState.screen as FocusScreen.Violation).failed)

    DisposableEffect(keepScreenOn) {
        try {
            onKeepScreenOnChanged(keepScreenOn)
        } catch (t: Throwable) {
            viewModel.logError("KeepScreenOn error: ${t.message ?: t.javaClass.simpleName}")
        }
        onDispose {
            try {
                onKeepScreenOnChanged(false)
            } catch (_: Throwable) {
            }
        }
    }

    Crossfade(
        targetState = uiState.screen,
        animationSpec = tween(durationMillis = 240),
        label = "screenTransition"
    ) { screen ->
        when (screen) {
            is FocusScreen.Home -> {
                HomeScreen(
                    uiState = uiState,
                    wallet = wallet,
                    recentSessions = recentSessions,
                    onSelectPreset = viewModel::selectPresetMinutes,
                    onSelectCustomMinutes = viewModel::selectCustomMinutes,
                    onStartClick = {
                        val hasCamera = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCamera) {
                            viewModel.startPlaceZone()
                        } else {
                            viewModel.openPermissionExplainer()
                        }
                    },
                    onOpenWallet = viewModel::openWalletSheet,
                    onOpenSettings = viewModel::openSettingsSheet,
                    onDismissPermissions = viewModel::dismissPermissionExplainer,
                    onRequestCameraAndContinue = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onContinueWithoutCamera = {
                        viewModel.onCameraUnavailable()
                        viewModel.startPlaceZone()
                    }
                )
            }

            is FocusScreen.PlaceZone -> {
                PlaceZoneScreen(
                    zoneTransform = uiState.zoneTransform,
                    telemetry = telemetry,
                    faceDownHoldSeconds = uiState.faceDownHoldSeconds,
                    showPlacementHint = uiState.showPlacementHint,
                    sensorsBlockedOrMissing = uiState.sensorsBlockedOrMissing,
                    showDebugPanel = uiState.showDebugPanel,
                    simulateFaceDown = uiState.simulateFaceDown,
                    cameraAvailable = uiState.cameraAvailable,
                    recentErrors = uiState.recentErrors,
                    onTopPillTap = viewModel::onTopPillTapped,
                    onTransformGesture = viewModel::updateZoneTransform,
                    onResetZone = viewModel::resetZoneTransform,
                    onStartManually = viewModel::startManually,
                    onCameraUnavailable = viewModel::onCameraUnavailable,
                    onLogError = viewModel::logError,
                    onClose = viewModel::exitToHome
                )
            }

            is FocusScreen.LockedIn -> {
                LockedInScreen(
                    progress = uiState.lockInProgress,
                    onCancel = viewModel::exitToHome
                )
            }

            is FocusScreen.ActiveSession -> {
                ActiveSessionScreen(
                    uiState = uiState,
                    onTogglePause = viewModel::togglePause,
                    onSimulateViolation = viewModel::simulateViolationForTesting,
                    onEndSession = viewModel::finishEarlyAndExit
                )
            }

            is FocusScreen.Violation -> {
                ViolationScreen(
                    chancesLeft = screen.chancesLeft,
                    failed = screen.failed,
                    onResume = viewModel::resumeFromViolation,
                    onBackHome = viewModel::exitToHome
                )
            }

            is FocusScreen.SessionComplete -> {
                SessionCompleteScreen(
                    focusedSeconds = screen.focusedSeconds,
                    creditsEarned = screen.creditsEarned,
                    streak = screen.streak,
                    onBackHome = viewModel::exitToHome,
                    onOpenWallet = viewModel::openWalletSheet
                )
            }
        }
    }

    if (uiState.showWalletSheet) {
        WalletSheet(
            creditsBalance = wallet.creditsBalance,
            activePassRemainingSeconds = uiState.activePassRemainingSeconds,
            feedbackMessage = uiState.walletFeedbackMessage,
            recentPasses = recentPasses,
            onRedeem = viewModel::redeemPass,
            onDismiss = viewModel::dismissWalletSheet
        )
    }

    if (uiState.showSettingsSheet) {
        SettingsSheet(
            simulateFaceDown = uiState.simulateFaceDown,
            telemetry = telemetry,
            onToggleSimulateFaceDown = viewModel::setSimulateFaceDown,
            onDismiss = viewModel::dismissSettingsSheet
        )
    }
}
