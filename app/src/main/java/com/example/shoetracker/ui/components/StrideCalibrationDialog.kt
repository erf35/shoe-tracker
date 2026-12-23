package com.example.shoetracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.health.StepSensorManager
import com.example.shoetracker.data.health.StrideEstimator
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.local.SettingsManager
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StrideCalibrationDialog(
    currentWalkStride: Float,
    currentRunStride: Float,
    strideSourceLabel: String,
    calibratedFlatRoute: ParsedActivity?,
    canUseStepSensor: Boolean,
    onReadLiveSensorSteps: suspend () -> Long?,
    onPickFlatRouteFile: () -> Unit,
    onClearFlatRoute: () -> Unit,
    onSaveStride: (walkMeters: Float, runMeters: Float, sourceLabel: String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("flat") } // "flat" or "manual"

    // Flat route state
    var distUnit by remember { mutableStateOf("m") } // "m", "km", "mi"
    var flatDistInput by remember { mutableStateOf("400") }
    var routeLabel by remember { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }
    var flatStepsInput by remember { mutableStateOf("") }
    var alsoUpdatePaired by remember { mutableStateOf(true) }
    var isCountingLive by remember { mutableStateOf(false) }
    var liveStartCumulative by remember { mutableStateOf<Long?>(null) }
    var sensorNote by remember { mutableStateOf<String?>(null) }

    // Manual / height state
    var walkInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", currentWalkStride)) }
    var runInput by remember { mutableStateOf(String.format(Locale.US, "%.2f", currentRunStride)) }
    var heightInput by remember { mutableStateOf("") }
    var pendingManualLabel by remember { mutableStateOf(SettingsManager.STRIDE_SOURCE_MANUAL) }

    LaunchedEffect(calibratedFlatRoute) {
        calibratedFlatRoute?.let { route ->
            mode = "flat"
            distUnit = "m"
            flatDistInput = String.format(Locale.US, "%.0f", route.distanceKm * 1000.0)
            routeLabel = route.title
            isRunning = route.activityLabel.contains("run", ignoreCase = true)
            onClearFlatRoute()
        }
    }

    val distanceMeters = when (distUnit) {
        "km" -> (flatDistInput.toDoubleOrNull() ?: 0.0) * 1000.0
        "mi" -> (flatDistInput.toDoubleOrNull() ?: 0.0) * 1609.344
        else -> flatDistInput.toDoubleOrNull() ?: 0.0
    }
    val enteredSteps = flatStepsInput.toLongOrNull() ?: 0L
    val flatResult = if (distanceMeters > 0.0 && enteredSteps > 0L) {
        StrideEstimator.computeFromKnownFlatRoute(distanceMeters, enteredSteps, isRunning, routeLabel)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calibrate Stride Length", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == "flat", onClick = { mode = "flat" }, label = { Text("Flat Route") })
                    FilterChip(selected = mode == "manual", onClick = { mode = "manual" }, label = { Text("Manual / Height") })
                }

                if (mode == "flat") {
                    Text(
                        "Import a flat path from Maps (KML / GPX / TCX) or enter a known distance and your actual steps.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onPickFlatRouteFile, modifier = Modifier.fillMaxWidth()) {
                        Text(if (routeLabel != null) "Route: $routeLabel" else "Pick Maps File (KML/GPX/TCX)")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("m", "km", "mi").forEach { unit ->
                            FilterChip(selected = distUnit == unit, onClick = { distUnit = unit }, label = { Text(unit) })
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { distUnit = "m"; flatDistInput = "400"; routeLabel = "400m track" }) { Text("400m") }
                        TextButton(onClick = { distUnit = "km"; flatDistInput = "1"; routeLabel = "1km flat" }) { Text("1km") }
                    }
                    OutlinedTextField(
                        value = flatDistInput,
                        onValueChange = { if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) flatDistInput = it },
                        label = { Text("Flat Distance ($distUnit)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !isRunning, onClick = { isRunning = false }, label = { Text("Walk") })
                        FilterChip(selected = isRunning, onClick = { isRunning = true }, label = { Text("Run") })
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = flatStepsInput,
                            onValueChange = { if (it.all(Char::isDigit)) flatStepsInput = it },
                            label = { Text("Steps Taken") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (canUseStepSensor) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        if (!isCountingLive) {
                                            val start = onReadLiveSensorSteps()
                                            if (start != null) {
                                                liveStartCumulative = start
                                                isCountingLive = true
                                                sensorNote = "Walk the flat path, then tap Stop."
                                            } else {
                                                sensorNote = "Step sensor timed out. Try walking a step first."
                                            }
                                        } else {
                                            val end = onReadLiveSensorSteps()
                                            val start = liveStartCumulative
                                            isCountingLive = false
                                            liveStartCumulative = null
                                            if (start != null && end != null) {
                                                val delta = StepSensorManager.computeDeltaSteps(start, end)
                                                flatStepsInput = delta.toString()
                                                sensorNote = "Measured $delta steps from sensor."
                                            } else {
                                                sensorNote = "Could not read ending sensor count."
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                Text(if (isCountingLive) "Stop" else "Count", fontSize = 12.sp)
                            }
                        }
                    }
                    sensorNote?.let {
                        Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    flatResult?.onSuccess { est ->
                        val kind = if (est.isRunning) "Run" else "Walk"
                        val other = if (est.isRunning) "Walk" else "Run"
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "$kind Stride: ${String.format(Locale.US, "%.2f", est.strideMeters)} m",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = alsoUpdatePaired, onCheckedChange = { alsoUpdatePaired = it })
                                    Text(
                                        "Also estimate $other (${String.format(Locale.US, "%.2f", est.pairedOtherStrideMeters)} m)",
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }?.onFailure { err ->
                        Text(err.message ?: "Invalid inputs", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = heightInput,
                            onValueChange = { if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) heightInput = it },
                            label = { Text("Height (cm)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val cm = heightInput.toDoubleOrNull()?.takeIf { it in 90.0..250.0 } ?: return@OutlinedButton
                                val h = cm / 100.0
                                walkInput = String.format(Locale.US, "%.2f", StrideEstimator.estimateWalkStrideFromHeight(h))
                                runInput = String.format(Locale.US, "%.2f", StrideEstimator.estimateRunStrideFromHeight(h))
                                pendingManualLabel = "Estimated from height (${cm.toInt()} cm)"
                            },
                            modifier = Modifier.padding(top = 8.dp)
                        ) { Text("Estimate") }
                    }
                    OutlinedTextField(
                        value = walkInput,
                        onValueChange = { if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) { walkInput = it; pendingManualLabel = SettingsManager.STRIDE_SOURCE_MANUAL } },
                        label = { Text("Walk Stride (m)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = runInput,
                        onValueChange = { if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) { runInput = it; pendingManualLabel = SettingsManager.STRIDE_SOURCE_MANUAL } },
                        label = { Text("Run Stride (m)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Current: $strideSourceLabel", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (mode == "flat") {
                val est = flatResult?.getOrNull()
                Button(
                    enabled = est != null,
                    onClick = {
                        val valid = est ?: return@Button
                        val walk = if (valid.isRunning) (if (alsoUpdatePaired) valid.pairedOtherStrideMeters else currentWalkStride) else valid.strideMeters
                        val run = if (valid.isRunning) valid.strideMeters else (if (alsoUpdatePaired) valid.pairedOtherStrideMeters else currentRunStride)
                        onSaveStride(walk, run, valid.sourceLabel)
                        onDismiss()
                    }
                ) { Text("Apply") }
            } else {
                Button(onClick = {
                    val walk = walkInput.toFloatOrNull() ?: currentWalkStride
                    val run = runInput.toFloatOrNull() ?: currentRunStride
                    onSaveStride(walk, run, pendingManualLabel)
                    onDismiss()
                }) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
