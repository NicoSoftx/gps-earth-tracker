package com.gpsearthtracker.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gpsearthtracker.app.domain.PayloadComposer
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.TrackerConfig
import com.gpsearthtracker.app.model.TrackingRuntimeState
import com.gpsearthtracker.app.ui.theme.AmberAccent
import com.gpsearthtracker.app.ui.theme.BorderSlate
import com.gpsearthtracker.app.ui.theme.CardSlateElevated
import com.gpsearthtracker.app.ui.theme.CardSlateSurface
import com.gpsearthtracker.app.ui.theme.CoralError
import com.gpsearthtracker.app.ui.theme.EmeraldAccent
import com.gpsearthtracker.app.ui.theme.SkyAccent
import com.gpsearthtracker.app.ui.theme.TextSecondary
import com.gpsearthtracker.app.util.GoogleEarthHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MonitorScreen(
    state: TrackingRuntimeState,
    config: TrackerConfig,
    hasForegroundLocation: Boolean,
    hasBackgroundLocation: Boolean,
    isTestingApi: Boolean,
    onRequestForegroundPermissions: () -> Unit,
    onRequestBackgroundPermission: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendNow: () -> Unit
) {
    val context = LocalContext.current
    val telemetry = state.telemetry
    val scrollState = rememberScrollState()

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val isBatteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Tarjeta de control del Servicio en Segundo Plano
        ServiceControlCard(
            state = state,
            config = config,
            hasForegroundLocation = hasForegroundLocation,
            isTestingApi = isTestingApi,
            onRequestPermissions = onRequestForegroundPermissions,
            onStartService = onStartService,
            onStopService = onStopService,
            onSendNow = onSendNow
        )

        // 2. Aviso de permisos en segundo plano y batería (si faltan)
        if (!hasForegroundLocation || !hasBackgroundLocation || !isBatteryExempt) {
            PermissionsChecklistCard(
                hasForegroundLocation = hasForegroundLocation,
                hasBackgroundLocation = hasBackgroundLocation,
                isBatteryExempt = isBatteryExempt,
                onRequestForeground = onRequestForegroundPermissions,
                onRequestBackground = onRequestBackgroundPermission,
                onOpenBatterySettings = {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            )
        }

        // 3. Tarjeta principal de Coordenadas + Google Earth
        CoordinatesHeroCard(
            telemetry = telemetry,
            onCopyCoordinates = {
                val text = String.format(Locale.US, "%.7f, %.7f", telemetry.latitude, telemetry.longitude)
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Coordenadas GPS", text))
                Toast.makeText(context, "Coordenadas copiadas: $text", Toast.LENGTH_SHORT).show()
            },
            onOpenGoogleEarth = {
                GoogleEarthHelper.openLocationInGoogleEarth(context, telemetry)
            }
        )

        // 4. Cuadrícula con todos los datos del GPS
        Text(
            text = "Telemetría completa del sensor GPS",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Speed,
                title = "Velocidad",
                primaryValue = String.format(Locale.US, "%.1f km/h", telemetry.speedKmh),
                secondaryValue = String.format(Locale.US, "%.2f m/s", telemetry.speedMs),
                accent = SkyAccent
            )
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Height,
                title = "Altitud",
                primaryValue = String.format(Locale.US, "%.1f m", telemetry.altitudeMeters),
                secondaryValue = telemetry.mslAltitudeMeters?.let {
                    String.format(Locale.US, "MSL: %.1f m", it)
                } ?: "Elipsoide WGS84",
                accent = EmeraldAccent
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Explore,
                title = "Rumbo",
                primaryValue = String.format(
                    Locale.US,
                    "%.0f° %s",
                    telemetry.bearingDegrees,
                    PayloadComposer.cardinalDirection(telemetry.bearingDegrees)
                ),
                secondaryValue = "Azimut verdadero",
                accent = AmberAccent
            )
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.GpsFixed,
                title = "Precisión",
                primaryValue = String.format(Locale.US, "±%.1f m", telemetry.accuracyMeters),
                secondaryValue = telemetry.verticalAccuracyMeters?.let {
                    String.format(Locale.US, "Vert: ±%.1f m", it)
                } ?: "Horizontal (68%)",
                accent = SkyAccent
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.SatelliteAlt,
                title = "Satélites GNSS",
                primaryValue = "${telemetry.satellitesUsed} / ${telemetry.satellitesVisible}",
                secondaryValue = "En uso / Visibles",
                accent = EmeraldAccent
            )
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Sensors,
                title = "Proveedor",
                primaryValue = telemetry.provider.uppercase(Locale.US),
                secondaryValue = if (telemetry.isMock) "Ubicación simulada" else "Sensor nativo",
                accent = if (telemetry.isMock) AmberAccent else SkyAccent
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.BatteryChargingFull,
                title = "Batería",
                primaryValue = if (telemetry.batteryPercent >= 0) "${telemetry.batteryPercent}%" else "--%",
                secondaryValue = config.displayName,
                accent = EmeraldAccent
            )
            val timeFormatted = if (telemetry.timestampEpochMs > 0L) {
                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(telemetry.timestampEpochMs))
            } else {
                "--:--:--"
            }
            TelemetryMetricCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Schedule,
                title = "Último fix",
                primaryValue = timeFormatted,
                secondaryValue = if (telemetry.hasFix) "Señal válida" else "Esperando fix",
                accent = SkyAccent
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ServiceControlCard(
    state: TrackingRuntimeState,
    config: TrackerConfig,
    hasForegroundLocation: Boolean,
    isTestingApi: Boolean,
    onRequestPermissions: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onSendNow: () -> Unit
) {
    val activeColor = if (state.isServiceRunning) EmeraldAccent else TextSecondary

    Card(
        colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
        border = BorderStroke(1.dp, if (state.isServiceRunning) EmeraldAccent.copy(alpha = 0.6f) else BorderSlate),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                    Column {
                        Text(
                            text = if (state.isServiceRunning) "Servicio GPS activo • ${config.displayName}" else "Servicio detenido • ${config.displayName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ID: ${config.deviceId} • ${config.enabledFields.size} campos • cada ${config.apiSendIntervalSec}s (${config.payloadFormat.displayName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Estadísticas rápidas del servicio
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSlateElevated)
                    .padding(vertical = 10.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat("Puntos", "${state.totalPointsRecorded}", SkyAccent)
                MiniStat("API OK", "${state.totalApiSuccess}", EmeraldAccent)
                MiniStat("Errores", "${state.totalApiErrors}", if (state.totalApiErrors > 0) CoralError else TextSecondary)
                MiniStat("Distancia", formatDistance(state.totalDistanceMeters), AmberAccent)
            }

            // Último estado de sincronización con la API
            Text(
                text = "Última API: ${state.lastSyncMessage}",
                style = MaterialTheme.typography.bodySmall,
                color = when (state.lastSyncSuccess) {
                    true -> EmeraldAccent
                    false -> CoralError
                    null -> TextSecondary
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    modifier = Modifier.weight(1.3f),
                    onClick = {
                        if (state.isServiceRunning) {
                            onStopService()
                        } else if (!hasForegroundLocation) {
                            onRequestPermissions()
                        } else {
                            onStartService()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isServiceRunning) CoralError else EmeraldAccent,
                        contentColor = if (state.isServiceRunning) Color.White else Color(0xFF032318)
                    )
                ) {
                    Icon(
                        imageVector = if (state.isServiceRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (state.isServiceRunning) "Detener servicio" else "Iniciar en 2° plano",
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = !isTestingApi,
                    onClick = onSendNow,
                    border = BorderStroke(1.dp, SkyAccent)
                ) {
                    if (isTestingApi) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Enviar ya")
                }
            }
        }
    }
}

@Composable
private fun PermissionsChecklistCard(
    hasForegroundLocation: Boolean,
    hasBackgroundLocation: Boolean,
    isBatteryExempt: Boolean,
    onRequestForeground: () -> Unit,
    onRequestBackground: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2112)),
        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(20.dp))
                Text(
                    text = "Permisos recomendados para segundo plano",
                    style = MaterialTheme.typography.titleSmall,
                    color = AmberAccent,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!hasForegroundLocation) {
                OutlinedButton(onClick = onRequestForeground, modifier = Modifier.fillMaxWidth()) {
                    Text("1. Conceder permiso de GPS preciso y notificaciones")
                }
            }
            if (hasForegroundLocation && !hasBackgroundLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                OutlinedButton(onClick = onRequestBackground, modifier = Modifier.fillMaxWidth()) {
                    Text("2. Permitir ubicación en segundo plano ('Todo el tiempo')")
                }
            }
            if (!isBatteryExempt) {
                OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
                    Text("3. Desactivar restricción de batería para servicio continuo")
                }
            }
        }
    }
}

@Composable
private fun CoordinatesHeroCard(
    telemetry: GpsTelemetry,
    onCopyCoordinates: () -> Unit,
    onOpenGoogleEarth: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
        border = BorderStroke(1.dp, BorderSlate),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Posición geográfica (WGS84)",
                    style = MaterialTheme.typography.titleSmall,
                    color = SkyAccent,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onCopyCoordinates) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar coordenadas", tint = SkyAccent)
                }
            }

            if (telemetry.hasFix) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LATITUD", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = String.format(Locale.US, "%.7f", telemetry.latitude),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = PayloadComposer.formatDms(telemetry.latitude, isLatitude = true),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("LONGITUD", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = String.format(Locale.US, "%.7f", telemetry.longitude),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = PayloadComposer.formatDms(telemetry.longitude, isLatitude = false),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                Text(
                    text = "Inicia el servicio GPS para recibir coordenadas en tiempo real.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }

            OutlinedButton(
                onClick = onOpenGoogleEarth,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.7f))
            ) {
                Icon(Icons.Default.Public, contentDescription = null, tint = EmeraldAccent)
                Spacer(Modifier.width(8.dp))
                Text("Ubicar posición actual en Google Earth", color = EmeraldAccent)
            }
        }
    }
}

@Composable
private fun TelemetryMetricCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    primaryValue: String,
    secondaryValue: String,
    accent: Color
) {
    Surface(
        modifier = modifier,
        color = CardSlateSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            }
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = secondaryValue,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, color = color, fontFamily = FontFamily.Monospace)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

fun formatDistance(meters: Double): String {
    return if (meters >= 1000.0) {
        String.format(Locale.US, "%.2f km", meters / 1000.0)
    } else {
        String.format(Locale.US, "%.0f m", meters)
    }
}
