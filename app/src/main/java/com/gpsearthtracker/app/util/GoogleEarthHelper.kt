package com.gpsearthtracker.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.gpsearthtracker.app.domain.PayloadComposer
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.TrackPoint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Utilidad para abrir la posición actual en Google Earth / mapas y para exportar
 * la trayectoria completa en formato KML compatible con Google Earth móvil y escritorio.
 */
object GoogleEarthHelper {

    private const val GOOGLE_EARTH_PACKAGE = "com.google.earth"

    /**
     * Abre la coordenada actual directamente en Google Earth (si está instalado)
     * o en Google Earth Web / aplicación de mapas disponible.
     */
    fun openLocationInGoogleEarth(context: Context, telemetry: GpsTelemetry) {
        if (!telemetry.hasFix) {
            Toast.makeText(context, "Aún no hay señal GPS para abrir en Google Earth", Toast.LENGTH_SHORT).show()
            return
        }

        // URL directa de Google Earth Web que también intercepta la app de Google Earth
        val earthWebUrl = String.format(
            Locale.US,
            "https://earth.google.com/web/@%.7f,%.7f,%.1fa,800d,35y,%.1fh,0t,0r",
            telemetry.latitude,
            telemetry.longitude,
            telemetry.altitudeMeters,
            telemetry.bearingDegrees
        )

        val geoUri = Uri.parse(
            String.format(
                Locale.US,
                "geo:%.7f,%.7f?q=%.7f,%.7f(Posición GPS)",
                telemetry.latitude,
                telemetry.longitude,
                telemetry.latitude,
                telemetry.longitude
            )
        )

        // Intentar primero con Google Earth instalado mediante archivo KML de punto único o geo:
        val earthInstalled = runCatching {
            context.packageManager.getPackageInfo(GOOGLE_EARTH_PACKAGE, 0)
            true
        }.getOrDefault(false)

        val intent = if (earthInstalled) {
            Intent(Intent.ACTION_VIEW, geoUri).apply {
                setPackage(GOOGLE_EARTH_PACKAGE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(earthWebUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        runCatching {
            context.startActivity(intent)
        }.onFailure {
            // Respaldo genérico geo:
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure {
                Toast.makeText(context, "No se encontró una app para abrir el mapa", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Genera un archivo .kml en caché y abre el selector de Android para abrirlo
     * en Google Earth o compartirlo.
     */
    fun exportAndShareTrackKml(
        context: Context,
        deviceId: String,
        telemetry: GpsTelemetry,
        trackPoints: List<TrackPoint>
    ) {
        if (!telemetry.hasFix && trackPoints.isEmpty()) {
            Toast.makeText(context, "No hay puntos GPS registrados para exportar", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val kmlDir = File(context.cacheDir, "kml").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val kmlFile = File(kmlDir, "gps_earth_track_$stamp.kml")

            val kmlContent = PayloadComposer.buildFullTrackKml(
                deviceId = deviceId,
                currentTelemetry = telemetry,
                trackPoints = trackPoints
            )
            kmlFile.writeText(kmlContent, Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                kmlFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.google-earth.kml+xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Ruta GPS Earth Tracker ($stamp)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Abrir o compartir KML en Google Earth").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Error exportando KML: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
