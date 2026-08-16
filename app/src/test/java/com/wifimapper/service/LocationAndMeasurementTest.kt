package com.wifimapper.service

import com.wifimapper.model.GpsLocation
import com.wifimapper.model.PointMeasurement
import com.wifimapper.model.WiFiMeasurement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LocationAndMeasurementTest {

    @Test
    fun `GpsLocation should store latitude, longitude and accuracy properly`() {
        val location = GpsLocation(
            latitude = -23.550520,
            longitude = -46.633308,
            accuracyMeters = 4.5f,
            altitudeMeters = 760.0,
            provider = "gps",
        )

        assertEquals(-23.550520, location.latitude, 0.000001)
        assertEquals(-46.633308, location.longitude, 0.000001)
        assertEquals(4.5f, location.accuracyMeters ?: 0f, 0.01f)
        assertEquals("gps", location.provider)
        assertNotNull(location.timestamp)
    }

    @Test
    fun `PointMeasurement should combine GPS location with WiFi measurements without loss`() {
        val location = GpsLocation(
            latitude = -21.123456,
            longitude = -50.456789,
            accuracyMeters = 3.2f,
        )

        val now = Instant.now()
        val m1 = WiFiMeasurement(
            ssid = "Rede_Corporativa",
            bssid = "00:11:22:33:44:55",
            dbm = -52,
            frequencyMhz = 5180,
            channelWidth = "80 MHz",
            latitude = location.latitude,
            longitude = location.longitude,
            timestamp = now,
        )
        val m2 = WiFiMeasurement(
            ssid = "Rede_Visitantes",
            bssid = "00:11:22:33:44:66",
            dbm = -67,
            frequencyMhz = 2412,
            channelWidth = "20 MHz",
            latitude = location.latitude,
            longitude = location.longitude,
            timestamp = now,
        )

        val point1 = PointMeasurement(
            pointIndex = 1,
            location = location,
            measurements = listOf(m1, m2),
            timestamp = now,
        )

        assertEquals(1, point1.pointIndex)
        assertEquals(2, point1.measurements.size)
        assertEquals(-21.123456, point1.measurements[0].latitude, 0.000001)
        assertEquals(-50.456789, point1.measurements[0].longitude, 0.000001)
        assertEquals(-52, point1.measurements[0].dbm)
        assertEquals("80 MHz", point1.measurements[0].channelWidth)
    }

    @Test
    fun `Accumulating multiple points should not overwrite earlier measurements`() {
        val loc1 = GpsLocation(latitude = -20.0001, longitude = -45.0001)
        val loc2 = GpsLocation(latitude = -20.0002, longitude = -45.0002)

        val p1 = PointMeasurement(
            pointIndex = 1,
            location = loc1,
            measurements = listOf(
                WiFiMeasurement(ssid = "WiFi_A", bssid = "AA:01", dbm = -50, latitude = loc1.latitude, longitude = loc1.longitude),
            ),
        )

        val p2 = PointMeasurement(
            pointIndex = 2,
            location = loc2,
            measurements = listOf(
                WiFiMeasurement(ssid = "WiFi_A", bssid = "AA:01", dbm = -60, latitude = loc2.latitude, longitude = loc2.longitude),
                WiFiMeasurement(ssid = "WiFi_B", bssid = "BB:01", dbm = -75, latitude = loc2.latitude, longitude = loc2.longitude),
            ),
        )

        val sessionPoints = listOf(p1, p2)

        assertEquals(2, sessionPoints.size)
        assertEquals(1, sessionPoints[0].pointIndex)
        assertEquals(2, sessionPoints[1].pointIndex)

        val allMeasurements = sessionPoints.flatMap { it.measurements }
        assertEquals(3, allMeasurements.size)

        val uniqueSsids = allMeasurements.map { it.ssid }.distinct()
        assertEquals(listOf("WiFi_A", "WiFi_B"), uniqueSsids)
    }
}
