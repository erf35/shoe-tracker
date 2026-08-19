package com.example.shoetracker.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.scale
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorderAfterLongPress
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.ui.UiState

@Composable
fun SyncScreen(
    uiState: UiState, 
    shoes: List<ShoeRecord>, 
    pendingPairingShoe: ShoeRecord?,
    distanceUnit: String,
    enableStepTracking: Boolean = true,
    onNavigateToAddShoe: () -> Unit, 
    onNavigateToSettings: () -> Unit,
    onToggleShoeState: (String) -> Unit,
    onUpdateShoe: (String, String, Long, Double, Long) -> Unit,
    onDeleteShoe: (String) -> Unit,
    onStartNfcPairing: (ShoeRecord) -> Unit,
    onCancelNfcPairing: () -> Unit,
    onMoveShoeByIndex: (Int, Int) -> Unit,
    onSyncLedger: () -> Unit
) {
    val kmToMi = 0.621371
    var shoeToEdit by remember { mutableStateOf<ShoeRecord?>(null) }
    var shoeToDelete by remember { mutableStateOf<ShoeRecord?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Shoe Tracker", 
                fontSize = 32.sp, 
                fontWeight = FontWeight.ExtraBold, 
                color = MaterialTheme.colorScheme.primary
            )
            IconButton(onClick = onNavigateToSettings) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Tap your phone to an already-initialized shoe tag to sync.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        
        if (pendingPairingShoe != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Ready to Pair NFC Tag",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Hold phone near a blank tag to link '${pendingPairingShoe.name}'.",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    TextButton(onClick = onCancelNfcPairing) {
                        Text("Cancel", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        when (uiState) {
            is UiState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            is UiState.Error -> Text("Error: ${uiState.error}", color = MaterialTheme.colorScheme.error)
            is UiState.ShoeStateChanged -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val statusAction = if (uiState.isStarted) "Started" else "Stopped"
                        Text("$statusAction tracking ${uiState.shoe.name}!", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        if (!uiState.isStarted) {
                            val addedDist = if (distanceUnit == SettingsManager.UNIT_MI) uiState.distanceAdded * kmToMi else uiState.distanceAdded
                            val distanceStr = String.format("%.2f", addedDist)
                            if (enableStepTracking) {
                                Text("+${uiState.stepsAdded} steps, +$distanceStr $distanceUnit added.", color = MaterialTheme.colorScheme.onSurface)
                            } else {
                                Text("+$distanceStr $distanceUnit added.", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        val totalDist = if (distanceUnit == SettingsManager.UNIT_MI) uiState.shoe.totalDistance * kmToMi else uiState.shoe.totalDistance
                        val totalDistanceStr = String.format("%.2f", totalDist)
                        if (enableStepTracking) {
                            Text("Total: ${uiState.shoe.totalSteps} steps | $totalDistanceStr $distanceUnit", color = MaterialTheme.colorScheme.onSurface)
                        } else {
                            Text("Total: $totalDistanceStr $distanceUnit", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            else -> {}
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onNavigateToAddShoe,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Text("Add New Shoe", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        
        Spacer(modifier = Modifier.height(40.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("My Collection", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        
        if (shoes.isEmpty()) {
            Text("No shoes added yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Start))
        } else {
            val state = rememberReorderableLazyListState(
                onMove = { from, to -> onMoveShoeByIndex(from.index, to.index) },
                onDragEnd = { _, _ -> onSyncLedger() }
            )
            
            LazyColumn(
                state = state.listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .reorderable(state),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(shoes, { it.shoeId }) { shoe ->
                    ReorderableItem(state, key = shoe.shoeId) { isDragging ->
                        val scale by animateFloatAsState(if (isDragging) 1.05f else 1f, label = "dragScale")
                        val bgColor by animateColorAsState(if (isDragging) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, label = "dragColor")
                        
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .scale(scale)
                                .detectReorderAfterLongPress(state),
                            colors = CardDefaults.cardColors(containerColor = bgColor),
                            elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 12.dp else 2.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = Icons.Default.Menu,
                                            contentDescription = "Drag to reorder",
                                            tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.padding(end = 12.dp)
                                        )
                                        Text(shoe.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { shoeToEdit = shoe }) {
                                            Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit")
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Button(
                                            onClick = { onToggleShoeState(shoe.shoeId) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (shoe.isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                                            )
                                        ) {
                                            Text(if (shoe.isActive) "Stop" else "Start")
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                val displayDist = if (distanceUnit == SettingsManager.UNIT_MI) shoe.totalDistance * kmToMi else shoe.totalDistance
                                val distStr = String.format("%.2f", displayDist)
                                
                                if (enableStepTracking) {
                                    val stepsFormatted = java.text.NumberFormat.getIntegerInstance().format(shoe.totalSteps)
                                    val goalFormatted = java.text.NumberFormat.getIntegerInstance().format(shoe.stepGoal)
                                    val progress = if (shoe.stepGoal > 0) (shoe.totalSteps.toFloat() / shoe.stepGoal).coerceIn(0f, 1f) else 0f
                                    
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
                                            CircularProgressIndicator(
                                                progress = progress,
                                                modifier = Modifier.fillMaxSize(),
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                                strokeWidth = 4.dp
                                            )
                                            Text(
                                                text = "${(progress * 100).toInt()}%",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Life Span (Steps)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("$stepsFormatted / $goalFormatted", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Distance ($distanceUnit)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(distStr, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Total Distance ($distanceUnit)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(distStr, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (shoeToEdit != null) {
            val currentEditingShoe = shoeToEdit!!
            var editName by remember(currentEditingShoe.shoeId) { mutableStateOf(currentEditingShoe.name) }
            var editSteps by remember(currentEditingShoe.shoeId) { mutableStateOf(currentEditingShoe.totalSteps.toString()) }
            var editDistance by remember(currentEditingShoe.shoeId) { mutableStateOf(currentEditingShoe.totalDistance.toString()) }
            var editGoal by remember(currentEditingShoe.shoeId) { mutableStateOf(currentEditingShoe.stepGoal.toString()) }
            
            AlertDialog(
                onDismissRequest = { shoeToEdit = null },
                title = { Text("Edit Shoe") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("Shoe Name") },
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (enableStepTracking) {
                            OutlinedTextField(
                                value = editSteps,
                                onValueChange = { input ->
                                    if (input.all { it.isDigit() }) {
                                        editSteps = input
                                    }
                                },
                                label = { Text("Total Steps") },
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        OutlinedTextField(
                            value = editDistance,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                    editDistance = input
                                }
                            },
                            label = { Text("Total Distance (km)") },
                            singleLine = true
                        )
                        if (enableStepTracking) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = editGoal,
                                onValueChange = { input ->
                                    if (input.all { it.isDigit() }) {
                                        editGoal = input
                                    }
                                },
                                label = { Text("Life Span Target (steps)") },
                                singleLine = true
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = {
                                val targetShoe = currentEditingShoe
                                shoeToEdit = null
                                onStartNfcPairing(targetShoe)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Pair NFC Tag")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                val targetShoe = currentEditingShoe
                                shoeToEdit = null
                                shoeToDelete = targetShoe
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Remove Shoe")
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val steps = editSteps.toLongOrNull() ?: currentEditingShoe.totalSteps
                            val distance = editDistance.toDoubleOrNull() ?: currentEditingShoe.totalDistance
                            val goal = editGoal.toLongOrNull() ?: currentEditingShoe.stepGoal
                            onUpdateShoe(currentEditingShoe.shoeId, editName.trim().ifEmpty { currentEditingShoe.name }, steps, distance, goal)
                            shoeToEdit = null
                        }
                    ) {
                        Text("Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { shoeToEdit = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (shoeToDelete != null) {
            AlertDialog(
                onDismissRequest = { shoeToDelete = null },
                title = { Text("Confirm Delete") },
                text = { Text("Are you sure you want to delete ${shoeToDelete!!.name}?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteShoe(shoeToDelete!!.shoeId)
                            shoeToDelete = null
                        }
                    ) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { shoeToDelete = null }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
