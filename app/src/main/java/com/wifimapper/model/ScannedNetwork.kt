package com.wifimapper.model

/**
 * Resultado de um scan Wi-Fi em tempo real para um Access Point individual (BSSID).
 */
data class ScannedNetwork(
    val ssid: String,
    val bssid: String,
    val dbm: Int,
    val frequencyMhz: Int = 0,
    val channelWidth: String = "20 MHz",
    val band: String = "2.4 GHz",
    val isHidden: Boolean = false,
)

/**
 * Agrupamento de vários Access Points (BSSIDs) sob um mesmo SSID.
 * Utilizado para visualização de cobertura global da rede lógica.
 */
data class GroupedSsidNetwork(
    val ssid: String,
    val isHidden: Boolean,
    val bestDbm: Int,
    val accessPoints: List<ScannedNetwork>,
)
