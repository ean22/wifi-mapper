package com.wifimapper.ui.export

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.service.JsonExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExportUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val selectedSession: SessionEntity? = null,
    val measurements: List<MeasurementEntity> = emptyList(),
    val jsonPreview: String = "",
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
            _uiState.update {
                it.copy(
                    measurements = measurements,
                    jsonPreview = json,
                    isLoading = false,
                )
            }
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
            _uiState.update { it.copy(infoMessage = "Arquivo JSON preparado para compartilhamento.") }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Erro ao exportar JSON: ${e.message}") }
        }
    }
}
