package com.example.shoetracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.health.StrideEstimator
import com.example.shoetracker.data.importer.ImportedActivityRecord
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.importer.RouteFileParser
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.ui.theme.WarningAmber
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportPreviewDialog(
    activity: ParsedActivity,
    duplicateRecord: ImportedActivityRecord?,
    shoes: List<ShoeRecord>,
    initialShoeId: String?,
    distanceUnit: String,
    savedStrideMeters: Float,
    savedRunStrideMeters: Float = SettingsManager.DEFAULT_RUN_STRIDE_LENGTH_METERS,
    onCalibrateFromRoute: ((walkMeters: Float?, runMeters: Float?, sourceLabel: String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (shoeId: String, updated: ParsedActivity) -> Unit
) {
    val kmToMi = 0.621371
    val defaultShoeId = initialShoeId?.takeIf { id -> shoes.any { it.shoeId == id } }
        ?: shoes.firstOrNull { it.isActive }?.shoeId
        ?: shoes.firstOrNull()?.shoeId
    var selectedShoeId by remember(activity.sourceKey, initialShoeId) { mutableStateOf(defaultShoeId) }
    var distInput by remember(activity.sourceKey) {
        val displayDist = if (distanceUnit == SettingsManager.UNIT_MI) activity.distanceKm * kmToMi else activity.distanceKm
        mutableStateOf(String.format(Locale.US, "%.2f", displayDist))
    }
    var stepsInput by remember(activity.sourceKey) { mutableStateOf(activity.steps.toString()) }
    var stepsManuallyEdited by remember(activity.sourceKey) { mutableStateOf(false) }
    var alsoCalibrate by remember(activity.sourceKey) { mutableStateOf(false) }
    var activePreset by remember(activity.sourceKey) { mutableStateOf(if (activity.stepsEstimated) "saved" else "actual") }

    val isRunActivity = activity.activityLabel.contains("run", ignoreCase = true)
    val currentDistKm = (distInput.toDoubleOrNull() ?: activity.distanceKm).let {
        if (distanceUnit == SettingsManager.UNIT_MI) it / kmToMi else it
    }
    val currentStepsLong = stepsInput.toLongOrNull() ?: 0L
    val calibrationEstimate = if (onCalibrateFromRoute != null && (!activity.stepsEstimated || stepsManuallyEdited)) {
        StrideEstimator.computeFromKnownFlatRoute(currentDistKm * 1000.0, currentStepsLong, isRunActivity, activity.title).getOrNull()
    } else null

    val dateStr = remember(activity.timestampMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(activity.timestampMs))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Activity", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(activity.title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoPill(activity.sourceType)
                    InfoPill(activity.activityLabel)
                    if (activity.pointCount > 0) InfoPill("${activity.pointCount} pts")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(dateStr, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (duplicateRecord != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = WarningAmber.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = "Already imported to ${duplicateRecord.shoeName} (+${NumberFormat.getIntegerInstance().format(duplicateRecord.stepsAdded)} steps). Confirming again will add it a second time.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                ShoePickerField(shoes = shoes, selectedShoeId = selectedShoeId, onSelected = { selectedShoeId = it })

                Spacer(modifier = Modifier.height(12.dp))
                Text("Step Estimate Preset", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val recalc = { stride: Float, preset: String ->
                        activePreset = preset
                        val enteredKm = (distInput.toDoubleOrNull() ?: activity.distanceKm).let {
                            if (distanceUnit == SettingsManager.UNIT_MI) it / kmToMi else it
                        }
                        stepsInput = RouteFileParser.estimateSteps(enteredKm, stride).toString()
                    }
                    FilterChip(
                        selected = activePreset == "walk",
                        onClick = { recalc(savedStrideMeters, "walk") },
                        label = { Text("Walk ${String.format(Locale.US, "%.2f", savedStrideMeters)}m") }
                    )
                    FilterChip(
                        selected = activePreset == "run",
                        onClick = { recalc(savedRunStrideMeters, "run") },
                        label = { Text("Run ${String.format(Locale.US, "%.2f", savedRunStrideMeters)}m") }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = distInput,
                    onValueChange = { if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) distInput = it },
                    label = { Text("Distance ($distanceUnit)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = stepsInput,
                    onValueChange = { if (it.all(Char::isDigit)) { stepsInput = it; stepsManuallyEdited = true } },
                    label = { Text(if (activity.stepsEstimated) "Steps (estimated)" else "Steps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                calibrationEstimate?.let { est ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = alsoCalibrate, onCheckedChange = { alsoCalibrate = it })
                        val kind = if (est.isRunning) "Run" else "Walk"
                        Text("Also calibrate $kind stride (${String.format(Locale.US, "%.2f", est.strideMeters)} m)", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedShoeId != null,
                onClick = {
                    val targetId = selectedShoeId ?: return@Button
                    val enteredDist = distInput.toDoubleOrNull() ?: activity.distanceKm
                    val distKm = if (distanceUnit == SettingsManager.UNIT_MI) enteredDist / kmToMi else enteredDist
                    val steps = stepsInput.toLongOrNull() ?: activity.steps
                    if (alsoCalibrate && calibrationEstimate != null && onCalibrateFromRoute != null) {
                        if (calibrationEstimate.isRunning) onCalibrateFromRoute(null, calibrationEstimate.strideMeters, calibrationEstimate.sourceLabel)
                        else onCalibrateFromRoute(calibrationEstimate.strideMeters, null, calibrationEstimate.sourceLabel)
                    }
                    onConfirm(targetId, activity.copy(distanceKm = distKm.coerceAtLeast(0.0), steps = steps.coerceAtLeast(0L)))
                }
            ) { Text("Add to Shoe") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BatchImportConfirmDialog(
    activities: List<ParsedActivity>,
    importedSourceKeys: Set<String>,
    shoes: List<ShoeRecord>,
    initialShoeId: String?,
    distanceUnit: String,
    onDismiss: () -> Unit,
    onConfirm: (shoeId: String, toImport: List<ParsedActivity>) -> Unit
) {
    val kmToMi = 0.621371
    val defaultShoeId = initialShoeId?.takeIf { id -> shoes.any { it.shoeId == id } }
        ?: shoes.firstOrNull { it.isActive }?.shoeId
        ?: shoes.firstOrNull()?.shoeId
    var selectedShoeId by remember { mutableStateOf(defaultShoeId) }
    val duplicateCount = activities.count { it.sourceKey in importedSourceKeys }
    var skipDuplicates by remember { mutableStateOf(true) }
    val effectiveList = if (skipDuplicates) activities.filter { it.sourceKey !in importedSourceKeys } else activities
    val totalSteps = effectiveList.sumOf { it.steps }
    val totalDistKm = effectiveList.sumOf { it.distanceKm }
    val displayDist = if (distanceUnit == SettingsManager.UNIT_MI) totalDistKm * kmToMi else totalDistKm

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import ${effectiveList.size} Workouts", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "+${NumberFormat.getIntegerInstance().format(totalSteps)} steps • +${String.format(Locale.US, "%.2f", displayDist)} $distanceUnit",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (duplicateCount > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                        Text("Skip $duplicateCount already imported", fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                ShoePickerField(shoes = shoes, selectedShoeId = selectedShoeId, onSelected = { selectedShoeId = it })
            }
        },
        confirmButton = {
            Button(
                enabled = selectedShoeId != null && effectiveList.isNotEmpty(),
                onClick = { onConfirm(selectedShoeId!!, effectiveList) }
            ) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun ShoePickerField(
    shoes: List<ShoeRecord>,
    selectedShoeId: String?,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = shoes.firstOrNull { it.shoeId == selectedShoeId }?.name ?: "No shoes available"
    Box {
        OutlinedButton(onClick = { if (shoes.isNotEmpty()) expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Shoe: $selectedName")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            shoes.forEach { shoe ->
                DropdownMenuItem(
                    text = { Text(if (shoe.isActive) "${shoe.name} (Active)" else shoe.name) },
                    onClick = { onSelected(shoe.shoeId); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun InfoPill(label: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
