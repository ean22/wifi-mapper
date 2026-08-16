package com.wifimapper.service

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.Build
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
        val networks = deduplicateAndParse(wifiManager.scanResults)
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

        @SuppressLint("MissingPermission")
        fun deduplicateAndParse(results: List<android.net.wifi.ScanResult>): List<ScannedNetwork> {
            return results
                .filter { it.BSSID.isNotBlank() }
                .groupBy { it.BSSID.uppercase() }
                .map { (_, duplicates) -> duplicates.maxBy { it.level } }
                .map { result ->
                    val (displaySsid, isHidden) = formatSsid(result.SSID)
                    ScannedNetwork(
                        ssid = displaySsid,
                        bssid = result.BSSID,
                        dbm = result.level,
                        isHidden = isHidden,
                    )
                }
                .sortedByDescending { it.dbm }
        }
    }
}

data class ScanOutcome(
    val networks: List<ScannedNetwork>,
    val usedCachedResults: Boolean,
)

class WifiDisabledException : Exception("Wi-Fi desligado")
