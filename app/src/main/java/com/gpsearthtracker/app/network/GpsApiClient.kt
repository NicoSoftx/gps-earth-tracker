package com.gpsearthtracker.app.network

import com.gpsearthtracker.app.domain.PayloadComposer
import com.gpsearthtracker.app.model.GpsTelemetry
import com.gpsearthtracker.app.model.HttpMethod
import com.gpsearthtracker.app.model.PayloadFormat
import com.gpsearthtracker.app.model.TrackerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class ApiSendResult(
    val success: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val summary: String,
    val payloadSent: String,
    val responseBody: String
)

/**
 * Cliente HTTP basado en OkHttp encargado de enviar los elementos GPS compuestos
 * hacia la API del usuario (JSON, parámetros URL o KML para Google Earth).
 */
class GpsApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun sendTelemetry(
        telemetry: GpsTelemetry,
        config: TrackerConfig
    ): ApiSendResult = withContext(Dispatchers.IO) {
        val rawUrl = config.endpointUrl.trim()
        if (rawUrl.isEmpty() || (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://"))) {
            return@withContext ApiSendResult(
                success = false,
                httpCode = null,
                latencyMs = 0L,
                summary = "URL inválida (debe iniciar con http:// o https://)",
                payloadSent = "",
                responseBody = ""
            )
        }

        val composedPayload = PayloadComposer.compose(
            telemetry = telemetry,
            config = config,
            pretty = false
        )

        val startedAt = System.currentTimeMillis()
        try {
            val requestBuilder = Request.Builder()

            // Cabecera de autenticación / API Key personalizada (opcional)
            val headerName = config.authHeaderName.trim()
            val headerValue = config.authHeaderValue.trim()
            if (headerName.isNotEmpty() && headerValue.isNotEmpty()) {
                requestBuilder.addHeader(headerName, headerValue)
            }

            // Si el método es GET o el formato es QUERY_PARAMS en GET, adjuntamos como query string
            val finalUrl: String
            val request: Request = when (config.httpMethod) {
                HttpMethod.GET -> {
                    val query = if (config.payloadFormat == PayloadFormat.QUERY_PARAMS) {
                        composedPayload
                    } else {
                        PayloadComposer.composeQueryString(telemetry, config)
                    }
                    finalUrl = if (query.isEmpty()) {
                        rawUrl
                    } else if (rawUrl.contains("?")) {
                        "$rawUrl&$query"
                    } else {
                        "$rawUrl?$query"
                    }
                    requestBuilder.url(finalUrl).get().build()
                }

                HttpMethod.POST, HttpMethod.PUT -> {
                    finalUrl = rawUrl
                    val mediaType = config.payloadFormat.contentType.toMediaType()
                    val body = composedPayload.toRequestBody(mediaType)
                    requestBuilder.url(finalUrl)
                    if (config.httpMethod == HttpMethod.POST) {
                        requestBuilder.post(body).build()
                    } else {
                        requestBuilder.put(body).build()
                    }
                }
            }

            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - startedAt
                val responseText = response.body?.string().orEmpty()
                val ok = response.isSuccessful
                ApiSendResult(
                    success = ok,
                    httpCode = response.code,
                    latencyMs = latency,
                    summary = if (ok) {
                        "HTTP ${response.code} OK (${latency} ms)"
                    } else {
                        "Error HTTP ${response.code} (${latency} ms)"
                    },
                    payloadSent = if (config.httpMethod == HttpMethod.GET) finalUrl else composedPayload,
                    responseBody = responseText.ifBlank { "(sin cuerpo de respuesta)" }
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startedAt
            ApiSendResult(
                success = false,
                httpCode = null,
                latencyMs = latency,
                summary = "Fallo de red: ${e.message ?: e.javaClass.simpleName}",
                payloadSent = composedPayload,
                responseBody = e.stackTraceToString().take(400)
            )
        }
    }
}
