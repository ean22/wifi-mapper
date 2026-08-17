package com.wifimapper.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.HeatmapSettings
import com.wifimapper.model.HeatmapVisualizationMode
import com.wifimapper.model.SignalGrade
import com.wifimapper.ui.heatmap.DelaunayTriangulator
import com.wifimapper.ui.heatmap.HexagonGridHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

enum class PdfExportMode {
    ONE_PAGE_PER_NETWORK, // Uma página separada por rede selecionada (Padrão)
    OVERLAID_ALL_IN_ONE, // Um PDF com todas as redes selecionadas sobrepostas
}

data class PdfExportConfig(
    val exportMode: PdfExportMode = PdfExportMode.ONE_PAGE_PER_NETWORK,
    val selectedSsids: Set<String> = emptySet(),
    val visualizationMode: HeatmapVisualizationMode = HeatmapSettings.defaultVisualizationMode,
    val hexagonRadiusMeters: Double = HeatmapSettings.hexagonRadiusMeters,
    val showHexagonLabels: Boolean = HeatmapSettings.showHexagonLabels,
    val includeLegend: Boolean = true,
    val includeStats: Boolean = true,
    val thresholds: DbmThresholds = DbmThresholds(),
)

object PdfExporter {

    private val timeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

    suspend fun generatePdfFile(
        context: Context,
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
        config: PdfExportConfig,
    ): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val sanitizedName = session.name.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
        val file = File(exportDir, "mapa_${sanitizedName}_${System.currentTimeMillis()}.pdf")

        val pdfDocument = PdfDocument()
        val pageWidth = 595 // A4 standard width in points (72 dpi)
        val pageHeight = 842 // A4 standard height in points

        val relevantMeasurements = measurements.filter { config.selectedSsids.contains(it.ssid) }
        val groupedBySsid = relevantMeasurements.groupBy { it.ssid }
        val orderedSsids = config.selectedSsids.filter { groupedBySsid.containsKey(it) }

        if (config.exportMode == PdfExportMode.OVERLAID_ALL_IN_ONE || orderedSsids.isEmpty()) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            drawPdfPage(
                context = context,
                canvas = page.canvas,
                width = pageWidth,
                height = pageHeight,
                session = session,
                pageTitle = "Mapa de Cobertura Sobreposto",
                subtitle = "${orderedSsids.size} redes selecionadas • Modo: ${config.visualizationMode.title}",
                measurementsToRender = relevantMeasurements,
                config = config,
                pageIndex = 1,
                totalPages = 1,
                networkSsid = if (orderedSsids.size == 1) orderedSsids.first() else null,
            )
            pdfDocument.finishPage(page)
        } else {
            // Modo Padrão: Uma página separada por rede selecionada (cada qual com header, legenda, estatísticas e footer)
            val totalPages = orderedSsids.size
            orderedSsids.forEachIndexed { index, ssid ->
                val pageIndex = index + 1
                val networkMeasurements = groupedBySsid[ssid] ?: emptyList()

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex).create()
                val page = pdfDocument.startPage(pageInfo)
                drawPdfPage(
                    context = context,
                    canvas = page.canvas,
                    width = pageWidth,
                    height = pageHeight,
                    session = session,
                    pageTitle = "Cobertura da Rede: $ssid",
                    subtitle = "SSID: $ssid • ${networkMeasurements.size} medições • Modo: ${config.visualizationMode.title}",
                    measurementsToRender = networkMeasurements,
                    config = config,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    networkSsid = ssid,
                )
                pdfDocument.finishPage(page)
            }
        }

        FileOutputStream(file).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()

        file
    }

    suspend fun exportAndSharePdf(
        context: Context,
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
        config: PdfExportConfig,
    ) {
        val file = generatePdfFile(context, session, measurements, config)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Mapa Wi-Fi - ${session.name}")
            putExtra(Intent.EXTRA_TEXT, "Relatório e mapa de calor da sessão \"${session.name}\" gerado com mapa de fundo.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(intent, "Compartilhar Mapa em PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawPdfPage(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        session: SessionEntity,
        pageTitle: String,
        subtitle: String,
        measurementsToRender: List<MeasurementEntity>,
        config: PdfExportConfig,
        pageIndex: Int,
        totalPages: Int,
        networkSsid: String?,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Fundo da Página (Branco)
        fillPaint.color = Color.WHITE
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)

        // 1. Cabeçalho Superior
        fillPaint.color = Color.rgb(24, 43, 73) // Azul escuro corporativo
        canvas.drawRect(0f, 0f, width.toFloat(), 64f, fillPaint)

        paint.color = Color.WHITE
        paint.textSize = 15f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("WiFi Mapper — Relatório de Cobertura", 24f, 26f, paint)

        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        val networkHeaderLabel = if (networkSsid != null) "Rede: $networkSsid • " else ""
        canvas.drawText("${networkHeaderLabel}Sessão: ${session.name} • Gerado em: ${timeFormatter.format(java.time.Instant.now())}", 24f, 44f, paint)

        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Página $pageIndex de $totalPages", (width - 24).toFloat(), 36f, paint)
        paint.textAlign = Paint.Align.LEFT

        // 2. Título da Seção com nome da rede
        paint.color = Color.rgb(26, 35, 126)
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(pageTitle, 24f, 84f, paint)

        paint.color = Color.rgb(100, 100, 100)
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(subtitle, 24f, 98f, paint)

        // 3. Retângulo da Área do Mapa
        val mapLeft = 24f
        val mapTop = 108f
        val mapWidth = (width - 48).toFloat()
        val mapHeight = 440f
        val mapRect = RectF(mapLeft, mapTop, mapLeft + mapWidth, mapTop + mapHeight)

        // Renderiza o mapa de fundo OpenStreetMap e as layers de medição
        drawMapWithOsmBackground(
            context = context,
            canvas = canvas,
            mapRect = mapRect,
            measurements = measurementsToRender,
            config = config,
        )

        // Borda elegante ao redor do mapa
        strokePaint.color = Color.rgb(180, 195, 215)
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(mapRect, 6f, 6f, strokePaint)

        // 4. Painel de Estatísticas da Rede
        var currentY = mapRect.bottom + 14f

        if (config.includeStats) {
            val statsRect = RectF(24f, currentY, (width - 24).toFloat(), currentY + 68f)
            fillPaint.color = Color.rgb(248, 249, 250)
            canvas.drawRoundRect(statsRect, 6f, 6f, fillPaint)
            strokePaint.color = Color.rgb(225, 230, 238)
            canvas.drawRoundRect(statsRect, 6f, 6f, strokePaint)

            val minDbm = measurementsToRender.minOfOrNull { it.dbm } ?: 0
            val maxDbm = measurementsToRender.maxOfOrNull { it.dbm } ?: 0
            val avgDbm = if (measurementsToRender.isNotEmpty()) measurementsToRender.map { it.dbm }.average().toInt() else 0
            val uniqueAps = measurementsToRender.mapNotNull { it.bssid }.distinct().size

            paint.color = Color.rgb(40, 40, 40)
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val statsTitle = if (networkSsid != null) "ESTATÍSTICAS DA REDE: $networkSsid" else "ESTATÍSTICAS DA ÁREA"
            canvas.drawText(statsTitle, 36f, currentY + 18f, paint)

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 9f
            canvas.drawText("Pontos medidos: ${measurementsToRender.size}", 36f, currentY + 36f, paint)
            canvas.drawText("Access Points: $uniqueAps BSSIDs", 36f, currentY + 52f, paint)

            canvas.drawText("Melhor Sinal: $maxDbm dBm", 210f, currentY + 36f, paint)
            canvas.drawText("Pior Sinal: $minDbm dBm", 210f, currentY + 52f, paint)

            canvas.drawText("Sinal Médio: $avgDbm dBm", 380f, currentY + 36f, paint)
            val grade = config.thresholds.classify(avgDbm)
            paint.color = Color.rgb(grade.red, grade.green, grade.blue)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Qualidade: ${grade.label}", 380f, currentY + 52f, paint)

            currentY = statsRect.bottom + 12f
        }

        // 5. Legenda de Classes dBm (Etapa 13)
        if (config.includeLegend) {
            paint.color = Color.rgb(50, 50, 50)
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("LEGENDA DE INTENSIDADE DE SINAL (dBm)", 24f, currentY + 12f, paint)

            val legendY = currentY + 22f
            val itemWidth = (width - 48) / 5f

            SignalGrade.values().forEachIndexed { i, grade ->
                val lx = 24f + (i * itemWidth)

                fillPaint.color = Color.rgb(grade.red, grade.green, grade.blue)
                canvas.drawCircle(lx + 6f, legendY + 8f, 5f, fillPaint)

                paint.color = Color.rgb(40, 40, 40)
                paint.textSize = 8.5f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(grade.label, lx + 16f, legendY + 7f, paint)

                paint.color = Color.rgb(110, 110, 110)
                paint.textSize = 7.5f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                canvas.drawText(grade.rangeDescription, lx + 16f, legendY + 17f, paint)
            }
        }

        // 6. Rodapé da Página
        paint.color = Color.rgb(150, 150, 150)
        paint.textSize = 8f
        paint.textAlign = Paint.Align.CENTER
        val footerText = if (networkSsid != null) {
            "WiFi Mapper • Rede: $networkSsid • Página $pageIndex de $totalPages"
        } else {
            "WiFi Mapper Android • Relatório Geral • Página $pageIndex de $totalPages"
        }
        canvas.drawText(footerText, (width / 2).toFloat(), (height - 18).toFloat(), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawMapWithOsmBackground(
        context: Context,
        canvas: Canvas,
        mapRect: RectF,
        measurements: List<MeasurementEntity>,
        config: PdfExportConfig,
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Fundo base do mapa
        fillPaint.color = Color.rgb(242, 239, 233) // Cor suave típica de mapa
        canvas.drawRoundRect(mapRect, 6f, 6f, fillPaint)

        if (measurements.isEmpty()) return

        val minLat = measurements.minOf { it.latitude }
        val maxLat = measurements.maxOf { it.latitude }
        val minLon = measurements.minOf { it.longitude }
        val maxLon = measurements.maxOf { it.longitude }

        // Margem de 20% ao redor dos pontos
        val latSpan = max(0.0002, maxLat - minLat)
        val lonSpan = max(0.0002, maxLon - minLon)
        val latMargin = latSpan * 0.20
        val lonMargin = lonSpan * 0.20

        val boundedMinLat = minLat - latMargin
        val boundedMaxLat = maxLat + latMargin
        val boundedMinLon = minLon - lonMargin
        val boundedMaxLon = maxLon + lonMargin

        // Salva o estado do canvas e aplica clip ao retângulo do mapa
        canvas.save()
        canvas.clipRect(mapRect)

        // 1. Tenta carregar e desenhar os tiles do OpenStreetMap no fundo
        val zoom = calculateOsmZoom(boundedMinLat, boundedMaxLat, boundedMinLon, boundedMaxLon, mapRect.width(), mapRect.height())
        drawOsmTiles(context, canvas, mapRect, boundedMinLat, boundedMaxLat, boundedMinLon, boundedMaxLon, zoom)

        // Funções de projeção geográfica para coordenadas de tela do PDF
        fun projectX(lon: Double): Float {
            val ratio = (lon - boundedMinLon) / (boundedMaxLon - boundedMinLon)
            return (mapRect.left + ratio * mapRect.width()).toFloat()
        }

        fun projectY(lat: Double): Float {
            val ratio = (boundedMaxLat - lat) / (boundedMaxLat - boundedMinLat)
            return (mapRect.top + ratio * mapRect.height()).toFloat()
        }

        // 2. Renderiza a camada de medição no modo selecionado
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.BLACK
        }

        when (config.visualizationMode) {
            HeatmapVisualizationMode.HEATMAP_RADIAL -> {
                val baseRadius = 32f
                for (m in measurements) {
                    val px = projectX(m.longitude)
                    val py = projectY(m.latitude)
                    val intensity = config.thresholds.normalizeSignalIntensity(m.dbm)
                    val radius = baseRadius * (0.75f + 0.5f * intensity)

                    val c1 = config.thresholds.getArgbColor(m.dbm, alpha = 190)
                    val c2 = config.thresholds.getArgbColor(m.dbm, alpha = 90)
                    val c3 = config.thresholds.getArgbColor(m.dbm, alpha = 0)

                    fillPaint.shader = RadialGradient(
                        px,
                        py,
                        radius,
                        intArrayOf(c1, c2, c3),
                        floatArrayOf(0.0f, 0.55f, 1.0f),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(px, py, radius, fillPaint)
                }
                fillPaint.shader = null
            }

            HeatmapVisualizationMode.REAL_POINTS -> {
                for (m in measurements) {
                    val px = projectX(m.longitude)
                    val py = projectY(m.latitude)

                    fillPaint.color = config.thresholds.getArgbColor(m.dbm, alpha = 230)
                    canvas.drawCircle(px, py, 10f, fillPaint)

                    strokePaint.color = Color.WHITE
                    strokePaint.strokeWidth = 1.5f
                    canvas.drawCircle(px, py, 10f, strokePaint)

                    textOutlinePaint.alpha = 200
                    canvas.drawText("${m.dbm}", px, py + 3.5f, textOutlinePaint)

                    textPaint.color = Color.WHITE
                    canvas.drawText("${m.dbm}", px, py + 3.5f, textPaint)
                }
            }

            HeatmapVisualizationMode.HEXAGON_GRID -> {
                val cells = HexagonGridHelper.computeGrid(measurements, config.hexagonRadiusMeters)
                val path = Path()

                for (cell in cells) {
                    path.reset()
                    for (i in cell.vertices.indices) {
                        val v = cell.vertices[i]
                        val vx = projectX(v.second)
                        val vy = projectY(v.first)
                        if (i == 0) path.moveTo(vx, vy) else path.lineTo(vx, vy)
                    }
                    path.close()

                    // Preenchimento com cor de intensidade
                    fillPaint.color = config.thresholds.getArgbColor(cell.avgDbm, alpha = if (cell.isInterpolated) 160 else 220)
                    canvas.drawPath(path, fillPaint)

                    // Borda do hexágono
                    strokePaint.color = Color.argb(if (cell.isInterpolated) 120 else 180, 255, 255, 255)
                    strokePaint.strokeWidth = if (cell.isInterpolated) 0.8f else 1.5f
                    canvas.drawPath(path, strokePaint)

                    // Legenda interna dentro do hexágono (se ativada pelo usuário)
                    if (config.showHexagonLabels) {
                        val cx = projectX(cell.centerLon)
                        val cy = projectY(cell.centerLat)

                        val text = "${cell.avgDbm}"
                        textOutlinePaint.alpha = 180
                        canvas.drawText(text, cx, cy + 3f, textOutlinePaint)

                        textPaint.color = Color.WHITE
                        canvas.drawText(text, cx, cy + 3f, textPaint)
                    }
                }
            }

            HeatmapVisualizationMode.TRIANGULATION_SURFACE -> {
                val triangles = DelaunayTriangulator.triangulate(measurements)
                val path = Path()

                for (t in triangles) {
                    val x1 = projectX(t.p1.longitude)
                    val y1 = projectY(t.p1.latitude)
                    val x2 = projectX(t.p2.longitude)
                    val y2 = projectY(t.p2.latitude)
                    val x3 = projectX(t.p3.longitude)
                    val y3 = projectY(t.p3.latitude)

                    path.reset()
                    path.moveTo(x1, y1)
                    path.lineTo(x2, y2)
                    path.lineTo(x3, y3)
                    path.close()

                    fillPaint.color = config.thresholds.getArgbColor(t.avgDbm, alpha = 175)
                    canvas.drawPath(path, fillPaint)

                    strokePaint.color = Color.argb(140, 255, 255, 255)
                    strokePaint.strokeWidth = 1f
                    canvas.drawPath(path, strokePaint)
                }

                // Vértices medidos
                for (m in measurements) {
                    val px = projectX(m.longitude)
                    val py = projectY(m.latitude)
                    fillPaint.color = config.thresholds.getArgbColor(m.dbm, alpha = 240)
                    canvas.drawCircle(px, py, 3.5f, fillPaint)
                    strokePaint.color = Color.WHITE
                    strokePaint.strokeWidth = 1f
                    canvas.drawCircle(px, py, 3.5f, strokePaint)
                }
            }
        }

        canvas.restore()
    }

    private fun calculateOsmZoom(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        widthPx: Float,
        heightPx: Float,
    ): Int {
        val latFraction = (maxLat - minLat) / 180.0
        val lonFraction = (maxLon - minLon) / 360.0

        val latZoom = floor(ln(heightPx / 256.0 / latFraction) / ln(2.0)).toInt()
        val lonZoom = floor(ln(widthPx / 256.0 / lonFraction) / ln(2.0)).toInt()

        return min(latZoom, lonZoom).coerceIn(14, 18)
    }

    private fun drawOsmTiles(
        context: Context,
        canvas: Canvas,
        mapRect: RectF,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        zoom: Int,
    ) {
        val n = 2.0.pow(zoom.toDouble())

        fun lonToTileX(lon: Double): Int = floor((lon + 180.0) / 360.0 * n).toInt()
        fun latToTileY(lat: Double): Int {
            val latRad = lat * PI / 180.0
            return floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
        }

        fun tileXToLon(x: Int): Double = x / n * 360.0 - 180.0
        fun tileYToLat(y: Int): Double {
            val latRad = kotlin.math.atan(kotlin.math.sinh(PI * (1.0 - 2.0 * y / n)))
            return latRad * 180.0 / PI
        }

        val tileMinX = lonToTileX(minLon)
        val tileMaxX = lonToTileX(maxLon)
        val tileMinY = latToTileY(maxLat)
        val tileMaxY = latToTileY(minLat)

        val tileCacheDir = File(context.cacheDir, "osmdroid/tiles").apply { mkdirs() }
        val tilePaint = Paint(Paint.FILTER_BITMAP_FLAG)

        // Limita a quantidade máxima de tiles para evitar travamentos
        if ((tileMaxX - tileMinX + 1) * (tileMaxY - tileMinY + 1) > 25) {
            drawFallbackGrid(canvas, mapRect)
            return
        }

        var anyTileDrawn = false

        for (tx in tileMinX..tileMaxX) {
            for (ty in tileMinY..tileMaxY) {
                val tileBitmap = loadTileBitmap(tx, ty, zoom, tileCacheDir) ?: continue

                val tMinLon = tileXToLon(tx)
                val tMaxLon = tileXToLon(tx + 1)
                val tMaxLat = tileYToLat(ty)
                val tMinLat = tileYToLat(ty + 1)

                val leftRatio = (tMinLon - minLon) / (maxLon - minLon)
                val rightRatio = (tMaxLon - minLon) / (maxLon - minLon)
                val topRatio = (maxLat - tMaxLat) / (maxLat - minLat)
                val bottomRatio = (maxLat - tMinLat) / (maxLat - minLat)

                val dstLeft = (mapRect.left + leftRatio * mapRect.width()).toFloat()
                val dstRight = (mapRect.left + rightRatio * mapRect.width()).toFloat()
                val dstTop = (mapRect.top + topRatio * mapRect.height()).toFloat()
                val dstBottom = (mapRect.top + bottomRatio * mapRect.height()).toFloat()

                val dstRect = RectF(dstLeft, dstTop, dstRight, dstBottom)
                canvas.drawBitmap(tileBitmap, null, dstRect, tilePaint)
                anyTileDrawn = true
            }
        }

        if (!anyTileDrawn) {
            drawFallbackGrid(canvas, mapRect)
        }
    }

    private fun loadTileBitmap(tx: Int, ty: Int, zoom: Int, cacheDir: File): Bitmap? {
        val cachedFile = File(cacheDir, "$zoom/$tx/$ty.png")
        if (cachedFile.exists() && cachedFile.length() > 0) {
            return BitmapFactory.decodeFile(cachedFile.absolutePath)
        }

        return try {
            val urlString = "https://tile.openstreetmap.org/$zoom/$tx/$ty.png"
            val url = URL(urlString)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "WiFiMapper-Android/1.0 (Mobile App; OpenStreetMap Export)")
                connectTimeout = 3000
                readTimeout = 3000
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val bytes = connection.inputStream.use { it.readBytes() }
                cachedFile.parentFile?.mkdirs()
                cachedFile.writeBytes(bytes)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun drawFallbackGrid(canvas: Canvas, mapRect: RectF) {
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(220, 226, 235)
            strokeWidth = 1f
        }
        var gx = mapRect.left + 35f
        while (gx < mapRect.right) {
            canvas.drawLine(gx, mapRect.top, gx, mapRect.bottom, gridPaint)
            gx += 35f
        }
        var gy = mapRect.top + 35f
        while (gy < mapRect.bottom) {
            canvas.drawLine(mapRect.left, gy, mapRect.right, gy, gridPaint)
            gy += 35f
        }
    }
}
