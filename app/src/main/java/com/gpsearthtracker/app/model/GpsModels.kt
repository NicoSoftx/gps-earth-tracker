package com.gpsearthtracker.app.model

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Representa una lectura completa de telemetría GPS/GNSS + estado del dispositivo.
 */
data class GpsTelemetry(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeMeters: Double = 0.0,
    val mslAltitudeMeters: Double? = null,
    val speedMs: Float = 0f,
    val bearingDegrees: Float = 0f,
    val accuracyMeters: Float = 0f,
    val verticalAccuracyMeters: Float? = null,
    val speedAccuracyMs: Float? = null,
    val provider: String = "sin señal",
    val timestampEpochMs: Long = 0L,
    val satellitesUsed: Int = 0,
    val satellitesVisible: Int = 0,
    val batteryPercent: Int = -1,
    val isMock: Boolean = false,
    val hasFix: Boolean = false
) {
    val speedKmh: Float
        get() = speedMs * 3.6f

    val timestampIso: String
        get() = if (timestampEpochMs > 0L) {
            DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(timestampEpochMs).atOffset(ZoneOffset.UTC))
        } else {
            ""
        }
}

/**
 * Elementos individuales del GPS que el usuario puede activar/desactivar
 * y renombrar en la pantalla de configuración antes de enviarlos a la API.
 */
enum class GpsField(
    val label: String,
    val description: String,
    val defaultKey: String,
    val defaultEnabled: Boolean
) {
    LATITUDE("Latitud", "Grados decimales (WGS84)", "latitude", true),
    LONGITUDE("Longitud", "Grados decimales (WGS84)", "longitude", true),
    ALTITUDE("Altitud (m)", "Elevación sobre el elipsoide WGS84", "altitude", true),
    SPEED_KMH("Velocidad (km/h)", "Velocidad actual en kilómetros/hora", "speed_kmh", true),
    SPEED_MS("Velocidad (m/s)", "Velocidad cruda en metros/segundo", "speed_ms", false),
    BEARING("Rumbo / Dirección (°)", "Orientación de movimiento 0° - 360°", "bearing", true),
    ACCURACY("Precisión horizontal (m)", "Radio estimado de error en metros", "accuracy", true),
    VERTICAL_ACCURACY("Precisión vertical (m)", "Error estimado de altitud en metros", "vertical_accuracy", false),
    TIMESTAMP_ISO("Fecha/Hora ISO 8601", "Marca temporal UTC (ej. 2026-12-31T03:00:00Z)", "timestamp", true),
    TIMESTAMP_EPOCH("Timestamp Unix (ms)", "Milisegundos desde 1970 UTC", "epoch_ms", false),
    PROVIDER("Proveedor GPS", "Fuente de señal (gps, fused, network)", "provider", true),
    SATELLITES_USED("Satélites en uso", "Cantidad de satélites usados en el cálculo", "satellites_used", true),
    SATELLITES_VISIBLE("Satélites visibles", "Cantidad total de satélites detectados", "satellites_visible", false),
    BATTERY_LEVEL("Nivel de batería (%)", "Porcentaje actual de batería del teléfono", "battery", false),
    DEVICE_ID("ID del dispositivo", "Identificador técnico configurable del celular", "device_id", true),
    DEVICE_ALIAS("Alias / Nombre en mapa", "Nombre visible del dispositivo en el portal o mapa", "alias", true);

    companion object {
        val defaultEnabledSet: Set<GpsField>
            get() = entries.filter { it.defaultEnabled }.toSet()

        val basicEarthSet: Set<GpsField>
            get() = setOf(LATITUDE, LONGITUDE, ALTITUDE, SPEED_KMH, BEARING, TIMESTAMP_ISO, DEVICE_ID, DEVICE_ALIAS)
    }
}

/**
 * Formato del cuerpo o parámetros que se envían a la API remota.
 */
enum class PayloadFormat(val displayName: String, val contentType: String) {
    JSON("JSON", "application/json; charset=utf-8"),
    QUERY_PARAMS("Parámetros URL", "application/x-www-form-urlencoded; charset=utf-8"),
    KML_GOOGLE_EARTH("KML (Google Earth)", "application/vnd.google-earth.kml+xml; charset=utf-8")
}

/**
 * Método HTTP configurable para el envío de telemetría.
 */
enum class HttpMethod(val verb: String) {
    POST("POST"),
    PUT("PUT"),
    GET("GET")
}

/**
 * Configuración persistida del rastreador GPS y del compositor de API.
 */
data class TrackerConfig(
    val endpointUrl: String = "https://httpbin.org/post",
    val httpMethod: HttpMethod = HttpMethod.POST,
    val payloadFormat: PayloadFormat = PayloadFormat.JSON,
    val authHeaderName: String = "Authorization",
    val authHeaderValue: String = "",
    val deviceId: String = "android-gps-01",
    val deviceAlias: String = "Mi Dispositivo",
    val gpsIntervalSec: Int = 5,
    val gpsMinDistanceMeters: Float = 0f,
    val apiSendIntervalSec: Int = 10,
    val autoStartOnBoot: Boolean = false,
    val enabledFields: Set<GpsField> = GpsField.defaultEnabledSet,
    val customKeyNames: Map<GpsField, String> = emptyMap()
) {
    val displayName: String
        get() = deviceAlias.trim().ifEmpty { deviceId.trim().ifEmpty { "GPS Tracker" } }
    fun keyFor(field: GpsField): String {
        val custom = customKeyNames[field]?.trim()
        return if (!custom.isNullOrEmpty()) custom else field.defaultKey
    }
}

/**
 * Punto almacenado en la ruta para calcular distancia y generar archivos KML de Google Earth.
 */
data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val speedKmh: Float,
    val bearingDegrees: Float,
    val timestampEpochMs: Long
)

/**
 * Registro de cada intento de envío hacia la API externa.
 */
data class ApiLogEntry(
    val id: Long,
    val timestampEpochMs: Long,
    val success: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val summary: String,
    val payloadPreview: String,
    val responsePreview: String
)

/**
 * Estado global observable compartido entre el Foreground Service y la UI.
 */
data class TrackingRuntimeState(
    val isServiceRunning: Boolean = false,
    val serviceStartedAtMs: Long? = null,
    val telemetry: GpsTelemetry = GpsTelemetry(),
    val totalPointsRecorded: Int = 0,
    val totalDistanceMeters: Double = 0.0,
    val totalApiSuccess: Int = 0,
    val totalApiErrors: Int = 0,
    val lastSyncMessage: String = "Sin envíos todavía",
    val lastSyncSuccess: Boolean? = null,
    val trackPoints: List<TrackPoint> = emptyList(),
    val apiLogs: List<ApiLogEntry> = emptyList()
)
