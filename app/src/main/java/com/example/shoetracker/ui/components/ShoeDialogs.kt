package com.example.shoetracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.update.GitHubReleaseInfo
import com.example.shoetracker.data.update.UpdateState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditShoeDialog(
    shoe: ShoeRecord,
    availableCategories: List<String>,
    distanceUnit: String,
    enableStepTracking: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, steps: Long, distanceKm: Double, stepGoal: Long, category: String) -> Unit,
    onPairNfc: () -> Unit,
    onImportForShoe: () -> Unit,
    onViewSessions: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val kmToMi = 0.621371
    val initialDisplayDist = if (distanceUnit == SettingsManager.UNIT_MI) {
        shoe.totalDistance * kmToMi
    } else {
        shoe.totalDistance
    }

    var editName by remember(shoe.shoeId) { mutableStateOf(shoe.name) }
    var editCategory by remember(shoe.shoeId) { mutableStateOf(shoe.effectiveCategory()) }
    var editSteps by remember(shoe.shoeId) { mutableStateOf(shoe.totalSteps.toString()) }
    var editDistance by remember(shoe.shoeId) {
        mutableStateOf(String.format(Locale.US, "%.2f", initialDisplayDist))
    }
    var editGoal by remember(shoe.shoeId) { mutableStateOf(shoe.stepGoal.toString()) }
    val chipCategories = remember(availableCategories, shoe.category) {
        (availableCategories + shoe.effectiveCategory()).distinctBy { it.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Shoe", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Shoe Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    chipCategories.forEach { cat ->
                        FilterChip(
                            selected = editCategory.equals(cat, ignoreCase = true),
                            onClick = { editCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                if (enableStepTracking) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editSteps,
                        onValueChange = { if (it.all(Char::isDigit)) editSteps = it },
                        label = { Text("Total Steps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = editDistance,
                    onValueChange = {
                        if (it.isEmpty() || it.matches(Regex("^\\d*\\.?\\d*$"))) editDistance = it
                    },
                    label = { Text("Total Distance ($distanceUnit)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (enableStepTracking) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editGoal,
                        onValueChange = { if (it.all(Char::isDigit)) editGoal = it },
                        label = { Text("Lifespan Target (steps)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onViewSessions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("View Sessions")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onImportForShoe,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import Walk / Run")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onPairNfc,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pair NFC Tag")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRequestDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Remove Shoe")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val steps = editSteps.toLongOrNull() ?: shoe.totalSteps
                    val enteredDist = editDistance.toDoubleOrNull()
                    val distKm = when {
                        enteredDist == null -> shoe.totalDistance
                        distanceUnit == SettingsManager.UNIT_MI -> enteredDist / kmToMi
                        else -> enteredDist
                    }
                    val goal = editGoal.toLongOrNull()?.takeIf { it > 0L } ?: shoe.stepGoal
                    onSave(editName.trim().ifEmpty { shoe.name }, steps, distKm, goal, editCategory)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DeleteShoeDialog(
    shoeName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove Shoe?", fontWeight = FontWeight.Bold) },
        text = { Text("Remove \"$shoeName\" and its tracking totals from your collection?") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun NfcScanConfirmDialog(
    shoe: ShoeRecord,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val actionWord = if (shoe.isActive) "Stop" else "Start"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NFC Tag Detected", fontWeight = FontWeight.Bold) },
        text = { Text("$actionWord tracking for \"${shoe.name}\"?") },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("$actionWord Tracking")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    state: UpdateState,
    onDownload: (GitHubReleaseInfo) -> Unit,
    onInstall: (UpdateState.ReadyToInstall) -> Unit,
    onDismiss: () -> Unit
) {
    val release = when (state) {
        is UpdateState.UpdateAvailable -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.ReadyToInstall -> state.release
        else -> return
    }

    AlertDialog(
        onDismissRequest = {
            if (state !is UpdateState.Downloading) onDismiss()
        },
        title = {
            Text("Update ${release.tagName} Available", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val sizeMb = release.apkSizeBytes / (1024.0 * 1024.0)
                if (sizeMb > 0.1) {
                    Text(
                        text = "${release.apkFileName} (${String.format(Locale.US, "%.1f", sizeMb)} MB)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Text(release.releaseNotes, fontSize = 14.sp)
                if (state is UpdateState.Downloading) {
                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = state.progressPercent / 100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Downloading… ${state.progressPercent}%", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateState.UpdateAvailable -> {
                    Button(onClick = { onDownload(release) }) {
                        Text("Download & Install")
                    }
                }
                is UpdateState.ReadyToInstall -> {
                    Button(onClick = { onInstall(state) }) {
                        Text("Install Now")
                    }
                }
                is UpdateState.Downloading -> {
                    Button(onClick = {}, enabled = false) {
                        Text("Downloading…")
                    }
                }
                else -> Unit
            }
        },
        dismissButton = {
            if (state !is UpdateState.Downloading) {
                TextButton(onClick = onDismiss) { Text("Later") }
            }
        }
    )
}
