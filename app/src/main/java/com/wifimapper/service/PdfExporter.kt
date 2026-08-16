package com.wifimapper.service

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.HeatmapVisualizationMode
import com.wifimapper.model.SignalGrade
import com.wifimapper.ui.heatmap.DelaunayTriangulator
import com.wifimapper.ui.heatmap.HexagonGridHelper
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

enum class PdfExportMode {
    OVERLAID_ALL_IN_ONE, // Um PDF com todas as redes selecionadas sobrepostas
    ONE_PAGE_PER_NETWORK, // Uma página separada por rede selecionada
}

data class PdfExportConfig(
    val exportMode: PdfExportMode = PdfExportMode.OVERLAID_ALL_IN_ONE,
    val selectedSsids: Set<String> = emptySet(),
    val visualizationMode: HeatmapVisualizationMode = HeatmapVisualizationMode.HEATMAP_RADIAL,
    val hexagonRadiusMeters: Double = 5.0,
    val includeLegend: Boolean = true,
    val includeStats: Boolean = true,
    val thresholds: DbmThresholds = DbmThresholds(),
)

object PdfExporter {

    private val timeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

    fun generatePdfFile(
        context: Context,
        session: SessionEntity,
        measurements: List<MeasurementEntity>,
        config: PdfExportConfig,
    ): File {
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
                canvas = page.canvas,
                width = pageWidth,
                height = pageHeight,
                session = session,
                pageTitle = "Mapa de Cobertura Sobreposto",
                subtitle = "${orderedSsids.size} redes selecionadas • Modo: ${config.visualizationMode.title}",
                measurementsToRender = relevantMeasurements,
                allSessionMeasurements = measurements,
                config = config,
                pageIndex = 1,
                totalPages = 1,
                isSingleNetwork = false,
                networkSsid = null,
            )
            pdfDocument.finishPage(page)
        } else {
            // Modo 2: Uma página por rede
            val totalPages = orderedSsids.size
            orderedSsids.forEachIndexed { index, ssid ->
                val pageIndex = index + 1
                val networkMeasurements = groupedBySsid[ssid] ?: emptyList()

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex).create()
                val page = pdfDocument.startPage(pageInfo)
                drawPdfPage(
                    canvas = page.canvas,
                    width = pageWidth,
                    height = pageHeight,
                    session = session,
                    pageTitle = "Cobertura: $ssid",
                    subtitle = "${networkMeasurements.size} medições • Modo: ${config.visualizationMode.title}",
                    measurementsToRender = networkMeasurements,
                    allSessionMeasurements = measurements,
                    config = config,
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    isSingleNetwork = true,
                    networkSsid = ssid,
                )
                pdfDocument.finishPage(page)
            }
        }

        FileOutputStream(file).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()

        return file
    }

    fun exportAndSharePdf(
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
            putExtra(Intent.EXTRA_TEXT, "Relatório e mapa de calor exportado da sessão \"${session.name}\".")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(intent, "Compartilhar Mapa em PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun drawPdfPage(
        canvas: Canvas,
        width: Int,
        height: Int,
        session: SessionEntity,
        pageTitle: String,
        subtitle: String,
        measurementsToRender: List<MeasurementEntity>,
        allSessionMeasurements: List<MeasurementEntity>,
        config: PdfExportConfig,
        pageIndex: Int,
        totalPages: Int,
        isSingleNetwork: Boolean,
        networkSsid: String?,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // Fundo da Página (Branco limpo)
        fillPaint.color = Color.WHITE
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)

        // 1. Cabeçalho Superior Elegante
        fillPaint.color = Color.rgb(24, 43, 73) // Azul escuro executivo
        canvas.drawRect(0f, 0f, width.toFloat(), 64f, fillPaint)

        paint.color = Color.WHITE
        paint.textSize = 16f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("WiFi Mapper — Relatório de Cobertura", 24f, 28f, paint)

        paint.textSize = 10f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("Sessão: ${session.name} • Gerado em: ${timeFormatter.format(java.time.Instant.now())}", 24f, 46f, paint)

        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Página $pageIndex de $totalPages", (width - 24).toFloat(), 38f, paint)
        paint.textAlign = Paint.Align.LEFT

        // 2. Título da Seção
        paint.color = Color.rgb(33, 33, 33)
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(pageTitle, 24f, 86f, paint)

        paint.color = Color.rgb(100, 100, 100)
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(subtitle, 24f, 100f, paint)

        // 3. Área do Mapa
        val mapLeft = 24f
        val mapTop = 112f
        val mapWidth = (width - 48).toFloat()
        val mapHeight = 440f
        val mapRect = RectF(mapLeft, mapTop, mapLeft + mapWidth, mapTop + mapHeight)

        // Fundo do mapa com grid sutil
        fillPaint.color = Color.rgb(245, 247, 250)
        canvas.drawRoundRect(mapRect, 8f, 8f, fillPaint)

        // Grade de fundo no mapa
        strokePaint.color = Color.rgb(228, 233, 240)
        strokePaint.strokeWidth = 1f
        val gridStep = 40f
        var gx = mapLeft + gridStep
        while (gx < mapRect.right) {
            canvas.drawLine(gx, mapTop, gx, mapRect.bottom, strokePaint)
            gx += gridStep
        }
        var gy = mapTop + gridStep
        while (gy < mapRect.bottom) {
            canvas.drawLine(mapLeft, gy, mapRect.right, gy, strokePaint)
            gy += gridStep
        }

        // Borda do mapa
        strokePaint.color = Color.rgb(200, 210, 225)
        strokePaint.strokeWidth = 1.5f
        canvas.drawRoundRect(mapRect, 8f, 8f, strokePaint)

        // Desenha as medições no retângulo do mapa
        if (measurementsToRender.isNotEmpty()) {
            drawMeasurementsOnMapCanvas(
                canvas = canvas,
                mapRect = mapRect,
                measurements = measurementsToRender,
                config = config,
            )
        } else {
            paint.color = Color.GRAY
            paint.textSize = 12f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("Nenhuma medição encontrada para esta visualização.", mapRect.centerX(), mapRect.centerY(), paint)
            paint.textAlign = Paint.Align.LEFT
        }

        // 4. Painel de Estatísticas da Sessão
        var currentY = mapRect.bottom + 18f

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

            paint.color = Color.rgb(50, 50, 50)
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("ESTATÍSTICAS DA ÁREA", 36f, currentY + 18f, paint)

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.textSize = 9f
            canvas.drawText("Total de Pontos: ${measurementsToRender.size}", 36f, currentY + 36f, paint)
            canvas.drawText("Access Points: $uniqueAps BSSIDs", 36f, currentY + 52f, paint)

            canvas.drawText("Melhor Sinal: $maxDbm dBm", 210f, currentY + 36f, paint)
            canvas.drawText("Pior Sinal: $minDbm dBm", 210f, currentY + 52f, paint)

            canvas.drawText("Sinal Médio: $avgDbm dBm", 380f, currentY + 36f, paint)
            val grade = config.thresholds.classify(avgDbm)
            paint.color = Color.rgb(grade.red, grade.green, grade.blue)
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Qualidade: ${grade.label}", 380f, currentY + 52f, paint)

            currentY = statsRect.bottom + 14f
        }

        // 5. Legenda de Classes dBm (Etapa 13)
        if (config.includeLegend) {
            paint.color = Color.rgb(50, 50, 50)
            paint.textSize = 9.5f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("LEGENDA DE INTENSIDADE DE SINAL", 24f, currentY + 12f, paint)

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

        // Rodapé
        paint.color = Color.rgb(150, 150, 150)
        paint.textSize = 8f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("WiFi Mapper Android — Gerado automaticamente", (width / 2).toFloat(), (height - 18).toFloat(), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawMeasurementsOnMapCanvas(
        canvas: Canvas,
        mapRect: RectF,
        measurements: List<MeasurementEntity>,
        config: PdfExportConfig,
    ) {
        val minLat = measurements.minOf { it.latitude }
        val maxLat = measurements.maxOf { it.latitude }
        val minLon = measurements.minOf { it.longitude }
        val maxLon = measurements.maxOf { it.longitude }

        val latMargin = max(0.0001, (maxLat - minLat) * 0.15)
        val lonMargin = max(0.0001, (maxLon - minLon) * 0.15)

        val boundedMinLat = minLat - latMargin
        val boundedMaxLat = maxLat + latMargin
        val boundedMinLon = minLon - lonMargin
        val boundedMaxLon = maxLon + lonMargin

        fun projectX(lon: Double): Float {
            val ratio = (lon - boundedMinLon) / (boundedMaxLon - boundedMinLon)
            return (mapRect.left + ratio * mapRect.width()).toFloat()
        }

        fun projectY(lat: Double): Float {
            // No Canvas Y cresce para baixo, latitude cresce para cima
            val ratio = (boundedMaxLat - lat) / (boundedMaxLat - boundedMinLat)
            return (mapRect.top + ratio * mapRect.height()).toFloat()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        when (config.visualizationMode) {
            HeatmapVisualizationMode.HEATMAP_RADIAL -> {
                val baseRadius = 24f
                for (m in measurements) {
                    val px = projectX(m.longitude)
                    val py = projectY(m.latitude)
                    val intensity = config.thresholds.normalizeSignalIntensity(m.dbm)
                    val radius = baseRadius * (0.8f + 0.4f * intensity)

                    val c1 = config.thresholds.getArgbColor(m.dbm, alpha = 180)
                    val c2 = config.thresholds.getArgbColor(m.dbm, alpha = 80)
                    val c3 = config.thresholds.getArgbColor(m.dbm, alpha = 0)

                    fillPaint.shader = RadialGradient(
                        px,
                        py,
                        radius,
                        intArrayOf(c1, c2, c3),
                        floatArrayOf(0.0f, 0.5f, 1.0f),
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
                    canvas.drawCircle(px, py, 9f, fillPaint)

                    strokePaint.color = Color.WHITE
                    strokePaint.strokeWidth = 1.5f
                    canvas.drawCircle(px, py, 9f, strokePaint)

                    textPaint.color = Color.WHITE
                    canvas.drawText("${m.dbm}", px, py + 3f, textPaint)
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

                    fillPaint.color = config.thresholds.getArgbColor(cell.avgDbm, alpha = if (cell.isInterpolated) 160 else 220)
                    canvas.drawPath(path, fillPaint)

                    strokePaint.color = Color.argb(120, 255, 255, 255)
                    strokePaint.strokeWidth = 1f
                    canvas.drawPath(path, strokePaint)

                    val cx = projectX(cell.centerLon)
                    val cy = projectY(cell.centerLat)
                    textPaint.color = Color.WHITE
                    canvas.drawText("${cell.avgDbm}", cx, cy + 3f, textPaint)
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

                    fillPaint.color = config.thresholds.getArgbColor(t.avgDbm, alpha = 170)
                    canvas.drawPath(path, fillPaint)

                    strokePaint.color = Color.argb(130, 255, 255, 255)
                    strokePaint.strokeWidth = 1f
                    canvas.drawPath(path, strokePaint)
                }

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
    }
}
