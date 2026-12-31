package com.gpsearthtracker.app.domain

import com.gpsearthtracker.app.model.GpsField
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackPoint
import com.gpsearthtracker.app.model.TrackerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadComposerTest {

    private val sampleTelemetry = GpsTelemetry(
        latitude = 4.7109886,
        longitude = -74.0720920,
        altitudeMeters = 2640.5,
        speedMs = 10.0f, // 36.0 km/h
        bearingDegrees = 90.0f,
        accuracyMeters = 4.5f,
        provider = "gps",
        timestampEpochMs = 1767150000000L,
        satellitesUsed = 11,
        satellitesVisible = 18,
        batteryPercent = 82,
        hasFix = true
    )

    @Test
    fun composeJson_respectsEnabledFieldsAndCustomKeyNames() {
        val config = TrackerConfig(
            deviceId = "camioneta-01",
            payloadFormat = PayloadFormat.JSON,
            enabledFields = setOf(GpsField.LATITUDE, GpsField.LONGITUDE, GpsField.SPEED_KMH, GpsField.DEVICE_ID),
            customKeyNames = mapOf(
                GpsField.LATITUDE to "lat",
                GpsField.LONGITUDE to "lng",
                GpsField.SPEED_KMH to "vel_kmh"
            )
        )

        val json = PayloadComposer.compose(sampleTelemetry, config, pretty = false)

        assertTrue(json.contains("\"lat\": 4.7109886"))
        assertTrue(json.contains("\"lng\": -74.072092"))
        assertTrue(json.contains("\"vel_kmh\": 36.0"))
        assertTrue(json.contains("\"device_id\": \"camioneta-01\""))
        assertFalse(json.contains("altitude"))
        assertFalse(json.contains("satellites_used"))
    }

    @Test
    fun composeQueryString_encodesOnlySelectedFields() {
        val config = TrackerConfig(
            deviceId = "moto 02",
            payloadFormat = PayloadFormat.QUERY_PARAMS,
            enabledFields = setOf(GpsField.LATITUDE, GpsField.LONGITUDE, GpsField.DEVICE_ID),
            customKeyNames = mapOf(GpsField.LATITUDE to "y", GpsField.LONGITUDE to "x")
        )

        val query = PayloadComposer.compose(sampleTelemetry, config)
        assertEquals("y=4.7109886&x=-74.072092&device_id=moto+02", query)
    }

    @Test
    fun composeSinglePointKml_containsValidCoordinatesAndExtendedData() {
        val config = TrackerConfig(
            deviceId = "drone-alpha",
            payloadFormat = PayloadFormat.KML_GOOGLE_EARTH,
            enabledFields = setOf(GpsField.LATITUDE, GpsField.LONGITUDE, GpsField.ALTITUDE, GpsField.SATELLITES_USED)
        )

        val kml = PayloadComposer.compose(sampleTelemetry, config)
        assertTrue(kml.contains("<kml xmlns=\"http://www.opengis.net/kml/2.2\">"))
        assertTrue(kml.contains("<coordinates>-74.0720920,4.7109886,2640.50</coordinates>"))
        assertTrue(kml.contains("<Data name=\"satellites_used\">"))
        assertTrue(kml.contains("<value>11</value>"))
    }

    @Test
    fun buildFullTrackKml_includesLineStringWhenMultiplePointsExist() {
        val points = listOf(
            TrackPoint(4.7100, -74.0700, 2600.0, 20f, 45f, 1767150000000L),
            TrackPoint(4.7110, -74.0710, 2605.0, 22f, 50f, 1767150010000L)
        )
        val kml = PayloadComposer.buildFullTrackKml("vehiculo-7", sampleTelemetry, points)
        assertTrue(kml.contains("<LineString>"))
        assertTrue(kml.contains("-74.0700000,4.7100000,2600.00"))
        assertTrue(kml.contains("-74.0710000,4.7110000,2605.00"))
    }

    @Test
    fun helpers_formatDmsCardinalAndHaversineDistance() {
        assertEquals("E", PayloadComposer.cardinalDirection(90f))
        assertEquals("N", PayloadComposer.cardinalDirection(358f))
        assertTrue(PayloadComposer.formatDms(4.7109886, isLatitude = true).endsWith("N"))
        assertTrue(PayloadComposer.formatDms(-74.072092, isLatitude = false).endsWith("W"))

        // ~111.19 km por grado de latitud
        val dist = PayloadComposer.distanceMeters(0.0, 0.0, 1.0, 0.0)
        assertTrue(dist in 111_000.0..111_400.0)
    }

    @Test
    fun compose_includesDeviceAliasWithDefaultAndCustomKeyAndKmlName() {
        val defaultKeyConfig = TrackerConfig(
            deviceId = "dev-09",
            deviceAlias = "Camioneta Norte",
            payloadFormat = PayloadFormat.JSON,
            enabledFields = setOf(GpsField.LATITUDE, GpsField.DEVICE_ID, GpsField.DEVICE_ALIAS)
        )
        val json = PayloadComposer.compose(sampleTelemetry, defaultKeyConfig, pretty = false)
        assertTrue(json.contains("\"alias\": \"Camioneta Norte\""))
        assertTrue(json.contains("\"device_id\": \"dev-09\""))

        val customKeyConfig = defaultKeyConfig.copy(
            payloadFormat = PayloadFormat.KML_GOOGLE_EARTH,
            customKeyNames = mapOf(GpsField.DEVICE_ALIAS to "nombre_portal")
        )
        val kml = PayloadComposer.compose(sampleTelemetry, customKeyConfig)
        assertTrue(kml.contains("<name>Camioneta Norte</name>"))
        assertTrue(kml.contains("<Data name=\"nombre_portal\">"))
        assertTrue(kml.contains("<value>Camioneta Norte</value>"))
    }
}
