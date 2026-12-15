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
    val showSettingsSheet: Boolean = false,
    val simulateFaceDown: Boolean = false,
    val showDebugPanel: Boolean = false,
    val sensorsBlockedOrMissing: Boolean = false,
    val zoneTransform: ZoneTransform = ZoneTransform(),
    val faceDownHoldSeconds: Float = 0f,
    val showPlacementHint: Boolean = false,
    val lockInProgress: Float = 0f,
    val remainingSeconds: Int = 30 * 60,
    val elapsedFocusedSeconds: Int = 0,
    val liveCreditsEarned: Double = 0.0,
    val isPaused: Boolean = false,
    val startedManually: Boolean = false,
    val violationsCount: Int = 0,
    val chancesLeft: Int = 3,
    val cameraAvailable: Boolean = true,
    val activePassRemainingSeconds: Int = 0,
    val walletFeedbackMessage: String? = null,
    val recentErrors: List<String> = emptyList()
)

class FocusViewModel(application: Application) : AndroidViewModel(application) {

    private val database = FocusDatabase.getInstance(application)
    private val repository = FocusRepository(database.focusDao())
    private val feedbackEngine = FeedbackEngine(application)
    private val sensorMonitor = FocusSensorMonitor(
        context = application,
        onError = { msg -> logError(msg) }
    )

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

    private var placeZoneEnteredElapsedMs: Long = 0L
    private var faceDownSinceMs: Long? = null
    private var recoverySteadySinceMs: Long? = null
    private var violationConditionSinceMs: Long? = null
    private var activeGraceUntilElapsedMs: Long = 0L

    private var pillTapCount = 0
    private var lastPillTapElapsedMs = 0L

    // Timestamp-based session tracking (independent of camera/visibility/frame throttling)
    private var sessionAnchorElapsedMs: Long = 0L
    private var accumulatedPausedMs: Long = 0L
    private var pauseStartedElapsedMs: Long? = null

    init {
        viewModelScope.launch {
            try {
                repository.ensureInitialized()
            } catch (t: Throwable) {
                logError("DB init error: ${t.message ?: t.javaClass.simpleName}")
            }
        }
        startPassCountdownTicker()
    }

    fun logError(message: String) {
        _uiState.update { state ->
            val updated = (listOf(message) + state.recentErrors).take(5)
            state.copy(recentErrors = updated)
        }
    }

    private fun startPassCountdownTicker() {
        viewModelScope.launch {
            while (true) {
                try {
                    val endsAt = wallet.value.activeScreenTimeEndsAtMillis
                    val remaining = ((endsAt - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                    if (_uiState.value.activePassRemainingSeconds != remaining) {
                        _uiState.update { it.copy(activePassRemainingSeconds = remaining) }
                    }
                } catch (t: Throwable) {
                    logError("Wallet ticker error: ${t.message}")
                }
                delay(1000L)
            }
        }
    }

    fun onTopPillTapped() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPillTapElapsedMs > 2500L) {
            pillTapCount = 1
        } else {
            pillTapCount++
        }
        lastPillTapElapsedMs = now
        if (pillTapCount >= 5) {
            pillTapCount = 0
            _uiState.update { it.copy(showDebugPanel = !it.showDebugPanel) }
        }
    }

    fun selectPresetMinutes(minutes: Int) {
        safeHaptic { feedbackEngine.playTapHaptic() }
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
        safeHaptic { feedbackEngine.playTapHaptic() }
        _uiState.update { it.copy(showPermissionExplainer = true) }
    }

    fun dismissPermissionExplainer() {
        _uiState.update { it.copy(showPermissionExplainer = false) }
    }

    fun openWalletSheet() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        _uiState.update { it.copy(showWalletSheet = true, walletFeedbackMessage = null) }
    }

    fun dismissWalletSheet() {
        _uiState.update { it.copy(showWalletSheet = false, walletFeedbackMessage = null) }
    }

    fun openSettingsSheet() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        _uiState.update { it.copy(showSettingsSheet = true) }
    }

    fun dismissSettingsSheet() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun setSimulateFaceDown(enabled: Boolean) {
        safeHaptic { feedbackEngine.playTapHaptic() }
        _uiState.update { it.copy(simulateFaceDown = enabled) }
    }

    fun startPlaceZone() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        val totalSeconds = _uiState.value.selectedDurationMinutes * 60
        placeZoneEnteredElapsedMs = SystemClock.elapsedRealtime()
        faceDownSinceMs = null
        recoverySteadySinceMs = null
        violationConditionSinceMs = null
        pillTapCount = 0

        sensorMonitor.resetCalibration()

        _uiState.update {
            it.copy(
                screen = FocusScreen.PlaceZone,
                showPermissionExplainer = false,
                sensorsBlockedOrMissing = !sensorMonitor.telemetry.value.hasAccelerometer,
                zoneTransform = ZoneTransform(),
                faceDownHoldSeconds = 0f,
                showPlacementHint = false,
                lockInProgress = 0f,
                remainingSeconds = totalSeconds,
                elapsedFocusedSeconds = 0,
                liveCreditsEarned = 0.0,
                isPaused = false,
                startedManually = false,
                violationsCount = 0,
                chancesLeft = 3
            )
        }
        startSensorsAndWatch()
    }

    fun startManually() {
        if (_uiState.value.screen !is FocusScreen.PlaceZone) return
        beginLockedSession(startedManually = true)
    }

    fun simulateViolationForTesting() {
        if (_uiState.value.screen is FocusScreen.ActiveSession && !_uiState.value.isPaused) {
            triggerViolation()
        }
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
        safeHaptic { feedbackEngine.playTapHaptic() }
        _uiState.update { it.copy(zoneTransform = ZoneTransform()) }
    }

    fun onCameraUnavailable() {
        _uiState.update { it.copy(cameraAvailable = false) }
    }

    fun exitToHome() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        stopSessionWork()
        _uiState.update {
            it.copy(
                screen = FocusScreen.Home,
                isPaused = false,
                lockInProgress = 0f,
                faceDownHoldSeconds = 0f,
                showPlacementHint = false,
                sensorsBlockedOrMissing = false
            )
        }
    }

    fun togglePause() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        val now = SystemClock.elapsedRealtime()
        val nowPaused = !_uiState.value.isPaused
        if (nowPaused) {
            pauseStartedElapsedMs = now
            violationConditionSinceMs = null
        } else {
            pauseStartedElapsedMs?.let { pausedAt ->
                accumulatedPausedMs += (now - pausedAt).coerceAtLeast(0L)
            }
            pauseStartedElapsedMs = null
            activeGraceUntilElapsedMs = now + 1500L
        }
        _uiState.update { it.copy(isPaused = nowPaused) }
    }

    fun finishEarlyAndExit() {
        safeHaptic { feedbackEngine.playTapHaptic() }
        val elapsed = _uiState.value.elapsedFocusedSeconds
        val planned = _uiState.value.selectedDurationMinutes * 60
        val violations = _uiState.value.violationsCount
        stopSessionWork()
        viewModelScope.launch {
            try {
                if (elapsed >= 60) {
                    val earned = ((elapsed / 60.0) * FocusRepository.CREDITS_PER_MINUTE * 100.0).roundToInt() / 100.0
                    val streak = repository.recordCompletedSession(planned, elapsed, earned, violations)
                    safeHaptic { feedbackEngine.playCompleteFeedback() }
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
            } catch (t: Throwable) {
                logError("Finish session error: ${t.message ?: t.javaClass.simpleName}")
                _uiState.update { it.copy(screen = FocusScreen.Home) }
            }
        }
    }

    fun resumeFromViolation() {
        val currentScreen = _uiState.value.screen
        if (currentScreen is FocusScreen.Violation && !currentScreen.failed) {
            safeHaptic { feedbackEngine.playTapHaptic() }
            val now = SystemClock.elapsedRealtime()
            pauseStartedElapsedMs?.let { pausedAt ->
                accumulatedPausedMs += (now - pausedAt).coerceAtLeast(0L)
            }
            pauseStartedElapsedMs = null
            recoverySteadySinceMs = null
            violationConditionSinceMs = null
            activeGraceUntilElapsedMs = now + 1500L
            _uiState.update {
                it.copy(
                    screen = FocusScreen.ActiveSession,
                    isPaused = false
                )
            }
        }
    }

    fun redeemPass(minutes: Int, costCredits: Double) {
        safeHaptic { feedbackEngine.playTapHaptic() }
        viewModelScope.launch {
            try {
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
                    safeHaptic { feedbackEngine.playCompleteFeedback() }
                }
            } catch (t: Throwable) {
                logError("Redeem error: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    private fun startSensorsAndWatch() {
        try {
            sensorMonitor.start()
        } catch (t: Throwable) {
            logError("Sensor start error: ${t.message ?: t.javaClass.simpleName}")
        }
        sensorWatchJob?.cancel()
        sensorWatchJob = viewModelScope.launch {
            while (true) {
                try {
                    evaluateSensors()
                } catch (t: Throwable) {
                    logError("Sensor loop error: ${t.message ?: t.javaClass.simpleName}")
                }
                delay(100L)
            }
        }
    }

    private fun effectiveTelemetry(): SensorTelemetry {
        val raw = sensorMonitor.telemetry.value
        return if (_uiState.value.simulateFaceDown) {
            raw.copy(
                hasAccelerometer = true,
                sensorPermissionState = "Simulated (Developer Mode)",
                hasReceivedReading = true,
                rawX = 0f,
                rawY = 0f,
                rawZ = -9.81f,
                tiltDeg = 180f,
                faceUpBaselineZ = raw.faceUpBaselineZ ?: 9.81f,
                linearDelta = 0.02f,
                isFaceDown = true,
                isFaceUp = false
            )
        } else {
            raw
        }
    }

    private fun evaluateSensors() {
        val state = _uiState.value
        val telemetry = effectiveTelemetry()
        val now = SystemClock.elapsedRealtime()

        when (val screen = state.screen) {
            is FocusScreen.PlaceZone -> {
                val elapsedOnScreen = now - placeZoneEnteredElapsedMs
                val showHint = !state.showPlacementHint && elapsedOnScreen >= PLACEMENT_HINT_DELAY_MS
                val blockedOrMissing = !state.simulateFaceDown &&
                    (!telemetry.hasAccelerometer || (elapsedOnScreen >= 2500L && !telemetry.hasReceivedReading))

                if (telemetry.isFaceDown) {
                    val since = faceDownSinceMs ?: now.also { faceDownSinceMs = it }
                    val heldMs = (now - since).coerceAtLeast(0L)
                    val holdSec = (heldMs / 1000f).coerceAtMost(REQUIRED_HOLD_SECONDS)

                    _uiState.update {
                        it.copy(
                            faceDownHoldSeconds = holdSec,
                            showPlacementHint = showHint || it.showPlacementHint,
                            sensorsBlockedOrMissing = blockedOrMissing
                        )
                    }

                    if (heldMs >= REQUIRED_HOLD_MS) {
                        beginLockedSession(startedManually = false)
                    }
                } else {
                    faceDownSinceMs = null
                    if (state.faceDownHoldSeconds != 0f || showHint || state.sensorsBlockedOrMissing != blockedOrMissing) {
                        _uiState.update {
                            it.copy(
                                faceDownHoldSeconds = 0f,
                                showPlacementHint = showHint || it.showPlacementHint,
                                sensorsBlockedOrMissing = blockedOrMissing
                            )
                        }
                    }
                }
            }

            is FocusScreen.ActiveSession -> {
                if (!state.startedManually && !state.simulateFaceDown && !state.isPaused && now >= activeGraceUntilElapsedMs) {
                    val movedTooMuch = telemetry.linearDelta > FocusSensorMonitor.VIOLATION_DELTA_THRESHOLD
                    val flippedFaceUp = telemetry.isFaceUp
                    if (movedTooMuch || flippedFaceUp) {
                        val since = violationConditionSinceMs ?: now.also { violationConditionSinceMs = it }
                        if (now - since > VIOLATION_HYSTERESIS_MS) {
                            violationConditionSinceMs = null
                            triggerViolation()
                        }
                    } else {
                        violationConditionSinceMs = null
                    }
                } else {
                    violationConditionSinceMs = null
                }
            }

            is FocusScreen.Violation -> {
                if (!screen.failed) {
                    val steadyFaceDown = telemetry.isFaceDown && telemetry.linearDelta < 1.2f
                    if (steadyFaceDown) {
                        val since = recoverySteadySinceMs ?: now.also { recoverySteadySinceMs = it }
                        if (now - since >= 1000L) {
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

    private fun beginLockedSession(startedManually: Boolean) {
        if (_uiState.value.screen !is FocusScreen.PlaceZone) return

        // 1. Immediately start timestamp-based timer BEFORE switching screens or touching camera
        val now = SystemClock.elapsedRealtime()
        sessionAnchorElapsedMs = now
        accumulatedPausedMs = 0L
        pauseStartedElapsedMs = null
        activeGraceUntilElapsedMs = now + 2200L
        violationConditionSinceMs = null

        _uiState.update {
            it.copy(
                screen = FocusScreen.LockedIn,
                lockInProgress = 0f,
                faceDownHoldSeconds = REQUIRED_HOLD_SECONDS,
                startedManually = startedManually
            )
        }

        startSessionCountdown()

        // 2. Vibrate once & play lock sound inside try/catch so audio/vibrator errors never block timer
        safeHaptic { feedbackEngine.playLockFeedback() }

        // 3. Animate LockedIn ring briefly then display ActiveSession
        lockInJob?.cancel()
        lockInJob = viewModelScope.launch {
            try {
                val totalSteps = 14
                for (step in 1..totalSteps) {
                    delay(90L)
                    if (_uiState.value.screen !is FocusScreen.LockedIn) return@launch
                    _uiState.update { it.copy(lockInProgress = step.toFloat() / totalSteps) }
                }
                if (_uiState.value.screen is FocusScreen.LockedIn) {
                    activeGraceUntilElapsedMs = SystemClock.elapsedRealtime() + 1200L
                    _uiState.update { it.copy(screen = FocusScreen.ActiveSession, isPaused = false) }
                }
            } catch (t: Throwable) {
                logError("Lock-in transition error: ${t.message ?: t.javaClass.simpleName}")
                _uiState.update { it.copy(screen = FocusScreen.ActiveSession, isPaused = false) }
            }
        }
    }

    private fun startSessionCountdown() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_uiState.value.screen is FocusScreen.LockedIn ||
                _uiState.value.screen is FocusScreen.ActiveSession ||
                (_uiState.value.screen is FocusScreen.Violation && !(_uiState.value.screen as FocusScreen.Violation).failed)
            ) {
                try {
                    val state = _uiState.value
                    val now = SystemClock.elapsedRealtime()
                    val pausedExtra = if (state.isPaused || state.screen is FocusScreen.Violation) {
                        pauseStartedElapsedMs?.let { (now - it).coerceAtLeast(0L) } ?: 0L
                    } else {
                        0L
                    }

                    val activeElapsedMs = (now - sessionAnchorElapsedMs - accumulatedPausedMs - pausedExtra)
                        .coerceAtLeast(0L)
                    val plannedTotalSec = state.selectedDurationMinutes * 60
                    val elapsedSec = (activeElapsedMs / 1000L).toInt().coerceAtMost(plannedTotalSec)
                    val remainingSec = (plannedTotalSec - elapsedSec).coerceAtLeast(0)
                    val liveCredits = ((activeElapsedMs / 60_000.0) * FocusRepository.CREDITS_PER_MINUTE * 100.0)
                        .roundToInt() / 100.0

                    _uiState.update {
                        it.copy(
                            remainingSeconds = remainingSec,
                            elapsedFocusedSeconds = elapsedSec,
                            liveCreditsEarned = liveCredits
                        )
                    }

                    if (remainingSec <= 0 && !state.isPaused && state.screen !is FocusScreen.Violation) {
                        completeSession(plannedTotalSec, elapsedSec, liveCredits, state.violationsCount)
                        return@launch
                    }
                } catch (t: Throwable) {
                    logError("Timer tick error: ${t.message ?: t.javaClass.simpleName}")
                }
                delay(200L)
            }
        }
    }

    private fun triggerViolation() {
        val state = _uiState.value
        val newViolations = state.violationsCount + 1
        val newChancesLeft = (3 - newViolations).coerceAtLeast(0)
        val failed = newViolations >= 3
        safeHaptic { feedbackEngine.playViolationFeedback() }
        recoverySteadySinceMs = null
        pauseStartedElapsedMs = SystemClock.elapsedRealtime()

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
                try {
                    repository.recordFailedSession(planned, focused, newViolations)
                } catch (t: Throwable) {
                    logError("Failed session save error: ${t.message}")
                }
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
        safeHaptic { feedbackEngine.playCompleteFeedback() }
        viewModelScope.launch {
            try {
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
            } catch (t: Throwable) {
                logError("Complete session save error: ${t.message}")
                _uiState.update {
                    it.copy(
                        screen = FocusScreen.SessionComplete(
                            focusedSeconds = focusedSec,
                            creditsEarned = creditsEarned,
                            streak = 1
                        )
                    )
                }
            }
        }
    }

    private fun safeHaptic(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            logError("Feedback error: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun stopSessionWork() {
        timerJob?.cancel()
        lockInJob?.cancel()
        sensorWatchJob?.cancel()
        try {
            sensorMonitor.stop()
        } catch (t: Throwable) {
            logError("Sensor stop error: ${t.message ?: t.javaClass.simpleName}")
        }
        faceDownSinceMs = null
        recoverySteadySinceMs = null
        violationConditionSinceMs = null
        pauseStartedElapsedMs = null
    }

    override fun onCleared() {
        super.onCleared()
        stopSessionWork()
    }

    companion object {
        const val REQUIRED_HOLD_MS = 1000L
        const val REQUIRED_HOLD_SECONDS = 1.0f
        const val VIOLATION_HYSTERESIS_MS = 500L
        const val PLACEMENT_HINT_DELAY_MS = 10_000L
    }
}
