package com.wifimapper.service

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import com.wifimapper.model.GroupedSsidNetwork
import com.wifimapper.model.ScannedNetwork

class WifiScanner(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val wifiManager: WifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    val isWifiEnabled: Boolean
        get() = wifiManager.isWifiEnabled

    @SuppressLint("MissingPermission")
    fun scan(onComplete: (Result<ScanOutcome>) -> Unit) {
        if (!wifiManager.isWifiEnabled) {
            onComplete(Result.failure(WifiDisabledException()))
            return
        }

        var receiverRegistered = false
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
                unregisterSafely(ctx, this)
                receiverRegistered = false
                deliverResults(usedCachedResults = false, onComplete)
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, filter)
        }
        receiverRegistered = true

        @Suppress("DEPRECATION")
        val scanStarted = wifiManager.startScan()
        if (!scanStarted) {
            unregisterSafely(appContext, receiver)
            receiverRegistered = false
            deliverResults(usedCachedResults = true, onComplete)
        }
    }

    @SuppressLint("MissingPermission")
    private fun deliverResults(
        usedCachedResults: Boolean,
        onComplete: (Result<ScanOutcome>) -> Unit,
    ) {
        val rawResults = wifiManager.scanResults ?: emptyList()
        val networks = deduplicateAndParse(rawResults)
        onComplete(
            Result.success(
                ScanOutcome(
                    networks = networks,
                    usedCachedResults = usedCachedResults,
                ),
            ),
        )
    }

    private fun unregisterSafely(context: Context, receiver: BroadcastReceiver) {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered.
        }
    }

    companion object {
        private const val UNKNOWN_SSID = "<unknown ssid>"

        fun formatSsid(rawSsid: String?): Pair<String, Boolean> {
            val isHidden = rawSsid.isNullOrBlank() ||
                rawSsid.equals(UNKNOWN_SSID, ignoreCase = true)
            val displayName = if (isHidden) "Rede oculta" else rawSsid
            return displayName to isHidden
        }

        fun parseChannelWidth(channelWidth: Int): String {
            return when (channelWidth) {
                ScanResult.CHANNEL_WIDTH_20MHZ -> "20 MHz"
                ScanResult.CHANNEL_WIDTH_40MHZ -> "40 MHz"
                ScanResult.CHANNEL_WIDTH_80MHZ -> "80 MHz"
                ScanResult.CHANNEL_WIDTH_160MHZ -> "160 MHz"
                ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> "80+80 MHz"
                5 -> "320 MHz" // ScanResult.CHANNEL_WIDTH_320MHZ adicionado no Android 13/14
                else -> "20 MHz"
            }
        }

        fun parseBand(frequencyMhz: Int): String {
            return when {
                frequencyMhz in 2400..2495 -> "2.4 GHz"
                frequencyMhz in 4900..5895 -> "5 GHz"
                frequencyMhz in 5925..7125 -> "6 GHz"
                frequencyMhz > 58000 -> "60 GHz"
                else -> if (frequencyMhz > 0) "${frequencyMhz} MHz" else "Desconhecida"
            }
        }

        @SuppressLint("MissingPermission")
        fun deduplicateAndParse(results: List<ScanResult>): List<ScannedNetwork> {
            return results
                .filter { it.BSSID != null && it.BSSID.isNotBlank() }
                .groupBy { it.BSSID.uppercase() }
                .map { (_, duplicates) -> duplicates.maxBy { it.level } }
                .map { result ->
                    val (displaySsid, isHidden) = formatSsid(result.SSID)
                    val width = parseChannelWidth(result.channelWidth)
                    val band = parseBand(result.frequency)
                    ScannedNetwork(
                        ssid = displaySsid,
                        bssid = result.BSSID.uppercase(),
                        dbm = result.level,
                        frequencyMhz = result.frequency,
                        channelWidth = width,
                        band = band,
                        isHidden = isHidden,
                    )
                }
                .sortedByDescending { it.dbm }
        }

        fun groupBySsid(networks: List<ScannedNetwork>): List<GroupedSsidNetwork> {
            return networks
                .groupBy { it.ssid }
                .map { (ssid, aps) ->
                    val sortedAps = aps.sortedByDescending { it.dbm }
                    GroupedSsidNetwork(
                        ssid = ssid,
                        isHidden = sortedAps.firstOrNull()?.isHidden ?: false,
                        bestDbm = sortedAps.first().dbm,
                        accessPoints = sortedAps,
                    )
                }
                .sortedByDescending { it.bestDbm }
        }
    }
}

data class ScanOutcome(
    val networks: List<ScannedNetwork>,
    val usedCachedResults: Boolean,
)

class WifiDisabledException : Exception("Wi-Fi desligado")
