package com.wifimapper.service

import com.wifimapper.model.ScannedNetwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiScannerTest {

    @Test
    fun `parseChannelWidth should map ScanResult channel width constants correctly`() {
        assertEquals("20 MHz", WifiScanner.parseChannelWidth(0))
        assertEquals("40 MHz", WifiScanner.parseChannelWidth(1))
        assertEquals("80 MHz", WifiScanner.parseChannelWidth(2))
        assertEquals("160 MHz", WifiScanner.parseChannelWidth(3))
        assertEquals("80+80 MHz", WifiScanner.parseChannelWidth(4))
        assertEquals("320 MHz", WifiScanner.parseChannelWidth(5))
        assertEquals("20 MHz", WifiScanner.parseChannelWidth(99)) // fallback
    }

    @Test
    fun `parseBand should identify 2_4GHz, 5GHz, 6GHz and 60GHz correctly`() {
        assertEquals("2.4 GHz", WifiScanner.parseBand(2412))
        assertEquals("2.4 GHz", WifiScanner.parseBand(2472))
        assertEquals("5 GHz", WifiScanner.parseBand(5180))
        assertEquals("5 GHz", WifiScanner.parseBand(5825))
        assertEquals("6 GHz", WifiScanner.parseBand(5955))
        assertEquals("6 GHz", WifiScanner.parseBand(6500))
        assertEquals("60 GHz", WifiScanner.parseBand(60000))
        assertEquals("Desconhecida", WifiScanner.parseBand(0))
    }

    @Test
    fun `formatSsid should identify hidden and unknown ssids`() {
        val (name1, hidden1) = WifiScanner.formatSsid("Minha_Rede")
        assertEquals("Minha_Rede", name1)
        assertFalse(hidden1)

        val (name2, hidden2) = WifiScanner.formatSsid("")
        assertEquals("Rede oculta", name2)
        assertTrue(hidden2)

        val (name3, hidden3) = WifiScanner.formatSsid(null)
        assertEquals("Rede oculta", name3)
        assertTrue(hidden3)

        val (name4, hidden4) = WifiScanner.formatSsid("<unknown ssid>")
        assertEquals("Rede oculta", name4)
        assertTrue(hidden4)
    }

    @Test
    fun `groupBySsid should preserve all BSSIDs and pick best dBm for same SSID`() {
        val ap1 = ScannedNetwork(
            ssid = "Empresa_WiFi",
            bssid = "AA:AA:AA:AA:AA:01",
            dbm = -68,
            frequencyMhz = 2412,
            channelWidth = "20 MHz",
            band = "2.4 GHz",
        )
        val ap2 = ScannedNetwork(
            ssid = "Empresa_WiFi",
            bssid = "AA:AA:AA:AA:AA:02",
            dbm = -42,
            frequencyMhz = 5180,
            channelWidth = "80 MHz",
            band = "5 GHz",
        )
        val ap3 = ScannedNetwork(
            ssid = "Empresa_WiFi",
            bssid = "AA:AA:AA:AA:AA:03",
            dbm = -55,
            frequencyMhz = 5240,
            channelWidth = "80 MHz",
            band = "5 GHz",
        )
        val apOther = ScannedNetwork(
            ssid = "Outra_Rede",
            bssid = "BB:BB:BB:BB:BB:01",
            dbm = -60,
            frequencyMhz = 2437,
            channelWidth = "20 MHz",
            band = "2.4 GHz",
        )

        val grouped = WifiScanner.groupBySsid(listOf(ap1, ap2, ap3, apOther))

        assertEquals(2, grouped.size)

        // Primeira rede deve ser Empresa_WiFi porque seu best dBm (-42) é maior que Outra_Rede (-60)
        val empresaGroup = grouped.first { it.ssid == "Empresa_WiFi" }
        assertEquals("Empresa_WiFi", empresaGroup.ssid)
        assertEquals(-42, empresaGroup.bestDbm)
        assertEquals(3, empresaGroup.accessPoints.size)

        // Confere se todos os 3 BSSIDs foram preservados e o primeiro da lista é o mais forte (-42)
        assertEquals("AA:AA:AA:AA:AA:02", empresaGroup.accessPoints[0].bssid)
        assertEquals(-42, empresaGroup.accessPoints[0].dbm)
        assertEquals("80 MHz", empresaGroup.accessPoints[0].channelWidth)

        assertEquals("AA:AA:AA:AA:AA:03", empresaGroup.accessPoints[1].bssid)
        assertEquals(-55, empresaGroup.accessPoints[1].dbm)

        assertEquals("AA:AA:AA:AA:AA:01", empresaGroup.accessPoints[2].bssid)
        assertEquals(-68, empresaGroup.accessPoints[2].dbm)

        // Outra rede
        val outraGroup = grouped.first { it.ssid == "Outra_Rede" }
        assertEquals(-60, outraGroup.bestDbm)
        assertEquals(1, outraGroup.accessPoints.size)
        assertEquals("BB:BB:BB:BB:BB:01", outraGroup.accessPoints[0].bssid)
    }
}
