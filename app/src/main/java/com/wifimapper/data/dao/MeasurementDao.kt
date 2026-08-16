package com.wifimapper.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.wifimapper.data.entity.MeasurementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MeasurementDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeasurements(measurements: List<MeasurementEntity>)

    @Query("SELECT * FROM measurements WHERE sessionId = :sessionId ORDER BY id ASC")
    fun getMeasurementsForSessionFlow(sessionId: Long): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurements WHERE sessionId = :sessionId ORDER BY id ASC")
    suspend fun getMeasurementsForSession(sessionId: Long): List<MeasurementEntity>

    @Query("SELECT * FROM measurements WHERE pointId = :pointId ORDER BY dbm DESC")
    suspend fun getMeasurementsForPoint(pointId: Long): List<MeasurementEntity>

    @Query("SELECT COUNT(*) FROM measurements WHERE sessionId = :sessionId")
    fun getMeasurementCountForSessionFlow(sessionId: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT ssid) FROM measurements WHERE sessionId = :sessionId")
    fun getUniqueSsidCountForSessionFlow(sessionId: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT bssid) FROM measurements WHERE sessionId = :sessionId")
    fun getUniqueBssidCountForSessionFlow(sessionId: Long): Flow<Int>

    @Query("SELECT DISTINCT ssid FROM measurements WHERE sessionId = :sessionId ORDER BY ssid ASC")
    suspend fun getDistinctSsidsForSession(sessionId: Long): List<String>

    @Query("SELECT * FROM measurements WHERE sessionId = :sessionId AND ssid = :ssid")
    suspend fun getMeasurementsForSsid(sessionId: Long, ssid: String): List<MeasurementEntity>

    @Query("DELETE FROM measurements WHERE sessionId = :sessionId")
    suspend fun deleteMeasurementsForSession(sessionId: Long)
}
