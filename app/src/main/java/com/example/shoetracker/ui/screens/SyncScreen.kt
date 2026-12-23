package com.example.shoetracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.example.shoetracker.data.health.LiveTrackingStats
import com.example.shoetracker.data.health.TrackingDiagnostics
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.model.ShoeSorter
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.UiState
import com.example.shoetracker.ui.components.ActiveShoeHeroCard
import com.example.shoetracker.ui.components.CollectionFilterBar
import com.example.shoetracker.ui.components.DeleteShoeDialog
import com.example.shoetracker.ui.components.EditShoeDialog
import com.example.shoetracker.ui.components.ShoeCard
import com.example.shoetracker.ui.theme.WarningAmber
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorderAfterLongPress
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(
    uiState: UiState,
    shoes: List<ShoeRecord>,
    shoeCategories: List<String>,
    sortOrder: String,
    pendingPairingShoe: ShoeRecord?,
    distanceUnit: String,
    enableStepTracking: Boolean,
    activeShoeLiveStats: LiveTrackingStats,
    trackingDiagnostics: TrackingDiagnostics,
    updateState: UpdateState,
    snackbarMessage: String?,
    onClearSnackbar: () -> Unit,
    onSortOrderChanged: (String) -> Unit,
    onNavigateToAddShoe: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToSessions: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onToggleShoeState: (String) -> Unit,
    onUpdateShoe: (String, String, Long, Double, Long, String) -> Unit,
    onDeleteShoe: (String) -> Unit,
    onStartNfcPairing: (ShoeRecord) -> Unit,
    onCancelNfcPairing: () -> Unit,
    onImportForShoe: (String) -> Unit,
    onViewSessionsForShoe: (String) -> Unit,
    onMoveShoeByIndex: (Int, Int) -> Unit,
    onSyncLedger: () -> Unit,
    onManualSyncNow: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val kmToMi = 0.621371
    var shoeToEdit by remember { mutableStateOf<ShoeRecord?>(null) }
    var shoeToDelete by remember { mutableStateOf<ShoeRecord?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage)
            onClearSnackbar()
        }
    }

    LaunchedEffect(uiState) {
        when (uiState) {
            is UiState.ShoeStateChanged -> {
                val msg = if (uiState.isStarted) {
                    "Started tracking ${uiState.shoe.name}"
                } else {
                    val dist = if (distanceUnit == SettingsManager.UNIT_MI) uiState.distanceAdded * kmToMi else uiState.distanceAdded
                    val distStr = String.format("%.2f %s", dist, distanceUnit)
                    if (enableStepTracking) "Stopped ${uiState.shoe.name} (+${uiState.stepsAdded} steps, +$distStr)"
                    else "Stopped ${uiState.shoe.name} (+$distStr)"
                }
                snackbarHostState.showSnackbar(msg)
            }
            is UiState.Error -> snackbarHostState.showSnackbar("Error: ${uiState.error}")
            else -> Unit
        }
    }

    val allCategories = remember(shoeCategories, shoes) {
        (shoeCategories + shoes.map { it.effectiveCategory() })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }
    val displayedShoes = remember(shoes, selectedCategory, sortOrder) {
        ShoeSorter.filterAndSort(shoes, selectedCategory, sortOrder)
    }
    val canReorder = sortOrder == ShoeSorter.SORT_MANUAL && selectedCategory == null
    val activeShoe = shoes.firstOrNull { it.isActive }
    val reorderState = rememberReorderableLazyListState(
        onMove = { from, to -> if (canReorder) onMoveShoeByIndex(from.index, to.index) },
        onDragEnd = { _, _ -> if (canReorder) onSyncLedger() }
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Shoe Tracker", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground) },
                actions = {
                    TextButton(onClick = onNavigateToSessions) { Text("Sessions", fontWeight = FontWeight.Bold) }
                    TextButton(onClick = onNavigateToImport) { Text("Import", fontWeight = FontWeight.Bold) }
                    IconButton(onClick = onManualSyncNow) { Icon(Icons.Default.Refresh, contentDescription = "Sync now") }
                    IconButton(onClick = onNavigateToSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateToAddShoe,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Shoe", fontWeight = FontWeight.Bold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        LazyColumn(
            state = reorderState.listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .then(if (canReorder) Modifier.reorderable(reorderState) else Modifier),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (updateState is UpdateState.UpdateAvailable) {
                item(key = "banner_update") {
                    InlineBannerCard("Update ${updateState.release.tagName} ready", "Tap to view changelog and install from GitHub.", "Update", onOpenUpdateDialog)
                }
            }

            if (enableStepTracking && !trackingDiagnostics.hasAnyWorkingSource) {
                item(key = "banner_permissions") {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = WarningAmber.copy(alpha = 0.14f))) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Step tracking needs permission", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground)
                                Text("Grant Health Connect or Activity Recognition so steps count.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = onRequestPermissions, shape = RoundedCornerShape(50)) { Text("Grant", fontSize = 12.sp) }
                        }
                    }
                }
            }

            if (pendingPairingShoe != null) {
                item(key = "banner_pairing") {
                    InlineBannerCard("Hold phone near NFC tag", "Ready to pair \"${pendingPairingShoe.name}\".", "Cancel", onCancelNfcPairing)
                }
            }

            if (activeShoe != null) {
                item(key = "hero_active") {
                    ActiveShoeHeroCard(
                        shoe = activeShoe,
                        liveStats = activeShoeLiveStats,
                        distanceUnit = distanceUnit,
                        enableStepTracking = enableStepTracking,
                        onStopClick = { onToggleShoeState(activeShoe.shoeId) }
                    )
                }
            }

            item(key = "filter_bar") {
                CollectionFilterBar(
                    categories = allCategories,
                    selectedCategory = selectedCategory,
                    sortOrder = sortOrder,
                    shoeCount = displayedShoes.size,
                    onCategorySelected = { selectedCategory = it },
                    onSortOrderSelected = onSortOrderChanged,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (displayedShoes.isEmpty()) {
                item(key = "empty_shoes") {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (shoes.isEmpty()) "No shoes yet" else "No shoes in this category", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                if (shoes.isEmpty()) "Add your first pair to track mileage with NFC tags or one tap."
                                else "Pick another category filter or clear it to view all pairs.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedShoes, key = { it.shoeId }) { shoe ->
                    if (canReorder) {
                        ReorderableItem(reorderState, key = shoe.shoeId) { isDragging ->
                            ShoeCard(
                                shoe = shoe, liveStats = activeShoeLiveStats, distanceUnit = distanceUnit,
                                enableStepTracking = enableStepTracking, isDragging = isDragging, canReorder = true,
                                onEdit = { shoeToEdit = shoe }, onToggleTracking = { onToggleShoeState(shoe.shoeId) },
                                modifier = Modifier.detectReorderAfterLongPress(reorderState)
                            )
                        }
                    } else {
                        ShoeCard(
                            shoe = shoe, liveStats = activeShoeLiveStats, distanceUnit = distanceUnit,
                            enableStepTracking = enableStepTracking, isDragging = false, canReorder = false,
                            onEdit = { shoeToEdit = shoe }, onToggleTracking = { onToggleShoeState(shoe.shoeId) }
                        )
                    }
                }
            }
        }
    }

    shoeToEdit?.let { editing ->
        EditShoeDialog(
            shoe = editing, availableCategories = allCategories, distanceUnit = distanceUnit, enableStepTracking = enableStepTracking,
            onDismiss = { shoeToEdit = null },
            onSave = { name, steps, distKm, goal, category -> onUpdateShoe(editing.shoeId, name, steps, distKm, goal, category); shoeToEdit = null },
            onPairNfc = { shoeToEdit = null; onStartNfcPairing(editing) },
            onImportForShoe = { shoeToEdit = null; onImportForShoe(editing.shoeId) },
            onViewSessions = { shoeToEdit = null; onViewSessionsForShoe(editing.shoeId) },
            onRequestDelete = { shoeToEdit = null; shoeToDelete = editing }
        )
    }

    shoeToDelete?.let { deleting ->
        DeleteShoeDialog(deleting.name, onConfirm = { onDeleteShoe(deleting.shoeId); shoeToDelete = null }, onDismiss = { shoeToDelete = null })
    }
}

@Composable
private fun InlineBannerCard(title: String, subtitle: String, actionLabel: String, onAction: () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
            }
            TextButton(onClick = onAction) { Text(actionLabel, fontWeight = FontWeight.Bold) }
        }
    }
}
