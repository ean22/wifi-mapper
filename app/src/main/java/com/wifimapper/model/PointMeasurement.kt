package com.wifimapper.model

import java.time.Instant

/**
 * Representa um ponto de medição completo (Etapa 3).
 * Contém a localização geográfica e a lista de medições Wi-Fi realizadas nesta posição.
 */
data class PointMeasurement(
    val pointIndex: Int,
    val location: GpsLocation,
    val measurements: List<WiFiMeasurement>,
    val timestamp: Instant = Instant.now(),
)
