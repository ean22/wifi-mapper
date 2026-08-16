package com.wifimapper.service

import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.MeasurementMode
import com.wifimapper.model.SignalGrade
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class JsonExportAndClassificationTest {

    @Test
    fun `JsonExporter should generate valid structured JSON matching schema`() {
        val now = Instant.now()
        val session = SessionEntity(
            id = 42,
            name = "Teste 01",
            startedAt = now,
            finishedAt = now.plusSeconds(300),
            mode = MeasurementMode.MANUAL_BUTTON,
            minDistanceMeters = 5.0,
        )

        val m1 = MeasurementEntity(
            id = 1,
            sessionId = 42,
            pointId = 10,
            ssid = "Rede_A",
            bssid = "00:11:22:33:44:55",
            dbm = -57,
            frequencyMhz = 5180,
            channelWidth = "80 MHz",
            latitude = -21.123,
            longitude = -50.456,
            timestamp = now,
        )

        val m2 = MeasurementEntity(
            id = 2,
            sessionId = 42,
            pointId = 11,
            ssid = "Rede_A",
            bssid = "00:11:22:33:44:66",
            dbm = -65,
            frequencyMhz = 5240,
            channelWidth = "80 MHz",
            latitude = -21.124,
            longitude = -50.457,
            timestamp = now.plusSeconds(10),
        )

        val m3 = MeasurementEntity(
            id = 3,
            sessionId = 42,
            pointId = 11,
            ssid = "Rede_B",
            bssid = "AA:BB:CC:DD:EE:FF",
            dbm = -75,
            frequencyMhz = 2412,
            channelWidth = "20 MHz",
            latitude = -21.124,
            longitude = -50.457,
            timestamp = now.plusSeconds(10),
        )

        val jsonString = JsonExporter.exportToJsonString(session, listOf(m1, m2, m3))
        assertNotNull(jsonString)

        val json = JSONObject(jsonString)

        // Valida objeto session
        val sessionObj = json.getJSONObject("session")
        assertEquals("Teste 01", sessionObj.getString("name"))
        assertEquals("MANUAL_BUTTON", sessionObj.getString("mode"))
        assertEquals(3, sessionObj.getInt("total_measurements"))

        // Valida redes agrupadas
        val networks = json.getJSONArray("networks")
        assertEquals(2, networks.length())

        val redeA = (0 until networks.length()).map { networks.getJSONObject(it) }.first { it.getString("ssid") == "Rede_A" }
        assertEquals(2, redeA.getInt("measurement_count"))
        assertEquals(2, redeA.getJSONArray("measurements").length())

        val firstMeas = redeA.getJSONArray("measurements").getJSONObject(0)
        assertEquals(-21.123, firstMeas.getDouble("latitude"), 0.0001)
        assertEquals(-50.456, firstMeas.getDouble("longitude"), 0.0001)
        assertEquals(-57, firstMeas.getInt("dbm"))
        assertEquals("80 MHz", firstMeas.getString("channel_width"))
    }

    @Test
    fun `DbmThresholds should classify signal strengths correctly`() {
        val thresholds = DbmThresholds()

        assertEquals(SignalGrade.EXCELLENT, thresholds.classify(-40))
        assertEquals(SignalGrade.EXCELLENT, thresholds.classify(-50))
        assertEquals(SignalGrade.GOOD, thresholds.classify(-55))
        assertEquals(SignalGrade.GOOD, thresholds.classify(-60))
        assertEquals(SignalGrade.FAIR, thresholds.classify(-65))
        assertEquals(SignalGrade.FAIR, thresholds.classify(-70))
        assertEquals(SignalGrade.WEAK, thresholds.classify(-75))
        assertEquals(SignalGrade.WEAK, thresholds.classify(-80))
        assertEquals(SignalGrade.VERY_WEAK, thresholds.classify(-85))
    }

    @Test
    fun `Custom DbmThresholds should apply user defined limits`() {
        val custom = DbmThresholds(
            excellentMin = -45,
            goodMin = -55,
            fairMin = -65,
            weakMin = -75,
        )

        assertEquals(SignalGrade.GOOD, custom.classify(-48)) // Em -48 é GOOD porque excelente exige >= -45
        assertEquals(SignalGrade.EXCELLENT, custom.classify(-42))
    }

    @Test
    fun `Signal intensity normalization should range between 0 and 1`() {
        val thresholds = DbmThresholds()
        val intensityStrong = thresholds.normalizeSignalIntensity(-30)
        val intensityWeak = thresholds.normalizeSignalIntensity(-90)
        val intensityMid = thresholds.normalizeSignalIntensity(-60)

        assertEquals(1.0f, intensityStrong, 0.01f)
        assertEquals(0.0f, intensityWeak, 0.01f)
        assertTrue(intensityMid in 0.49f..0.51f)
    }
}
