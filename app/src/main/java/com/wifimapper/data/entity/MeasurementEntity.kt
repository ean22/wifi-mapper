package com.wifimapper.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant

@Entity(
    tableName = "measurements",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = PointEntity::class,
            parentColumns = ["id"],
            childColumns = ["pointId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sessionId"]),
        Index(value = ["pointId"]),
        Index(value = ["ssid"]),
        Index(value = ["bssid"]),
    ],
)
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val pointId: Long,
    val ssid: String,
    val bssid: String?,
    val dbm: Int,
    val frequencyMhz: Int? = null,
    val channelWidth: String? = null,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Instant = Instant.now(),
)
