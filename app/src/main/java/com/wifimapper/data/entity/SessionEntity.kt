package com.wifimapper.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.wifimapper.model.MeasurementMode
import java.time.Instant

@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val startedAt: Instant = Instant.now(),
    val finishedAt: Instant? = null,
    val minDistanceMeters: Double = 5.0,
    val mode: MeasurementMode = MeasurementMode.MANUAL_BUTTON,
)
