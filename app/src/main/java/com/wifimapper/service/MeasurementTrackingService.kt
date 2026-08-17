package com.wifimapper.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.wifimapper.MainActivity
import com.wifimapper.data.db.AppDatabase
import com.wifimapper.data.repository.SessionRepository
import com.wifimapper.model.GpsLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant

class MeasurementTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null

    private lateinit var locationProvider: LocationProvider
    private lateinit var wifiScanner: WifiScanner
    private lateinit var repository: SessionRepository
    private lateinit var notificationManager: NotificationManager

    private var currentSessionId: Long = -1L
    private var sessionName: String = "Sessão"
    private var minDistanceMeters: Double = 5.0

    private var lastRecordedLocation: GpsLocation? = null
    private var isCurrentlyMeasuring = false

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        locationProvider = LocationProvider(this)
        wifiScanner = WifiScanner(this)
        val db = AppDatabase.getInstance(this)
        repository = SessionRepository(db.sessionDao(), db.pointDao(), db.measurementDao())
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        createNotificationChannels()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        when (action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                currentSessionId = intent?.getLongExtra(EXTRA_SESSION_ID, -1L) ?: -1L
                sessionName = intent?.getStringExtra(EXTRA_SESSION_NAME) ?: "Sessão"
                minDistanceMeters = intent?.getDoubleExtra(EXTRA_MIN_DISTANCE, 5.0) ?: 5.0

                if (currentSessionId <= 0) {
                    stopTrackingAndSelf()
                    return START_NOT_STICKY
                }

                startForegroundServiceNotification()
                startLocationMonitoring()
            }
        }

        return START_STICKY
    }

    private fun startForegroundServiceNotification() {
        val notification = buildOngoingNotification(
            title = "Mapeando Wi-Fi em Segundo Plano",
            text = "Sessão: $sessionName • Medições a cada ${minDistanceMeters.toInt()}m (Tela bloqueada ativa)",
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startLocationMonitoring() {
        locationProvider.startLocationUpdates(minTimeMs = 1500L, minDistanceMeters = 0f) { currentLocation ->
            checkAndTriggerMeasurement(currentLocation)
        }
    }

    private fun checkAndTriggerMeasurement(currentLocation: GpsLocation) {
        if (isCurrentlyMeasuring) return

        val lastLoc = lastRecordedLocation
        val distance = if (lastLoc != null) {
            LocationProvider.distanceBetween(
                lastLoc.latitude,
                lastLoc.longitude,
                currentLocation.latitude,
                currentLocation.longitude,
            )
        } else null

        val shouldMeasure = (distance == null) || (distance >= minDistanceMeters)

        if (shouldMeasure) {
            performBackgroundScanAndRecord(currentLocation)
        }
    }

    private fun performBackgroundScanAndRecord(location: GpsLocation) {
        isCurrentlyMeasuring = true

        wifiScanner.scan { scanResult ->
            scanResult.fold(
                onSuccess = { outcome ->
                    serviceScope.launch {
                        try {
                            val point = repository.recordPointWithMeasurements(
                                sessionId = currentSessionId,
                                location = location,
                                scannedNetworks = outcome.networks,
                            )
                            lastRecordedLocation = location
                            isCurrentlyMeasuring = false

                            // Atualiza notificação com dados recentes
                            val updatedNotif = buildOngoingNotification(
                                title = "Mapeando Wi-Fi em Segundo Plano",
                                text = "Ponto #${point.pointIndex}: ${outcome.networks.size} redes salvas • Distância: ${minDistanceMeters.toInt()}m",
                            )
                            notificationManager.notify(NOTIFICATION_ID, updatedNotif)
                        } catch (e: Exception) {
                            isCurrentlyMeasuring = false
                            handleFatalError("Erro ao salvar medição no banco: ${e.message}")
                        }
                    }
                },
                onFailure = { error ->
                    isCurrentlyMeasuring = false
                    handleFatalError(formatErrorMessage(error))
                },
            )
        }
    }

    private fun handleFatalError(errorMessage: String) {
        serviceScope.launch {
            try {
                if (currentSessionId > 0) {
                    repository.finishSession(currentSessionId)
                }
            } catch (_: Exception) {}

            showErrorNotification(errorMessage)
            stopTrackingAndSelf()
        }
    }

    private fun stopTrackingAndSelf() {
        locationProvider.stopLocationUpdates()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        isRunning = false
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "WiFiMapper:MeasurementTrackingWakeLock",
            ).apply {
                acquire(12 * 60 * 60 * 1000L) // Limite de 12 horas
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) it.release()
            }
            wakeLock = null
        } catch (_: Exception) {}
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val trackingChannel = NotificationChannel(
                CHANNEL_ID,
                "Mapeamento Wi-Fi em Execução",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Notificação persistente durante a coleta de sinal em segundo plano."
            }

            val errorChannel = NotificationChannel(
                ERROR_CHANNEL_ID,
                "Alertas e Erros de Coleta",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Notificações de finalização de sessão por erro."
            }

            notificationManager.createNotificationChannel(trackingChannel)
            notificationManager.createNotificationChannel(errorChannel)
        }
    }

    private fun buildOngoingNotification(title: String, text: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun showErrorNotification(errorMessage: String) {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val errorNotification = NotificationCompat.Builder(this, ERROR_CHANNEL_ID)
            .setContentTitle("Sessão Finalizada por Erro")
            .setContentText("A coleta foi interrompida e salva: $errorMessage")
            .setStyle(NotificationCompat.BigTextStyle().bigText("A coleta da sessão \"$sessionName\" foi finalizada automaticamente devido ao seguinte erro:\n$errorMessage"))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        notificationManager.notify(ERROR_NOTIFICATION_ID, errorNotification)
    }

    private fun formatErrorMessage(error: Throwable): String {
        return when (error) {
            is WifiDisabledException -> "Wi-Fi foi desligado durante a coleta."
            is LocationDisabledException -> "GPS / Localização foi desativada no dispositivo."
            is NoLocationFixException -> "Sinal de GPS perdido por tempo prolongado."
            else -> error.message ?: "Erro desconhecido durante a leitura."
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        locationProvider.stopLocationUpdates()
        releaseWakeLock()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "wifi_mapper_tracking_channel"
        const val ERROR_CHANNEL_ID = "wifi_mapper_error_channel"
        const val NOTIFICATION_ID = 1001
        const val ERROR_NOTIFICATION_ID = 1002

        const val ACTION_START = "com.wifimapper.ACTION_START_TRACKING"
        const val ACTION_STOP = "com.wifimapper.ACTION_STOP_TRACKING"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_SESSION_NAME = "extra_session_name"
        const val EXTRA_MIN_DISTANCE = "extra_min_distance"

        var isRunning = false
            private set

        fun startTracking(context: Context, sessionId: Long, sessionName: String, minDistance: Double) {
            val intent = Intent(context, MeasurementTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_SESSION_NAME, sessionName)
                putExtra(EXTRA_MIN_DISTANCE, minDistance)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopTracking(context: Context) {
            val intent = Intent(context, MeasurementTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
