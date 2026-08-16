package com.wifimapper.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wifimapper.data.dao.MeasurementDao
import com.wifimapper.data.dao.PointDao
import com.wifimapper.data.dao.SessionDao
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.PointEntity
import com.wifimapper.data.entity.SessionEntity

@Database(
    entities = [
        SessionEntity::class,
        PointEntity::class,
        MeasurementEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun sessionDao(): SessionDao
    abstract fun pointDao(): PointDao
    abstract fun measurementDao(): MeasurementDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "wifi_mapper.db",
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
