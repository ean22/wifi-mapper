package com.wifimapper.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wifimapper.data.entity.PointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PointDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: PointEntity): Long

    @Query("SELECT * FROM points WHERE sessionId = :sessionId ORDER BY pointIndex ASC")
    fun getPointsForSessionFlow(sessionId: Long): Flow<List<PointEntity>>

    @Query("SELECT * FROM points WHERE sessionId = :sessionId ORDER BY pointIndex ASC")
    suspend fun getPointsForSession(sessionId: Long): List<PointEntity>

    @Query("SELECT COUNT(*) FROM points WHERE sessionId = :sessionId")
    fun getPointCountForSessionFlow(sessionId: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM points WHERE sessionId = :sessionId")
    suspend fun getPointCountForSession(sessionId: Long): Int

    @Query("DELETE FROM points WHERE sessionId = :sessionId")
    suspend fun deletePointsForSession(sessionId: Long)
}
