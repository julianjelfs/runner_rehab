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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
                Scaffold { innerPadding ->
                    RunnerRehabScreen(Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
private fun RunnerRehabScreen(modifier: Modifier = Modifier) {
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

    if (uiState.isRunning) {
        RunningScreen(uiState, modifier)
    } else {
        IdleScreen(uiState, modifier)
    }
}

@Composable
private fun IdleScreen(uiState: SessionUiState, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(24.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DurationSelector(
                    label = "Run",
                    totalSeconds = uiState.schedule.runSeconds,
                    onDurationChange = { runSeconds ->
                        SessionStore.saveSchedule(context, uiState.schedule.copy(runSeconds = runSeconds))
                    },
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))

                DurationSelector(
                    label = "Walk",
                    totalSeconds = uiState.schedule.walkSeconds,
                    onDurationChange = { walkSeconds ->
                        SessionStore.saveSchedule(context, uiState.schedule.copy(walkSeconds = walkSeconds))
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
                val schedule = uiState.schedule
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
private fun RunningScreen(uiState: SessionUiState, modifier: Modifier = Modifier) {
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
                Text(
                    text = "${formatMmSs(uiState.schedule.runSeconds)} run / ${formatMmSs(uiState.schedule.walkSeconds)} walk",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Elapsed: ${formatElapsed(uiState.elapsedMillis)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(24.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = segmentLabel(uiState.segment),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (uiState.isPaused)
                        "Paused · ${formatRemaining(uiState.remainingMillis)}"
                    else
                        formatRemaining(uiState.remainingMillis),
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
                    if (uiState.isPaused) {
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
                    text = if (uiState.isPaused) "Resume" else "Pause",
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
