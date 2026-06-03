package com.runnerrehab

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.Executors

private enum class AppTab {
    TIMER,
    MAPS,
}

@Composable
fun RunnerRehabApp() {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(AppTab.TIMER) }
    var openedMapId by rememberSaveable { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = activeTab.ordinal) {
                Tab(
                    selected = activeTab == AppTab.TIMER,
                    onClick = {
                        activeTab = AppTab.TIMER
                    },
                    text = { Text("Timer") },
                )
                Tab(
                    selected = activeTab == AppTab.MAPS,
                    onClick = {
                        activeTab = AppTab.MAPS
                    },
                    text = { Text("Maps") },
                )
            }

            when (activeTab) {
                AppTab.TIMER -> {
                    TimerScreen(
                        modifier = Modifier.weight(1f),
                    )
                }

                AppTab.MAPS -> {
                    MapLibraryScreen(
                        openedMapId = openedMapId,
                        onOpenedMapChange = { openedMapId = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerScreen(
    modifier: Modifier = Modifier,
) {
    val sessionState by SessionStore.uiState.collectAsStateWithLifecycle()

    if (sessionState.isRunning) {
        RunningSessionSummary(
            sessionState = sessionState,
            modifier = modifier,
        )
    } else {
        IdleSessionScreen(sessionState = sessionState, modifier = modifier)
    }
}

@Composable
private fun IdleSessionScreen(
    sessionState: SessionUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DurationSelector(
                    label = "Run",
                    totalSeconds = sessionState.schedule.runSeconds,
                    onDurationChange = { runSeconds ->
                        SessionStore.saveSchedule(context, sessionState.schedule.copy(runSeconds = runSeconds))
                    },
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                DurationSelector(
                    label = "Walk",
                    totalSeconds = sessionState.schedule.walkSeconds,
                    onDurationChange = { walkSeconds ->
                        SessionStore.saveSchedule(context, sessionState.schedule.copy(walkSeconds = walkSeconds))
                    },
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Range: 00:01 to 59:59 per interval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                val schedule = sessionState.schedule
                SessionStore.saveSchedule(context, schedule)
                RunnerSessionService.start(context, schedule.runSeconds, schedule.walkSeconds)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
        ) {
            Text("Start", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun RunningSessionSummary(
    sessionState: SessionUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .padding(32.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "${formatMmSs(sessionState.schedule.runSeconds)} run / ${formatMmSs(sessionState.schedule.walkSeconds)} walk",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Elapsed: ${formatElapsed(sessionState.elapsedMillis)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                }

                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = segmentLabel(sessionState.segment),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (sessionState.isPaused) {
                        "Paused · ${formatRemaining(sessionState.remainingMillis)}"
                    } else {
                        formatRemaining(sessionState.remainingMillis)
                    },
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = {
                    if (sessionState.isPaused) {
                        RunnerSessionService.resume(context)
                    } else {
                        RunnerSessionService.pause(context)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp),
            ) {
                Text(
                    text = if (sessionState.isPaused) "Resume" else "Pause",
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            Button(
                onClick = { RunnerSessionService.stop(context) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(72.dp),
            ) {
                Text("Stop", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun RunningMapScreen(
    map: StoredMap,
    modifier: Modifier = Modifier,
    onMinimize: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val locationPermissionGranted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var followingCurrentLocation by rememberSaveable(map.id) { mutableStateOf(false) }
    var lifecycleStarted by remember {
        mutableStateOf(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
        )
    }
    val currentLocation by rememberCurrentLocation(
        enabled = locationPermissionGranted && lifecycleStarted,
        smooth = followingCurrentLocation && lifecycleStarted,
    )

    LaunchedEffect(Unit) {
        if (!locationPermissionGranted) {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            lifecycleStarted =
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize(),
    ) {
        RoutePreviewView(
            map = map,
            currentLocation = currentLocation,
            followingCurrentLocation = followingCurrentLocation,
            modifier = Modifier.fillMaxSize(),
        )

        RunningMapSummaryCard(
            locationPermissionGranted = locationPermissionGranted,
            followingCurrentLocation = followingCurrentLocation,
            onFollowingToggle = { followingCurrentLocation = !followingCurrentLocation },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
                .fillMaxWidth(),
            onMinimize = onMinimize,
        )
    }
}

@Composable
private fun RunningMapSummaryCard(
    locationPermissionGranted: Boolean,
    followingCurrentLocation: Boolean,
    onFollowingToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onMinimize: () -> Unit,
) {
    val sessionState by SessionStore.uiState.collectAsStateWithLifecycle()

    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val mapTimerLabel = when (sessionState.segment) {
                        SessionSegment.WALK, SessionSegment.COUNTDOWN_TO_WALK -> "Walk"
                        else -> "Run"
                    }
                    Text(
                        text = "${formatMmSs(sessionState.schedule.runSeconds)} run / ${formatMmSs(sessionState.schedule.walkSeconds)} walk",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "$mapTimerLabel: ${formatRemaining(sessionState.remainingMillis)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalIconButton(
                        onClick = onFollowingToggle,
                        enabled = locationPermissionGranted,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            tint = if (followingCurrentLocation) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            contentDescription = if (followingCurrentLocation) "Stop following" else "Follow current location",
                        )
                    }

                    IconButton(onClick = onMinimize) {
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = "Minimize",
                        )
                    }
                }
            }

            if (!locationPermissionGranted) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Location permission needed for current position",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MapLibraryScreen(
    openedMapId: String?,
    onOpenedMapChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mapState by MapStore.uiState.collectAsStateWithLifecycle()
    var pendingImportUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingImportName by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<StoredMap?>(null) }
    var renameValue by rememberSaveable { mutableStateOf("") }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingImportUri = uri.toString()
            pendingImportName = defaultMapName(context, uri)
        }
    }

    val openedMap = openedMapId?.let { id -> mapState.maps.firstOrNull { it.id == id } }

    if (openedMap != null) {
        RunningMapScreen(
            map = openedMap,
            modifier = modifier,
            onMinimize = { onOpenedMapChange(null) },
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Maps", style = MaterialTheme.typography.headlineMedium)
                Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                    Text("Import GPX")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = if (mapState.maps.isEmpty()) "No maps imported yet." else "Tap a map to open it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            errorMessage?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(text = it, color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(mapState.maps, key = { it.id }) { storedMap ->
                    MapItemCard(
                        map = storedMap,
                        onOpen = {
                            onOpenedMapChange(storedMap.id)
                        },
                        onRename = {
                            renameTarget = storedMap
                            renameValue = storedMap.name
                        },
                        onDelete = {
                            MapStore.deleteMap(context, storedMap.id)
                        },
                    )
                }
            }
        }
    }

    pendingImportUri?.let { uriString ->
        MapNameDialog(
            title = "Import GPX",
            value = pendingImportName,
            confirmLabel = "Import",
            onDismiss = {
                pendingImportUri = null
                pendingImportName = ""
            },
            onConfirm = { name ->
                val uri = Uri.parse(uriString)
                scope.launch {
                    try {
                        MapStore.importMap(context, uri, name)
                        pendingImportUri = null
                        pendingImportName = ""
                        errorMessage = null
                    } catch (exception: IllegalArgumentException) {
                        errorMessage = exception.message
                    } catch (exception: IOException) {
                        errorMessage = exception.message
                    }
                }
            },
        )
    }

    renameTarget?.let { target ->
        MapNameDialog(
            title = "Rename map",
            value = renameValue,
            confirmLabel = "Rename",
            onDismiss = {
                renameTarget = null
                renameValue = ""
            },
            onConfirm = { name ->
                MapStore.renameMap(context, target.id, name)
                renameTarget = null
                renameValue = ""
            },
        )
    }
}

@Composable
private fun MapItemCard(
    map: StoredMap,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = map.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${map.points.size} route points",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpen) {
                    Text("Open")
                }
                OutlinedButton(onClick = onRename) {
                    Text("Rename")
                }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun MapNameDialog(
    title: String,
    value: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(value) { mutableStateOf(value) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotEmpty(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun DurationSelector(
    label: String,
    totalSeconds: Int,
    onDurationChange: (Int) -> Unit,
) {
    val minutes = (totalSeconds / 60).coerceIn(0, 59)
    val seconds = (totalSeconds % 60).coerceIn(0, 59)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DurationDropdown(
                label = "Minutes",
                selectedValue = minutes,
                values = (0..59).toList(),
                onValueSelected = { selectedMinutes ->
                    val updatedDuration = ((selectedMinutes * 60) + seconds).coerceIn(1, MAX_DURATION_SECONDS)
                    onDurationChange(updatedDuration)
                },
            )

            DurationDropdown(
                label = "Seconds",
                selectedValue = seconds,
                values = (0..59).toList(),
                onValueSelected = { selectedSeconds ->
                    val updatedDuration = ((minutes * 60) + selectedSeconds).coerceIn(1, MAX_DURATION_SECONDS)
                    onDurationChange(updatedDuration)
                },
            )
        }
    }
}

@Composable
private fun DurationDropdown(
    label: String,
    selectedValue: Int,
    values: List<Int>,
    onValueSelected: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.width(140.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "%02d".format(selectedValue),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        }

        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            values.forEach { value ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("%02d".format(value)) },
                    onClick = {
                        expanded = false
                        onValueSelected(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun RoutePreviewView(
    map: StoredMap,
    currentLocation: Location?,
    followingCurrentLocation: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val routePoints = remember(map.id) {
        map.points.map { LatLng(it.latitude, it.longitude) }
    }
    val currentLatLng = currentLocation?.let { LatLng(it.latitude, it.longitude) }
    val routeColor = MaterialTheme.colorScheme.primary
    val currentColor = MaterialTheme.colorScheme.tertiary
    val mapView = remember(map.id) {
        MapView(context).apply {
            onCreate(Bundle())
            onResume()
        }
    }
    var googleMap by remember { mutableStateOf<GoogleMap?>(null) }
    var routePolyline by remember { mutableStateOf<Polyline?>(null) }
    var routeMarker by remember { mutableStateOf<Marker?>(null) }
    var positionMarker by remember { mutableStateOf<Marker?>(null) }
    var fittedBounds by remember(map.id) { mutableStateOf(false) }

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { mapView },
    )

    LaunchedEffect(mapView) {
        mapView.getMapAsync { mapInstance ->
            googleMap = mapInstance
        }
    }

    LaunchedEffect(googleMap, routePoints) {
        val mapInstance = googleMap ?: return@LaunchedEffect
        routePolyline?.remove()
        routeMarker?.remove()
        positionMarker?.remove()

        mapInstance.uiSettings.isZoomControlsEnabled = true
        mapInstance.uiSettings.isMapToolbarEnabled = false
        mapInstance.uiSettings.isCompassEnabled = true
        mapInstance.uiSettings.isMyLocationButtonEnabled = false

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            mapInstance.isMyLocationEnabled = true
        }

        if (routePoints.isNotEmpty()) {
            routePolyline = mapInstance.addPolyline(
                PolylineOptions()
                    .addAll(routePoints)
                    .color(routeColor.toArgb())
                    .width(10f)
                    .geodesic(true),
            )
            routeMarker = mapInstance.addMarker(
                MarkerOptions()
                    .position(routePoints.first())
                    .title(map.name),
            )
        }

        if (!fittedBounds && routePoints.size > 1) {
            val boundsBuilder = LatLngBounds.builder()
            routePoints.forEach { boundsBuilder.include(it) }
            mapInstance.setOnMapLoadedCallback {
                mapInstance.moveCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 80))
            }
            fittedBounds = true
        }
    }

    LaunchedEffect(googleMap, currentLatLng, followingCurrentLocation) {
        val mapInstance = googleMap ?: return@LaunchedEffect
        positionMarker?.remove()
        positionMarker = currentLatLng?.let {
            mapInstance.addMarker(
                MarkerOptions()
                    .position(it)
                    .title("You")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)),
            )
        }

        if (followingCurrentLocation) {
            currentLatLng?.let {
                mapInstance.animateCamera(CameraUpdateFactory.newLatLngZoom(it, 17f))
            }
        }
    }

    DisposableEffect(mapView) {
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }
}

@Composable
private fun rememberCurrentLocation(
    enabled: Boolean,
    smooth: Boolean,
): androidx.compose.runtime.State<Location?> {
    val context = LocalContext.current
    val locationState = remember { mutableStateOf<Location?>(null) }

    DisposableEffect(enabled, smooth) {
        if (!enabled) {
            onDispose { }
        } else {
            val requestIntervalMillis = if (smooth) 1000L else 2500L
            val minUpdateIntervalMillis = if (smooth) 500L else 1000L
            val minDistanceMeters = if (smooth) 1f else 5f
            val minPublishIntervalMillis = if (smooth) 500L else 2000L
            val client = LocationServices.getFusedLocationProviderClient(context)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, requestIntervalMillis)
                .setMinUpdateIntervalMillis(minUpdateIntervalMillis)
                .build()
            val executor = Executors.newSingleThreadExecutor()
            var lastPublishedLocation: Location? = null
            var lastPublishedElapsed = 0L

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val location = result.lastLocation ?: return
                    val now = SystemClock.elapsedRealtime()
                    val lastLocation = lastPublishedLocation
                    val movedEnough =
                        lastLocation == null || location.distanceTo(lastLocation) >= minDistanceMeters
                    val timeElapsed = now - lastPublishedElapsed >= minPublishIntervalMillis
                    if (!movedEnough && !timeElapsed) {
                        return
                    }

                    lastPublishedLocation = location
                    lastPublishedElapsed = now
                    context.mainExecutor.execute {
                        locationState.value = location
                    }
                }
            }

            @SuppressLint("MissingPermission")
            client.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    context.mainExecutor.execute {
                        locationState.value = location
                    }
                }
            }

            @SuppressLint("MissingPermission")
            client.requestLocationUpdates(request, executor, callback)

            onDispose {
                client.removeLocationUpdates(callback)
                executor.shutdownNow()
            }
        }
    }

    return locationState
}

private fun defaultMapName(context: Context, uri: Uri): String {
    val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) {
            cursor.getString(index)
        } else {
            null
        }
    }

    return displayName
        ?.substringBeforeLast('.')
        ?.takeIf { it.isNotBlank() }
        ?: "Imported map"
}
