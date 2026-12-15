package com.example

import com.example.data.FocusDao
import com.example.data.FocusRepository
import com.example.data.FocusSessionEntity
import com.example.data.UserWalletEntity
import com.example.data.WalletPassEntity
import com.example.sensors.FocusSensorMonitor
import com.example.ui.formatCredits
import com.example.ui.formatDurationBadge
import com.example.ui.formatTimer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeFocusDao : FocusDao {
    private val walletState = MutableStateFlow<UserWalletEntity?>(null)
    private val sessionsState = MutableStateFlow<List<FocusSessionEntity>>(emptyList())
    private val passesState = MutableStateFlow<List<WalletPassEntity>>(emptyList())

    override fun observeWallet(): Flow<UserWalletEntity?> = walletState
    override suspend fun getWalletOnce(): UserWalletEntity? = walletState.value
    override suspend fun upsertWallet(wallet: UserWalletEntity) {
        walletState.value = wallet
    }

    override fun observeRecentSessions(): Flow<List<FocusSessionEntity>> = sessionsState
    override suspend fun insertSession(session: FocusSessionEntity) {
        sessionsState.value = listOf(session) + sessionsState.value
    }

    override fun observeRecentPasses(): Flow<List<WalletPassEntity>> = passesState
    override suspend fun insertPass(pass: WalletPassEntity) {
        passesState.value = listOf(pass) + passesState.value
    }
}

class ExampleUnitTest {

    @Test
    fun completingSessionAwardsCreditsAndIncrementsStreak() = runTest {
        val repo = FocusRepository(FakeFocusDao())
        repo.ensureInitialized()
        val streak = repo.recordCompletedSession(
            plannedDurationSeconds = 1800,
            focusedSeconds = 1800,
            creditsEarned = 60.0,
            violationsCount = 0
        )
        assertEquals(1, streak)
        val wallet = repo.walletFlow.first()
        assertEquals(60.0, wallet.creditsBalance, 0.001)
        assertEquals(1, wallet.currentStreak)
        assertEquals(1800L, wallet.totalFocusedSeconds)
    }

    @Test
    fun redeemingScreenTimePassDeductsCreditsWhenSufficient() = runTest {
        val repo = FocusRepository(FakeFocusDao())
        repo.ensureInitialized()
        repo.recordCompletedSession(900, 900, 30.0, 0)

        assertTrue(repo.redeemScreenTimePass(minutes = 10, costCredits = 15.0))
        assertEquals(15.0, repo.walletFlow.first().creditsBalance, 0.001)

        assertFalse(repo.redeemScreenTimePass(minutes = 20, costCredits = 28.0))
    }

    @Test
    fun failingSessionResetsStreakWithoutAddingCredits() = runTest {
        val repo = FocusRepository(FakeFocusDao())
        repo.ensureInitialized()
        repo.recordCompletedSession(900, 900, 30.0, 0)
        repo.recordFailedSession(900, 120, 3)

        val wallet = repo.walletFlow.first()
        assertEquals(0, wallet.currentStreak)
        assertEquals(30.0, wallet.creditsBalance, 0.001)
    }

    @Test
    fun formattersOutputCleanTimerAndCredits() {
        assertEquals("1:29:58", formatTimer(5398))
        assertEquals("29:58", formatTimer(1798))
        assertEquals("1h 30m", formatDurationBadge(90))
        assertEquals("674.04", formatCredits(674.04))
    }

    @Test
    fun faceDownDetectionAcceptsNegativeSixAndAutoCalibratedSignFlip() {
        // Standard Android face-down: z < -6
        assertTrue(FocusSensorMonitor.evaluateFaceDown(z = -6.5f, baselineZ = 9.8f))
        assertFalse(FocusSensorMonitor.evaluateFaceDown(z = -5.5f, baselineZ = 9.8f))
        assertFalse(FocusSensorMonitor.evaluateFaceDown(z = 9.8f, baselineZ = 9.8f))

        // Inverted hardware sensor: face-up baseline was -9.5, flipped face-down gives +7.2
        assertTrue(FocusSensorMonitor.evaluateFaceDown(z = 7.2f, baselineZ = -9.5f))
        assertFalse(FocusSensorMonitor.evaluateFaceDown(z = 5.2f, baselineZ = -9.5f))
    }
}
