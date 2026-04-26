package com.runnerrehab

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SessionStore.init(this)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    RunnerRehabScreen()
                }
            }
        }
    }
}

@Composable
private fun RunnerRehabScreen() {
    val context = LocalContext.current
    val uiState by SessionStore.uiState.collectAsStateWithLifecycle()

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Runner rehab", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Use minute and second dropdowns for each interval. App remembers last values and should keep pause/stop controls visible from notification while phone is locked.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.height(24.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Schedule", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))

                DurationSelector(
                    label = "Run",
                    totalSeconds = uiState.schedule.runSeconds,
                    onDurationChange = { runSeconds ->
                        SessionStore.saveSchedule(context, uiState.schedule.copy(runSeconds = runSeconds))
                    },
                )

                Spacer(modifier = Modifier.height(16.dp))

                DurationSelector(
                    label = "Walk",
                    totalSeconds = uiState.schedule.walkSeconds,
                    onDurationChange = { walkSeconds ->
                        SessionStore.saveSchedule(context, uiState.schedule.copy(walkSeconds = walkSeconds))
                    },
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Range: 00:01 to 59:59 per interval.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Current session", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (uiState.isRunning) segmentLabel(uiState.segment) else "Ready",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        !uiState.isRunning -> "Next session: ${formatMmSs(uiState.schedule.runSeconds)} run / ${formatMmSs(uiState.schedule.walkSeconds)} walk"
                        uiState.isPaused -> "Paused at ${formatRemaining(uiState.remainingMillis)}"
                        else -> "${formatRemaining(uiState.remainingMillis)} remaining"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = {
                    val schedule = uiState.schedule
                    SessionStore.saveSchedule(context, schedule)
                    RunnerSessionService.start(context, schedule.runSeconds, schedule.walkSeconds)
                },
                enabled = !uiState.isRunning,
            ) {
                Text("Start")
            }

            Button(
                onClick = {
                    if (uiState.isPaused) {
                        RunnerSessionService.resume(context)
                    } else {
                        RunnerSessionService.pause(context)
                    }
                },
                enabled = uiState.isRunning,
            ) {
                Text(if (uiState.isPaused) "Resume" else "Pause")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { RunnerSessionService.stop(context) },
            enabled = uiState.isRunning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Stop")
        }
    }
}

@Composable
private fun DurationSelector(
    label: String,
    totalSeconds: Int,
    onDurationChange: (Int) -> Unit,
) {
    val minutes = (totalSeconds / 60).coerceIn(0, 59)
    val seconds = (totalSeconds % 60).coerceIn(0, 59)

    Column {
        Text(text = label, style = MaterialTheme.typography.titleMedium)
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

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            values.forEach { value ->
                DropdownMenuItem(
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
