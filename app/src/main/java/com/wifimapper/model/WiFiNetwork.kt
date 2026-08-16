package com.wifimapper.model

/**
 * Representa uma rede identificada durante uma sessão de coleta.
 */
data class WiFiNetwork(
    val ssid: String,
    val bssid: String?,
    val measurementCount: Int = 0,
    val minDbm: Int? = null,
    val maxDbm: Int? = null,
)
