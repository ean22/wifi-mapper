package com.wifimapper.ui.heatmap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifimapper.model.HeatmapVisualizationMode
import com.wifimapper.model.SignalGrade
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

@Composable
fun HeatmapScreen(
    viewModel: HeatmapViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var sessionDropdownExpanded by remember { mutableStateOf(false) }
    var layersPanelExpanded by remember { mutableStateOf(true) }
    var isBottomPanelVisible by remember { mutableStateOf(true) }

    val mapView = remember {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(17.5)
            controller.setCenter(GeoPoint(-23.550520, -46.633308))
        }
    }

    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Atualiza o overlay de heatmap sempre que as camadas, thresholds, modo de visualização ou labels mudam
    LaunchedEffect(
        uiState.layers,
        uiState.thresholds,
        uiState.visualizationMode,
        uiState.hexagonRadiusMeters,
        uiState.showHexagonLabels,
    ) {
        mapView.overlays.clear()
        val heatmapOverlay = HeatmapOverlay(
            layers = uiState.layers,
            thresholds = uiState.thresholds,
            mode = uiState.visualizationMode,
            hexagonRadiusMeters = uiState.hexagonRadiusMeters,
            showHexagonLabels = uiState.showHexagonLabels,
        )
        mapView.overlays.add(heatmapOverlay)
        mapView.invalidate()

        // Centraliza o mapa na média das coordenadas das medições se disponível
        if (uiState.centerLatitude != null && uiState.centerLongitude != null) {
            mapView.controller.setCenter(GeoPoint(uiState.centerLatitude!!, uiState.centerLongitude!!))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Visualização do Mapa com Heatmap Overlay
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        // Card Superior: Seleção de Sessão e Status
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .align(Alignment.TopCenter),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            ),
            shape = RoundedCornerShape(12.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Visualização de Sinal Wi-Fi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Sessão: ${uiState.selectedSession?.name ?: "Nenhuma"} • Modo: ${uiState.visualizationMode.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box {
                    OutlinedButton(onClick = { sessionDropdownExpanded = !sessionDropdownExpanded }) {
                        Text("Sessão", style = MaterialTheme.typography.bodySmall)
                        Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(
                        expanded = sessionDropdownExpanded,
                        onDismissRequest = { sessionDropdownExpanded = false },
                    ) {
                        uiState.sessions.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.name) },
                                onClick = {
                                    sessionDropdownExpanded = false
                                    viewModel.selectSession(s)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Botão para Centralizar no Heatmap
        FloatingActionButton(
            onClick = {
                if (uiState.centerLatitude != null && uiState.centerLongitude != null) {
                    mapView.controller.animateTo(GeoPoint(uiState.centerLatitude!!, uiState.centerLongitude!!))
                }
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp, bottom = if (isBottomPanelVisible) 240.dp else 80.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            Icon(Icons.Default.MyLocation, contentDescription = "Centralizar Heatmap")
        }

        // Botão Flutuante para Restaurar o Painel quando estiver ocultado
        if (!isBottomPanelVisible) {
            ExtendedFloatingActionButton(
                onClick = { isBottomPanelVisible = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                text = { Text("Exibir Controles e Modos", fontWeight = FontWeight.SemiBold) },
            )
        }

        // Painel Inferior: Modos de Visualização, Legenda de dBm & Controle de Layers (Etapa 11, 12 e 13)
        AnimatedVisibility(
            visible = isBottomPanelVisible,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                ),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Header do Painel com botão de Minimizar/Ocultar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Modo de Visualização",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Ocultar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { isBottomPanelVisible = false }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                            IconButton(
                                onClick = { isBottomPanelVisible = false },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Ocultar Painel",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Seletor de Modo de Visualização (4 Modos)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HeatmapVisualizationMode.values().forEach { mode ->
                            FilterChip(
                                selected = uiState.visualizationMode == mode,
                                onClick = { viewModel.setVisualizationMode(mode) },
                                label = {
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }

                    // Opções contextuais para Grid Hexagonal com Interpolação (1m a 20m + Toggle de Legenda Interna)
                    AnimatedVisibility(visible = uiState.visualizationMode == HeatmapVisualizationMode.HEXAGON_GRID) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Raio dos hexágonos:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${uiState.hexagonRadiusMeters.toInt()} metros",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = uiState.hexagonRadiusMeters.toFloat(),
                                onValueChange = { viewModel.setHexagonRadiusMeters(it.toDouble()) },
                                valueRange = 1f..20f,
                                steps = 18,
                                modifier = Modifier.height(26.dp),
                            )

                            // Toggle para exibir/ocultar a legenda interna com valor de dBm
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Exibir valores internos (dBm) nos hexágonos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Switch(
                                    checked = uiState.showHexagonLabels,
                                    onCheckedChange = { viewModel.toggleHexagonLabels(it) },
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    // Cabeçalho colapsável da Legenda & Camadas
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { layersPanelExpanded = !layersPanelExpanded }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Legenda & Camadas (${uiState.layers.count { it.isVisible }}/${uiState.layers.size} ativas)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Icon(
                            imageVector = if (layersPanelExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                        )
                    }

                    // Legenda de Cores de Sinal (Etapa 11 e 13)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        SignalGrade.values().forEach { grade ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier.size(8.dp),
                                    shape = CircleShape,
                                    color = grade.composeColor,
                                ) {}
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = grade.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = layersPanelExpanded) {
                        Column(modifier = Modifier.padding(top = 4.dp)) {
                            HorizontalDivider(modifier = Modifier.padding(bottom = 6.dp))

                            if (uiState.layers.isNotEmpty()) {
                                LazyColumn(
                                    modifier = Modifier.height(130.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items(
                                        items = uiState.layers,
                                        key = { it.ssid },
                                    ) { layer ->
                                        HeatmapLayerItem(
                                            layer = layer,
                                            onToggleVisibility = { viewModel.toggleLayerVisibility(layer.ssid) },
                                            onOpacityChange = { viewModel.setLayerOpacity(layer.ssid, it) },
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Nenhuma rede com medições para gerar visualização.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeatmapLayerItem(
    layer: HeatmapLayerData,
    onToggleVisibility: () -> Unit,
    onOpacityChange: (Int) -> Unit,
) {
    val minDbm = layer.measurements.minOfOrNull { it.dbm } ?: 0
    val maxDbm = layer.measurements.maxOfOrNull { it.dbm } ?: 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Checkbox(
                        checked = layer.isVisible,
                        onCheckedChange = { onToggleVisibility() },
                        modifier = Modifier.size(24.dp).padding(end = 4.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = layer.ssid,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Sinal: $maxDbm a $minDbm dBm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text(
                    text = "${layer.measurements.size} pts • ${layer.opacityPercent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (layer.isVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Opacidade:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = layer.opacityPercent.toFloat(),
                        onValueChange = { onOpacityChange(it.toInt()) },
                        valueRange = 10f..100f,
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                }
            }
        }
    }
}
