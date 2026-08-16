package com.wifimapper.ui.heatmap

import com.wifimapper.data.entity.MeasurementEntity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class HexagonCell(
    val q: Int,
    val r: Int,
    val centerLat: Double,
    val centerLon: Double,
    val vertices: List<Pair<Double, Double>>, // (lat, lon) das 6 pontas
    val avgDbm: Int,
    val measurementCount: Int,
    val measurements: List<MeasurementEntity>,
)

object HexagonGridHelper {
    private const val EARTH_RADIUS = 6378137.0 // Raio médio da Terra em metros
    private val SQRT_3 = sqrt(3.0)

    fun computeGrid(
        measurements: List<MeasurementEntity>,
        hexagonRadiusMeters: Double,
    ): List<HexagonCell> {
        if (measurements.isEmpty()) return emptyList()

        val safeRadius = hexagonRadiusMeters.coerceIn(1.0, 50.0)

        // Ponto de referência local para projeção plana métrica
        val refLat = measurements.map { it.latitude }.average()
        val refLon = measurements.map { it.longitude }.average()
        val refLatRad = refLat * PI / 180.0
        val cosRefLat = cos(refLatRad).coerceAtLeast(0.0001)

        // Agrupa medições por coordenadas axiais de hexágono
        val groups = HashMap<Pair<Int, Int>, MutableList<MeasurementEntity>>()

        for (m in measurements) {
            val dLatRad = (m.latitude - refLat) * PI / 180.0
            val dLonRad = (m.longitude - refLon) * PI / 180.0

            val yMeters = dLatRad * EARTH_RADIUS
            val xMeters = dLonRad * EARTH_RADIUS * cosRefLat

            val hexCoord = pointToHexCoord(xMeters, yMeters, safeRadius)
            groups.getOrPut(hexCoord) { mutableListOf() }.add(m)
        }

        return groups.map { (coord, cellMeasurements) ->
            val (q, r) = coord
            val (xCenter, yCenter) = hexCoordToCenterMeters(q, r, safeRadius)

            val centerLat = refLat + (yCenter / EARTH_RADIUS) * (180.0 / PI)
            val centerLon = refLon + (xCenter / (EARTH_RADIUS * cosRefLat)) * (180.0 / PI)

            val vertices = (0..5).map { i ->
                val angleDeg = 60.0 * i + 30.0
                val angleRad = angleDeg * PI / 180.0
                val vx = xCenter + safeRadius * cos(angleRad)
                val vy = yCenter + safeRadius * sin(angleRad)

                val vLat = refLat + (vy / EARTH_RADIUS) * (180.0 / PI)
                val vLon = refLon + (vx / (EARTH_RADIUS * cosRefLat)) * (180.0 / PI)
                Pair(vLat, vLon)
            }

            val avgDbm = cellMeasurements.map { it.dbm }.average().roundToInt()

            HexagonCell(
                q = q,
                r = r,
                centerLat = centerLat,
                centerLon = centerLon,
                vertices = vertices,
                avgDbm = avgDbm,
                measurementCount = cellMeasurements.size,
                measurements = cellMeasurements,
            )
        }
    }

    private fun pointToHexCoord(x: Double, y: Double, radius: Double): Pair<Int, Int> {
        val qFrac = (SQRT_3 / 3.0 * x - 1.0 / 3.0 * y) / radius
        val rFrac = (2.0 / 3.0 * y) / radius

        // Converte axial para cúbico fracionário
        val xCube = qFrac
        val zCube = rFrac
        val yCube = -xCube - zCube

        var rx = xCube.roundToInt()
        var ry = yCube.roundToInt()
        var rz = zCube.roundToInt()

        val xDiff = abs(rx - xCube)
        val yDiff = abs(ry - yCube)
        val zDiff = abs(rz - zCube)

        if (xDiff > yDiff && xDiff > zDiff) {
            rx = -ry - rz
        } else if (yDiff > zDiff) {
            ry = -rx - rz
        } else {
            rz = -rx - ry
        }

        return Pair(rx, rz)
    }

    private fun hexCoordToCenterMeters(q: Int, r: Int, radius: Double): Pair<Double, Double> {
        val x = radius * (SQRT_3 * q + SQRT_3 / 2.0 * r)
        val y = radius * (1.5 * r)
        return Pair(x, y)
    }
}
