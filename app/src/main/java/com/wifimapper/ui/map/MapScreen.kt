package com.wifimapper.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifimapper.data.entity.PointEntity
import com.wifimapper.model.GpsLocation
import com.wifimapper.ui.measurement.MeasurementViewModel
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun MapScreen(
    viewModel: MeasurementViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val mapView = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(17.5)
            // Default inicial: centro de SP ou localização atual
            val initialLat = uiState.currentLocation?.latitude ?: -23.550520
            val initialLon = uiState.currentLocation?.longitude ?: -46.633308
            controller.setCenter(GeoPoint(initialLat, initialLon))
        }
    }

    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Atualiza marcadores no mapa quando os pontos ou a localização mudam
    LaunchedEffect(uiState.points, uiState.currentLocation) {
        updateMapOverlays(
            context = context,
            mapView = mapView,
            points = uiState.points,
            currentLocation = uiState.currentLocation,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Visualização do Mapa OpenStreetMap (OSMDroid)
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Overlay Superior: Dados da Sessão (Etapa 5)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            ),
            shape = RoundedCornerShape(12.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sessão: ${uiState.activeSession?.name ?: "Nenhuma"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Pontos: ${uiState.totalPoints} • Medições: ${uiState.totalWifiMeasurements}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.isAutoMeasuring) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFF2E7D32),
                    ) {
                        Text(
                            text = "Auto Ativo (${uiState.minDistanceMeters.toInt()}m)",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }

        // Botão Flutuante para Centralizar na Minha Posição
        FloatingActionButton(
            onClick = {
                uiState.currentLocation?.let { loc ->
                    mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude))
                } ?: run {
                    uiState.points.lastOrNull()?.let { p ->
                        mapView.controller.animateTo(GeoPoint(p.latitude, p.longitude))
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp, bottom = 80.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = "Centralizar")
        }

        // Barra Inferior de Ações de Medição
        if (!uiState.isSessionFinished && uiState.activeSession != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.BottomCenter),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                ),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { viewModel.performManualMeasurement() },
                        enabled = !uiState.isMeasuring && !uiState.isAutoMeasuring,
                        modifier = Modifier.weight(1.2f).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        if (uiState.isMeasuring) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.RadioButtonChecked,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(end = 4.dp),
                            )
                            Text("MEDIR", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (!uiState.isAutoMeasuring) {
                        OutlinedButton(
                            onClick = { viewModel.startAutoMeasurement() },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(end = 4.dp),
                            )
                            Text("AUTO")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopAutoMeasurement() },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(end = 4.dp),
                            )
                            Text("PARAR")
                        }
                    }
                }
            }
        }
    }
}

private fun updateMapOverlays(
    context: Context,
    mapView: MapView,
    points: List<PointEntity>,
    currentLocation: GpsLocation?,
) {
    mapView.overlays.clear()

    // 1. Marcador da Posição Atual (Azul com pulso)
    if (currentLocation != null) {
        val currentGeo = GeoPoint(currentLocation.latitude, currentLocation.longitude)
        val userMarker = Marker(mapView).apply {
            position = currentGeo
            title = "Sua Posição Atual"
            snippet = "Precisão: ±${String.format("%.1f", currentLocation.accuracyMeters ?: 0f)}m"
            icon = createCircleMarkerDrawable(context, color = android.graphics.Color.parseColor("#1E88E5"), text = "●", radiusDp = 14)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(userMarker)
    }

    // 2. Marcadores dos Pontos Medidos
    points.forEach { point ->
        val geo = GeoPoint(point.latitude, point.longitude)
        val marker = Marker(mapView).apply {
            position = geo
            title = "Ponto #${point.pointIndex}"
            snippet = "Coord: (${String.format("%.5f", point.latitude)}, ${String.format("%.5f", point.longitude)})\nPrecisão: ±${String.format("%.1f", point.accuracyMeters ?: 0f)}m"
            icon = createCircleMarkerDrawable(context, color = android.graphics.Color.parseColor("#D81B60"), text = "${point.pointIndex}", radiusDp = 16)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(marker)
    }

    mapView.invalidate()
}

private fun createCircleMarkerDrawable(
    context: Context,
    color: Int,
    text: String,
    radiusDp: Int,
): Drawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (radiusDp * 2 * density).toInt()

    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    val radius = sizePx / 2f - 2f * density
    val center = sizePx / 2f

    canvas.drawCircle(center, center, radius, circlePaint)
    canvas.drawCircle(center, center, radius, strokePaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.WHITE
        textSize = (radiusDp * 0.9f) * density
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    val textBounds = android.graphics.Rect()
    textPaint.getTextBounds(text, 0, text.length, textBounds)
    val textY = center - textBounds.exactCenterY()

    canvas.drawText(text, center, textY, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}
