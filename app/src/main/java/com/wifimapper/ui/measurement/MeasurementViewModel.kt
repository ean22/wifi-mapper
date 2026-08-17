package com.wifimapper.ui.measurement

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.entity.MeasurementEntity
import com.wifimapper.data.entity.PointEntity
import com.wifimapper.data.entity.SessionEntity
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.model.GpsLocation
import com.wifimapper.model.GroupedSsidNetwork
import com.wifimapper.model.MeasurementMode
import com.wifimapper.model.ScannedNetwork
import com.wifimapper.service.LocationDisabledException
import com.wifimapper.service.LocationProvider
import com.wifimapper.service.MeasurementTrackingService
import com.wifimapper.service.NoLocationFixException
import com.wifimapper.service.WifiDisabledException
import com.wifimapper.service.WifiScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ScanViewMode {
    BY_SSID,
    BY_BSSID,
}

data class SessionFinishedSummary(
    val sessionName: String,
    val totalPoints: Int,
    val totalMeasurements: Int,
    val uniqueSsids: Int,
    val durationSeconds: Long,
)

data class MeasurementUiState(
    // Sessões
    val sessions: List<SessionEntity> = emptyList(),
    val activeSession: SessionEntity? = null,
    val isSessionFinished: Boolean = false,

    // Dados da sessão ativa
    val points: List<PointEntity> = emptyList(),
    val measurements: List<MeasurementEntity> = emptyList(),
    val totalPoints: Int = 0,
    val totalWifiMeasurements: Int = 0,
    val uniqueSsidCount: Int = 0,
    val uniqueBssidCount: Int = 0,

    // Localização atual
    val currentLocation: GpsLocation? = null,
    val lastGpsFormatted: String = "—",

    // Status de Operação
    val isMeasuring: Boolean = false,
    val isScanning: Boolean = false,
    val isFetchingGps: Boolean = false,
    val isAutoMeasuring: Boolean = false,
    val minDistanceMeters: Double = 5.0,
    val distanceSinceLastPoint: Float? = null,

    // Visualização de Redes
    val viewMode: ScanViewMode = ScanViewMode.BY_SSID,
    val lastScannedNetworks: List<ScannedNetwork> = emptyList(),
    val lastGroupedNetworks: List<GroupedSsidNetwork> = emptyList(),
    val lastScanFormatted: String = "—",

    // Mensagens & Diálogos
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val finishedSummary: SessionFinishedSummary? = null,
)

class MeasurementViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = SessionRepository(
        sessionDao = db.sessionDao(),
        pointDao = db.pointDao(),
        measurementDao = db.measurementDao(),
    )

    private val wifiScanner = WifiScanner(application)
    private val locationProvider = LocationProvider(application)

    private val _uiState = MutableStateFlow(MeasurementUiState())
    val uiState: StateFlow<MeasurementUiState> = _uiState.asStateFlow()

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    private var activeSessionPointsJob: Job? = null
    private var activeSessionMeasurementsJob: Job? = null

    init {
        observeSessions()
        startRealtimeLocationTracking()
    }

    private fun observeSessions() {
        viewModelScope.launch {
            repository.getAllSessionsFlow().collectLatest { sessionList ->
                _uiState.update { state ->
                    val currentActive = state.activeSession
                    val updatedActive = if (currentActive != null) {
                        sessionList.find { it.id == currentActive.id } ?: sessionList.firstOrNull()
                    } else {
                        sessionList.firstOrNull()
                    }

                    state.copy(
                        sessions = sessionList,
                        activeSession = updatedActive,
                        isSessionFinished = updatedActive?.finishedAt != null,
                        minDistanceMeters = updatedActive?.minDistanceMeters ?: state.minDistanceMeters,
                    )
                }

                _uiState.value.activeSession?.let { observeActiveSessionData(it.id) }
            }
        }
    }

    private fun observeActiveSessionData(sessionId: Long) {
        activeSessionPointsJob?.cancel()
        activeSessionMeasurementsJob?.cancel()

        activeSessionPointsJob = viewModelScope.launch {
            repository.getPointsForSessionFlow(sessionId).collectLatest { pts ->
                _uiState.update { state ->
                    state.copy(
                        points = pts,
                        totalPoints = pts.size,
                    )
                }
            }
        }

        activeSessionMeasurementsJob = viewModelScope.launch {
            repository.getMeasurementsForSessionFlow(sessionId).collectLatest { ms ->
                val uniqueSsids = ms.map { it.ssid }.distinct().size
                val uniqueBssids = ms.mapNotNull { it.bssid }.distinct().size

                _uiState.update { state ->
                    state.copy(
                        measurements = ms,
                        totalWifiMeasurements = ms.size,
                        uniqueSsidCount = uniqueSsids,
                        uniqueBssidCount = uniqueBssids,
                    )
                }
            }
        }
    }

    private fun startRealtimeLocationTracking() {
        locationProvider.startLocationUpdates(minTimeMs = 1000L, minDistanceMeters = 0f) { loc ->
            val now = Instant.now()
            val lastPoint = _uiState.value.points.lastOrNull()
            val dist = if (lastPoint != null) {
                LocationProvider.distanceBetween(
                    lastPoint.latitude,
                    lastPoint.longitude,
                    loc.latitude,
                    loc.longitude,
                )
            } else null

            _uiState.update {
                it.copy(
                    currentLocation = loc,
                    lastGpsFormatted = timeFormatter.format(now),
                    distanceSinceLastPoint = dist,
                )
            }

            // Se o serviço de segundo plano não estiver ativo e auto-medição estiver ativada na UI
            if (_uiState.value.isAutoMeasuring && !MeasurementTrackingService.isRunning && !_uiState.value.isMeasuring) {
                checkAndTriggerAutoMeasurement(loc, dist)
            }
        }
    }

    private fun checkAndTriggerAutoMeasurement(currentLoc: GpsLocation, dist: Float?) {
        val targetDist = _uiState.value.minDistanceMeters
        val shouldTrigger = (dist == null) || (dist >= targetDist)

        if (shouldTrigger && !_uiState.value.isSessionFinished) {
            performMeasurementWithLocation(currentLoc, isAuto = true)
        }
    }

    // --- Ações de Sessão ---

    fun createNewSession(
        name: String,
        mode: MeasurementMode = MeasurementMode.MANUAL_BUTTON,
        minDistance: Double = 5.0,
    ) {
        viewModelScope.launch {
            if (_uiState.value.isAutoMeasuring) {
                stopAutoMeasurement()
            }
            val newId = repository.createSession(
                name = name,
                mode = mode,
                minDistanceMeters = minDistance,
            )
            val newSession = repository.getSessionById(newId)
            _uiState.update {
                it.copy(
                    activeSession = newSession,
                    isSessionFinished = false,
                    minDistanceMeters = minDistance,
                    isAutoMeasuring = false,
                    finishedSummary = null,
                    infoMessage = "Sessão \"${newSession?.name}\" criada.",
                    errorMessage = null,
                )
            }
            newSession?.let { observeActiveSessionData(it.id) }
        }
    }

    fun selectSession(session: SessionEntity) {
        if (_uiState.value.isAutoMeasuring) {
            stopAutoMeasurement()
        }
        _uiState.update {
            it.copy(
                activeSession = session,
                isSessionFinished = session.finishedAt != null,
                minDistanceMeters = session.minDistanceMeters,
                finishedSummary = null,
                infoMessage = "Sessão \"${session.name}\" selecionada.",
                errorMessage = null,
            )
        }
        observeActiveSessionData(session.id)
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_uiState.value.activeSession?.id == sessionId) {
                stopAutoMeasurement()
            }
            repository.deleteSession(sessionId)
            _uiState.update {
                it.copy(
                    infoMessage = "Sessão excluída com sucesso.",
                    finishedSummary = null,
                )
            }
        }
    }

    fun updateMinDistance(distance: Double) {
        _uiState.update { it.copy(minDistanceMeters = distance) }
        val session = _uiState.value.activeSession ?: return
        viewModelScope.launch {
            repository.updateSession(session.copy(minDistanceMeters = distance))
        }
    }

    // --- Modo Manual ("MEDIR AGORA") ---

    fun performManualMeasurement() {
        if (_uiState.value.isMeasuring) return

        val active = _uiState.value.activeSession
        if (active == null) {
            createNewSession(name = "Sessão Manual", mode = MeasurementMode.MANUAL_BUTTON)
            return
        }

        if (active.finishedAt != null) {
            _uiState.update { it.copy(errorMessage = "Esta sessão já foi finalizada. Crie uma nova sessão para continuar medindo.") }
            return
        }

        _uiState.update { it.copy(isMeasuring = true, errorMessage = null, infoMessage = null) }

        viewModelScope.launch {
            locationProvider.getCurrentLocation { locResult ->
                locResult.fold(
                    onSuccess = { location ->
                        performMeasurementWithLocation(location, isAuto = false)
                    },
                    onFailure = { error ->
                        handleMeasurementFailure(error)
                    },
                )
            }
        }
    }

    private fun performMeasurementWithLocation(location: GpsLocation, isAuto: Boolean) {
        val sessionId = _uiState.value.activeSession?.id ?: return

        _uiState.update {
            it.copy(
                isMeasuring = true,
                currentLocation = location,
                lastGpsFormatted = timeFormatter.format(Instant.now()),
            )
        }

        viewModelScope.launch {
            wifiScanner.scan { scanResult ->
                scanResult.fold(
                    onSuccess = { outcome ->
                        viewModelScope.launch {
                            try {
                                val point = repository.recordPointWithMeasurements(
                                    sessionId = sessionId,
                                    location = location,
                                    scannedNetworks = outcome.networks,
                                )
                                val now = Instant.now()
                                val grouped = WifiScanner.groupBySsid(outcome.networks)

                                _uiState.update {
                                    it.copy(
                                        isMeasuring = false,
                                        lastScannedNetworks = outcome.networks,
                                        lastGroupedNetworks = grouped,
                                        lastScanFormatted = timeFormatter.format(now),
                                        distanceSinceLastPoint = 0f,
                                        infoMessage = if (isAuto) {
                                            "[Auto] Ponto #${point.pointIndex}: ${outcome.networks.size} redes salvas no banco de dados."
                                        } else {
                                            "Medição realizada: ${outcome.networks.size} redes salvas no Ponto #${point.pointIndex}."
                                        },
                                    )
                                }
                            } catch (e: Exception) {
                                handleMeasurementFailure(e)
                            }
                        }
                    },
                    onFailure = { error ->
                        handleMeasurementFailure(error)
                    },
                )
            }
        }
    }

    // --- Finalização Automática da Sessão em Caso de Erro ---

    private fun handleMeasurementFailure(error: Throwable) {
        val session = _uiState.value.activeSession
        val formattedError = formatErrorMessage(error)

        _uiState.update {
            it.copy(
                isMeasuring = false,
                isAutoMeasuring = false,
                errorMessage = if (session != null && session.finishedAt == null) {
                    "Sessão \"${session.name}\" finalizada automaticamente devido ao erro: $formattedError"
                } else {
                    formattedError
                },
            )
        }

        // Finaliza automaticamente a sessão no banco de dados
        if (session != null && session.finishedAt == null) {
            viewModelScope.launch {
                stopAutoMeasurement()
                repository.finishSession(session.id)
                val updated = repository.getSessionById(session.id)
                _uiState.update {
                    it.copy(
                        activeSession = updated,
                        isSessionFinished = true,
                    )
                }
            }
        }
    }

    // --- Modo Automático por Distância com Serviço em Segundo Plano (Tela Bloqueada) ---

    fun startAutoMeasurement() {
        val active = _uiState.value.activeSession
        if (active == null) {
            createNewSession(name = "Sessão Auto", mode = MeasurementMode.AUTOMATIC_DISTANCE)
            return
        }

        if (active.finishedAt != null) {
            _uiState.update { it.copy(errorMessage = "Esta sessão já foi finalizada. Crie uma nova sessão.") }
            return
        }

        _uiState.update {
            it.copy(
                isAutoMeasuring = true,
                errorMessage = null,
                infoMessage = "Modo automático em segundo plano ativado (medição a cada ${_uiState.value.minDistanceMeters.toInt()}m com tela bloqueada).",
            )
        }

        // Inicia o Foreground Service com WakeLock para manter leitura ativa com celular bloqueado
        MeasurementTrackingService.startTracking(
            context = getApplication(),
            sessionId = active.id,
            sessionName = active.name,
            minDistance = _uiState.value.minDistanceMeters,
        )

        // Se nenhum ponto foi registrado ainda, dispara primeira medição imediatamente
        if (_uiState.value.points.isEmpty()) {
            _uiState.value.currentLocation?.let { loc ->
                performMeasurementWithLocation(loc, isAuto = true)
            } ?: performManualMeasurement()
        }
    }

    fun stopAutoMeasurement() {
        MeasurementTrackingService.stopTracking(getApplication())
        _uiState.update {
            it.copy(
                isAutoMeasuring = false,
                infoMessage = "Modo automático pausado.",
            )
        }
    }

    // --- Finalização Manual da Sessão ---

    fun finishCurrentSession() {
        val session = _uiState.value.activeSession ?: return
        if (session.finishedAt != null) return

        stopAutoMeasurement()

        viewModelScope.launch {
            repository.finishSession(session.id)
            val updated = repository.getSessionById(session.id)
            val pts = repository.getPointsForSession(session.id)
            val ms = repository.getMeasurementsForSession(session.id)
            val duration = if (updated?.finishedAt != null) {
                updated.finishedAt.epochSecond - updated.startedAt.epochSecond
            } else 0L

            val summary = SessionFinishedSummary(
                sessionName = session.name,
                totalPoints = pts.size,
                totalMeasurements = ms.size,
                uniqueSsids = ms.map { it.ssid }.distinct().size,
                durationSeconds = duration,
            )

            _uiState.update {
                it.copy(
                    activeSession = updated,
                    isSessionFinished = true,
                    isAutoMeasuring = false,
                    finishedSummary = summary,
                    infoMessage = "Sessão finalizada com sucesso! ${pts.size} pontos e ${ms.size} medições salvas permanentemente.",
                )
            }
        }
    }

    fun dismissFinishedSummary() {
        _uiState.update { it.copy(finishedSummary = null) }
    }

    // --- Diagnósticos e Permissões ---

    fun setViewMode(mode: ScanViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun scanWifiOnly() {
        if (_uiState.value.isScanning || _uiState.value.isMeasuring) return
        _uiState.update { it.copy(isScanning = true, errorMessage = null, infoMessage = null) }

        viewModelScope.launch {
            wifiScanner.scan { result ->
                result.fold(
                    onSuccess = { outcome ->
                        val now = Instant.now()
                        val grouped = WifiScanner.groupBySsid(outcome.networks)
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                lastScannedNetworks = outcome.networks,
                                lastGroupedNetworks = grouped,
                                lastScanFormatted = timeFormatter.format(now),
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                errorMessage = formatErrorMessage(error),
                            )
                        }
                    },
                )
            }
        }
    }

    fun fetchGpsOnly() {
        if (_uiState.value.isFetchingGps || _uiState.value.isMeasuring) return
        _uiState.update { it.copy(isFetchingGps = true, errorMessage = null, infoMessage = null) }

        viewModelScope.launch {
            locationProvider.getCurrentLocation { result ->
                result.fold(
                    onSuccess = { loc ->
                        val now = Instant.now()
                        _uiState.update {
                            it.copy(
                                isFetchingGps = false,
                                currentLocation = loc,
                                lastGpsFormatted = timeFormatter.format(now),
                                infoMessage = "GPS atualizado com sucesso (±${String.format("%.1f", loc.accuracyMeters ?: 0f)}m).",
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isFetchingGps = false,
                                errorMessage = formatErrorMessage(error),
                            )
                        }
                    },
                )
            }
        }
    }

    fun onPermissionsDenied() {
        _uiState.update {
            it.copy(errorMessage = "Permissões de localização, notificações e dispositivos próximos são necessárias.")
        }
    }

    private fun formatErrorMessage(error: Throwable): String {
        return when (error) {
            is WifiDisabledException -> "Wi-Fi desligado. Ative o Wi-Fi para realizar medições."
            is LocationDisabledException -> "GPS desligado. Ative a localização nas configurações do Android."
            is NoLocationFixException -> "Sem sinal de GPS no momento. Tente novamente em local aberto."
            else -> error.message ?: "Ocorreu um erro inesperado."
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationProvider.stopLocationUpdates()
        if (_uiState.value.isAutoMeasuring) {
            MeasurementTrackingService.stopTracking(getApplication())
        }
    }

    companion object {
        fun requiredPermissions(): Array<String> {
            val list = mutableListOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                list.add(android.Manifest.permission.NEARBY_WIFI_DEVICES)
                list.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }

            return list.toTypedArray()
        }
    }
}
