package com.wifimapper.data.repository

import com.wifimapper.data.dao.MeasurementDao
import com.wifimapper.data.dao.PointDao
import com.wifimapper.data.dao.SessionDao
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.PointEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.model.GpsLocation
import com.wifimapper.model.MeasurementMode
import com.wifimapper.model.PointMeasurement
import com.wifimapper.model.ScannedNetwork
import com.wifimapper.model.WiFiMeasurement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Instant

class SessionRepository(
    private val sessionDao: SessionDao,
    private val pointDao: PointDao,
    private val measurementDao: MeasurementDao,
) {
    fun getAllSessionsFlow(): Flow<List<SessionEntity>> =
        sessionDao.getAllSessionsFlow()

    suspend fun getAllSessions(): List<SessionEntity> = withContext(Dispatchers.IO) {
        sessionDao.getAllSessions()
    }

    suspend fun getSessionById(sessionId: Long): SessionEntity? = withContext(Dispatchers.IO) {
        sessionDao.getSessionById(sessionId)
    }

    fun getSessionByIdFlow(sessionId: Long): Flow<SessionEntity?> =
        sessionDao.getSessionByIdFlow(sessionId)

    suspend fun createSession(
        name: String,
        mode: MeasurementMode = MeasurementMode.MANUAL_BUTTON,
        minDistanceMeters: Double = 5.0,
    ): Long = withContext(Dispatchers.IO) {
        val session = SessionEntity(
            name = name.ifBlank { "Sessão ${System.currentTimeMillis() % 10000}" },
            startedAt = Instant.now(),
            mode = mode,
            minDistanceMeters = minDistanceMeters,
        )
        sessionDao.insertSession(session)
    }

    suspend fun updateSession(session: SessionEntity) = withContext(Dispatchers.IO) {
        sessionDao.updateSession(session)
    }

    suspend fun finishSession(sessionId: Long) = withContext(Dispatchers.IO) {
        val session = sessionDao.getSessionById(sessionId) ?: return@withContext
        if (session.finishedAt == null) {
            sessionDao.updateSession(session.copy(finishedAt = Instant.now()))
        }
    }

    suspend fun deleteSession(sessionId: Long) = withContext(Dispatchers.IO) {
        sessionDao.deleteSessionById(sessionId)
    }

    suspend fun recordPointWithMeasurements(
        sessionId: Long,
        location: GpsLocation,
        scannedNetworks: List<ScannedNetwork>,
    ): PointMeasurement = withContext(Dispatchers.IO) {
        val pointCount = pointDao.getPointCountForSession(sessionId)
        val pointIndex = pointCount + 1
        val now = Instant.now()

        val pointEntity = PointEntity(
            sessionId = sessionId,
            pointIndex = pointIndex,
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracyMeters,
            altitudeMeters = location.altitudeMeters,
            provider = location.provider,
            timestamp = now,
        )
        val pointId = pointDao.insertPoint(pointEntity)

        val measurementEntities = scannedNetworks.map { net ->
            MeasurementEntity(
                sessionId = sessionId,
                pointId = pointId,
                ssid = net.ssid,
                bssid = net.bssid,
                dbm = net.dbm,
                frequencyMhz = net.frequencyMhz,
                channelWidth = net.channelWidth,
                latitude = location.latitude,
                longitude = location.longitude,
                timestamp = now,
            )
        }
        measurementDao.insertMeasurements(measurementEntities)

        val domainMeasurements = measurementEntities.map { m ->
            WiFiMeasurement(
                id = m.id,
                sessionId = m.sessionId,
                ssid = m.ssid,
                bssid = m.bssid,
                dbm = m.dbm,
                frequencyMhz = m.frequencyMhz,
                channelWidth = m.channelWidth,
                latitude = m.latitude,
                longitude = m.longitude,
                timestamp = m.timestamp,
            )
        }

        PointMeasurement(
            pointIndex = pointIndex,
            location = location,
            measurements = domainMeasurements,
            timestamp = now,
        )
    }

    fun getPointsForSessionFlow(sessionId: Long): Flow<List<PointEntity>> =
        pointDao.getPointsForSessionFlow(sessionId)

    suspend fun getPointsForSession(sessionId: Long): List<PointEntity> = withContext(Dispatchers.IO) {
        pointDao.getPointsForSession(sessionId)
    }

    fun getMeasurementsForSessionFlow(sessionId: Long): Flow<List<MeasurementEntity>> =
        measurementDao.getMeasurementsForSessionFlow(sessionId)

    suspend fun getMeasurementsForSession(sessionId: Long): List<MeasurementEntity> = withContext(Dispatchers.IO) {
        measurementDao.getMeasurementsForSession(sessionId)
    }

    fun getPointCountForSessionFlow(sessionId: Long): Flow<Int> =
        pointDao.getPointCountForSessionFlow(sessionId)

    fun getMeasurementCountForSessionFlow(sessionId: Long): Flow<Int> =
        measurementDao.getMeasurementCountForSessionFlow(sessionId)

    fun getUniqueSsidCountForSessionFlow(sessionId: Long): Flow<Int> =
        measurementDao.getUniqueSsidCountForSessionFlow(sessionId)

    fun getUniqueBssidCountForSessionFlow(sessionId: Long): Flow<Int> =
        measurementDao.getUniqueBssidCountForSessionFlow(sessionId)
}
