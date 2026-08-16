package com.wifimapper.model

import java.time.Instant

/**
 * Representa a posição geográfica obtida pelo dispositivo (Etapa 2).
 */
data class GpsLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val provider: String = "gps",
    val timestamp: Instant = Instant.now(),
)
