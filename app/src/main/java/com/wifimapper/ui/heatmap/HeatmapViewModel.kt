package com.wifimapper.ui.heatmap

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.model.DbmThresholds
import com.wifimapper.model.HeatmapVisualizationMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HeatmapUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val selectedSession: SessionEntity? = null,
    val layers: List<HeatmapLayerData> = emptyList(),
    val thresholds: DbmThresholds = DbmThresholds(),
    val visualizationMode: HeatmapVisualizationMode = HeatmapVisualizationMode.HEATMAP_RADIAL,
    val hexagonRadiusMeters: Double = 5.0,
    val centerLatitude: Double? = null,
    val centerLongitude: Double? = null,
    val isLoading: Boolean = false,
)

class HeatmapViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = SessionRepository(
        sessionDao = db.sessionDao(),
        pointDao = db.pointDao(),
        measurementDao = db.measurementDao(),
    )

    private val _uiState = MutableStateFlow(HeatmapUiState())
    val uiState: StateFlow<HeatmapUiState> = _uiState.asStateFlow()

    init {
        observeSessions()
    }

    private fun observeSessions() {
        viewModelScope.launch {
            repository.getAllSessionsFlow().collectLatest { sessionList ->
                _uiState.update { state ->
                    val currentSelected = state.selectedSession
                    val updated = if (currentSelected != null) {
                        sessionList.find { it.id == currentSelected.id } ?: sessionList.firstOrNull()
                    } else {
                        sessionList.firstOrNull()
                    }
                    state.copy(sessions = sessionList, selectedSession = updated)
                }
                _uiState.value.selectedSession?.let { loadHeatmapData(it.id) }
            }
        }
    }

    fun selectSession(session: SessionEntity) {
        _uiState.update { it.copy(selectedSession = session, isLoading = true) }
        loadHeatmapData(session.id)
    }

    private fun loadHeatmapData(sessionId: Long) {
        viewModelScope.launch {
            repository.getMeasurementsForSessionFlow(sessionId).collectLatest { ms ->
                val grouped = ms.groupBy { it.ssid }
                val currentLayers = _uiState.value.layers

                val newLayers = grouped.map { (ssid, measurements) ->
                    val existing = currentLayers.find { it.ssid == ssid }
                    HeatmapLayerData(
                        ssid = ssid,
                        measurements = measurements,
                        opacityPercent = existing?.opacityPercent ?: 70,
                        isVisible = existing?.isVisible ?: true,
                    )
                }.sortedByDescending { it.measurements.size }

                val avgLat = if (ms.isNotEmpty()) ms.map { it.latitude }.average() else null
                val avgLon = if (ms.isNotEmpty()) ms.map { it.longitude }.average() else null

                _uiState.update {
                    it.copy(
                        layers = newLayers,
                        centerLatitude = avgLat,
                        centerLongitude = avgLon,
                        isLoading = false,
                    )
                }
            }
        }
    }

    fun setVisualizationMode(mode: HeatmapVisualizationMode) {
        _uiState.update { it.copy(visualizationMode = mode) }
    }

    fun setHexagonRadiusMeters(radius: Double) {
        _uiState.update { it.copy(hexagonRadiusMeters = radius.coerceIn(1.0, 20.0)) }
    }

    fun toggleLayerVisibility(ssid: String) {
        _uiState.update { state ->
            state.copy(
                layers = state.layers.map {
                    if (it.ssid == ssid) it.copy(isVisible = !it.isVisible) else it
                },
            )
        }
    }

    fun setLayerOpacity(ssid: String, opacityPercent: Int) {
        _uiState.update { state ->
            state.copy(
                layers = state.layers.map {
                    if (it.ssid == ssid) it.copy(opacityPercent = opacityPercent) else it
                },
            )
        }
    }

    fun updateThresholds(thresholds: DbmThresholds) {
        _uiState.update { it.copy(thresholds = thresholds) }
    }
}
