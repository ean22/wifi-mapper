package com.wifimapper.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object HeatmapSettings {
    var hexagonRadiusMeters: Double = 5.0
    var showHexagonLabels: Boolean = true
    var defaultVisualizationMode: HeatmapVisualizationMode = HeatmapVisualizationMode.HEATMAP_RADIAL

    // Estado compartilhado e reativo de redes (SSIDs) selecionadas entre NetworksScreen, HeatmapScreen e ExportScreen
    private val _selectedSsidsFlow = MutableStateFlow<Set<String>?>(null)
    val selectedSsidsFlow: StateFlow<Set<String>?> = _selectedSsidsFlow.asStateFlow()

    fun updateSelectedSsids(ssids: Set<String>) {
        _selectedSsidsFlow.value = ssids
    }

    fun isSsidSelected(ssid: String): Boolean {
        val current = _selectedSsidsFlow.value ?: return true
        return current.contains(ssid)
    }
}
