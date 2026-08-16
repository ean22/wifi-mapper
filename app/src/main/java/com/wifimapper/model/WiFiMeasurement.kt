package com.wifimapper.model

import java.time.Instant

/**
 * Representa uma medição individual de sinal Wi-Fi em uma posição geográfica.
 */
data class WiFiMeasurement(
    val id: Long = 0,
    val sessionId: Long = 0,
    val ssid: String,
    val bssid: String?,
    val dbm: Int,
    val frequencyMhz: Int? = null,
    val channelWidth: String? = null,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Instant = Instant.now(),
)

