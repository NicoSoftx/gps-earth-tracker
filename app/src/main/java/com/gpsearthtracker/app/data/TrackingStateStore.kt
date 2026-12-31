package com.gpsearthtracker.app.data

import com.gpsearthtracker.app.domain.PayloadComposer
import com.gpsearthtracker.app.model.ApiLogEntry
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.TrackPoint
import com.gpsearthtracker.app.model.TrackingRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Almacén reactivo en memoria que conecta el Foreground Service con la interfaz Compose.
 */
object TrackingStateStore {

    private const val MAX_TRACK_POINTS = 2000
    private const val MAX_API_LOGS = 80

    private val logIdGen = AtomicLong(1L)
    private val _state = MutableStateFlow(TrackingRuntimeState())
    val state: StateFlow<TrackingRuntimeState> = _state.asStateFlow()

    fun setServiceRunning(running: Boolean) {
        _state.update { current ->
            current.copy(
                isServiceRunning = running,
                serviceStartedAtMs = if (running) (current.serviceStartedAtMs ?: System.currentTimeMillis()) else null
            )
        }
    }

    fun updateTelemetry(telemetry: GpsTelemetry) {
        _state.update { current ->
            val newTrack = current.trackPoints.toMutableList()
            var newDistance = current.totalDistanceMeters
            var newCount = current.totalPointsRecorded

            if (telemetry.hasFix) {
                val prev = newTrack.lastOrNull()
                val shouldAppend = if (prev == null) {
                    true
                } else {
                    val dist = PayloadComposer.distanceMeters(
                        prev.latitude, prev.longitude,
                        telemetry.latitude, telemetry.longitude
                    )
                    // Filtrar saltos irreales o duplicados exactos
                    if (dist >= 1.5) {
                        newDistance += dist
                        true
                    } else {
                        false
                    }
                }
                if (shouldAppend) {
                    newTrack.add(
                        TrackPoint(
                            latitude = telemetry.latitude,
                            longitude = telemetry.longitude,
                            altitudeMeters = telemetry.altitudeMeters,
                            speedKmh = telemetry.speedKmh,
                            bearingDegrees = telemetry.bearingDegrees,
                            timestampEpochMs = telemetry.timestampEpochMs
                        )
                    )
                    if (newTrack.size > MAX_TRACK_POINTS) {
                        newTrack.removeAt(0)
                    }
                }
                newCount += 1
            }

            current.copy(
                telemetry = telemetry,
                totalPointsRecorded = newCount,
                totalDistanceMeters = newDistance,
                trackPoints = newTrack
            )
        }
    }

    fun updateSatellites(used: Int, visible: Int) {
        _state.update { current ->
            current.copy(
                telemetry = current.telemetry.copy(
                    satellitesUsed = used,
                    satellitesVisible = visible
                )
            )
        }
    }

    fun recordApiResult(
        success: Boolean,
        httpCode: Int?,
        latencyMs: Long,
        summary: String,
        payloadPreview: String,
        responsePreview: String
    ) {
        val entry = ApiLogEntry(
            id = logIdGen.getAndIncrement(),
            timestampEpochMs = System.currentTimeMillis(),
            success = success,
            httpCode = httpCode,
            latencyMs = latencyMs,
            summary = summary,
            payloadPreview = payloadPreview.take(800),
            responsePreview = responsePreview.take(500)
        )
        _state.update { current ->
            val updatedLogs = (listOf(entry) + current.apiLogs).take(MAX_API_LOGS)
            current.copy(
                totalApiSuccess = current.totalApiSuccess + if (success) 1 else 0,
                totalApiErrors = current.totalApiErrors + if (success) 0 else 1,
                lastSyncMessage = summary,
                lastSyncSuccess = success,
                apiLogs = updatedLogs
            )
        }
    }

    fun clearTrackAndLogs() {
        _state.update { current ->
            current.copy(
                totalPointsRecorded = 0,
                totalDistanceMeters = 0.0,
                totalApiSuccess = 0,
                totalApiErrors = 0,
                lastSyncMessage = "Historial reiniciado",
                lastSyncSuccess = null,
                trackPoints = emptyList(),
                apiLogs = emptyList()
            )
        }
    }
}
