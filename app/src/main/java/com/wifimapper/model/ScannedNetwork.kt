package com.wifimapper.model

/**
 * Resultado de um scan Wi-Fi em tempo real (Etapa 1 — não persistido).
 */
data class ScannedNetwork(
    val ssid: String,
    val bssid: String?,
    val dbm: Int,
    val isHidden: Boolean = false,
)
