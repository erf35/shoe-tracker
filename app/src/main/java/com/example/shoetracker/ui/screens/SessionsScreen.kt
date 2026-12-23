package com.example.shoetracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.sessions.SessionHistoryManager
import com.example.shoetracker.data.sessions.TrackingSession
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    sessions: List<TrackingSession>,
    shoes: List<ShoeRecord>,
    selectedShoeId: String?,
    selectedCategory: String?,
    distanceUnit: String,
    snackbarMessage: String?,
    onClearSnackbar: () -> Unit,
    onShoeFilterChanged: (String?) -> Unit,
    onCategoryFilterChanged: (String?) -> Unit,
    onDeleteSession: (TrackingSession, subtractFromShoe: Boolean) -> Unit,
    onNavigateBack: () -> Unit
) {
    val kmToMi = 0.621371
    val snackbarHostState = remember { SnackbarHostState() }
    var sessionToDelete by remember { mutableStateOf<TrackingSession?>(null) }

    LaunchedEffect(snackbarMessage) {
        if (!snackbarMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(snackbarMessage)
            onClearSnackbar()
        }
    }

    val filtered = remember(sessions, selectedShoeId, selectedCategory) {
        sessions.filter { s ->
            (selectedShoeId == null || s.shoeId == selectedShoeId) &&
                (selectedCategory == null || s.shoeCategory.equals(selectedCategory, ignoreCase = true))
        }
    }
    val summary = remember(filtered) { SessionHistoryManager.computeSummary(filtered) }
    val categories = remember(sessions) {
        sessions.map { it.shoeCategory }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sorted()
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
                title = { Text("Sessions", fontWeight = FontWeight.ExtraBold) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "summary_card") {
                val distDisplay = if (distanceUnit == SettingsManager.UNIT_MI) summary.totalDistanceKm * kmToMi else summary.totalDistanceKm
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SummaryStat("Sessions", summary.count.toString())
                        SummaryStat("Steps", NumberFormat.getIntegerInstance().format(summary.totalSteps))
                        SummaryStat("Distance", "${String.format(Locale.US, "%.2f", distDisplay)} $distanceUnit")
                        SummaryStat("Time", formatDuration(summary.totalDurationMs))
                    }
                }
            }

            if (shoes.isNotEmpty() || categories.size > 1) {
                item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (shoes.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(selected = selectedShoeId == null, onClick = { onShoeFilterChanged(null) }, label = { Text("All shoes") })
                                shoes.forEach { shoe ->
                                    FilterChip(
                                        selected = selectedShoeId == shoe.shoeId,
                                        onClick = { onShoeFilterChanged(if (selectedShoeId == shoe.shoeId) null else shoe.shoeId) },
                                        label = { Text(shoe.name) }
                                    )
                                }
                            }
                        }
                        if (categories.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(selected = selectedCategory == null, onClick = { onCategoryFilterChanged(null) }, label = { Text("All categories") })
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory.equals(cat, ignoreCase = true),
                                        onClick = { onCategoryFilterChanged(if (selectedCategory.equals(cat, ignoreCase = true)) null else cat) },
                                        label = { Text(cat) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty_sessions") {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No sessions logged yet", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Stopping a tracked shoe or importing a walk/run path will appear here.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.sessionId }) { session ->
                    val distDisplay = if (distanceUnit == SettingsManager.UNIT_MI) session.distanceKm * kmToMi else session.distanceKm
                    val dateStr = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(session.endTimeMs))
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(session.shoeName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    SmallPill(session.shoeCategory)
                                    SmallPill(session.source, secondary = true)
                                }
                                if (session.notes.isNotBlank()) {
                                    Text(session.notes, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Text(
                                    "$dateStr" + if (session.durationMs > 0L) " • ${formatDuration(session.durationMs)}" else "",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "${NumberFormat.getIntegerInstance().format(session.steps)} steps • ${String.format(Locale.US, "%.2f", distDisplay)} $distanceUnit",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { sessionToDelete = session }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete session", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    sessionToDelete?.let { target ->
        var subtract by remember(target.sessionId) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            title = { Text("Delete Session?", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Remove this session for \"${target.shoeName}\"?")
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = subtract, onCheckedChange = { subtract = it })
                        Text("Also subtract steps & distance from shoe", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onDeleteSession(target, subtract); sessionToDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { sessionToDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f))
    }
}

@Composable
private fun SmallPill(label: String, secondary: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (secondary) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (secondary) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

private fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "0m"
    val totalMinutes = durationMs / 60_000L
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        mins > 0L -> "${mins}m"
        else -> "${(durationMs / 1000L).coerceAtLeast(1L)}s"
    }
}
