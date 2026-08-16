package com.wifimapper.data.db

import androidx.room.TypeConverter
import com.wifimapper.model.MeasurementMode
import java.time.Instant

class Converters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Instant? {
        return value?.let { Instant.ofEpochMilli(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Instant?): Long? {
        return date?.toEpochMilli()
    }

    @TypeConverter
    fun fromMeasurementMode(value: String?): MeasurementMode {
        return value?.let { enumValueOf<MeasurementMode>(it) } ?: MeasurementMode.MANUAL_BUTTON
    }

    @TypeConverter
    fun measurementModeToString(mode: MeasurementMode?): String {
        return mode?.name ?: MeasurementMode.MANUAL_BUTTON.name
    }
}
