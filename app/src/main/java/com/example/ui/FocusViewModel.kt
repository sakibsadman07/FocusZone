package com.example.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FocusDatabase
import com.example.data.FocusRepository
import com.example.data.FocusSessionEntity
import com.example.data.UserWalletEntity
import com.example.data.WalletPassEntity
import com.example.sensors.FeedbackEngine
import com.example.sensors.FocusSensorMonitor
import com.example.sensors.SensorTelemetry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

sealed interface FocusScreen {
    data object Home : FocusScreen
    data object PlaceZone : FocusScreen
    data object LockedIn : FocusScreen
    data object ActiveSession : FocusScreen
    data class Violation(val chancesLeft: Int, val failed: Boolean) : FocusScreen
    data class SessionComplete(
        val focusedSeconds: Int,
        val creditsEarned: Double,
        val streak: Int
    ) : FocusScreen
}

data class ZoneTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f
)

data class FocusUiState(
    val screen: FocusScreen = FocusScreen.Home,
    val selectedDurationMinutes: Int = 30,
    val isCustomDuration: Boolean = false,
    val showPermissionExplainer: Boolean = false,
    val showWalletSheet: Boolean = false,
    val zoneTransform: ZoneTransform = ZoneTransform(),
    val lockInProgress: Float = 0f,
    val remainingSeconds: Int = 30 * 60,
    val elapsedFocusedSeconds: Int = 0,
    val liveCreditsEarned: Double = 0.0,
    val isPaused: Boolean = false,
    val violationsCount: Int = 0,
    val chancesLeft: Int = 3,
    val cameraLuma: Float = 128f,
    val cameraAvailable: Boolean = true,
    val activePassRemainingSeconds: Int = 0,
    val walletFeedbackMessage: String? = null
)

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FocusDatabase.getInstance(application)
    private val repository = FocusRepository(database.focusDao())
    private val sensorMonitor = FocusSensorMonitor(application)
    private val feedbackEngine = FeedbackEngine(application)

    val wallet: StateFlow<UserWalletEntity> = repository.walletFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserWalletEntity())

    val recentSessions: StateFlow<List<FocusSessionEntity>> = repository.recentSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentPasses: StateFlow<List<WalletPassEntity>> = repository.recentPassesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sensorTelemetry: StateFlow<SensorTelemetry> = sensorMonitor.telemetry

    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var lockInJob: Job? = null
    private var sensorWatchJob: Job? = null
    private var activeGraceUntilElapsedMs: Long = 0L
    private var faceDownSteadySinceMs: Long? = null
    private var recoverySteadySinceMs: Long? = null

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
        startPassCountdownTicker()
    }

    private fun startPassCountdownTicker() {
        viewModelScope.launch {
            while (true) {
                val endsAt = wallet.value.activeScreenTimeEndsAtMillis
                val remaining = ((endsAt - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                if (_uiState.value.activePassRemainingSeconds != remaining) {
                    _uiState.update { it.copy(activePassRemainingSeconds = remaining) }
                }
                delay(1000L)
            }
        }
    }

    fun selectPresetMinutes(minutes: Int) {
        feedbackEngine.playTapHaptic()
        _uiState.update {
            it.copy(
                selectedDurationMinutes = minutes,
                isCustomDuration = false
            )
        }
    }

    fun selectCustomMinutes(minutes: Int) {
        _uiState.update {
            it.copy(
                selectedDurationMinutes = minutes.coerceIn(1, 180),
                isCustomDuration = true
            )
        }
    }

    fun openPermissionExplainer() {
        feedbackEngine.playTapHaptic()
        _uiState.update { it.copy(showPermissionExplainer = true) }
    }

    fun dismissPermissionExplainer() {
        _uiState.update { it.copy(showPermissionExplainer = false) }
    }

    fun openWalletSheet() {
        feedbackEngine.playTapHaptic()
        _uiState.update { it.copy(showWalletSheet = true, walletFeedbackMessage = null) }
    }

    fun dismissWalletSheet() {
        _uiState.update { it.copy(showWalletSheet = false, walletFeedbackMessage = null) }
    }

    fun startPlaceZone() {
        feedbackEngine.playTapHaptic()
        val totalSeconds = _uiState.value.selectedDurationMinutes * 60
        faceDownSteadySinceMs = null
        recoverySteadySinceMs = null
        _uiState.update {
            it.copy(
                screen = FocusScreen.PlaceZone,
                showPermissionExplainer = false,
                zoneTransform = ZoneTransform(),
                lockInProgress = 0f,
                remainingSeconds = totalSeconds,
                elapsedFocusedSeconds = 0,
                liveCreditsEarned = 0.0,
                isPaused = false,
                violationsCount = 0,
                chancesLeft = 3
            )
        }
        startSensorsAndWatch()
    }

    fun updateZoneTransform(
        panDeltaX: Float,
        panDeltaY: Float,
        zoomFactor: Float,
        rotationDelta: Float
    ) {
        _uiState.update { state ->
            val current = state.zoneTransform
            state.copy(
                zoneTransform = current.copy(
                    offsetX = (current.offsetX + panDeltaX).coerceIn(-360f, 360f),
                    offsetY = (current.offsetY + panDeltaY).coerceIn(-520f, 520f),
                    scale = (current.scale * zoomFactor).coerceIn(0.6f, 2.1f),
                    rotationDeg = current.rotationDeg + rotationDelta
                )
            )
        }
    }

    fun resetZoneTransform() {
        feedbackEngine.playTapHaptic()
        _uiState.update { it.copy(zoneTransform = ZoneTransform()) }
    }

    fun onCameraLumaChanged(luma: Float) {
        _uiState.update { it.copy(cameraLuma = luma, cameraAvailable = true) }
    }

    fun onCameraUnavailable() {
        _uiState.update { it.copy(cameraAvailable = false) }
    }

    fun exitToHome() {
        feedbackEngine.playTapHaptic()
        stopSessionWork()
        _uiState.update {
            it.copy(
                screen = FocusScreen.Home,
                isPaused = false,
                lockInProgress = 0f
            )
        }
    }

    fun togglePause() {
        feedbackEngine.playTapHaptic()
        val nowPaused = !_uiState.value.isPaused
        if (!nowPaused) {
            activeGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 1400L
        }
        _uiState.update { it.copy(isPaused = nowPaused) }
    }

    fun finishEarlyAndExit() {
        feedbackEngine.playTapHaptic()
        val elapsed = _uiState.value.elapsedFocusedSeconds
        val planned = _uiState.value.selectedDurationMinutes * 60
        val violations = _uiState.value.violationsCount
        stopSessionWork()
        viewModelScope.launch {
            if (elapsed >= 60) {
                val earned = ((elapsed / 60.0) * FocusRepository.CREDITS_PER_MINUTE * 100.0).roundToInt() / 100.0
                val streak = repository.recordCompletedSession(planned, elapsed, earned, violations)
                feedbackEngine.playCompleteFeedback()
                _uiState.update {
                    it.copy(
                        screen = FocusScreen.SessionComplete(
                            focusedSeconds = elapsed,
                            creditsEarned = earned,
                            streak = streak
                        )
                    )
                }
            } else {
                _uiState.update { it.copy(screen = FocusScreen.Home) }
            }
        }
    }

    fun resumeFromViolation() {
        val currentScreen = _uiState.value.screen
        if (currentScreen is FocusScreen.Violation && !currentScreen.failed) {
            feedbackEngine.playTapHaptic()
            recoverySteadySinceMs = null
            activeGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 1500L
            _uiState.update {
                it.copy(
                    screen = FocusScreen.ActiveSession,
                    isPaused = false
                )
            }
        }
    }

    fun redeemPass(minutes: Int, costCredits: Double) {
        feedbackEngine.playTapHaptic()
        viewModelScope.launch {
            val ok = repository.redeemScreenTimePass(minutes, costCredits)
            _uiState.update {
                it.copy(
                    walletFeedbackMessage = if (ok) {
                        "Unlocked $minutes min Screen Time pass!"
                    } else {
                        "Not enough credits yet. Complete a focus session to earn more."
                    }
                )
            }
            if (ok) {
                feedbackEngine.playCompleteFeedback()
            }
        }
    }

    private fun startSensorsAndWatch() {
        sensorMonitor.start()
        sensorWatchJob?.cancel()
        sensorWatchJob = viewModelScope.launch {
            while (true) {
                evaluateSensors()
                delay(120L)
            }
        }
    }

    private fun evaluateSensors() {
        val state = _uiState.value
        val telemetry = sensorMonitor.telemetry.value
        val now = SystemClock.elapsedRealtime()

        when (val screen = state.screen) {
            is FocusScreen.PlaceZone -> {
                val isCameraDark = !state.cameraAvailable || state.cameraLuma < 32f
                val isDarkOrNear = isCameraDark || telemetry.isProximityNear ||
                    (telemetry.ambientLux != null && telemetry.ambientLux < 20f)

                val placedFaceDown = telemetry.isFaceDown
                if (placedFaceDown) {
                    val since = faceDownSteadySinceMs ?: now.also { faceDownSteadySinceMs = it }
                    val requiredHoldMs = if (isDarkOrNear) 550L else 950L
                    if (now - since >= requiredHoldMs && telemetry.linearMotionMagnitude < 1.2f) {
                        enterLockedIn()
                    }
                } else {
                    faceDownSteadySinceMs = null
                }
            }

            is FocusScreen.ActiveSession -> {
                if (!state.isPaused && now >= activeGraceUntilElapsedMs) {
                    val movedTooMuch = telemetry.linearMotionMagnitude > 2.3f
                    val flippedFaceUp = telemetry.isFaceUp
                    if (movedTooMuch || flippedFaceUp) {
                        triggerViolation()
                    }
                }
            }

            is FocusScreen.Violation -> {
                if (!screen.failed) {
                    val steadyFaceDown = telemetry.isFaceDown && telemetry.linearMotionMagnitude < 0.9f
                    if (steadyFaceDown) {
                        val since = recoverySteadySinceMs ?: now.also { recoverySteadySinceMs = it }
                        if (now - since >= 1400L) {
                            resumeFromViolation()
                        }
                    } else {
                        recoverySteadySinceMs = null
                    }
                }
            }

            else -> Unit
        }
    }

    private fun enterLockedIn() {
        if (_uiState.value.screen !is FocusScreen.PlaceZone) return
        feedbackEngine.playLockFeedback()
        _uiState.update { it.copy(screen = FocusScreen.LockedIn, lockInProgress = 0f) }

        lockInJob?.cancel()
        lockInJob = viewModelScope.launch {
            val totalSteps = 22
            for (step in 1..totalSteps) {
                delay(100L)
                if (_uiState.value.screen !is FocusScreen.LockedIn) return@launch
                _uiState.update { it.copy(lockInProgress = step.toFloat() / totalSteps) }
            }
            enterActiveSession()
        }
    }

    private fun enterActiveSession() {
        activeGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 1600L
        _uiState.update { it.copy(screen = FocusScreen.ActiveSession, isPaused = false) }
        startSessionCountdown()
    }

    private fun startSessionCountdown() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            var lastTickMs = SystemClock.elapsedRealtime()
            var accumulatedMs = 0L

            while (_uiState.value.screen is FocusScreen.ActiveSession ||
                (_uiState.value.screen is FocusScreen.Violation && !(_uiState.value.screen as FocusScreen.Violation).failed)
            ) {
                delay(200L)
                val now = SystemClock.elapsedRealtime()
                val delta = now - lastTickMs
                lastTickMs = now

                val state = _uiState.value
                if (state.screen is FocusScreen.ActiveSession && !state.isPaused) {
                    accumulatedMs += delta
                    val plannedTotalSec = state.selectedDurationMinutes * 60
                    val elapsedSec = (accumulatedMs / 1000L).toInt().coerceAtMost(plannedTotalSec)
                    val remainingSec = (plannedTotalSec - elapsedSec).coerceAtLeast(0)
                    val liveCredits = ((accumulatedMs / 60_000.0) * FocusRepository.CREDITS_PER_MINUTE * 100.0)
                        .roundToInt() / 100.0

                    _uiState.update {
                        it.copy(
                            remainingSeconds = remainingSec,
                            elapsedFocusedSeconds = elapsedSec,
                            liveCreditsEarned = liveCredits
                        )
                    }

                    if (remainingSec <= 0) {
                        completeSession(plannedTotalSec, elapsedSec, liveCredits, state.violationsCount)
                        return@launch
                    }
                }
            }
        }
    }

    private fun triggerViolation() {
        val state = _uiState.value
        val newViolations = state.violationsCount + 1
        val newChancesLeft = (3 - newViolations).coerceAtLeast(0)
        val failed = newViolations >= 3
        feedbackEngine.playViolationFeedback()
        recoverySteadySinceMs = null

        if (failed) {
            val planned = state.selectedDurationMinutes * 60
            val focused = state.elapsedFocusedSeconds
            stopSessionWork()
            _uiState.update {
                it.copy(
                    violationsCount = newViolations,
                    chancesLeft = 0,
                    liveCreditsEarned = 0.0,
                    screen = FocusScreen.Violation(chancesLeft = 0, failed = true)
                )
            }
            viewModelScope.launch {
                repository.recordFailedSession(planned, focused, newViolations)
            }
        } else {
            _uiState.update {
                it.copy(
                    violationsCount = newViolations,
                    chancesLeft = newChancesLeft,
                    screen = FocusScreen.Violation(chancesLeft = newChancesLeft, failed = false)
                )
            }
        }
    }

    private fun completeSession(
        plannedSec: Int,
        focusedSec: Int,
        creditsEarned: Double,
        violations: Int
    ) {
        stopSessionWork()
        feedbackEngine.playCompleteFeedback()
        viewModelScope.launch {
            val streak = repository.recordCompletedSession(
                plannedDurationSeconds = plannedSec,
                focusedSeconds = focusedSec,
                creditsEarned = creditsEarned,
                violationsCount = violations
            )
            _uiState.update {
                it.copy(
                    screen = FocusScreen.SessionComplete(
                        focusedSeconds = focusedSec,
                        creditsEarned = creditsEarned,
                        streak = streak
                    )
                )
            }
        }
    }

    private fun stopSessionWork() {
        timerJob?.cancel()
        lockInJob?.cancel()
        sensorWatchJob?.cancel()
        sensorMonitor.stop()
    }

    override fun onCleared() {
        super.onCleared()
        stopSessionWork()
    }
}
