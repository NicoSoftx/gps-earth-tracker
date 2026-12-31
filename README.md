# GPS Earth Tracker (Android - Kotlin & Jetpack Compose)

Aplicación Android nativa escrita en **Kotlin + Jetpack Compose (Material 3)** que ejecuta un **servicio GPS en segundo plano** (`ForegroundService`), muestra toda la telemetría del sensor GPS/GNSS en tiempo real, incluye un **compositor configurable de elementos GPS para enviar a tu API**, y exporta/abre rutas en **Google Earth (KML)**.

---

## Características principales

1. **Servicio en segundo plano (`GpsTrackingService`)**
   - `ForegroundService` con tipo `location` (`FOREGROUND_SERVICE_LOCATION`).
   - Notificación persistente con coordenadas, velocidad, satélites, estado de la API y botón directo para detener.
   - Lectura directa del sensor nativo `LocationManager` + estado de satélites `GnssStatus.Callback` (no depende de Google Play Services).
   - Opción de inicio automático al reiniciar el teléfono (`BootCompletedReceiver`).

2. **Monitor GPS en tiempo real (`MonitorScreen`)**
   - Latitud y Longitud (decimal y DMS), botón de copiado y acceso directo a **Google Earth**.
   - Altitud (WGS84 y MSL en Android 14+), velocidad (`km/h` y `m/s`), rumbo (grados y punto cardinal), precisión horizontal y vertical, satélites en uso/visibles, proveedor, batería y hora del último fix.
   - Asistente integrado de permisos (ubicación precisa, ubicación en segundo plano y exclusión de ahorro de batería).

3. **Configuración y Compositor de API (`ConfigScreen` + `PayloadComposer`)**
   - URL de API configurable, método HTTP (`POST`, `PUT`, `GET`), cabecera de autenticación opcional (`Authorization`, `X-API-Key`, etc.) e `ID` del dispositivo.
   - Tres formatos de envío: **JSON**, **Parámetros URL** y **KML (Google Earth)**.
   - Activación/desactivación individual de los **15 elementos GPS** y **renombrado de claves** (por ejemplo, cambiar `latitude` a `lat` o `coord_y`).
   - Vista previa en vivo del paquete que se enviará + botón **"Probar envío a la API ahora"**.

4. **Trayectoria local, Google Earth e Historial (`HistoryEarthScreen`)**
   - Dibujo 2D local de la trayectoria recorrida en `Canvas` (100% offline).
   - Exportación de archivo `.kml` con `<LineString>` y `<Placemark>` para abrir o compartir directo con **Google Earth**.
   - Registro expandible de cada petición HTTP enviada (código de respuesta, latencia, payload y respuesta del servidor).

---

## Estructura del código fuente (guía para analizar y modificar)

```text
app/src/main/java/com/gpsearthtracker/app/
├── MainActivity.kt                  # Navegación inferior y flujo de permisos en tiempo real
├── model/
│   └── GpsModels.kt                 # Data classes: GpsTelemetry, GpsField, TrackerConfig, ApiLogEntry
├── domain/
│   └── PayloadComposer.kt           # Compositor puro de JSON, Query Params, KML y utilidades geográficas
├── data/
│   ├── ConfigRepository.kt          # Persistencia con Jetpack DataStore Preferences
│   └── TrackingStateStore.kt        # StateFlow compartido entre el Servicio y la UI
├── network/
│   └── GpsApiClient.kt              # Cliente HTTP con OkHttp (POST/PUT/GET + headers)
├── service/
│   ├── GpsTrackingService.kt        # ForegroundService de ubicación continua y envío periódico
│   └── BootCompletedReceiver.kt     # Reinicio automático tras encender el dispositivo
├── util/
│   └── GoogleEarthHelper.kt         # Apertura directa en Google Earth y exportación .kml con FileProvider
└── ui/
    ├── MainViewModel.kt             # Coordinador entre UI, configuración y acciones
    ├── theme/Theme.kt               # Paleta oscura de telemetría GIS (Material 3)
    └── screens/
        ├── MonitorScreen.kt         # Dashboard en vivo del GPS y control del servicio
        ├── ConfigScreen.kt          # Configuración API y compositor de campos GPS
        └── HistoryEarthScreen.kt    # Ruta local, exportación Google Earth e historial de logs
```

---

## Cómo abrir y compilar en tu PC (Android Studio)

1. Descomprime el proyecto o clona el repositorio.
2. Abre la carpeta `GpsEarthTracker` en **Android Studio** (Ladybug o superior, JDK 17+).
3. Espera a que sincronice Gradle y ejecuta `./gradlew assembleDebug` o presiona **Run**.

### Cómo agregar un nuevo elemento GPS al compositor
1. Agrega la nueva entrada en `enum class GpsField` dentro de `model/GpsModels.kt`.
2. Mapea su valor dentro de `PayloadComposer.extractSelectedEntries(...)` en `domain/PayloadComposer.kt`.
3. ¡Automáticamente aparecerá en la interfaz de configuración con interruptor y clave editable!
