package com.srijamalhar.thattu.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EvidenceDao {
    @Query("SELECT * FROM evidence ORDER BY seq")
    fun observeAll(): Flow<List<EvidenceEntity>>

    @Query("SELECT * FROM evidence ORDER BY seq")
    suspend fun all(): List<EvidenceEntity>

    @Query("SELECT * FROM evidence ORDER BY seq DESC LIMIT 1")
    suspend fun last(): EvidenceEntity?

    @Insert
    suspend fun insert(entity: EvidenceEntity)

    @Query("DELETE FROM evidence")
    suspend fun clear()
}

@Dao
interface ClaimDao {
    @Query("SELECT * FROM claims ORDER BY id DESC LIMIT 1")
    fun observeLatest(): Flow<ClaimEntity?>

    @Query("SELECT * FROM claims WHERE id = :id")
    suspend fun byId(id: Long): ClaimEntity?

    @Insert
    suspend fun insert(claim: ClaimEntity): Long

    @Update
    suspend fun update(claim: ClaimEntity)
}
