package com.wifimapper.ui.measurement

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifimapper.model.GroupedSsidNetwork
import com.wifimapper.model.ScannedNetwork
import com.wifimapper.service.WifiDisabledException
import com.wifimapper.service.WifiScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ScanViewMode {
    BY_SSID,
    BY_BSSID,
}

data class MeasurementUiState(
    val isScanning: Boolean = false,
    val networks: List<ScannedNetwork> = emptyList(),
    val groupedNetworks: List<GroupedSsidNetwork> = emptyList(),
    val viewMode: ScanViewMode = ScanViewMode.BY_SSID,
    val apCount: Int = 0,
    val ssidCount: Int = 0,
    val lastScanAt: Instant? = null,
    val lastScanFormatted: String = "—",
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

class MeasurementViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val wifiScanner = WifiScanner(application)

    private val _uiState = MutableStateFlow(MeasurementUiState())
    val uiState: StateFlow<MeasurementUiState> = _uiState.asStateFlow()

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        .withZone(ZoneId.systemDefault())

    fun scanNetworks() {
        if (_uiState.value.isScanning) return

        _uiState.update {
            it.copy(
                isScanning = true,
                errorMessage = null,
                infoMessage = null,
            )
        }

        viewModelScope.launch {
            wifiScanner.scan { result ->
                result.fold(
                    onSuccess = { outcome ->
                        val now = Instant.now()
                        val grouped = WifiScanner.groupBySsid(outcome.networks)
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                networks = outcome.networks,
                                groupedNetworks = grouped,
                                apCount = outcome.networks.size,
                                ssidCount = grouped.size,
                                lastScanAt = now,
                                lastScanFormatted = timeFormatter.format(now),
                                infoMessage = buildInfoMessage(outcome.usedCachedResults),
                            )
                        }
                    },
                    onFailure = { error ->
                        _uiState.update {
                            it.copy(
                                isScanning = false,
                                errorMessage = when (error) {
                                    is WifiDisabledException ->
                                        "Wi-Fi desligado. Ative o Wi-Fi e tente novamente."
                                    else -> error.message ?: "Falha ao escanear redes."
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    fun setViewMode(mode: ScanViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun onPermissionsDenied() {
        _uiState.update {
            it.copy(
                errorMessage = "Permissão necessária para escanear redes Wi-Fi.",
            )
        }
    }

    private fun buildInfoMessage(usedCachedResults: Boolean): String? {
        return when {
            usedCachedResults ->
                "Scan limitado pelo Android. Exibindo último resultado disponível do cache do sistema."
            else -> null
        }
    }

    companion object {
        fun requiredPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(
                    android.Manifest.permission.NEARBY_WIFI_DEVICES,
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                )
            } else {
                arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
    }
}
