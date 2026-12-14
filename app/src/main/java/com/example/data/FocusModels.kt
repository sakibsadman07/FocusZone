package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_wallet")
data class UserWalletEntity(
    @PrimaryKey val id: Int = 1,
    val creditsBalance: Double = 0.0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedEpochDay: Long = -1L,
    val totalFocusedSeconds: Long = 0L,
    val activeScreenTimeEndsAtMillis: Long = 0L
)

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val plannedDurationSeconds: Int,
    val focusedSeconds: Int,
    val creditsEarned: Double,
    val violationsCount: Int,
    val completed: Boolean,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallet_passes")
data class WalletPassEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val minutesUnlocked: Int,
    val creditsSpent: Double,
    val redeemedAtMillis: Long = System.currentTimeMillis()
)
