package com.gpsearthtracker.app.domain

import com.gpsearthtracker.app.model.GpsField
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackPoint
import com.gpsearthtracker.app.model.TrackerConfig
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Compositor de elementos GPS para la API y generador de KML compatible con Google Earth.
 *
 * Esta clase es pura (sin dependencias del framework Android) para facilitar
 * su análisis, modificación y pruebas unitarias.
 */
object PayloadComposer {

    /**
     * Extrae únicamente los campos activados por el usuario, respetando sus nombres
     * de clave personalizados.
     */
    fun extractSelectedEntries(
        telemetry: GpsTelemetry,
        config: TrackerConfig
    ): List<Pair<String, Any?>> {
        val entries = mutableListOf<Pair<String, Any?>>()
        for (field in GpsField.entries) {
            if (field !in config.enabledFields) continue
            val key = config.keyFor(field)
            val value: Any? = when (field) {
                GpsField.LATITUDE -> roundDouble(telemetry.latitude, 7)
                GpsField.LONGITUDE -> roundDouble(telemetry.longitude, 7)
                GpsField.ALTITUDE -> roundDouble(telemetry.altitudeMeters, 2)
                GpsField.SPEED_KMH -> roundDouble(telemetry.speedKmh.toDouble(), 2)
                GpsField.SPEED_MS -> roundDouble(telemetry.speedMs.toDouble(), 2)
                GpsField.BEARING -> roundDouble(telemetry.bearingDegrees.toDouble(), 1)
                GpsField.ACCURACY -> roundDouble(telemetry.accuracyMeters.toDouble(), 1)
                GpsField.VERTICAL_ACCURACY -> telemetry.verticalAccuracyMeters?.let { roundDouble(it.toDouble(), 1) }
                GpsField.TIMESTAMP_ISO -> telemetry.timestampIso.ifEmpty {
                    DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))
                }
                GpsField.TIMESTAMP_EPOCH -> if (telemetry.timestampEpochMs > 0L) telemetry.timestampEpochMs else System.currentTimeMillis()
                GpsField.PROVIDER -> telemetry.provider
                GpsField.SATELLITES_USED -> telemetry.satellitesUsed
                GpsField.SATELLITES_VISIBLE -> telemetry.satellitesVisible
                GpsField.BATTERY_LEVEL -> telemetry.batteryPercent
                GpsField.DEVICE_ID -> config.deviceId
                GpsField.DEVICE_ALIAS -> config.deviceAlias
            }
            entries.add(key to value)
        }
        return entries
    }

    /**
     * Compone el payload según el formato elegido en configuración (JSON, Query Params o KML).
     */
    fun compose(
        telemetry: GpsTelemetry,
        config: TrackerConfig,
        pretty: Boolean = true
    ): String = when (config.payloadFormat) {
        PayloadFormat.JSON -> composeJson(telemetry, config, pretty)
        PayloadFormat.QUERY_PARAMS -> composeQueryString(telemetry, config)
        PayloadFormat.KML_GOOGLE_EARTH -> composeSinglePointKml(telemetry, config)
    }

    /**
     * Genera un objeto JSON válido con solo los elementos seleccionados.
     */
    fun composeJson(
        telemetry: GpsTelemetry,
        config: TrackerConfig,
        pretty: Boolean = true
    ): String {
        val pairs = extractSelectedEntries(telemetry, config)
        if (pairs.isEmpty()) return "{}"

        val separator = if (pretty) ",\n" else ","
        val indent = if (pretty) "  " else ""
        val newline = if (pretty) "\n" else ""

        val body = pairs.joinToString(separator) { (k, v) ->
            val encodedKey = "\"${escapeJson(k)}\""
            val encodedVal = when (v) {
                null -> "null"
                is Number, is Boolean -> v.toString()
                else -> "\"${escapeJson(v.toString())}\""
            }
            "$indent$encodedKey: $encodedVal"
        }
        return "{$newline$body$newline}"
    }

    /**
     * Genera una cadena de parámetros URL (ej. latitude=4.711&longitude=-74.0721).
     */
    fun composeQueryString(
        telemetry: GpsTelemetry,
        config: TrackerConfig
    ): String {
        val pairs = extractSelectedEntries(telemetry, config)
        return pairs.joinToString("&") { (k, v) ->
            val ek = URLEncoder.encode(k, StandardCharsets.UTF_8.name())
            val ev = URLEncoder.encode(v?.toString() ?: "", StandardCharsets.UTF_8.name())
            "$ek=$ev"
        }
    }

    /**
     * Genera un documento KML de un solo punto (Placemark) con los campos seleccionados
     * dentro de <ExtendedData>, listo para APIs o visor de Google Earth.
     */
    fun composeSinglePointKml(
        telemetry: GpsTelemetry,
        config: TrackerConfig
    ): String {
        val pairs = extractSelectedEntries(telemetry, config)
        val name = escapeXml(config.displayName)
        val coords = String.format(
            Locale.US,
            "%.7f,%.7f,%.2f",
            telemetry.longitude,
            telemetry.latitude,
            telemetry.altitudeMeters
        )
        val timestampXml = telemetry.timestampIso.ifEmpty {
            DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))
        }

        val extendedData = buildString {
            for ((k, v) in pairs) {
                appendLine("        <Data name=\"${escapeXml(k)}\">")
                appendLine("          <value>${escapeXml(v?.toString() ?: "")}</value>")
                appendLine("        </Data>")
            }
        }

        return """
<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>$name</name>
    <Placemark>
      <name>$name</name>
      <TimeStamp><when>${escapeXml(timestampXml)}</when></TimeStamp>
      <ExtendedData>
$extendedData      </ExtendedData>
      <Point>
        <altitudeMode>clampToGround</altitudeMode>
        <coordinates>$coords</coordinates>
      </Point>
    </Placemark>
  </Document>
</kml>
        """.trimIndent()
    }

    /**
     * Genera un archivo KML completo con la trayectoria (LineString) y el marcador
     * de la posición actual para abrir directamente en Google Earth.
     */
    fun buildFullTrackKml(
        deviceId: String,
        currentTelemetry: GpsTelemetry,
        trackPoints: List<TrackPoint>
    ): String {
        val safeName = escapeXml(deviceId.ifBlank { "Ruta GPS Earth Tracker" })
        val points = if (trackPoints.isNotEmpty()) {
            trackPoints
        } else if (currentTelemetry.hasFix) {
            listOf(
                TrackPoint(
                    latitude = currentTelemetry.latitude,
                    longitude = currentTelemetry.longitude,
                    altitudeMeters = currentTelemetry.altitudeMeters,
                    speedKmh = currentTelemetry.speedKmh,
                    bearingDegrees = currentTelemetry.bearingDegrees,
                    timestampEpochMs = currentTelemetry.timestampEpochMs
                )
            )
        } else {
            emptyList()
        }

        val lineCoords = points.joinToString("\n            ") { p ->
            String.format(Locale.US, "%.7f,%.7f,%.2f", p.longitude, p.latitude, p.altitudeMeters)
        }

        val latest = points.lastOrNull()
        val latestCoords = if (latest != null) {
            String.format(Locale.US, "%.7f,%.7f,%.2f", latest.longitude, latest.latitude, latest.altitudeMeters)
        } else {
            "0.0,0.0,0.0"
        }

        val latestTime = latest?.let {
            DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(it.timestampEpochMs).atOffset(ZoneOffset.UTC))
        } ?: DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))

        val linePlacemark = if (points.size >= 2) {
            """
    <Placemark>
      <name>Recorrido ($safeName)</name>
      <styleUrl>#trackLineStyle</styleUrl>
      <LineString>
        <tessellate>1</tessellate>
        <altitudeMode>clampToGround</altitudeMode>
        <coordinates>
            $lineCoords
        </coordinates>
      </LineString>
    </Placemark>"""
        } else {
            ""
        }

        return """
<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>GPS Earth Tracker - $safeName</name>
    <description>Generado por GPS Earth Tracker (${points.size} puntos)</description>
    <Style id="trackLineStyle">
      <LineStyle>
        <color>ff38bdf8</color>
        <width>4</width>
      </LineStyle>
    </Style>
    <Style id="currentPinStyle">
      <IconStyle>
        <color>ff10b981</color>
        <scale>1.2</scale>
      </IconStyle>
    </Style>
    <Placemark>
      <name>Posición actual - $safeName</name>
      <description>Velocidad: ${String.format(Locale.US, "%.1f", currentTelemetry.speedKmh)} km/h | Rumbo: ${String.format(Locale.US, "%.0f", currentTelemetry.bearingDegrees)}° | Precisión: ${String.format(Locale.US, "%.1f", currentTelemetry.accuracyMeters)} m</description>
      <TimeStamp><when>${escapeXml(latestTime)}</when></TimeStamp>
      <styleUrl>#currentPinStyle</styleUrl>
      <Point>
        <coordinates>$latestCoords</coordinates>
      </Point>
    </Placemark>$linePlacemark
  </Document>
</kml>
        """.trimIndent()
    }

    /**
     * Convierte una coordenada decimal en formato Grados, Minutos, Segundos (DMS).
     */
    fun formatDms(decimal: Double, isLatitude: Boolean): String {
        val hemisphere = when {
            isLatitude && decimal >= 0 -> "N"
            isLatitude -> "S"
            decimal >= 0 -> "E"
            else -> "W"
        }
        val absVal = abs(decimal)
        val degrees = floor(absVal).toInt()
        val minutesFull = (absVal - degrees) * 60.0
        val minutes = floor(minutesFull).toInt()
        val seconds = (minutesFull - minutes) * 60.0
        return String.format(Locale.US, "%d° %02d' %05.2f\" %s", degrees, minutes, seconds, hemisphere)
    }

    /**
     * Devuelve el punto cardinal correspondiente a un ángulo en grados.
     */
    fun cardinalDirection(bearingDegrees: Float): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
        val normalized = ((bearingDegrees % 360f) + 360f) % 360f
        val idx = (((normalized + 22.5f) / 45f).toInt()) % 8
        return dirs[idx]
    }

    /**
     * Calcula la distancia en metros entre dos coordenadas usando la fórmula de Haversine.
     */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    private fun roundDouble(value: Double, decimals: Int): Double {
        if (!value.isFinite()) return 0.0
        var factor = 1.0
        repeat(decimals) { factor *= 10.0 }
        return kotlin.math.round(value * factor) / factor
    }

    private fun escapeJson(raw: String): String = buildString {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
