package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.max
import kotlin.math.roundToInt

class FocusRepository(private val dao: FocusDao) {

    val walletFlow: Flow<UserWalletEntity> = dao.observeWallet().map { it ?: UserWalletEntity() }
    val recentSessionsFlow: Flow<List<FocusSessionEntity>> = dao.observeRecentSessions()
    val recentPassesFlow: Flow<List<WalletPassEntity>> = dao.observeRecentPasses()

    suspend fun ensureInitialized() {
        if (dao.getWalletOnce() == null) {
            dao.upsertWallet(UserWalletEntity())
        }
    }

    suspend fun recordCompletedSession(
        plannedDurationSeconds: Int,
        focusedSeconds: Int,
        creditsEarned: Double,
        violationsCount: Int
    ): Int {
        val current = dao.getWalletOnce() ?: UserWalletEntity()
        val todayEpochDay = System.currentTimeMillis() / MILLIS_PER_DAY
        val newStreak = when {
            current.lastCompletedEpochDay == todayEpochDay -> max(1, current.currentStreak)
            current.lastCompletedEpochDay == todayEpochDay - 1L -> current.currentStreak + 1
            else -> 1
        }
        val roundedCredits = ((current.creditsBalance + creditsEarned) * 100.0).roundToInt() / 100.0
        val updated = current.copy(
            creditsBalance = roundedCredits,
            currentStreak = newStreak,
            bestStreak = max(current.bestStreak, newStreak),
            lastCompletedEpochDay = todayEpochDay,
            totalFocusedSeconds = current.totalFocusedSeconds + focusedSeconds
        )
        dao.upsertWallet(updated)
        dao.insertSession(
            FocusSessionEntity(
                plannedDurationSeconds = plannedDurationSeconds,
                focusedSeconds = focusedSeconds,
                creditsEarned = creditsEarned,
                violationsCount = violationsCount,
                completed = true
            )
        )
        return newStreak
    }

    suspend fun recordFailedSession(
        plannedDurationSeconds: Int,
        focusedSeconds: Int,
        violationsCount: Int
    ) {
        val current = dao.getWalletOnce() ?: UserWalletEntity()
        dao.upsertWallet(
            current.copy(
                currentStreak = 0,
                totalFocusedSeconds = current.totalFocusedSeconds + focusedSeconds
            )
        )
        dao.insertSession(
            FocusSessionEntity(
                plannedDurationSeconds = plannedDurationSeconds,
                focusedSeconds = focusedSeconds,
                creditsEarned = 0.0,
                violationsCount = violationsCount,
                completed = false
            )
        )
    }

    suspend fun redeemScreenTimePass(minutes: Int, costCredits: Double): Boolean {
        val current = dao.getWalletOnce() ?: UserWalletEntity()
        if (current.creditsBalance + 1e-6 < costCredits) return false

        val now = System.currentTimeMillis()
        val baseEnd = max(now, current.activeScreenTimeEndsAtMillis)
        val newEndsAt = baseEnd + minutes * 60_000L
        val newBalance = max(0.0, ((current.creditsBalance - costCredits) * 100.0).roundToInt() / 100.0)

        dao.upsertWallet(
            current.copy(
                creditsBalance = newBalance,
                activeScreenTimeEndsAtMillis = newEndsAt
            )
        )
        dao.insertPass(
            WalletPassEntity(
                minutesUnlocked = minutes,
                creditsSpent = costCredits,
                redeemedAtMillis = now
            )
        )
        return true
    }

    companion object {
        const val CREDITS_PER_MINUTE = 2.0
        const val MILLIS_PER_DAY = 86_400_000L
    }
}
