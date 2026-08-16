package com.wifimapper.model

import java.time.Instant

/**
 * Representa uma sessão de coleta de medições Wi-Fi.
 */
data class MeasurementSession(
    val id: Long = 0,
    val name: String,
    val startedAt: Instant = Instant.now(),
    val finishedAt: Instant? = null,
    val minDistanceMeters: Double = 5.0,
    val mode: MeasurementMode = MeasurementMode.MANUAL_BUTTON,
)
