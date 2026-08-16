package com.wifimapper.ui

import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.model.HeatmapVisualizationMode
import com.wifimapper.ui.heatmap.DelaunayTriangulator
import com.wifimapper.ui.heatmap.HexagonGridHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class VisualizationModesTest {

    private fun createMeasurement(
        id: Long = 1L,
        sessionId: Long = 1L,
        pointId: Long = 1L,
        ssid: String = "TestWiFi",
        bssid: String = "00:11:22:33:44:55",
        dbm: Int = -50,
        lat: Double = -23.550520,
        lon: Double = -46.633308,
    ): MeasurementEntity {
        return MeasurementEntity(
            id = id,
            sessionId = sessionId,
            pointId = pointId,
            ssid = ssid,
            bssid = bssid,
            dbm = dbm,
            latitude = lat,
            longitude = lon,
            timestamp = Instant.now(),
        )
    }

    @Test
    fun testVisualizationModesEnum() {
        val modes = HeatmapVisualizationMode.values()
        assertEquals(4, modes.size)
        assertTrue(modes.contains(HeatmapVisualizationMode.HEATMAP_RADIAL))
        assertTrue(modes.contains(HeatmapVisualizationMode.REAL_POINTS))
        assertTrue(modes.contains(HeatmapVisualizationMode.HEXAGON_GRID))
        assertTrue(modes.contains(HeatmapVisualizationMode.TRIANGULATION_SURFACE))
    }

    @Test
    fun testHexagonGridHelper_emptyList() {
        val cells = HexagonGridHelper.computeGrid(emptyList(), hexagonRadiusMeters = 5.0)
        assertTrue(cells.isEmpty())
    }

    @Test
    fun testHexagonGridHelper_aggregationAndAverages() {
        // Três medições no mesmo local ou muito próximas (devem cair no mesmo hexágono)
        val m1 = createMeasurement(id = 1, dbm = -40, lat = -23.550520, lon = -46.633308)
        val m2 = createMeasurement(id = 2, dbm = -50, lat = -23.550521, lon = -46.633309)
        val m3 = createMeasurement(id = 3, dbm = -60, lat = -23.550520, lon = -46.633308)

        val cells = HexagonGridHelper.computeGrid(listOf(m1, m2, m3), hexagonRadiusMeters = 10.0)

        assertEquals(1, cells.size)
        val cell = cells.first()
        assertEquals(3, cell.measurementCount)
        // Média de -40, -50, -60 = -50
        assertEquals(-50, cell.avgDbm)
        assertEquals(6, cell.vertices.size)
    }

    @Test
    fun testHexagonGridHelper_distinctCells() {
        // Duas medições a ~200 metros de distância
        val m1 = createMeasurement(id = 1, dbm = -45, lat = -23.550000, lon = -46.633000)
        val m2 = createMeasurement(id = 2, dbm = -75, lat = -23.552000, lon = -46.633000)

        val cells = HexagonGridHelper.computeGrid(listOf(m1, m2), hexagonRadiusMeters = 5.0)

        assertEquals(2, cells.size)
        assertTrue(cells.any { it.avgDbm == -45 && it.measurementCount == 1 })
        assertTrue(cells.any { it.avgDbm == -75 && it.measurementCount == 1 })
    }

    @Test
    fun testDelaunayTriangulator_lessThanThreePoints() {
        val emptyTriangles = DelaunayTriangulator.triangulate(emptyList())
        assertTrue(emptyTriangles.isEmpty())

        val m1 = createMeasurement(id = 1, lat = -23.5500, lon = -46.6330)
        val m2 = createMeasurement(id = 2, lat = -23.5501, lon = -46.6331)
        val twoPointTriangles = DelaunayTriangulator.triangulate(listOf(m1, m2))
        assertTrue(twoPointTriangles.isEmpty())
    }

    @Test
    fun testDelaunayTriangulator_threePointsSingleTriangle() {
        val m1 = createMeasurement(id = 1, dbm = -40, lat = -23.5500, lon = -46.6330)
        val m2 = createMeasurement(id = 2, dbm = -60, lat = -23.5510, lon = -46.6330)
        val m3 = createMeasurement(id = 3, dbm = -80, lat = -23.5505, lon = -46.6340)

        val triangles = DelaunayTriangulator.triangulate(listOf(m1, m2, m3))

        assertEquals(1, triangles.size)
        val t = triangles.first()
        // Média de -40, -60, -80 = -60
        assertEquals(-60, t.avgDbm)
        assertFalse(t.hasSuperVertex())
    }

    @Test
    fun testDelaunayTriangulator_fourPointsTriangulation() {
        // Quatro pontos formando um quadrilátero (2 triângulos)
        val m1 = createMeasurement(id = 1, dbm = -40, lat = -23.5500, lon = -46.6330)
        val m2 = createMeasurement(id = 2, dbm = -50, lat = -23.5510, lon = -46.6330)
        val m3 = createMeasurement(id = 3, dbm = -60, lat = -23.5510, lon = -46.6340)
        val m4 = createMeasurement(id = 4, dbm = -70, lat = -23.5500, lon = -46.6340)

        val triangles = DelaunayTriangulator.triangulate(listOf(m1, m2, m3, m4))

        assertEquals(2, triangles.size)
        for (t in triangles) {
            assertFalse(t.hasSuperVertex())
        }
    }
}
