package com.wifimapper.ui.networks

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.model.DbmThresholds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SsidItemState(
    val ssid: String,
    val measurementCount: Int,
    val minDbm: Int,
    val maxDbm: Int,
    val bssids: List<String>,
    val isSelected: Boolean = true,
)

data class NetworksUiState(
    val sessions: List<SessionEntity> = emptyList(),
    val selectedSession: SessionEntity? = null,
    val networks: List<SsidItemState> = emptyList(),
    val selectedSsids: Set<String> = emptySet(),
    val thresholds: DbmThresholds = DbmThresholds(),
    val isLoading: Boolean = false,
)

class NetworksViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = SessionRepository(
        sessionDao = db.sessionDao(),
        pointDao = db.pointDao(),
        measurementDao = db.measurementDao(),
    )

    private val _uiState = MutableStateFlow(NetworksUiState())
    val uiState: StateFlow<NetworksUiState> = _uiState.asStateFlow()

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
                _uiState.value.selectedSession?.let { loadNetworksForSession(it.id) }
            }
        }
    }

    fun selectSession(session: SessionEntity) {
        _uiState.update { it.copy(selectedSession = session) }
        loadNetworksForSession(session.id)
    }

    private fun loadNetworksForSession(sessionId: Long) {
        viewModelScope.launch {
            repository.getMeasurementsForSessionFlow(sessionId).collectLatest { ms ->
                val grouped = ms.groupBy { it.ssid }.map { (ssid, measurements) ->
                    val min = measurements.minOfOrNull { it.dbm } ?: -100
                    val max = measurements.maxOfOrNull { it.dbm } ?: -30
                    val bssids = measurements.mapNotNull { it.bssid }.distinct()
                    val isSelected = _uiState.value.selectedSsids.contains(ssid) || _uiState.value.selectedSsids.isEmpty()

                    SsidItemState(
                        ssid = ssid,
                        measurementCount = measurements.size,
                        minDbm = min,
                        maxDbm = max,
                        bssids = bssids,
                        isSelected = isSelected,
                    )
                }.sortedByDescending { it.measurementCount }

                val currentSelected = if (_uiState.value.selectedSsids.isEmpty()) {
                    grouped.map { it.ssid }.toSet()
                } else {
                    _uiState.value.selectedSsids.filter { ssid -> grouped.any { it.ssid == ssid } }.toSet()
                }

                _uiState.update {
                    it.copy(
                        networks = grouped.map { net -> net.copy(isSelected = currentSelected.contains(net.ssid)) },
                        selectedSsids = currentSelected,
                    )
                }
            }
        }
    }

    fun toggleSsidSelection(ssid: String) {
        val current = _uiState.value.selectedSsids.toMutableSet()
        if (current.contains(ssid)) {
            current.remove(ssid)
        } else {
            current.add(ssid)
        }

        _uiState.update { state ->
            state.copy(
                selectedSsids = current,
                networks = state.networks.map { it.copy(isSelected = current.contains(it.ssid)) },
            )
        }
    }

    fun selectAll() {
        val all = _uiState.value.networks.map { it.ssid }.toSet()
        _uiState.update { state ->
            state.copy(
                selectedSsids = all,
                networks = state.networks.map { it.copy(isSelected = true) },
            )
        }
    }

    fun deselectAll() {
        _uiState.update { state ->
            state.copy(
                selectedSsids = emptySet(),
                networks = state.networks.map { it.copy(isSelected = false) },
            )
        }
    }

    fun updateThresholds(thresholds: DbmThresholds) {
        _uiState.update { it.copy(thresholds = thresholds) }
    }

    fun resetThresholds() {
        _uiState.update { it.copy(thresholds = DbmThresholds()) }
    }
}
