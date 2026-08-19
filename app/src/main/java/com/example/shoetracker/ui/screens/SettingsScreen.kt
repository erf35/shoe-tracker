package com.example.shoetracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.data.local.SettingsManager

@Composable
fun SettingsScreen(
    signedInEmail: String?,
    showActiveShoeNotification: Boolean,
    defaultStepGoal: Long,
    enableStepTracking: Boolean,
    distanceUnit: String,
    darkMode: String,
    autoSync: Boolean,
    onDistanceUnitChanged: (String) -> Unit,
    onDarkModeChanged: (String) -> Unit,
    onAutoSyncChanged: (Boolean) -> Unit,
    onShowActiveShoeNotificationChanged: (Boolean) -> Unit,
    onDefaultStepGoalChanged: (Long) -> Unit,
    onEnableStepTrackingChanged: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onSignIn: () -> Unit,
    onWipeData: () -> Unit,
    onExportCsv: () -> Unit,
    onNavigateBack: () -> Unit
) {
    var showWipeConfirmDialog by remember { mutableStateOf(false) }
    var showStepGoalDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "Settings",
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // --- Google Account Section ---
        SectionHeader("Google Account")

        SettingsRow(
            title = if (signedInEmail != null) "Signed in as" else "Google Account",
            subtitle = signedInEmail ?: "Not signed in"
        ) {
            if (signedInEmail != null) {
                OutlinedButton(onClick = onSignOut) {
                    Text("Sign Out")
                }
            } else {
                Button(onClick = onSignIn) {
                    Text("Sign In")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- Tracking & Lifespan Section ---
        SectionHeader("Tracking & Lifespan")

        SettingsRow(
            title = "Enable Step Tracking",
            subtitle = "Track step counts from Health Connect"
        ) {
            Switch(
                checked = enableStepTracking,
                onCheckedChange = onEnableStepTrackingChanged
            )
        }

        Divider(modifier = Modifier.padding(vertical = 4.dp))

        SettingsRow(
            title = "Show Active Shoe Notification",
            subtitle = "Persistent status bar notification when tracking"
        ) {
            Switch(
                checked = showActiveShoeNotification,
                onCheckedChange = onShowActiveShoeNotificationChanged
            )
        }

        if (enableStepTracking) {
            Divider(modifier = Modifier.padding(vertical = 4.dp))

            SettingsRow(
                title = "Default Shoe Lifespan",
                subtitle = "${java.text.NumberFormat.getIntegerInstance().format(defaultStepGoal)} steps target"
            ) {
                OutlinedButton(onClick = { showStepGoalDialog = true }) {
                    Text("Edit")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- Data Section ---
        SectionHeader("Data")

        // Export CSV
        SettingsRow(
            title = "Export CSV",
            subtitle = "Download shoe data as a CSV file"
        ) {
            OutlinedButton(onClick = onExportCsv) {
                Text("Export")
            }
        }

        Divider(modifier = Modifier.padding(vertical = 4.dp))

        // Distance Unit
        DistanceUnitRow(
            currentUnit = distanceUnit,
            onUnitChanged = onDistanceUnitChanged
        )

        Divider(modifier = Modifier.padding(vertical = 4.dp))

        // Data Reset / Wipe
        SettingsRow(
            title = "Data Reset / Wipe",
            subtitle = "Clear all local data and Google Drive backup"
        ) {
            Button(
                onClick = { showWipeConfirmDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Wipe Data")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- Appearance Section ---
        SectionHeader("Appearance")

        DarkModeRow(
            currentMode = darkMode,
            onModeChanged = onDarkModeChanged
        )

        Spacer(modifier = Modifier.height(24.dp))

        // --- Sync Section ---
        SectionHeader("Sync")

        SettingsRow(
            title = "Auto-sync to Google Drive",
            subtitle = "Push changes to Drive automatically"
        ) {
            Switch(
                checked = autoSync,
                onCheckedChange = onAutoSyncChanged
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // --- About Section ---
        SectionHeader("About")
        Text(
            "Shoe Tracker v1.0",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )
    }

    if (showWipeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showWipeConfirmDialog = false },
            title = { Text("Confirm Data Wipe") },
            text = { Text("Are you sure you want to reset and wipe all data? This will delete all local shoes and permanently remove your Google Drive cloud backup. This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeConfirmDialog = false
                        onWipeData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Wipe All Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showStepGoalDialog) {
        var inputGoal by remember { mutableStateOf(defaultStepGoal.toString()) }
        AlertDialog(
            onDismissRequest = { showStepGoalDialog = false },
            title = { Text("Default Shoe Lifespan Target") },
            text = {
                OutlinedTextField(
                    value = inputGoal,
                    onValueChange = { input ->
                        if (input.all { it.isDigit() }) {
                            inputGoal = input
                        }
                    },
                    label = { Text("Lifespan Target (steps)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = inputGoal.toLongOrNull()
                        if (parsed != null && parsed > 0) {
                            onDefaultStepGoalChanged(parsed)
                        }
                        showStepGoalDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStepGoalDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        trailing()
    }
}

@Composable
private fun DistanceUnitRow(
    currentUnit: String,
    onUnitChanged: (String) -> Unit
) {
    SettingsRow(
        title = "Distance Unit",
        subtitle = if (currentUnit == SettingsManager.UNIT_KM) "Kilometers" else "Miles"
    ) {
        SegmentedControl(
            options = listOf(SettingsManager.UNIT_KM, SettingsManager.UNIT_MI),
            labels = listOf("km", "mi"),
            selected = currentUnit,
            onSelected = onUnitChanged
        )
    }
}



@Composable
private fun DarkModeRow(
    currentMode: String,
    onModeChanged: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val modeLabel = when (currentMode) {
        SettingsManager.DARK_MODE_LIGHT -> "Light"
        SettingsManager.DARK_MODE_DARK -> "Dark"
        else -> "System"
    }

    SettingsRow(
        title = "Theme",
        subtitle = modeLabel
    ) {
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(modeLabel)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("System") },
                    onClick = {
                        onModeChanged(SettingsManager.DARK_MODE_SYSTEM)
                        expanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("Light") },
                    onClick = {
                        onModeChanged(SettingsManager.DARK_MODE_LIGHT)
                        expanded = false
                    }
                )
                DropdownMenuItem(
                    text = { Text("Dark") },
                    onClick = {
                        onModeChanged(SettingsManager.DARK_MODE_DARK)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun SegmentedControl(
    options: List<String>,
    labels: List<String>,
    selected: String,
    onSelected: (String) -> Unit
) {
    Row {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            FilledTonalButton(
                onClick = { onSelected(option) },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.padding(start = if (index > 0) 4.dp else 0.dp)
            ) {
                Text(labels[index], fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
