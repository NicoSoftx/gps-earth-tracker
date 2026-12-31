package com.gpsearthtracker.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gpsearthtracker.app.model.GpsField
import com.gpsearthtracker.app.model.HttpMethod
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackerConfig
import com.gpsearthtracker.app.ui.theme.BorderSlate
import com.gpsearthtracker.app.ui.theme.CardSlateElevated
import com.gpsearthtracker.app.ui.theme.CardSlateSurface
import com.gpsearthtracker.app.ui.theme.DeepSlateBg
import com.gpsearthtracker.app.ui.theme.EmeraldAccent
import com.gpsearthtracker.app.ui.theme.SkyAccent
import com.gpsearthtracker.app.ui.theme.TextSecondary

/**
 * Pantalla de configuración de conexión API y compositor visual de elementos GPS.
 * Permite elegir exactamente qué campos del sensor se envían y con qué nombre de clave.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigScreen(
    config: TrackerConfig,
    livePayloadPreview: String,
    isTestingApi: Boolean,
    onEndpointChange: (String) -> Unit,
    onMethodChange: (HttpMethod) -> Unit,
    onFormatChange: (PayloadFormat) -> Unit,
    onAuthHeaderNameChange: (String) -> Unit,
    onAuthHeaderValueChange: (String) -> Unit,
    onDeviceIdChange: (String) -> Unit,
    onDeviceAliasChange: (String) -> Unit,
    onGpsIntervalChange: (Int) -> Unit,
    onMinDistanceChange: (Float) -> Unit,
    onApiSendIntervalChange: (Int) -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onToggleField: (GpsField, Boolean) -> Unit,
    onCustomKeyChange: (GpsField, String) -> Unit,
    onSelectAllFields: () -> Unit,
    onSelectBasicEarthFields: () -> Unit,
    onResetKeys: () -> Unit,
    onTestApiSend: () -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Configuración de Conexión API
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
            border = BorderStroke(1.dp, BorderSlate),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Api, contentDescription = null, tint = SkyAccent)
                    Text("Conexión a API externa", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                OutlinedTextField(
                    value = config.endpointUrl,
                    onValueChange = onEndpointChange,
                    label = { Text("URL del endpoint de tu API") },
                    placeholder = { Text("https://mi-servidor.com/api/gps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Método HTTP", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HttpMethod.entries.forEach { method ->
                        FilterChip(
                            selected = config.httpMethod == method,
                            onClick = { onMethodChange(method) },
                            label = { Text(method.verb) },
                            leadingIcon = if (config.httpMethod == method) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }

                Text("Formato del paquete a enviar", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayloadFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = config.payloadFormat == fmt,
                            onClick = { onFormatChange(fmt) },
                            label = { Text(fmt.displayName) },
                            leadingIcon = if (config.payloadFormat == fmt) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }

                OutlinedTextField(
                    value = config.deviceAlias,
                    onValueChange = onDeviceAliasChange,
                    label = { Text("Alias / Nombre en el portal o mapa") },
                    placeholder = { Text("Ej. Camioneta 01, Ruta Norte...") },
                    supportingText = { Text("Nombre visible para identificar este dispositivo en el mapa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = config.deviceId,
                    onValueChange = onDeviceIdChange,
                    label = { Text("ID técnico del dispositivo (device_id)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = config.authHeaderName,
                        onValueChange = onAuthHeaderNameChange,
                        label = { Text("Header auth") },
                        placeholder = { Text("Authorization") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = config.authHeaderValue,
                        onValueChange = onAuthHeaderValueChange,
                        label = { Text("Token / API Key (opcional)") },
                        placeholder = { Text("Bearer xxx...") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
            }
        }

        // 2. Frecuencias y comportamiento del servicio en segundo plano
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
            border = BorderStroke(1.dp, BorderSlate),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Frecuencia del servicio en segundo plano", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = config.gpsIntervalSec.toString(),
                        onValueChange = { txt -> txt.toIntOrNull()?.let(onGpsIntervalChange) },
                        label = { Text("GPS (seg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = config.apiSendIntervalSec.toString(),
                        onValueChange = { txt -> txt.toIntOrNull()?.let(onApiSendIntervalChange) },
                        label = { Text("Envío API (seg)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = config.gpsMinDistanceMeters.toInt().toString(),
                        onValueChange = { txt -> txt.toFloatOrNull()?.let(onMinDistanceChange) },
                        label = { Text("Dist. mín (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Iniciar automáticamente al encender", fontWeight = FontWeight.Medium)
                        Text(
                            "Reanuda el servicio GPS tras reiniciar el celular",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Switch(
                        checked = config.autoStartOnBoot,
                        onCheckedChange = onAutoStartChange
                    )
                }
            }
        }

        // 3. Compositor de elementos del GPS
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
            border = BorderStroke(1.dp, SkyAccent.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = EmeraldAccent)
                    Column {
                        Text(
                            "Compositor de elementos GPS (${config.enabledFields.size}/${GpsField.entries.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Activa los datos que deseas enviar y personaliza el nombre de cada clave",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = onSelectAllFields) {
                        Text("Todos")
                    }
                    OutlinedButton(onClick = onSelectBasicEarthFields) {
                        Text("Básicos Google Earth")
                    }
                    OutlinedButton(onClick = onResetKeys) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Claves por defecto")
                    }
                }

                HorizontalDivider(color = BorderSlate)

                GpsField.entries.forEach { field ->
                    val enabled = field in config.enabledFields
                    val currentKey = config.customKeyNames[field] ?: field.defaultKey

                    Surface(
                        color = if (enabled) CardSlateElevated else DeepSlateBg.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (enabled) SkyAccent.copy(alpha = 0.35f) else BorderSlate.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(field.label, fontWeight = FontWeight.SemiBold)
                                    Text(field.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { onToggleField(field, it) }
                                )
                            }

                            if (enabled) {
                                OutlinedTextField(
                                    value = currentKey,
                                    onValueChange = { onCustomKeyChange(field, it) },
                                    label = { Text("Nombre de clave en la API") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Vista previa en vivo del payload compuesto + Botón Probar API
        Card(
            colors = CardDefaults.cardColors(containerColor = CardSlateSurface),
            border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = SkyAccent)
                    Text(
                        "Vista previa en vivo (${config.payloadFormat.displayName})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                val hScroll = rememberScrollState()
                Text(
                    text = livePayloadPreview,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = Color(0xFFA7F3D0),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(DeepSlateBg)
                        .horizontalScroll(hScroll)
                        .padding(12.dp)
                )

                Button(
                    onClick = onTestApiSend,
                    enabled = !isTestingApi,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SkyAccent,
                        contentColor = Color(0xFF041C2A)
                    )
                ) {
                    if (isTestingApi) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Probar envío a la API ahora", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
