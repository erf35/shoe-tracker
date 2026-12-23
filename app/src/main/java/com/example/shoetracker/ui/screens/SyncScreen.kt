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
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.UiState
import com.example.shoetracker.ui.components.ActiveShoeHeroCard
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
    pendingPairingShoe: ShoeRecord?,
    distanceUnit: String,
    enableStepTracking: Boolean,
    activeShoeLiveStats: LiveTrackingStats,
    trackingDiagnostics: TrackingDiagnostics,
    updateState: UpdateState,
    snackbarMessage: String?,
    onClearSnackbar: () -> Unit,
    onNavigateToAddShoe: () -> Unit,
    onNavigateToImport: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onToggleShoeState: (String) -> Unit,
    onUpdateShoe: (String, String, Long, Double, Long) -> Unit,
    onDeleteShoe: (String) -> Unit,
    onStartNfcPairing: (ShoeRecord) -> Unit,
    onCancelNfcPairing: () -> Unit,
    onImportForShoe: (String) -> Unit,
    onMoveShoeByIndex: (Int, Int) -> Unit,
    onSyncLedger: () -> Unit,
    onManualSyncNow: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenUpdateDialog: () -> Unit
) {
    val kmToMi = 0.621371
    var shoeToEdit by remember { mutableStateOf<ShoeRecord?>(null) }
    var shoeToDelete by remember { mutableStateOf<ShoeRecord?>(null) }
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
                    if (enableStepTracking) {
                        "Stopped ${uiState.shoe.name} (+${uiState.stepsAdded} steps, +$distStr)"
                    } else {
                        "Stopped ${uiState.shoe.name} (+$distStr)"
                    }
                }
                snackbarHostState.showSnackbar(msg)
            }
            is UiState.Error -> snackbarHostState.showSnackbar("Error: ${uiState.error}")
            else -> Unit
        }
    }

    val activeShoe = shoes.firstOrNull { it.isActive }
    val reorderState = rememberReorderableLazyListState(
        onMove = { from, to -> onMoveShoeByIndex(from.index, to.index) },
        onDragEnd = { _, _ -> onSyncLedger() }
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        "Shoe Tracker",
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                actions = {
                    TextButton(onClick = onNavigateToImport) {
                        Text("Import", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onManualSyncNow) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync now")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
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
                .reorderable(reorderState),
            contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (updateState is UpdateState.UpdateAvailable) {
                item(key = "banner_update") {
                    InlineBannerCard(
                        title = "Update ${updateState.release.tagName} ready",
                        subtitle = "Tap to view changelog and install from GitHub.",
                        actionLabel = "Update",
                        onAction = onOpenUpdateDialog
                    )
                }
            }

            if (enableStepTracking && !trackingDiagnostics.hasAnyWorkingSource) {
                item(key = "banner_permissions") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = WarningAmber.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Step tracking needs permission",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    "Grant Health Connect or Activity Recognition so steps count.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = onRequestPermissions, shape = RoundedCornerShape(50)) {
                                Text("Grant", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (pendingPairingShoe != null) {
                item(key = "banner_pairing") {
                    InlineBannerCard(
                        title = "Hold phone near NFC tag",
                        subtitle = "Ready to pair \"${pendingPairingShoe.name}\".",
                        actionLabel = "Cancel",
                        onAction = onCancelNfcPairing
                    )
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

            item(key = "header_collection") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("My Collection", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${shoes.size} ${if (shoes.size == 1) "pair" else "pairs"}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (shoes.isEmpty()) {
                item(key = "empty_shoes") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No shoes yet", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Add your first pair to track mileage with NFC tags or one tap.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(shoes, key = { it.shoeId }) { shoe ->
                    ReorderableItem(reorderState, key = shoe.shoeId) { isDragging ->
                        ShoeCard(
                            shoe = shoe,
                            liveStats = activeShoeLiveStats,
                            distanceUnit = distanceUnit,
                            enableStepTracking = enableStepTracking,
                            isDragging = isDragging,
                            onEdit = { shoeToEdit = shoe },
                            onToggleTracking = { onToggleShoeState(shoe.shoeId) },
                            modifier = Modifier.detectReorderAfterLongPress(reorderState)
                        )
                    }
                }
            }
        }
    }

    shoeToEdit?.let { editing ->
        EditShoeDialog(
            shoe = editing,
            distanceUnit = distanceUnit,
            enableStepTracking = enableStepTracking,
            onDismiss = { shoeToEdit = null },
            onSave = { name, steps, distKm, goal ->
                onUpdateShoe(editing.shoeId, name, steps, distKm, goal)
                shoeToEdit = null
            },
            onPairNfc = {
                shoeToEdit = null
                onStartNfcPairing(editing)
            },
            onImportForShoe = {
                shoeToEdit = null
                onImportForShoe(editing.shoeId)
            },
            onRequestDelete = {
                shoeToEdit = null
                shoeToDelete = editing
            }
        )
    }

    shoeToDelete?.let { deleting ->
        DeleteShoeDialog(
            shoeName = deleting.name,
            onConfirm = {
                onDeleteShoe(deleting.shoeId)
                shoeToDelete = null
            },
            onDismiss = { shoeToDelete = null }
        )
    }
}

@Composable
private fun InlineBannerCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
            }
            TextButton(onClick = onAction) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}
