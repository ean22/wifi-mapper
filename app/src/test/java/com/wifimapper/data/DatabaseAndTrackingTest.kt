package com.wifimapper.data

import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.PointEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.model.MeasurementMode
import com.wifimapper.service.LocationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class DatabaseAndTrackingTest {

    @Test
    fun `distanceBetween should accurately compute distance between two GPS coordinates`() {
        // Ponto 1: Marco Zero SP (-23.550520, -46.633308)
        // Ponto 2: ~111 metros ao norte (-23.549520, -46.633308)
        val dist = LocationProvider.distanceBetween(
            -23.550520,
            -46.633308,
            -23.549520,
            -46.633308,
        )
        assertTrue("Distância esperada em torno de 111 metros, obtido: $dist", dist in 100f..120f)
    }

    @Test
    fun `distanceBetween should return zero for same coordinates`() {
        val dist = LocationProvider.distanceBetween(
            -21.123456,
            -50.654321,
            -21.123456,
            -50.654321,
        )
        assertEquals(0f, dist, 0.001f)
    }

    @Test
    fun `SessionEntity should initialize with manual mode and open end date`() {
        val now = Instant.now()
        val session = SessionEntity(
            name = "Teste 01",
            startedAt = now,
            mode = MeasurementMode.MANUAL_BUTTON,
            minDistanceMeters = 5.0,
        )

        assertEquals("Teste 01", session.name)
        assertEquals(MeasurementMode.MANUAL_BUTTON, session.mode)
        assertEquals(5.0, session.minDistanceMeters, 0.001)
        assertNull(session.finishedAt)
    }

    @Test
    fun `Finishing a session should set finishedAt timestamp`() {
        val start = Instant.now().minusSeconds(60)
        val session = SessionEntity(
            name = "Sessão Concluída",
            startedAt = start,
        )

        val finishTime = Instant.now()
        val finishedSession = session.copy(finishedAt = finishTime)

        assertNotNull(finishedSession.finishedAt)
        assertTrue(finishedSession.finishedAt!!.isAfter(finishedSession.startedAt))
    }

    @Test
    fun `PointEntity and MeasurementEntity relationship preserves BSSID and frequencies`() {
        val point = PointEntity(
            id = 10,
            sessionId = 1,
            pointIndex = 1,
            latitude = -23.55,
            longitude = -46.63,
            accuracyMeters = 3.5f,
        )

        val m1 = MeasurementEntity(
            id = 100,
            sessionId = 1,
            pointId = point.id,
            ssid = "Empresa_WiFi",
            bssid = "AA:BB:CC:DD:EE:01",
            dbm = -45,
            frequencyMhz = 5180,
            channelWidth = "80 MHz",
            latitude = point.latitude,
            longitude = point.longitude,
        )

        val m2 = MeasurementEntity(
            id = 101,
            sessionId = 1,
            pointId = point.id,
            ssid = "Empresa_WiFi",
            bssid = "AA:BB:CC:DD:EE:02",
            dbm = -65,
            frequencyMhz = 2412,
            channelWidth = "20 MHz",
            latitude = point.latitude,
            longitude = point.longitude,
        )

        assertEquals(10L, m1.pointId)
        assertEquals(10L, m2.pointId)
        assertEquals("80 MHz", m1.channelWidth)
        assertEquals("20 MHz", m2.channelWidth)
        assertEquals("AA:BB:CC:DD:EE:01", m1.bssid)
        assertEquals("AA:BB:CC:DD:EE:02", m2.bssid)
    }
}
