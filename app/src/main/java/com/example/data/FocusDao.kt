package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusDao {
    @Query("SELECT * FROM user_wallet WHERE id = 1")
    fun observeWallet(): Flow<UserWalletEntity?>

    @Query("SELECT * FROM user_wallet WHERE id = 1")
    suspend fun getWalletOnce(): UserWalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallet(wallet: UserWalletEntity)

    @Query("SELECT * FROM focus_sessions ORDER BY createdAtMillis DESC LIMIT 20")
    fun observeRecentSessions(): Flow<List<FocusSessionEntity>>

    @Insert
    suspend fun insertSession(session: FocusSessionEntity)

    @Query("SELECT * FROM wallet_passes ORDER BY redeemedAtMillis DESC LIMIT 10")
    fun observeRecentPasses(): Flow<List<WalletPassEntity>>

    @Insert
    suspend fun insertPass(pass: WalletPassEntity)
}
