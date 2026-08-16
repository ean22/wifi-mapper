package com.wifimapper.ui.networks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.SignalGrade

@Composable
fun NetworksScreen(
    viewModel: NetworksViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var sessionDropdownExpanded by remember { mutableStateOf(false) }
    var showDbmConfigDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp),
    ) {
        item {
            Text(
                text = "Seleção de Redes",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Etapas 9 e 10 — Selecione as redes para gerar mapas e configure as classes de sinal",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        // Seletor de Sessão
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sessão Ativa",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = uiState.selectedSession?.name ?: "Nenhuma sessão",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Box {
                        OutlinedButton(onClick = { sessionDropdownExpanded = !sessionDropdownExpanded }) {
                            Text("Trocar", style = MaterialTheme.typography.bodySmall)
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
        }

        // Ações de Seleção e Configuração de dBm
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.selectAll() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Marcar Todas", style = MaterialTheme.typography.bodySmall)
                }

                OutlinedButton(
                    onClick = { viewModel.deselectAll() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Desmarcar", style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = { showDbmConfigDialog = true },
                    modifier = Modifier.weight(1.2f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                    Text("Classes dBm", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Resumo de Seleção
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${uiState.selectedSsids.size} de ${uiState.networks.size} redes selecionadas",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Lista de Redes com Checkbox (Etapa 9)
        if (uiState.networks.isNotEmpty()) {
            items(
                items = uiState.networks,
                key = { it.ssid },
            ) { net ->
                SsidSelectionCard(
                    net = net,
                    thresholds = uiState.thresholds,
                    onToggle = { viewModel.toggleSsidSelection(net.ssid) },
                )
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Nenhuma rede Wi-Fi encontrada nesta sessão.\nRealize coletas na aba Medição.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Modal para Configuração das Classes de dBm (Etapa 10)
    if (showDbmConfigDialog) {
        DbmClassesConfigDialog(
            currentThresholds = uiState.thresholds,
            onDismiss = { showDbmConfigDialog = false },
            onSave = { updated ->
                viewModel.updateThresholds(updated)
                showDbmConfigDialog = false
            },
            onReset = {
                viewModel.resetThresholds()
                showDbmConfigDialog = false
            },
        )
    }
}

@Composable
private fun SsidSelectionCard(
    net: SsidItemState,
    thresholds: DbmThresholds,
    onToggle: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onToggle() },
        colors = CardDefaults.cardColors(
            containerColor = if (net.isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = net.isSelected,
                onCheckedChange = { onToggle() },
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = net.ssid,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "${net.measurementCount} medições",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sinal: ${net.maxDbm} a ${net.minDbm} dBm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Text(
                        text = "${net.bssids.size} AP${if (net.bssids.size > 1) "s" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun DbmClassesConfigDialog(
    currentThresholds: DbmThresholds,
    onDismiss: () -> Unit,
    onSave: (DbmThresholds) -> Unit,
    onReset: () -> Unit,
) {
    var excellent by remember { mutableFloatStateOf(currentThresholds.excellentMin.toFloat()) }
    var good by remember { mutableFloatStateOf(currentThresholds.goodMin.toFloat()) }
    var fair by remember { mutableFloatStateOf(currentThresholds.fairMin.toFloat()) }
    var weak by remember { mutableFloatStateOf(currentThresholds.weakMin.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configurar Classes de dBm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Ajuste os limiares de intensidade de sinal para as legendas e o mapa de calor:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                ThresholdSlider(
                    label = "Excelente (Verde escuro)",
                    value = excellent,
                    color = Color(0xFF2E7D32),
                    range = -60f..-30f,
                    onValueChange = { excellent = it },
                )

                ThresholdSlider(
                    label = "Bom (Verde claro)",
                    value = good,
                    color = Color(0xFF4CAF50),
                    range = -70f..-45f,
                    onValueChange = { good = it },
                )

                ThresholdSlider(
                    label = "Regular (Laranja)",
                    value = fair,
                    color = Color(0xFFF57C00),
                    range = -80f..-55f,
                    onValueChange = { fair = it },
                )

                ThresholdSlider(
                    label = "Fraco (Laranja escuro)",
                    value = weak,
                    color = Color(0xFFE65100),
                    range = -90f..-65f,
                    onValueChange = { weak = it },
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    DbmThresholds(
                        excellentMin = excellent.toInt(),
                        goodMin = good.toInt(),
                        fairMin = fair.toInt(),
                        weakMin = weak.toInt(),
                    ),
                )
            }) {
                Text("Salvar")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                    Text("Padrão")
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
            }
        },
    )
}

@Composable
private fun ThresholdSlider(
    label: String,
    value: Float,
    color: Color,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(10.dp),
                    shape = RoundedCornerShape(2.dp),
                    color = color,
                ) {}
                Spacer(modifier = Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
            Text(
                text = "≥ ${value.toInt()} dBm",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = ((range.endInclusive - range.start).toInt() - 1),
        )
    }
}
