package com.wifimapper.ui.heatmap

import com.wifimapper.data.entity.MeasurementEntity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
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
    val isInterpolated: Boolean = false,
    val measurements: List<MeasurementEntity> = emptyList(),
)

object HexagonGridHelper {
    private const val EARTH_RADIUS = 6378137.0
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

        // Agrupa medições reais por coordenadas axiais de hexágono
        val measuredGroups = HashMap<Pair<Int, Int>, MutableList<MeasurementEntity>>()

        // Lista de hexágonos medidos ordenados cronologicamente
        data class MeasuredHexNode(
            val coord: Pair<Int, Int>,
            val dbm: Int,
            val xMeters: Double,
            val yMeters: Double,
        )

        val nodeSequence = mutableListOf<MeasuredHexNode>()

        for (m in measurements) {
            val dLatRad = (m.latitude - refLat) * PI / 180.0
            val dLonRad = (m.longitude - refLon) * PI / 180.0

            val yMeters = dLatRad * EARTH_RADIUS
            val xMeters = dLonRad * EARTH_RADIUS * cosRefLat

            val hexCoord = pointToHexCoord(xMeters, yMeters, safeRadius)
            measuredGroups.getOrPut(hexCoord) { mutableListOf() }.add(m)
            nodeSequence.add(MeasuredHexNode(hexCoord, m.dbm, xMeters, yMeters))
        }

        // Mapa de valores médios dos hexágonos diretamente medidos
        val measuredAvgDbm = HashMap<Pair<Int, Int>, Int>()
        for ((coord, list) in measuredGroups) {
            measuredAvgDbm[coord] = list.map { it.dbm }.average().roundToInt()
        }

        // Mapa para acumular valores de interpolação em hexágonos intermediários
        val interpolatedDbmMap = HashMap<Pair<Int, Int>, MutableList<Double>>()

        // Interpolação ao longo da sequência de medições e conexões de proximidade
        val uniqueMeasuredCoords = measuredAvgDbm.keys.toList()

        // 1. Interpolação ao longo dos pontos sequenciais consecutivos
        for (i in 0 until nodeSequence.size - 1) {
            val n1 = nodeSequence[i]
            val n2 = nodeSequence[i + 1]
            interpolateBetweenHexes(
                coord1 = n1.coord,
                dbm1 = measuredAvgDbm[n1.coord] ?: n1.dbm,
                coord2 = n2.coord,
                dbm2 = measuredAvgDbm[n2.coord] ?: n2.dbm,
                measuredCoords = measuredAvgDbm.keys,
                interpolatedMap = interpolatedDbmMap,
            )
        }

        // 2. Interpolação entre pares de hexágonos medidos próximos (até 150m) para preenchimento de área
        for (i in uniqueMeasuredCoords.indices) {
            for (j in (i + 1) until uniqueMeasuredCoords.size) {
                val c1 = uniqueMeasuredCoords[i]
                val c2 = uniqueMeasuredCoords[j]
                val distHex = hexDistance(c1, c2)
                // Se a distância for razoável (ex: até 25 hexágonos de distância), interpola o degradê
                if (distHex in 2..25) {
                    val dbm1 = measuredAvgDbm[c1] ?: -70
                    val dbm2 = measuredAvgDbm[c2] ?: -70
                    interpolateBetweenHexes(
                        coord1 = c1,
                        dbm1 = dbm1,
                        coord2 = c2,
                        dbm2 = dbm2,
                        measuredCoords = measuredAvgDbm.keys,
                        interpolatedMap = interpolatedDbmMap,
                    )
                }
            }
        }

        // Monta o conjunto final de todas as células (medidas + interpoladas)
        val allCoords = HashSet<Pair<Int, Int>>()
        allCoords.addAll(measuredAvgDbm.keys)
        allCoords.addAll(interpolatedDbmMap.keys)

        return allCoords.map { coord ->
            val (q, r) = coord
            val isMeasured = measuredGroups.containsKey(coord)

            val finalDbm = if (isMeasured) {
                measuredAvgDbm[coord] ?: -70
            } else {
                val interpolatedList = interpolatedDbmMap[coord] ?: listOf(-70.0)
                interpolatedList.average().roundToInt()
            }

            val cellMeasurements = measuredGroups[coord] ?: emptyList()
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

            HexagonCell(
                q = q,
                r = r,
                centerLat = centerLat,
                centerLon = centerLon,
                vertices = vertices,
                avgDbm = finalDbm,
                measurementCount = cellMeasurements.size,
                isInterpolated = !isMeasured,
                measurements = cellMeasurements,
            )
        }
    }

    private fun interpolateBetweenHexes(
        coord1: Pair<Int, Int>,
        dbm1: Int,
        coord2: Pair<Int, Int>,
        dbm2: Int,
        measuredCoords: Set<Pair<Int, Int>>,
        interpolatedMap: HashMap<Pair<Int, Int>, MutableList<Double>>,
    ) {
        val (q1, r1) = coord1
        val (q2, r2) = coord2

        val (x1, y1, z1) = axialToCube(q1, r1)
        val (x2, y2, z2) = axialToCube(q2, r2)

        val distance = max(abs(x1 - x2), max(abs(y1 - y2), abs(z1 - z2)))
        if (distance <= 1) return // Adjacentes ou mesmo ponto, não há hexágonos intermediários

        for (step in 1 until distance) {
            val t = step.toDouble() / distance.toDouble()

            // Linha hexagonal com leve nudge para evitar ambiguidades em arestas
            val cx = lerp(x1.toDouble(), x2.toDouble(), t) + 1e-6
            val cy = lerp(y1.toDouble(), y2.toDouble(), t) + 1e-6
            val cz = lerp(z1.toDouble(), z2.toDouble(), t) - 2e-6

            val (rx, _, rz) = roundCube(cx, cy, cz)
            val intermediateCoord = Pair(rx, rz)

            // Se este hexágono intermediário não for um dos pontos medidos diretamente, recebe o valor interpolado
            if (!measuredCoords.contains(intermediateCoord)) {
                val interpolatedVal = dbm1 + t * (dbm2 - dbm1)
                interpolatedMap.getOrPut(intermediateCoord) { mutableListOf() }.add(interpolatedVal)
            }
        }
    }

    private fun lerp(a: Double, b: Double, t: Double): Double = a + t * (b - a)

    private fun axialToCube(q: Int, r: Int): Triple<Int, Int, Int> {
        val x = q
        val z = r
        val y = -x - z
        return Triple(x, y, z)
    }

    private fun roundCube(x: Double, y: Double, z: Double): Triple<Int, Int, Int> {
        var rx = x.roundToInt()
        var ry = y.roundToInt()
        var rz = z.roundToInt()

        val xDiff = abs(rx - x)
        val yDiff = abs(ry - y)
        val zDiff = abs(rz - z)

        if (xDiff > yDiff && xDiff > zDiff) {
            rx = -ry - rz
        } else if (yDiff > zDiff) {
            ry = -rx - rz
        } else {
            rz = -rx - ry
        }

        return Triple(rx, ry, rz)
    }

    private fun hexDistance(c1: Pair<Int, Int>, c2: Pair<Int, Int>): Int {
        val (x1, y1, z1) = axialToCube(c1.first, c1.second)
        val (x2, y2, z2) = axialToCube(c2.first, c2.second)
        return max(abs(x1 - x2), max(abs(y1 - y2), abs(z1 - z2)))
    }

    private fun pointToHexCoord(x: Double, y: Double, radius: Double): Pair<Int, Int> {
        val qFrac = (SQRT_3 / 3.0 * x - 1.0 / 3.0 * y) / radius
        val rFrac = (2.0 / 3.0 * y) / radius
        val cube = roundCube(qFrac, -qFrac - rFrac, rFrac)
        return Pair(cube.first, cube.third)
    }

    private fun hexCoordToCenterMeters(q: Int, r: Int, radius: Double): Pair<Double, Double> {
        val x = radius * (SQRT_3 * q + SQRT_3 / 2.0 * r)
        val y = radius * (1.5 * r)
        return Pair(x, y)
    }
}
