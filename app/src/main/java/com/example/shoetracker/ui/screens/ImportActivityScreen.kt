package com.example.shoetracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.health.HealthWorkoutSession
import com.example.shoetracker.data.importer.ImportedActivityRecord
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.ui.components.BatchImportConfirmDialog
import com.example.shoetracker.ui.components.ImportPreviewDialog
import com.example.shoetracker.ui.components.ShoePickerField
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportActivityScreen(
    shoes: List<ShoeRecord>,
    preselectedShoeId: String?,
    distanceUnit: String,
    savedStrideMeters: Float,
    savedRunStrideMeters: Float,
    workouts: List<HealthWorkoutSession>,
    isLoadingWorkouts: Boolean,
    workoutsError: String?,
    hasExercisePermission: Boolean,
    daysBack: Int,
    includeAllTypes: Boolean,
    batchMode: Boolean,
    selectedSessionIds: Set<String>,
    pendingPreview: ParsedActivity?,
    duplicateRecord: ImportedActivityRecord?,
    importHistory: List<ImportedActivityRecord>,
    importedSourceKeys: Set<String>,
    statusMessage: String?,
    snackbarMessage: String?,
    onClearStatusMessage: () -> Unit,
    onClearSnackbar: () -> Unit,
    onPickRouteFile: () -> Unit,
    onRequestExercisePermission: () -> Unit,
    onRefreshWorkouts: () -> Unit,
    onDaysBackChanged: (Int) -> Unit,
    onIncludeAllTypesChanged: (Boolean) -> Unit,
    onWorkoutClick: (HealthWorkoutSession) -> Unit,
    onToggleBatchMode: () -> Unit,
    onGetSelectedActivities: () -> List<ParsedActivity>,
    onConfirmImport: (shoeId: String, activities: List<ParsedActivity>) -> Unit,
    onCalibrateFromRoute: (walkMeters: Float?, runMeters: Float?, sourceLabel: String) -> Unit,
    onDismissPreview: () -> Unit,
    onUndoImport: (ImportedActivityRecord) -> Unit,
    onNavigateBack: () -> Unit
) {
    val kmToMi = 0.621371
    val defaultShoeId = preselectedShoeId?.takeIf { id -> shoes.any { it.shoeId == id } }
        ?: shoes.firstOrNull { it.isActive }?.shoeId
        ?: shoes.firstOrNull()?.shoeId
    var targetShoeId by remember(preselectedShoeId, shoes) { mutableStateOf(defaultShoeId) }
    var showBatchDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatusMessage()
        }
    }
    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage)
            onClearSnackbar()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Import Activity", fontWeight = FontWeight.ExtraBold) },
                actions = {
                    IconButton(onClick = onRefreshWorkouts) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh workouts")
                    }
                }
            )
        },
        bottomBar = {
            if (batchMode && selectedSessionIds.isNotEmpty()) {
                Surface(tonalElevation = 4.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${selectedSessionIds.size} selected", fontWeight = FontWeight.Bold)
                        Button(onClick = { showBatchDialog = true }, shape = RoundedCornerShape(50)) {
                            Text("Import Selected (${selectedSessionIds.size})")
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "shoe_picker") {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("TARGET SHOE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        ShoePickerField(shoes = shoes, selectedShoeId = targetShoeId, onSelected = { targetShoeId = it })
                    }
                }
            }

            item(key = "route_file_card") {
                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("ROUTE FILE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Import walked or run paths from GPX, TCX, or KML files exported from Strava, Garmin, Komoot, or Google Maps.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onPickRouteFile, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                            Text("Pick GPX / TCX / KML File", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item(key = "hc_header") {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("HEALTH CONNECT WORKOUTS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        if (hasExercisePermission && workouts.isNotEmpty()) {
                            TextButton(onClick = onToggleBatchMode) {
                                Text(if (batchMode) "Done" else "Select multiple", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (hasExercisePermission) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = daysBack == 30, onClick = { onDaysBackChanged(30) }, label = { Text("30 days") })
                            FilterChip(selected = daysBack == 90, onClick = { onDaysBackChanged(90) }, label = { Text("90 days") })
                            FilterChip(selected = !includeAllTypes, onClick = { onIncludeAllTypesChanged(false) }, label = { Text("Walk & Run") })
                            FilterChip(selected = includeAllTypes, onClick = { onIncludeAllTypesChanged(true) }, label = { Text("All types") })
                        }
                    }
                }
            }

            if (!hasExercisePermission) {
                item(key = "hc_perm") {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Exercise permission needed", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Allow Health Connect exercise access to browse past walks and runs.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = onRequestExercisePermission, shape = RoundedCornerShape(50)) { Text("Grant Exercise Access") }
                        }
                    }
                }
            } else if (isLoadingWorkouts) {
                item(key = "hc_loading") { CircularProgressIndicator(modifier = Modifier.padding(16.dp)) }
            } else if (!workoutsError.isNullOrBlank()) {
                item(key = "hc_error") { Text(workoutsError, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            } else if (workouts.isEmpty()) {
                item(key = "hc_empty") {
                    Text("No workouts found in the selected range.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                }
            } else {
                items(workouts, key = { it.sessionId }) { session ->
                    val isImported = "hc:${session.sessionId}" in importedSourceKeys
                    val isSelected = session.sessionId in selectedSessionIds
                    val distDisplay = if (distanceUnit == SettingsManager.UNIT_MI) session.distanceKm * kmToMi else session.distanceKm
                    val dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(session.startTimeMs))
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth().clickable { onWorkoutClick(session) }
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (batchMode) {
                                Checkbox(checked = isSelected, onCheckedChange = { onWorkoutClick(session) })
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(session.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    if (isImported) {
                                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                                            Text("Imported", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Text("${session.exerciseLabel} • $dateStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${NumberFormat.getIntegerInstance().format(session.steps)}${if (session.stepsEstimated) " est." else ""} steps • ${String.format(Locale.US, "%.2f", distDisplay)} $distanceUnit",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (importHistory.isNotEmpty()) {
                item(key = "history_card") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("RECENT IMPORTS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 6.dp))
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            importHistory.take(20).forEachIndexed { i, rec ->
                                if (i > 0) Divider()
                                val dist = if (distanceUnit == SettingsManager.UNIT_MI) rec.distanceKmAdded * kmToMi else rec.distanceKmAdded
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${rec.shoeName} • +${NumberFormat.getIntegerInstance().format(rec.stepsAdded)} steps • +${String.format(Locale.US, "%.2f", dist)} $distanceUnit",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = { onUndoImport(rec) }) { Text("Undo", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPreview?.let { preview ->
        ImportPreviewDialog(
            activity = preview,
            duplicateRecord = duplicateRecord,
            shoes = shoes,
            initialShoeId = targetShoeId,
            distanceUnit = distanceUnit,
            savedStrideMeters = savedStrideMeters,
            savedRunStrideMeters = savedRunStrideMeters,
            onCalibrateFromRoute = onCalibrateFromRoute,
            onDismiss = onDismissPreview,
            onConfirm = { shoeId, updated ->
                onConfirmImport(shoeId, listOf(updated))
                onDismissPreview()
            }
        )
    }

    if (showBatchDialog) {
        BatchImportConfirmDialog(
            activities = onGetSelectedActivities(),
            importedSourceKeys = importedSourceKeys,
            shoes = shoes,
            initialShoeId = targetShoeId,
            distanceUnit = distanceUnit,
            onDismiss = { showBatchDialog = false },
            onConfirm = { shoeId, list ->
                onConfirmImport(shoeId, list)
                showBatchDialog = false
            }
        )
    }
}
