package com.wifimapper.service

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object JsonExporter {

    private val isoFormatter = DateTimeFormatter.ISO_INSTANT

    fun generateJson(
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
    ): JSONObject {
        val root = JSONObject()

        // 1. Session info
        val sessionJson = JSONObject().apply {
            put("id", session.id)
            put("name", session.name)
            put("created_at", isoFormatter.format(session.startedAt))
            session.finishedAt?.let { put("finished_at", isoFormatter.format(it)) }
            put("mode", session.mode.name)
            put("min_distance_meters", session.minDistanceMeters)
            put("total_measurements", measurements.size)
        }
        root.put("session", sessionJson)

        // 2. Networks grouped by SSID
        val networksArray = JSONArray()
        val groupedBySsid = measurements.groupBy { it.ssid }

        for ((ssid, mList) in groupedBySsid) {
            val networkObj = JSONObject().apply {
                put("ssid", ssid)
                put("measurement_count", mList.size)

                val bssids = mList.mapNotNull { it.bssid }.distinct()
                val bssidArray = JSONArray()
                bssids.forEach { bssidArray.put(it) }
                put("bssids", bssidArray)

                val measurementsArray = JSONArray()
                for (m in mList) {
                    val mObj = JSONObject().apply {
                        m.bssid?.let { put("bssid", it) }
                        put("latitude", m.latitude)
                        put("longitude", m.longitude)
                        put("dbm", m.dbm)
                        m.frequencyMhz?.let { put("frequency_mhz", it) }
                        m.channelWidth?.let { put("channel_width", it) }
                        put("timestamp", isoFormatter.format(m.timestamp))
                    }
                    measurementsArray.put(mObj)
                }
                put("measurements", measurementsArray)
            }
            networksArray.put(networkObj)
        }
        root.put("networks", networksArray)

        return root
    }

    fun exportToJsonString(
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
        indentSpaces: Int = 2,
    ): String {
        return generateJson(session, measurements).toString(indentSpaces)
    }

    fun exportAndShare(
        context: Context,
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
    ) {
        val jsonString = exportToJsonString(session, measurements, indentSpaces = 2)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val sanitizedName = session.name.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
        val file = File(exportDir, "wifi_mapper_${sanitizedName}_${session.id}.json")

        FileOutputStream(file).use { out ->
            out.write(jsonString.toByteArray(Charsets.UTF_8))
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Exportação Wi-Fi: ${session.name}")
            putExtra(Intent.EXTRA_TEXT, "Dados de medição Wi-Fi da sessão \"${session.name}\" (${measurements.size} medições).")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(shareIntent, "Compartilhar dados JSON")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
