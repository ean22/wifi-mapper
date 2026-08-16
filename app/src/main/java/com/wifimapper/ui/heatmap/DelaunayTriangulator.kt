package com.wifimapper.ui.heatmap

import com.wifimapper.data.entity.MeasurementEntity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class TriangulationPoint(
    val latitude: Double,
    val longitude: Double,
    val x: Double,
    val y: Double,
    val dbm: Int,
    val isSuperVertex: Boolean = false,
)

data class Triangle(
    val p1: TriangulationPoint,
    val p2: TriangulationPoint,
    val p3: TriangulationPoint,
) {
    val avgDbm: Int get() = ((p1.dbm + p2.dbm + p3.dbm) / 3.0).roundToInt()

    fun containsVertex(p: TriangulationPoint): Boolean {
        return p == p1 || p == p2 || p == p3
    }

    fun hasSuperVertex(): Boolean {
        return p1.isSuperVertex || p2.isSuperVertex || p3.isSuperVertex
    }
}

private data class Edge(
    val p1: TriangulationPoint,
    val p2: TriangulationPoint,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Edge) return false
        return (p1 == other.p1 && p2 == other.p2) || (p1 == other.p2 && p2 == other.p1)
    }

    override fun hashCode(): Int {
        return p1.hashCode() xor p2.hashCode()
    }
}

object DelaunayTriangulator {
    private const val EARTH_RADIUS = 6378137.0

    fun triangulate(measurements: List<MeasurementEntity>): List<Triangle> {
        if (measurements.isEmpty()) return emptyList()

        val refLat = measurements.map { it.latitude }.average()
        val refLon = measurements.map { it.longitude }.average()
        val cosRefLat = cos(refLat * PI / 180.0).coerceAtLeast(0.0001)

        // Agrupa pontos muito próximos (< 0.05m) para evitar duplicatas e instabilidades
        val metricPointsMap = HashMap<Pair<Long, Long>, MutableList<MeasurementEntity>>()
        for (m in measurements) {
            val dLatRad = (m.latitude - refLat) * PI / 180.0
            val dLonRad = (m.longitude - refLon) * PI / 180.0
            val yM = dLatRad * EARTH_RADIUS
            val xM = dLonRad * EARTH_RADIUS * cosRefLat

            // Quantização em passos de 5cm
            val key = Pair((xM * 20).roundToInt().toLong(), (yM * 20).roundToInt().toLong())
            metricPointsMap.getOrPut(key) { mutableListOf() }.add(m)
        }

        val uniquePoints = metricPointsMap.values.map { list ->
            val m = list.first()
            val dLatRad = (m.latitude - refLat) * PI / 180.0
            val dLonRad = (m.longitude - refLon) * PI / 180.0
            val yM = dLatRad * EARTH_RADIUS
            val xM = dLonRad * EARTH_RADIUS * cosRefLat
            val avgDbm = list.map { it.dbm }.average().roundToInt()

            TriangulationPoint(
                latitude = m.latitude,
                longitude = m.longitude,
                x = xM,
                y = yM,
                dbm = avgDbm,
            )
        }

        if (uniquePoints.size < 3) return emptyList()

        // Bounding box
        val minX = uniquePoints.minOf { it.x }
        val maxX = uniquePoints.maxOf { it.x }
        val minY = uniquePoints.minOf { it.y }
        val maxY = uniquePoints.maxOf { it.y }

        val dx = (maxX - minX).coerceAtLeast(10.0)
        val dy = (maxY - minY).coerceAtLeast(10.0)
        val dMax = dx.coerceAtLeast(dy)
        val midX = (minX + maxX) / 2.0
        val midY = (minY + maxY) / 2.0

        // Cria o super-triângulo que envolve todos os pontos
        val st1 = TriangulationPoint(
            latitude = 0.0,
            longitude = 0.0,
            x = midX - 20 * dMax,
            y = midY - dMax,
            dbm = -70,
            isSuperVertex = true,
        )
        val st2 = TriangulationPoint(
            latitude = 0.0,
            longitude = 0.0,
            x = midX,
            y = midY + 20 * dMax,
            dbm = -70,
            isSuperVertex = true,
        )
        val st3 = TriangulationPoint(
            latitude = 0.0,
            longitude = 0.0,
            x = midX + 20 * dMax,
            y = midY - dMax,
            dbm = -70,
            isSuperVertex = true,
        )

        val triangulation = mutableListOf<Triangle>()
        triangulation.add(Triangle(st1, st2, st3))

        for (point in uniquePoints) {
            val badTriangles = mutableListOf<Triangle>()
            for (triangle in triangulation) {
                if (isInsideCircumcircle(point, triangle)) {
                    badTriangles.add(triangle)
                }
            }

            val polygon = mutableListOf<Edge>()
            for (triangle in badTriangles) {
                val edges = listOf(
                    Edge(triangle.p1, triangle.p2),
                    Edge(triangle.p2, triangle.p3),
                    Edge(triangle.p3, triangle.p1),
                )
                for (edge in edges) {
                    val shared = badTriangles.count { t ->
                        t !== triangle && (
                            Edge(t.p1, t.p2) == edge ||
                            Edge(t.p2, t.p3) == edge ||
                            Edge(t.p3, t.p1) == edge
                        )
                    }
                    if (shared == 0) {
                        polygon.add(edge)
                    }
                }
            }

            triangulation.removeAll(badTriangles)

            for (edge in polygon) {
                triangulation.add(Triangle(edge.p1, edge.p2, point))
            }
        }

        // Remove triângulos conectados aos vértices do super-triângulo
        return triangulation.filterNot { it.hasSuperVertex() }
    }

    private fun isInsideCircumcircle(p: TriangulationPoint, t: Triangle): Boolean {
        val x1 = t.p1.x
        val y1 = t.p1.y
        val x2 = t.p2.x
        val y2 = t.p2.y
        val x3 = t.p3.x
        val y3 = t.p3.y

        val d = 2.0 * (x1 * (y2 - y3) + x2 * (y3 - y1) + x3 * (y1 - y2))
        if (abs(d) < 1e-12) return false

        val ux = ((x1 * x1 + y1 * y1) * (y2 - y3) + (x2 * x2 + y2 * y2) * (y3 - y1) + (x3 * x3 + y3 * y3) * (y1 - y2)) / d
        val uy = ((x1 * x1 + y1 * y1) * (x3 - x2) + (x2 * x2 + y2 * y2) * (x1 - x3) + (x3 * x3 + y3 * y3) * (x2 - x1)) / d

        val radiusSq = (x1 - ux) * (x1 - ux) + (y1 - uy) * (y1 - uy)
        val distSq = (p.x - ux) * (p.x - ux) + (p.y - uy) * (p.y - uy)

        return distSq <= radiusSq + 1e-7
    }
}
