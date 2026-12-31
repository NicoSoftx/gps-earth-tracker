package com.gpsearthtracker.app.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gpsearthtracker.app.MainActivity
import com.gpsearthtracker.app.R
import com.gpsearthtracker.app.data.ConfigRepository
import com.gpsearthtracker.app.data.TrackingStateStore
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.TrackerConfig
import com.gpsearthtracker.app.network.GpsApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Servicio en primer plano (Foreground Service) que mantiene activo el receptor GPS/GNSS
 * incluso cuando la aplicación está en segundo plano o la pantalla está apagada,
 * y envía periódicamente los elementos configurados a la API remota.
 */
class GpsTrackingService : Service() {

    companion object {
        const val ACTION_START = "com.gpsearthtracker.app.action.START"
        const val ACTION_STOP = "com.gpsearthtracker.app.action.STOP"
        const val ACTION_SEND_NOW = "com.gpsearthtracker.app.action.SEND_NOW"

        private const val NOTIFICATION_CHANNEL_ID = "gps_earth_tracker_channel"
        private const val NOTIFICATION_ID = 1001

        fun startService(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun triggerImmediateSend(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_SEND_NOW
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager
    private lateinit var configRepository: ConfigRepository
    private val apiClient = GpsApiClient()

    private var currentConfig: TrackerConfig = TrackerConfig()
    private var configObserverJob: Job? = null
    private var lastGpsFixMs: Long = 0L
    private var lastApiSentMs: Long = 0L
    private var satellitesUsed: Int = 0
    private var satellitesVisible: Int = 0
    private var isLocationListening: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleNewLocation(location)
        }

        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            val total = status.satelliteCount
            for (i in 0 until total) {
                if (status.usedInFix(i)) used++
            }
            satellitesUsed = used
            satellitesVisible = total
            TrackingStateStore.updateSatellites(used, total)
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        configRepository = ConfigRepository(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }

            ACTION_SEND_NOW -> {
                serviceScope.launch {
                    val telemetry = TrackingStateStore.state.value.telemetry
                    val cfg = configRepository.getCurrentConfig()
                    sendTelemetryToApi(telemetry, cfg, force = true)
                }
                return START_STICKY
            }

            ACTION_START, null -> {
                if (!hasLocationPermission()) {
                    TrackingStateStore.setServiceRunning(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground(TrackingStateStore.state.value.telemetry)
                TrackingStateStore.setServiceRunning(true)
                observeConfigAndStartUpdates()
                return START_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopLocationUpdates()
        configObserverJob?.cancel()
        serviceScope.cancel()
        TrackingStateStore.setServiceRunning(false)
        super.onDestroy()
    }

    private fun observeConfigAndStartUpdates() {
        if (configObserverJob != null) return
        configObserverJob = serviceScope.launch {
            configRepository.configFlow.collectLatest { updated ->
                val needsResubscribe = !isLocationListening ||
                    updated.gpsIntervalSec != currentConfig.gpsIntervalSec ||
                    updated.gpsMinDistanceMeters != currentConfig.gpsMinDistanceMeters
                currentConfig = updated
                if (needsResubscribe) {
                    mainHandler.post {
                        restartLocationUpdates(updated)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun restartLocationUpdates(config: TrackerConfig) {
        if (!hasLocationPermission()) return
        stopLocationUpdates()

        val intervalMs = (config.gpsIntervalSec.coerceAtLeast(1) * 1000L)
        val minDist = config.gpsMinDistanceMeters.coerceAtLeast(0f)

        try {
            // 1. Última ubicación conocida para mostrar datos inmediatos en pantalla
            val lastGps = runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
            val lastNet = runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            val bestLast = when {
                lastGps != null && lastNet != null -> if (lastGps.time >= lastNet.time) lastGps else lastNet
                else -> lastGps ?: lastNet
            }
            if (bestLast != null && !TrackingStateStore.state.value.telemetry.hasFix) {
                handleNewLocation(bestLast, allowApiSend = false)
            }

            // 2. Proveedor GPS principal (alta precisión)
            if (locationManager.allProviders.contains(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMs,
                    minDist,
                    locationListener,
                    Looper.getMainLooper()
                )
            }

            // 3. Proveedor de red como respaldo inicial en interiores
            if (locationManager.allProviders.contains(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    (intervalMs * 2).coerceAtLeast(10_000L),
                    minDist,
                    locationListener,
                    Looper.getMainLooper()
                )
            }

            // 4. Escuchar estado GNSS (satélites visibles y usados en el fix)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.registerGnssStatusCallback(mainExecutor, gnssCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager.registerGnssStatusCallback(gnssCallback, mainHandler)
            }
            isLocationListening = true
        } catch (_: SecurityException) {
            stopTrackingAndSelf()
        } catch (_: Exception) {
            // Ignorar si algún proveedor no está disponible en el dispositivo
        }
    }

    private fun stopLocationUpdates() {
        if (!isLocationListening) return
        runCatching { locationManager.removeUpdates(locationListener) }
        runCatching { locationManager.unregisterGnssStatusCallback(gnssCallback) }
        isLocationListening = false
    }

    private fun handleNewLocation(location: Location, allowApiSend: Boolean = true) {
        val now = System.currentTimeMillis()
        val provider = location.provider ?: "unknown"

        // Si ya tenemos señal GPS reciente (<15s), ignorar lecturas de red menos precisas
        if (provider == LocationManager.GPS_PROVIDER) {
            lastGpsFixMs = now
        } else if (now - lastGpsFixMs < 15_000L) {
            return
        }

        val mslAlt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && location.hasMslAltitude()) {
            location.mslAltitudeMeters
        } else {
            null
        }

        val verticalAcc = if (location.hasVerticalAccuracy()) {
            location.verticalAccuracyMeters
        } else {
            null
        }

        val speedAcc = if (location.hasSpeedAccuracy()) {
            location.speedAccuracyMetersPerSecond
        } else {
            null
        }

        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }

        val telemetry = GpsTelemetry(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else 0.0,
            mslAltitudeMeters = mslAlt,
            speedMs = if (location.hasSpeed()) location.speed else 0f,
            bearingDegrees = if (location.hasBearing()) location.bearing else 0f,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
            verticalAccuracyMeters = verticalAcc,
            speedAccuracyMs = speedAcc,
            provider = provider,
            timestampEpochMs = if (location.time > 0L) location.time else now,
            satellitesUsed = satellitesUsed,
            satellitesVisible = satellitesVisible,
            batteryPercent = readBatteryPercent(),
            isMock = isMock,
            hasFix = true
        )

        TrackingStateStore.updateTelemetry(telemetry)
        updateNotification(telemetry)

        if (allowApiSend) {
            val sendIntervalMs = currentConfig.apiSendIntervalSec.coerceAtLeast(2) * 1000L
            if (now - lastApiSentMs >= sendIntervalMs) {
                lastApiSentMs = now
                val configSnapshot = currentConfig
                serviceScope.launch {
                    sendTelemetryToApi(telemetry, configSnapshot, force = false)
                }
            }
        }
    }

    private suspend fun sendTelemetryToApi(
        telemetry: GpsTelemetry,
        config: TrackerConfig,
        force: Boolean
    ) {
        if (!force && config.endpointUrl.isBlank()) return
        val result = apiClient.sendTelemetry(telemetry, config)
        TrackingStateStore.recordApiResult(
            success = result.success,
            httpCode = result.httpCode,
            latencyMs = result.latencyMs,
            summary = result.summary,
            payloadPreview = result.payloadSent,
            responsePreview = result.responseBody
        )
        updateNotification(TrackingStateStore.state.value.telemetry)
    }

    private fun readBatteryPercent(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun promoteToForeground(telemetry: GpsTelemetry) {
        val notification = buildNotification(telemetry)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun updateNotification(telemetry: GpsTelemetry) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(telemetry))
    }

    private fun buildNotification(telemetry: GpsTelemetry): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GpsTrackingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val state = TrackingStateStore.state.value
        val contentText = if (telemetry.hasFix) {
            String.format(
                Locale.US,
                "%.5f, %.5f | %.1f km/h | Sat: %d | %s",
                telemetry.latitude,
                telemetry.longitude,
                telemetry.speedKmh,
                telemetry.satellitesUsed,
                state.lastSyncMessage
            )
        } else {
            "Buscando señal GPS... (${state.lastSyncMessage})"
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("GPS Earth Tracker • ${currentConfig.displayName}")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_media_pause, "Detener", stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Servicio GPS en segundo plano",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Mantiene activo el rastreo GPS y envío de telemetría a la API"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun stopTrackingAndSelf() {
        stopLocationUpdates()
        TrackingStateStore.setServiceRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
