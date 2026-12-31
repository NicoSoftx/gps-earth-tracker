package com.gpsearthtracker.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gpsearthtracker.app.model.GpsField
import com.gpsearthtracker.app.model.HttpMethod
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.trackerDataStore: DataStore<Preferences> by preferencesDataStore(name = "gps_earth_tracker_config")

/**
 * Repositorio persistente basado en Jetpack DataStore para guardar la configuración
 * de la API, intervalos de muestreo y composición de elementos GPS.
 */
class ConfigRepository(private val context: Context) {

    private object Keys {
        val ENDPOINT_URL = stringPreferencesKey("endpoint_url")
        val HTTP_METHOD = stringPreferencesKey("http_method")
        val PAYLOAD_FORMAT = stringPreferencesKey("payload_format")
        val AUTH_HEADER_NAME = stringPreferencesKey("auth_header_name")
        val AUTH_HEADER_VALUE = stringPreferencesKey("auth_header_value")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_ALIAS = stringPreferencesKey("device_alias")
        val GPS_INTERVAL_SEC = intPreferencesKey("gps_interval_sec")
        val GPS_MIN_DISTANCE_M = floatPreferencesKey("gps_min_distance_m")
        val API_SEND_INTERVAL_SEC = intPreferencesKey("api_send_interval_sec")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val ENABLED_FIELDS = stringSetPreferencesKey("enabled_fields")

        fun customKey(field: GpsField) = stringPreferencesKey("custom_key_${field.name}")
    }

    val configFlow: Flow<TrackerConfig> = context.trackerDataStore.data.map { prefs ->
        val defaultConfig = TrackerConfig()

        val storedEnabledSet = prefs[Keys.ENABLED_FIELDS]?.mapNotNull { name ->
            runCatching { GpsField.valueOf(name) }.getOrNull()
        }?.toSet()

        // Si el usuario viene de v1.0.0 (donde aún no existía DEVICE_ALIAS), activarlo por defecto la primera vez
        val enabledSet = when {
            storedEnabledSet == null -> defaultConfig.enabledFields
            prefs[Keys.DEVICE_ALIAS] == null -> storedEnabledSet + GpsField.DEVICE_ALIAS
            else -> storedEnabledSet
        }

        val customKeys = buildMap {
            for (field in GpsField.entries) {
                val custom = prefs[Keys.customKey(field)]
                if (!custom.isNullOrBlank()) {
                    put(field, custom)
                }
            }
        }

        val method = prefs[Keys.HTTP_METHOD]?.let {
            runCatching { HttpMethod.valueOf(it) }.getOrNull()
        } ?: defaultConfig.httpMethod

        val format = prefs[Keys.PAYLOAD_FORMAT]?.let {
            runCatching { PayloadFormat.valueOf(it) }.getOrNull()
        } ?: defaultConfig.payloadFormat

        TrackerConfig(
            endpointUrl = prefs[Keys.ENDPOINT_URL] ?: defaultConfig.endpointUrl,
            httpMethod = method,
            payloadFormat = format,
            authHeaderName = prefs[Keys.AUTH_HEADER_NAME] ?: defaultConfig.authHeaderName,
            authHeaderValue = prefs[Keys.AUTH_HEADER_VALUE] ?: defaultConfig.authHeaderValue,
            deviceId = prefs[Keys.DEVICE_ID] ?: defaultConfig.deviceId,
            deviceAlias = prefs[Keys.DEVICE_ALIAS] ?: defaultConfig.deviceAlias,
            gpsIntervalSec = (prefs[Keys.GPS_INTERVAL_SEC] ?: defaultConfig.gpsIntervalSec).coerceIn(1, 300),
            gpsMinDistanceMeters = (prefs[Keys.GPS_MIN_DISTANCE_M] ?: defaultConfig.gpsMinDistanceMeters).coerceIn(0f, 1000f),
            apiSendIntervalSec = (prefs[Keys.API_SEND_INTERVAL_SEC] ?: defaultConfig.apiSendIntervalSec).coerceIn(2, 600),
            autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: defaultConfig.autoStartOnBoot,
            enabledFields = enabledSet,
            customKeyNames = customKeys
        )
    }

    suspend fun getCurrentConfig(): TrackerConfig = configFlow.first()

    suspend fun saveConfig(config: TrackerConfig) {
        context.trackerDataStore.edit { prefs ->
            prefs[Keys.ENDPOINT_URL] = config.endpointUrl
            prefs[Keys.HTTP_METHOD] = config.httpMethod.name
            prefs[Keys.PAYLOAD_FORMAT] = config.payloadFormat.name
            prefs[Keys.AUTH_HEADER_NAME] = config.authHeaderName
            prefs[Keys.AUTH_HEADER_VALUE] = config.authHeaderValue
            prefs[Keys.DEVICE_ID] = config.deviceId
            prefs[Keys.DEVICE_ALIAS] = config.deviceAlias
            prefs[Keys.GPS_INTERVAL_SEC] = config.gpsIntervalSec
            prefs[Keys.GPS_MIN_DISTANCE_M] = config.gpsMinDistanceMeters
            prefs[Keys.API_SEND_INTERVAL_SEC] = config.apiSendIntervalSec
            prefs[Keys.AUTO_START_ON_BOOT] = config.autoStartOnBoot
            prefs[Keys.ENABLED_FIELDS] = config.enabledFields.map { it.name }.toSet()

            for (field in GpsField.entries) {
                val custom = config.customKeyNames[field]?.trim()
                if (custom.isNullOrEmpty() || custom == field.defaultKey) {
                    prefs.remove(Keys.customKey(field))
                } else {
                    prefs[Keys.customKey(field)] = custom
                }
            }
        }
    }
}
