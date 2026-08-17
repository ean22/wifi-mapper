package com.wifimapper.ui.export

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.model.HeatmapSettings
import com.wifimapper.model.HeatmapVisualizationMode
import com.wifimapper.service.JsonExporter
import com.wifimapper.service.PdfExportConfig
import com.wifimapper.service.PdfExportMode
import com.wifimapper.service.PdfExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SsidSummary(
    val ssid: String,
    val count: Int,
    val minDbm: Int,
    val maxDbm: Int,
)

data class ExportUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val selectedSession: SessionEntity? = null,
    val measurements: List<MeasurementEntity> = emptyList(),
    val availableSsids: List<SsidSummary> = emptyList(),
    val jsonPreview: String = "",
    val pdfConfig: PdfExportConfig = PdfExportConfig(
        exportMode = PdfExportMode.ONE_PAGE_PER_NETWORK,
        visualizationMode = HeatmapSettings.defaultVisualizationMode,
        hexagonRadiusMeters = HeatmapSettings.hexagonRadiusMeters,
        showHexagonLabels = HeatmapSettings.showHexagonLabels,
    ),
    val isExportingPdf: Boolean = false,
    val isLoading: Boolean = false,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
)

class ExportViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = SessionRepository(
        sessionDao = db.sessionDao(),
        pointDao = db.pointDao(),
        measurementDao = db.measurementDao(),
    )

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    init {
        loadSessions()
    }

    private fun loadSessions() {
        viewModelScope.launch {
            repository.getAllSessionsFlow().collectLatest { sessionList ->
                _uiState.update { state ->
                    val currentSelected = state.selectedSession
                    val updatedSelected = if (currentSelected != null) {
                        sessionList.find { it.id == currentSelected.id } ?: sessionList.firstOrNull()
                    } else {
                        sessionList.firstOrNull()
                    }

                    state.copy(
                        sessions = sessionList,
                        selectedSession = updatedSelected,
                    )
                }

                _uiState.value.selectedSession?.let { loadSessionData(it) }
            }
        }
    }

    fun selectSession(session: SessionEntity) {
        _uiState.update { it.copy(selectedSession = session, isLoading = true) }
        loadSessionData(session)
    }

    private fun loadSessionData(session: SessionEntity) {
        viewModelScope.launch {
            val measurements = repository.getMeasurementsForSession(session.id)
            val json = JsonExporter.exportToJsonString(session, measurements, indentSpaces = 2)

            val grouped = measurements.groupBy { it.ssid }
            val summaries = grouped.map { (ssid, ms) ->
                SsidSummary(
                    ssid = ssid,
                    count = ms.size,
                    minDbm = ms.minOfOrNull { it.dbm } ?: 0,
                    maxDbm = ms.maxOfOrNull { it.dbm } ?: 0,
                )
            }.sortedByDescending { it.count }

            val allSsidNames = summaries.map { it.ssid }.toSet()

            _uiState.update {
                it.copy(
                    measurements = measurements,
                    availableSsids = summaries,
                    jsonPreview = json,
                    pdfConfig = it.pdfConfig.copy(
                        selectedSsids = allSsidNames,
                        visualizationMode = HeatmapSettings.defaultVisualizationMode,
                        hexagonRadiusMeters = HeatmapSettings.hexagonRadiusMeters,
                        showHexagonLabels = HeatmapSettings.showHexagonLabels,
                    ),
                    isLoading = false,
                )
            }
        }
    }

    fun togglePdfSsid(ssid: String) {
        _uiState.update { state ->
            val current = state.pdfConfig.selectedSsids.toMutableSet()
            if (current.contains(ssid)) {
                current.remove(ssid)
            } else {
                current.add(ssid)
            }
            state.copy(pdfConfig = state.pdfConfig.copy(selectedSsids = current))
        }
    }

    fun selectAllPdfSsids() {
        _uiState.update { state ->
            val all = state.availableSsids.map { it.ssid }.toSet()
            state.copy(pdfConfig = state.pdfConfig.copy(selectedSsids = all))
        }
    }

    fun deselectAllPdfSsids() {
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(selectedSsids = emptySet()))
        }
    }

    fun setPdfExportMode(mode: PdfExportMode) {
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(exportMode = mode))
        }
    }

    fun setPdfVisualizationMode(mode: HeatmapVisualizationMode) {
        HeatmapSettings.defaultVisualizationMode = mode
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(visualizationMode = mode))
        }
    }

    fun setPdfHexagonRadius(radius: Double) {
        val safe = radius.coerceIn(1.0, 20.0)
        HeatmapSettings.hexagonRadiusMeters = safe
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(hexagonRadiusMeters = safe))
        }
    }

    fun togglePdfShowHexagonLabels(show: Boolean) {
        HeatmapSettings.showHexagonLabels = show
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(showHexagonLabels = show))
        }
    }

    fun togglePdfIncludeLegend(include: Boolean) {
        _uiState.update { state ->
            state.copy(pdfConfig = state.pdfConfig.copy(includeLegend = include))
        }
    }

    fun exportAndShareJson(context: Context) {
        val session = _uiState.value.selectedSession ?: return
        val measurements = _uiState.value.measurements
        if (measurements.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "A sessão selecionada não possui medições para exportar.") }
            return
        }

        try {
            JsonExporter.exportAndShare(context, session, measurements)
            _uiState.update { it.copy(infoMessage = "Arquivo JSON preparado para compartilhamento.", errorMessage = null) }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Erro ao exportar JSON: ${e.message}") }
        }
    }

    fun exportAndSharePdf(context: Context) {
        val session = _uiState.value.selectedSession ?: return
        val measurements = _uiState.value.measurements
        val config = _uiState.value.pdfConfig

        if (measurements.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "A sessão selecionada não possui medições para exportar em PDF.") }
            return
        }

        if (config.selectedSsids.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Selecione ao menos uma rede Wi-Fi para gerar o PDF.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isExportingPdf = true, errorMessage = null) }
            try {
                PdfExporter.exportAndSharePdf(context, session, measurements, config)
                _uiState.update { it.copy(isExportingPdf = false, infoMessage = "PDF com mapa de fundo gerado com sucesso!") }
            } catch (e: Exception) {
                _uiState.update { it.copy(isExportingPdf = false, errorMessage = "Erro ao gerar PDF: ${e.message}") }
            }
        }
    }
}
