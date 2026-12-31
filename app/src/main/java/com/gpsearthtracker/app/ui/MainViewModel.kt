package com.gpsearthtracker.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gpsearthtracker.app.data.ConfigRepository
import com.gpsearthtracker.app.data.TrackingStateStore
import com.gpsearthtracker.app.domain.PayloadComposer
import com.gpsearthtracker.app.model.GpsField
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.HttpMethod
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackerConfig
import com.gpsearthtracker.app.model.TrackingRuntimeState
import com.gpsearthtracker.app.network.GpsApiClient
import com.gpsearthtracker.app.service.GpsTrackingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel principal que expone el estado del servicio GPS, la configuración editable
 * y las acciones de envío, prueba de API y exportación a Google Earth.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val configRepository = ConfigRepository(application.applicationContext)
    private val apiClient = GpsApiClient()

    val runtimeState: StateFlow<TrackingRuntimeState> = TrackingStateStore.state

    val savedConfig: StateFlow<TrackerConfig> = configRepository.configFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TrackerConfig()
    )

    private val _draftConfig = MutableStateFlow(TrackerConfig())
    val draftConfig: StateFlow<TrackerConfig> = _draftConfig.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

    private var hasInitializedDraft = false

    init {
        viewModelScope.launch {
            configRepository.configFlow.collect { stored ->
                if (!hasInitializedDraft) {
                    _draftConfig.value = stored
                    hasInitializedDraft = true
                }
            }
        }
    }

    fun startTrackingService() {
        GpsTrackingService.startService(getApplication())
    }

    fun stopTrackingService() {
        GpsTrackingService.stopService(getApplication())
    }

    fun sendNow() {
        val state = runtimeState.value
        val telemetryToSend = if (state.telemetry.hasFix) {
            state.telemetry
        } else {
            sampleTelemetryForPreview()
        }
        viewModelScope.launch {
            _isTestingApi.value = true
            val cfg = _draftConfig.value
            configRepository.saveConfig(cfg)
            val result = apiClient.sendTelemetry(telemetryToSend, cfg)
            TrackingStateStore.recordApiResult(
                success = result.success,
                httpCode = result.httpCode,
                latencyMs = result.latencyMs,
                summary = result.summary,
                payloadPreview = result.payloadSent,
                responsePreview = result.responseBody
            )
            _statusBanner.value = if (result.success) {
                "Envío exitoso: ${result.summary}"
            } else {
                "Error al enviar: ${result.summary}"
            }
            _isTestingApi.value = false
        }
    }

    fun updateDraft(transform: (TrackerConfig) -> TrackerConfig) {
        val updated = transform(_draftConfig.value)
        _draftConfig.value = updated
        viewModelScope.launch {
            configRepository.saveConfig(updated)
        }
    }

    fun updateEndpointUrl(url: String) = updateDraft { it.copy(endpointUrl = url) }
    fun updateHttpMethod(method: HttpMethod) = updateDraft { it.copy(httpMethod = method) }
    fun updatePayloadFormat(format: PayloadFormat) = updateDraft { it.copy(payloadFormat = format) }
    fun updateAuthHeaderName(name: String) = updateDraft { it.copy(authHeaderName = name) }
    fun updateAuthHeaderValue(value: String) = updateDraft { it.copy(authHeaderValue = value) }
    fun updateDeviceId(id: String) = updateDraft { it.copy(deviceId = id) }
    fun updateDeviceAlias(alias: String) = updateDraft { it.copy(deviceAlias = alias) }
    fun updateGpsInterval(sec: Int) = updateDraft { it.copy(gpsIntervalSec = sec.coerceIn(1, 300)) }
    fun updateMinDistance(meters: Float) = updateDraft { it.copy(gpsMinDistanceMeters = meters.coerceIn(0f, 1000f)) }
    fun updateApiSendInterval(sec: Int) = updateDraft { it.copy(apiSendIntervalSec = sec.coerceIn(2, 600)) }
    fun updateAutoStartOnBoot(enabled: Boolean) = updateDraft { it.copy(autoStartOnBoot = enabled) }

    fun toggleField(field: GpsField, enabled: Boolean) = updateDraft { cfg ->
        val next = cfg.enabledFields.toMutableSet()
        if (enabled) next.add(field) else next.remove(field)
        cfg.copy(enabledFields = next)
    }

    fun updateCustomKey(field: GpsField, customKey: String) = updateDraft { cfg ->
        val next = cfg.customKeyNames.toMutableMap()
        if (customKey.isBlank() || customKey.trim() == field.defaultKey) {
            next.remove(field)
        } else {
            next[field] = customKey
        }
        cfg.copy(customKeyNames = next)
    }

    fun selectAllFields() = updateDraft { it.copy(enabledFields = GpsField.entries.toSet()) }

    fun selectBasicEarthFields() = updateDraft { it.copy(enabledFields = GpsField.basicEarthSet) }

    fun resetCustomKeys() = updateDraft { it.copy(customKeyNames = emptyMap()) }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearHistory() {
        TrackingStateStore.clearTrackAndLogs()
        _statusBanner.value = "Ruta e historial limpiados"
    }

    fun buildLivePayloadPreview(): String {
        val current = runtimeState.value.telemetry
        val source = if (current.hasFix) current else sampleTelemetryForPreview()
        return PayloadComposer.compose(source, _draftConfig.value, pretty = true)
    }

    private fun sampleTelemetryForPreview(): GpsTelemetry = GpsTelemetry(
        latitude = 4.7109886,
        longitude = -74.0720920,
        altitudeMeters = 2640.5,
        speedMs = 11.2f,
        bearingDegrees = 142.0f,
        accuracyMeters = 4.2f,
        verticalAccuracyMeters = 6.5f,
        provider = "gps",
        timestampEpochMs = System.currentTimeMillis(),
        satellitesUsed = 12,
        satellitesVisible = 19,
        batteryPercent = 84,
        hasFix = false
    )
}
