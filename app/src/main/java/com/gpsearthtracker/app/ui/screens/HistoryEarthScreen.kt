package com.gpsearthtracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gpsearthtracker.app.model.ApiLogEntry
import com.gpsearthtracker.app.model.TrackPoint
import com.gpsearthtracker.app.model.TrackerConfig
import com.gpsearthtracker.app.model.TrackingRuntimeState
import com.gpsearthtracker.app.ui.theme.AmberAccent
import com.gpsearthtracker.app.ui.theme.BorderSlate
import com.gpsearthtracker.app.ui.theme.CardSlateElevated
import com.gpsearthtracker.app.ui.theme.CardSlateSurface
import com.gpsearthtracker.app.ui.theme.CoralError
import com.gpsearthtracker.app.ui.theme.DeepSlateBg
import com.gpsearthtracker.app.ui.theme.EmeraldAccent
import com.gpsearthtracker.app.ui.theme.SkyAccent
import com.gpsearthtracker.app.ui.theme.TextSecondary
import com.gpsearthtracker.app.util.GoogleEarthHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla de visualización de trayectoria local, exportación KML para Google Earth
 * e historial detallado de peticiones HTTP enviadas a la API.
 */
@Composable
fun HistoryEarthScreen(
    state: TrackingRuntimeState,
    config: TrackerConfig,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Vista previa de ruta GPS + Google Earth
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
            border = BorderStroke(1.dp, BorderSlate),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Route, contentDescription = null, tint = EmeraldAccent)
                        Text("Trayectoria y Google Earth", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "${state.trackPoints.size} pts • ${formatDistance(state.totalDistanceMeters)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SkyAccent,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Lienzo 2D local con la silueta del recorrido registrado
                TrackCanvasPreview(
                    points = state.trackPoints,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepSlateBg)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            GoogleEarthHelper.openLocationInGoogleEarth(context, state.telemetry)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color(0xFF032318)
                        )
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Google Earth", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            GoogleEarthHelper.exportAndShareTrackKml(
                                context = context,
                                deviceId = config.displayName,
                                telemetry = state.telemetry,
                                trackPoints = state.trackPoints
                            )
                        },
                        border = BorderStroke(1.dp, SkyAccent)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Exportar .KML")
                    }
                }

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClearHistory,
                    border = BorderStroke(1.dp, BorderSlate)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Limpiar ruta e historial")
                }
            }
        }

        // 2. Registro de envíos a la API
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Historial de envíos a la API (${state.apiLogs.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "OK: ${state.totalApiSuccess} | Err: ${state.totalApiErrors}",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }

        if (state.apiLogs.isEmpty()) {
            Surface(
                color = CardSlateSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BorderSlate),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Todavía no se han registrado envíos. Usa 'Enviar ya' en el Monitor o 'Probar envío' en Configuración.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            state.apiLogs.forEach { entry ->
                ApiLogCard(entry = entry)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun TrackCanvasPreview(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (points.isEmpty()) {
            Text(
                text = "La trayectoria aparecerá aquí al moverte con el GPS activo",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                // Cuadrícula de radar de fondo
                val gridColor = Color(0xFF1A3142)
                for (i in 0..4) {
                    val x = size.width * i / 4f
                    val y = size.height * i / 4f
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }

                val minLat = points.minOf { it.latitude }
                val maxLat = points.maxOf { it.latitude }
                val minLon = points.minOf { it.longitude }
                val maxLon = points.maxOf { it.longitude }

                val latSpan = (maxLat - minLat).coerceAtLeast(0.0002)
                val lonSpan = (maxLon - minLon).coerceAtLeast(0.0002)

                fun toOffset(p: TrackPoint): Offset {
                    val nx = ((p.longitude - minLon) / lonSpan).toFloat()
                    val ny = 1f - ((p.latitude - minLat) / latSpan).toFloat()
                    return Offset(nx * size.width, ny * size.height)
                }

                if (points.size >= 2) {
                    val path = Path()
                    val first = toOffset(points.first())
                    path.moveTo(first.x, first.y)
                    for (i in 1 until points.size) {
                        val pt = toOffset(points[i])
                        path.lineTo(pt.x, pt.y)
                    }
                    drawPath(
                        path = path,
                        color = SkyAccent,
                        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    // Punto inicial (ámbar)
                    drawCircle(color = AmberAccent, radius = 7f, center = first)
                }

                // Punto actual (esmeralda brillante)
                val current = toOffset(points.last())
                drawCircle(color = EmeraldAccent.copy(alpha = 0.25f), radius = 18f, center = current)
                drawCircle(color = EmeraldAccent, radius = 8f, center = current)
            }
        }
    }
}

@Composable
private fun ApiLogCard(entry: ApiLogEntry) {
    var expanded by remember(entry.id) { mutableStateOf(false) }
    val timeStr = remember(entry.timestampEpochMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timestampEpochMs))
    }
    val statusColor = if (entry.success) EmeraldAccent else CoralError

    Surface(
        color = CardSlateSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (entry.success) BorderSlate else CoralError.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (entry.success) Icons.Default.CheckCircle else Icons.Default.Error,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = entry.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (expanded) {
                Text("Payload enviado:", style = MaterialTheme.typography.labelSmall, color = SkyAccent)
                Text(
                    text = entry.payloadPreview,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CardSlateElevated)
                        .padding(8.dp)
                )
                Text("Respuesta del servidor:", style = MaterialTheme.typography.labelSmall, color = EmeraldAccent)
                Text(
                    text = entry.responsePreview,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DeepSlateBg)
                        .padding(8.dp)
                )
            } else {
                Text(
                    text = "Toca para inspeccionar payload y respuesta",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}
