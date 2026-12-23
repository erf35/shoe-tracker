package com.example.shoetracker.ui.screens

import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.BuildConfig
import com.example.shoetracker.data.health.TrackingDiagnostics
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.update.FeedbackType
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.components.FeedbackDialog
import com.example.shoetracker.ui.components.ManageCategoriesDialog
import com.example.shoetracker.ui.components.StrideCalibrationDialog
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    signedInEmail: String?,
    showActiveShoeNotification: Boolean,
    defaultStepGoal: Long,
    enableStepTracking: Boolean,
    trackingSource: String,
    strideLengthMeters: Float,
    runStrideLengthMeters: Float,
    strideSourceLabel: String,
    calibratedFlatRoute: ParsedActivity?,
    canUseStepSensor: Boolean,
    trackingDiagnostics: TrackingDiagnostics,
    instantNfcToggle: Boolean,
    shoeCategories: List<String>,
    useDynamicColor: Boolean,
    distanceUnit: String,
    darkMode: String,
    autoSync: Boolean,
    githubRepo: String,
    updateState: UpdateState,
    onDistanceUnitChanged: (String) -> Unit,
    onDarkModeChanged: (String) -> Unit,
    onUseDynamicColorChanged: (Boolean) -> Unit,
    onAutoSyncChanged: (Boolean) -> Unit,
    onShowActiveShoeNotificationChanged: (Boolean) -> Unit,
    onDefaultStepGoalChanged: (Long) -> Unit,
    onEnableStepTrackingChanged: (Boolean) -> Unit,
    onTrackingSourceChanged: (String) -> Unit,
    onSaveManualStride: (walkMeters: Float, runMeters: Float, sourceLabel: String) -> Unit,
    onAutoCalibrateStride: () -> Unit,
    onPickFlatRouteForCalibration: () -> Unit,
    onClearFlatRouteForCalibration: () -> Unit,
    onReadLiveSensorSteps: suspend () -> Long?,
    onInstantNfcToggleChanged: (Boolean) -> Unit,
    onAddShoeCategory: (String) -> Boolean,
    onRemoveShoeCategory: (String) -> Boolean,
    onGithubRepoChanged: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onOpenGitHubIssue: (url: String) -> Unit,
    onCopyReport: (label: String, text: String) -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onSignOut: () -> Unit,
    onSignIn: () -> Unit,
    onManualSyncNow: () -> Unit,
    onWipeData: () -> Unit,
    onExportCsv: () -> Unit,
    onNavigateBack: () -> Unit
) {
    var activeCategory by remember { mutableStateOf("All") }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showStrideDialog by remember { mutableStateOf(false) }
    var showRepoDialog by remember { mutableStateOf(false) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var activeFeedbackType by remember { mutableStateOf<FeedbackType?>(null) }

    val optionTabs = listOf("All", "Tracking", "Shoes", "Appearance", "Sync & Data", "Support")
    val showTracking = activeCategory == "All" || activeCategory == "Tracking"
    val showShoes = activeCategory == "All" || activeCategory == "Shoes"
    val showAppearance = activeCategory == "All" || activeCategory == "Appearance"
    val showSyncData = activeCategory == "All" || activeCategory == "Sync & Data"
    val showSupport = activeCategory == "All" || activeCategory == "Support"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                title = { Text("Settings", fontWeight = FontWeight.ExtraBold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                optionTabs.forEach { tab ->
                    FilterChip(selected = activeCategory == tab, onClick = { activeCategory = tab }, label = { Text(tab) })
                }
            }

            if (showTracking) {
                SettingsSectionCard("Step Tracking & Diagnostics") {
                    SettingsRow("Enable Step Tracking", "Count steps via Health Connect or phone sensor") {
                        Switch(checked = enableStepTracking, onCheckedChange = onEnableStepTrackingChanged)
                    }
                    if (enableStepTracking) {
                        Divider()
                        Text("Tracking Source", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                        SegmentedControl(
                            options = listOf(SettingsManager.SOURCE_AUTO, SettingsManager.SOURCE_HEALTH_CONNECT, SettingsManager.SOURCE_PHONE_SENSOR),
                            labels = listOf("Auto", "Health Connect", "Sensor"),
                            selected = trackingSource,
                            onSelected = onTrackingSourceChanged
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DiagnosticPill(if (trackingDiagnostics.hcAvailable) "HC Available" else if (trackingDiagnostics.hcUpdateRequired) "HC Update Req" else "HC Missing", trackingDiagnostics.hcAvailable, trackingDiagnostics.hcUpdateRequired)
                            DiagnosticPill("HC Steps", trackingDiagnostics.hasHcSteps)
                            DiagnosticPill("HC Distance", trackingDiagnostics.hasHcDistance)
                            DiagnosticPill(if (trackingDiagnostics.hasSensorHardware) "Step Sensor" else "No Sensor", trackingDiagnostics.hasSensorHardware && trackingDiagnostics.hasActivityPermission, trackingDiagnostics.hasSensorHardware && !trackingDiagnostics.hasActivityPermission)
                        }
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onRequestPermissions, modifier = Modifier.weight(1f), shape = RoundedCornerShape(50)) { Text("Grant Perms", fontSize = 12.sp) }
                            OutlinedButton(onClick = onOpenHealthConnect, modifier = Modifier.weight(1f), shape = RoundedCornerShape(50)) { Text("Health Connect", fontSize = 12.sp) }
                        }
                        Divider()
                        SettingsRow("Stride Length", "${String.format(Locale.US, "%.2f", strideLengthMeters)}m walk • ${String.format(Locale.US, "%.2f", runStrideLengthMeters)}m run ($strideSourceLabel)") {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = onAutoCalibrateStride) { Text("Auto") }
                                OutlinedButton(onClick = { showStrideDialog = true }) { Text("Edit") }
                            }
                        }
                    }
                    Divider()
                    SettingsRow("Active Shoe Notification", "Persistent status bar notification while tracking") {
                        Switch(checked = showActiveShoeNotification, onCheckedChange = onShowActiveShoeNotificationChanged)
                    }
                }
            }

            if (showShoes) {
                SettingsSectionCard("Shoes & NFC") {
                    SettingsRow("Shoe Categories", "${shoeCategories.size} categories (${shoeCategories.take(3).joinToString(", ")}${if (shoeCategories.size > 3) "…" else ""})") {
                        OutlinedButton(onClick = { showCategoriesDialog = true }) { Text("Manage") }
                    }
                    Divider()
                    SettingsRow("Default Shoe Lifespan", "${NumberFormat.getIntegerInstance().format(defaultStepGoal)} steps") {
                        OutlinedButton(onClick = { showGoalDialog = true }) { Text("Edit") }
                    }
                    Divider()
                    SettingsRow("Instant NFC Toggle", "Start or stop immediately on tag scan without confirming") {
                        Switch(checked = instantNfcToggle, onCheckedChange = onInstantNfcToggleChanged)
                    }
                }
            }

            if (showAppearance) {
                SettingsSectionCard("Appearance") {
                    SettingsRow("Theme", darkMode.replaceFirstChar { it.uppercase() }) {
                        SegmentedControl(
                            options = listOf(SettingsManager.DARK_MODE_SYSTEM, SettingsManager.DARK_MODE_LIGHT, SettingsManager.DARK_MODE_DARK),
                            labels = listOf("Auto", "Light", "Dark"),
                            selected = darkMode,
                            onSelected = onDarkModeChanged
                        )
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Divider()
                        SettingsRow("Dynamic Color (Material You)", "Adapt colors to your device wallpaper") {
                            Switch(checked = useDynamicColor, onCheckedChange = onUseDynamicColorChanged)
                        }
                    }
                }
            }

            if (showSyncData) {
                SettingsSectionCard("Sync & Account") {
                    SettingsRow(if (signedInEmail != null) "Signed in" else "Google Drive Backup", signedInEmail ?: "Offline mode (local only)") {
                        if (signedInEmail != null) OutlinedButton(onClick = onSignOut) { Text("Sign Out") }
                        else Button(onClick = onSignIn) { Text("Sign In") }
                    }
                    Divider()
                    SettingsRow("Auto-sync to Drive", "Push changes automatically when online") { Switch(checked = autoSync, onCheckedChange = onAutoSyncChanged) }
                    if (signedInEmail != null) {
                        Divider()
                        SettingsRow("Manual Sync", "Upload current local ledger now") { OutlinedButton(onClick = onManualSyncNow) { Text("Sync") } }
                    }
                }
                SettingsSectionCard("Data") {
                    SettingsRow("Distance Unit", if (distanceUnit == SettingsManager.UNIT_KM) "Kilometers" else "Miles") {
                        SegmentedControl(listOf(SettingsManager.UNIT_KM, SettingsManager.UNIT_MI), listOf("km", "mi"), distanceUnit, onDistanceUnitChanged)
                    }
                    Divider()
                    SettingsRow("Export CSV", "Save shoe totals and categories as a spreadsheet") { OutlinedButton(onClick = onExportCsv) { Text("Export") } }
                    Divider()
                    SettingsRow("Wipe All Data", "Delete local shoes, sessions, imports, and Drive backup") {
                        Button(onClick = { showWipeConfirm = true }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Wipe") }
                    }
                }
            }

            if (showSupport) {
                SettingsSectionCard("Updates & Support") {
                    val updateSubtitle = when (updateState) {
                        is UpdateState.Checking -> "Checking GitHub Releases…"
                        is UpdateState.UpToDate -> "Up to date (v${updateState.checkedVersion})"
                        is UpdateState.UpdateAvailable -> "New version ${updateState.release.tagName} available!"
                        is UpdateState.Downloading -> "Downloading ${updateState.progressPercent}%…"
                        is UpdateState.ReadyToInstall -> "Ready to install ${updateState.release.tagName}"
                        is UpdateState.Error -> updateState.message
                        UpdateState.Idle -> "Installed v${BuildConfig.VERSION_NAME}"
                    }
                    SettingsRow("Shoe Tracker v${BuildConfig.VERSION_NAME}", updateSubtitle) {
                        if (updateState is UpdateState.UpdateAvailable || updateState is UpdateState.ReadyToInstall) {
                            Button(onClick = onOpenUpdateDialog, shape = RoundedCornerShape(50)) { Text("Install") }
                        } else {
                            OutlinedButton(onClick = onCheckForUpdates, enabled = updateState !is UpdateState.Checking && updateState !is UpdateState.Downloading) { Text("Check") }
                        }
                    }
                    if (updateState is UpdateState.Downloading) {
                        LinearProgressIndicator(progress = updateState.progressPercent / 100f, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                    }
                    Divider()
                    SettingsRow("Report a Bug", "Open a pre-filled issue on GitHub or copy diagnostics") {
                        OutlinedButton(onClick = { activeFeedbackType = FeedbackType.BUG }) { Text("Report") }
                    }
                    Divider()
                    SettingsRow("Send Feedback", "Suggest features or improvements") {
                        OutlinedButton(onClick = { activeFeedbackType = FeedbackType.FEEDBACK }) { Text("Send") }
                    }
                    Divider()
                    SettingsRow("GitHub Repository", githubRepo.ifBlank { "Not configured (tap Edit)" }) {
                        OutlinedButton(onClick = { showRepoDialog = true }) { Text("Edit") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Confirm Data Wipe", fontWeight = FontWeight.Bold) },
            text = { Text("Delete all local shoes, sessions, imports, and permanently remove your Google Drive backup? This cannot be undone.") },
            confirmButton = {
                Button(onClick = { showWipeConfirm = false; onWipeData() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Wipe All Data") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showGoalDialog) {
        var input by remember { mutableStateOf(defaultStepGoal.toString()) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Default Lifespan Target") },
            text = { OutlinedTextField(value = input, onValueChange = { if (it.all(Char::isDigit)) input = it }, label = { Text("Steps") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { input.toLongOrNull()?.takeIf { it > 0L }?.let(onDefaultStepGoalChanged); showGoalDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") } }
        )
    }

    if (showStrideDialog) {
        StrideCalibrationDialog(
            strideLengthMeters, runStrideLengthMeters, strideSourceLabel, calibratedFlatRoute,
            canUseStepSensor, onReadLiveSensorSteps, onPickFlatRouteForCalibration,
            onClearFlatRouteForCalibration, onSaveManualStride
        ) { showStrideDialog = false }
    }

    if (showCategoriesDialog) {
        ManageCategoriesDialog(shoeCategories, onAddShoeCategory, onRemoveShoeCategory) { showCategoriesDialog = false }
    }

    activeFeedbackType?.let { fbType ->
        FeedbackDialog(fbType, githubRepo, trackingSource, trackingDiagnostics, onOpenGitHubIssue, onCopyReport) { activeFeedbackType = null }
    }

    if (showRepoDialog) {
        var input by remember { mutableStateOf(githubRepo) }
        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            title = { Text("GitHub Repository") },
            text = { OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("owner/repo") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onGithubRepoChanged(input); showRepoDialog = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showRepoDialog = false }) { Text("Cancel") } }
        )
    }
}
