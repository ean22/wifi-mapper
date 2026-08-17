package com.wifimapper.ui.heatmap

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.HeatmapVisualizationMode
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay

data class HeatmapLayerData(
    val ssid: String,
    val measurements: List<MeasurementEntity>,
    val opacityPercent: Int = 70,
    val isVisible: Boolean = true,
)

class HeatmapOverlay(
    private val layers: List<HeatmapLayerData>,
    private val thresholds: DbmThresholds = DbmThresholds(),
    private val mode: HeatmapVisualizationMode = HeatmapVisualizationMode.HEATMAP_RADIAL,
    private val hexagonRadiusMeters: Double = 5.0,
    private val showHexagonLabels: Boolean = true,
) : Overlay() {

    private val screenPoint = Point()
    private val p1Screen = Point()
    private val p2Screen = Point()
    private val p3Screen = Point()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val textOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        style = Paint.Style.STROKE
        color = Color.BLACK
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return

        val projection = mapView.projection ?: return
        val density = mapView.context.resources.displayMetrics.density

        for (layer in layers) {
            if (!layer.isVisible || layer.measurements.isEmpty()) continue

            val alphaRatio = (layer.opacityPercent / 100f).coerceIn(0.1f, 1.0f)

            when (mode) {
                HeatmapVisualizationMode.HEATMAP_RADIAL -> {
                    drawHeatmapRadial(canvas, mapView, layer, alphaRatio, density)
                }
                HeatmapVisualizationMode.REAL_POINTS -> {
                    drawRealPoints(canvas, mapView, layer, alphaRatio, density)
                }
                HeatmapVisualizationMode.HEXAGON_GRID -> {
                    drawHexagonGrid(canvas, mapView, layer, alphaRatio, density)
                }
                HeatmapVisualizationMode.TRIANGULATION_SURFACE -> {
                    drawTriangulatedSurface(canvas, mapView, layer, alphaRatio, density)
                }
            }
        }
    }

    private fun drawHeatmapRadial(
        canvas: Canvas,
        mapView: MapView,
        layer: HeatmapLayerData,
        alphaRatio: Float,
        density: Float,
    ) {
        val projection = mapView.projection ?: return
        val baseRadiusPx = 45f * density

        for (m in layer.measurements) {
            val geoPoint = GeoPoint(m.latitude, m.longitude)
            projection.toPixels(geoPoint, screenPoint)

            val x = screenPoint.x.toFloat()
            val y = screenPoint.y.toFloat()

            if (x < -baseRadiusPx * 2 || x > canvas.width + baseRadiusPx * 2 ||
                y < -baseRadiusPx * 2 || y > canvas.height + baseRadiusPx * 2
            ) {
                continue
            }

            val intensity = thresholds.normalizeSignalIntensity(m.dbm)
            val radius = baseRadiusPx * (0.75f + 0.5f * intensity)
            val centerAlpha = (220 * alphaRatio * (0.6f + 0.4f * intensity)).toInt().coerceIn(10, 255)
            val midAlpha = (110 * alphaRatio * intensity).toInt().coerceIn(0, 255)

            val centerColor = thresholds.getArgbColor(m.dbm, alpha = centerAlpha)
            val midColor = thresholds.getArgbColor(m.dbm, alpha = midAlpha)
            val edgeColor = thresholds.getArgbColor(m.dbm, alpha = 0)

            fillPaint.shader = RadialGradient(
                x,
                y,
                radius,
                intArrayOf(centerColor, midColor, edgeColor),
                floatArrayOf(0.0f, 0.55f, 1.0f),
                Shader.TileMode.CLAMP,
            )

            canvas.drawCircle(x, y, radius, fillPaint)
        }
        fillPaint.shader = null
    }

    private fun drawRealPoints(
        canvas: Canvas,
        mapView: MapView,
        layer: HeatmapLayerData,
        alphaRatio: Float,
        density: Float,
    ) {
        val projection = mapView.projection ?: return
        val pointRadius = 14f * density
        val strokeWidth = 2f * density
        val textSize = 11f * density

        textPaint.textSize = textSize
        textOutlinePaint.textSize = textSize
        textOutlinePaint.strokeWidth = 3f * density
        strokePaint.strokeWidth = strokeWidth

        val alphaInt = (255 * alphaRatio).toInt().coerceIn(20, 255)

        for (m in layer.measurements) {
            val geoPoint = GeoPoint(m.latitude, m.longitude)
            projection.toPixels(geoPoint, screenPoint)

            val x = screenPoint.x.toFloat()
            val y = screenPoint.y.toFloat()

            if (x < -50 || x > canvas.width + 50 || y < -50 || y > canvas.height + 50) continue

            val fillColor = thresholds.getArgbColor(m.dbm, alpha = alphaInt)
            fillPaint.color = fillColor
            canvas.drawCircle(x, y, pointRadius, fillPaint)

            // Borda branca com opacidade para contraste
            strokePaint.color = Color.argb((220 * alphaRatio).toInt(), 255, 255, 255)
            canvas.drawCircle(x, y, pointRadius, strokePaint)

            // Texto do valor de dBm
            val text = "${m.dbm}"
            val textY = y + (textSize * 0.35f)

            textOutlinePaint.alpha = (200 * alphaRatio).toInt()
            canvas.drawText(text, x, textY, textOutlinePaint)

            textPaint.color = Color.WHITE
            textPaint.alpha = alphaInt
            canvas.drawText(text, x, textY, textPaint)
        }
    }

    private fun drawHexagonGrid(
        canvas: Canvas,
        mapView: MapView,
        layer: HeatmapLayerData,
        alphaRatio: Float,
        density: Float,
    ) {
        val projection = mapView.projection ?: return
        val cells = HexagonGridHelper.computeGrid(layer.measurements, hexagonRadiusMeters)

        val alphaInt = (200 * alphaRatio).toInt().coerceIn(20, 255)
        val strokeAlpha = (160 * alphaRatio).toInt().coerceIn(10, 255)
        val path = Path()

        val textSize = 10f * density
        textPaint.textSize = textSize
        textOutlinePaint.textSize = textSize
        textOutlinePaint.strokeWidth = 2.5f * density

        strokePaint.strokeWidth = 1.5f * density

        for (cell in cells) {
            if (cell.vertices.size < 6) continue

            path.reset()
            var isAnyVisible = false

            for (i in cell.vertices.indices) {
                val v = cell.vertices[i]
                projection.toPixels(GeoPoint(v.first, v.second), screenPoint)

                val x = screenPoint.x.toFloat()
                val y = screenPoint.y.toFloat()

                if (x >= 0 && x <= canvas.width && y >= 0 && y <= canvas.height) {
                    isAnyVisible = true
                }

                if (i == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }
            path.close()

            if (!isAnyVisible) continue

            // Preenche o hexágono
            fillPaint.color = thresholds.getArgbColor(cell.avgDbm, alpha = if (cell.isInterpolated) (alphaInt * 0.85f).toInt() else alphaInt)
            canvas.drawPath(path, fillPaint)

            // Borda do hexágono
            strokePaint.color = if (cell.isInterpolated) {
                Color.argb((strokeAlpha * 0.7f).toInt(), 255, 255, 255)
            } else {
                Color.argb(strokeAlpha, 255, 255, 255)
            }
            canvas.drawPath(path, strokePaint)

            // Rótulo de dBm médio no centro do hexágono (se habilitado)
            if (showHexagonLabels) {
                projection.toPixels(GeoPoint(cell.centerLat, cell.centerLon), screenPoint)
                val cx = screenPoint.x.toFloat()
                val cy = screenPoint.y.toFloat()

                val text = "${cell.avgDbm} dBm"
                val textY = cy + (textSize * 0.35f)

                textOutlinePaint.alpha = (180 * alphaRatio).toInt()
                canvas.drawText(text, cx, textY, textOutlinePaint)

                textPaint.color = Color.WHITE
                textPaint.alpha = alphaInt
                canvas.drawText(text, cx, textY, textPaint)
            }
        }
    }

    private fun drawTriangulatedSurface(
        canvas: Canvas,
        mapView: MapView,
        layer: HeatmapLayerData,
        alphaRatio: Float,
        density: Float,
    ) {
        val projection = mapView.projection ?: return
        val triangles = DelaunayTriangulator.triangulate(layer.measurements)

        val alphaInt = (180 * alphaRatio).toInt().coerceIn(20, 255)
        val strokeAlpha = (140 * alphaRatio).toInt().coerceIn(10, 255)
        val path = Path()

        strokePaint.strokeWidth = 1.2f * density

        for (triangle in triangles) {
            projection.toPixels(GeoPoint(triangle.p1.latitude, triangle.p1.longitude), p1Screen)
            projection.toPixels(GeoPoint(triangle.p2.latitude, triangle.p2.longitude), p2Screen)
            projection.toPixels(GeoPoint(triangle.p3.latitude, triangle.p3.longitude), p3Screen)

            val x1 = p1Screen.x.toFloat()
            val y1 = p1Screen.y.toFloat()
            val x2 = p2Screen.x.toFloat()
            val y2 = p2Screen.y.toFloat()
            val x3 = p3Screen.x.toFloat()
            val y3 = p3Screen.y.toFloat()

            // Verifica visibilidade básica do triângulo na tela
            val minX = minOf(x1, x2, x3)
            val maxX = maxOf(x1, x2, x3)
            val minY = minOf(y1, y2, y3)
            val maxY = maxOf(y1, y2, y3)

            if (maxX < 0 || minX > canvas.width || maxY < 0 || minY > canvas.height) {
                continue
            }

            path.reset()
            path.moveTo(x1, y1)
            path.lineTo(x2, y2)
            path.lineTo(x3, y3)
            path.close()

            // Preenche o triângulo com a cor do dBm médio dos vértices
            fillPaint.color = thresholds.getArgbColor(triangle.avgDbm, alpha = alphaInt)
            canvas.drawPath(path, fillPaint)

            // Borda do triângulo
            strokePaint.color = Color.argb(strokeAlpha, 255, 255, 255)
            canvas.drawPath(path, strokePaint)
        }

        // Desenha os pontos dos vértices discretos sobre a malha
        val vertexRadius = 4f * density
        for (m in layer.measurements) {
            projection.toPixels(GeoPoint(m.latitude, m.longitude), screenPoint)
            val vx = screenPoint.x.toFloat()
            val vy = screenPoint.y.toFloat()

            if (vx < 0 || vx > canvas.width || vy < 0 || vy > canvas.height) continue

            fillPaint.color = thresholds.getArgbColor(m.dbm, alpha = (240 * alphaRatio).toInt())
            canvas.drawCircle(vx, vy, vertexRadius, fillPaint)

            strokePaint.color = Color.WHITE
            canvas.drawCircle(vx, vy, vertexRadius, strokePaint)
        }
    }
}
