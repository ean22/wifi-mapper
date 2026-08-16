package com.wifimapper.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.location.LocationManagerCompat
import com.wifimapper.model.GpsLocation
import java.time.Instant
import java.util.concurrent.Executors

class LocationProvider(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private var activeLocationListener: LocationListener? = null

    val isLocationEnabled: Boolean
        get() = LocationManagerCompat.isLocationEnabled(locationManager)

    @SuppressLint("MissingPermission")
    fun getCurrentLocation(
        timeoutMs: Long = 10000L,
        onComplete: (Result<GpsLocation>) -> Unit,
    ) {
        if (!isLocationEnabled) {
            onComplete(Result.failure(LocationDisabledException()))
            return
        }

        val executor = Executors.newSingleThreadExecutor()
        val cancellationSignal = CancellationSignal()
        val handler = Handler(Looper.getMainLooper())

        var delivered = false

        fun deliverOnce(result: Result<GpsLocation>) {
            if (delivered) return
            delivered = true
            cancellationSignal.cancel()
            handler.post { onComplete(result) }
        }

        // Timer de timeout para recorrer à última localização conhecida se a busca demorar
        val timeoutRunnable = Runnable {
            val lastKnown = getBestLastKnownLocation()
            if (lastKnown != null) {
                deliverOnce(Result.success(lastKnown.toGpsLocation()))
            } else {
                deliverOnce(Result.failure(NoLocationFixException()))
            }
        }
        handler.postDelayed(timeoutRunnable, timeoutMs)

        try {
            val provider = when {
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> LocationManager.PASSIVE_PROVIDER
            }

            LocationManagerCompat.getCurrentLocation(
                locationManager,
                provider,
                cancellationSignal,
                executor,
            ) { location ->
                handler.removeCallbacks(timeoutRunnable)
                if (location != null) {
                    deliverOnce(Result.success(location.toGpsLocation()))
                } else {
                    val lastKnown = getBestLastKnownLocation()
                    if (lastKnown != null) {
                        deliverOnce(Result.success(lastKnown.toGpsLocation()))
                    } else {
                        deliverOnce(Result.failure(NoLocationFixException()))
                    }
                }
            }
        } catch (_: Exception) {
            requestSingleUpdate(
                onLocation = { loc ->
                    handler.removeCallbacks(timeoutRunnable)
                    deliverOnce(Result.success(loc.toGpsLocation()))
                },
                onError = {
                    handler.removeCallbacks(timeoutRunnable)
                    val lastKnown = getBestLastKnownLocation()
                    if (lastKnown != null) {
                        deliverOnce(Result.success(lastKnown.toGpsLocation()))
                    } else {
                        deliverOnce(Result.failure(NoLocationFixException()))
                    }
                },
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startLocationUpdates(
        minTimeMs: Long = 1000L,
        minDistanceMeters: Float = 0f,
        onLocationChanged: (GpsLocation) -> Unit,
    ) {
        stopLocationUpdates()

        if (!isLocationEnabled) return

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLocationChanged(location.toGpsLocation())
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        activeLocationListener = listener

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
        ).filter { locationManager.isProviderEnabled(it) }

        for (provider in providers) {
            try {
                locationManager.requestLocationUpdates(
                    provider,
                    minTimeMs,
                    minDistanceMeters,
                    listener,
                    Looper.getMainLooper(),
                )
            } catch (_: SecurityException) {
                // Permission not granted
            } catch (_: Exception) {
                // Provider error
            }
        }
    }

    fun stopLocationUpdates() {
        activeLocationListener?.let { listener ->
            try {
                locationManager.removeUpdates(listener)
            } catch (_: Exception) {
                // Ignore
            }
            activeLocationListener = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestSingleUpdate(
        onLocation: (Location) -> Unit,
        onError: () -> Unit,
    ) {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
        ).filter { locationManager.isProviderEnabled(it) }

        if (providers.isEmpty()) {
            onError()
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                locationManager.removeUpdates(this)
                onLocation(location)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try {
            for (provider in providers) {
                locationManager.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            }
        } catch (_: Exception) {
            onError()
        }
    }

    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )

        var bestLocation: Location? = null
        for (provider in providers) {
            try {
                if (!locationManager.isProviderEnabled(provider)) continue
                val loc = locationManager.getLastKnownLocation(provider) ?: continue
                if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                    bestLocation = loc
                }
            } catch (_: SecurityException) {
                // Ignore missing permissions
            } catch (_: IllegalArgumentException) {
                // Ignore unsupported provider
            }
        }
        return bestLocation
    }

    companion object {
        /**
         * Calcula a distância geodésica em metros entre dois pontos geográficos usando a fórmula Haversine.
         */
        fun distanceBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
            val earthRadius = 6371000.0 // Raio da Terra em metros
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0)
            val c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a))
            return (earthRadius * c).toFloat()
        }

        fun Location.toGpsLocation(): GpsLocation {
            return GpsLocation(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = if (hasAccuracy()) accuracy else null,
                altitudeMeters = if (hasAltitude()) altitude else null,
                provider = provider ?: "gps",
                timestamp = Instant.ofEpochMilli(time),
            )
        }
    }
}

class LocationDisabledException : Exception("GPS / Serviços de localização desativados no dispositivo.")
class NoLocationFixException : Exception("Não foi possível obter a posição GPS no momento. Verifique se o GPS está com visão para o céu.")
