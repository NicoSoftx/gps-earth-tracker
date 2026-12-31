package com.gpsearthtracker.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsearthtracker.app.ui.MainViewModel
import com.gpsearthtracker.app.ui.screens.ConfigScreen
import com.gpsearthtracker.app.ui.screens.HistoryEarthScreen
import com.gpsearthtracker.app.ui.screens.MonitorScreen
import com.gpsearthtracker.app.ui.theme.CardSlateSurface
import com.gpsearthtracker.app.ui.theme.DeepSlateBg
import com.gpsearthtracker.app.ui.theme.GpsEarthTrackerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            GpsEarthTrackerTheme {
                GpsEarthTrackerApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GpsEarthTrackerApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val draftConfig by viewModel.draftConfig.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val isTestingApi by viewModel.isTestingApi.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    fun checkForegroundLocation(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun checkBackgroundLocation(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    var hasForegroundLocation by remember { mutableStateOf(checkForegroundLocation()) }
    var hasBackgroundLocation by remember { mutableStateOf(checkBackgroundLocation()) }

    val foregroundPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasForegroundLocation = checkForegroundLocation()
        hasBackgroundLocation = checkBackgroundLocation()
    }

    val backgroundPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        hasBackgroundLocation = checkBackgroundLocation()
    }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val livePayloadPreview = remember(draftConfig, runtimeState.telemetry) {
        viewModel.buildLivePayloadPreview()
    }

    Scaffold(
        containerColor = DeepSlateBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            0 -> "GPS Earth Tracker"
                            1 -> "Configuración y Compositor API"
                            else -> "Google Earth e Historial"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = CardSlateSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CardSlateSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.MyLocation, contentDescription = "Monitor GPS") },
                    label = { Text("Monitor GPS") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Tune, contentDescription = "Configurar API") },
                    label = { Text("Config API") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Public, contentDescription = "Google Earth y Logs") },
                    label = { Text("Earth & Logs") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> MonitorScreen(
                    state = runtimeState,
                    config = draftConfig,
                    hasForegroundLocation = hasForegroundLocation,
                    hasBackgroundLocation = hasBackgroundLocation,
                    isTestingApi = isTestingApi,
                    onRequestForegroundPermissions = {
                        val perms = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        foregroundPermLauncher.launch(perms)
                    },
                    onRequestBackgroundPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            backgroundPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    },
                    onStartService = { viewModel.startTrackingService() },
                    onStopService = { viewModel.stopTrackingService() },
                    onSendNow = { viewModel.sendNow() }
                )

                1 -> ConfigScreen(
                    config = draftConfig,
                    livePayloadPreview = livePayloadPreview,
                    isTestingApi = isTestingApi,
                    onEndpointChange = viewModel::updateEndpointUrl,
                    onMethodChange = viewModel::updateHttpMethod,
                    onFormatChange = viewModel::updatePayloadFormat,
                    onAuthHeaderNameChange = viewModel::updateAuthHeaderName,
                    onAuthHeaderValueChange = viewModel::updateAuthHeaderValue,
                    onDeviceIdChange = viewModel::updateDeviceId,
                    onDeviceAliasChange = viewModel::updateDeviceAlias,
                    onGpsIntervalChange = viewModel::updateGpsInterval,
                    onMinDistanceChange = viewModel::updateMinDistance,
                    onApiSendIntervalChange = viewModel::updateApiSendInterval,
                    onAutoStartChange = viewModel::updateAutoStartOnBoot,
                    onToggleField = viewModel::toggleField,
                    onCustomKeyChange = viewModel::updateCustomKey,
                    onSelectAllFields = viewModel::selectAllFields,
                    onSelectBasicEarthFields = viewModel::selectBasicEarthFields,
                    onResetKeys = viewModel::resetCustomKeys,
                    onTestApiSend = viewModel::sendNow
                )

                2 -> HistoryEarthScreen(
                    state = runtimeState,
                    config = draftConfig,
                    onClearHistory = viewModel::clearHistory
                )
            }
        }
    }
}
