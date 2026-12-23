package com.example.shoetracker.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shoetracker.BuildConfig
import com.example.shoetracker.data.health.TrackingDiagnostics
import com.example.shoetracker.data.update.FeedbackHelper
import com.example.shoetracker.data.update.FeedbackType

@Composable
fun FeedbackDialog(
    type: FeedbackType,
    githubRepo: String,
    trackingSource: String,
    diagnostics: TrackingDiagnostics,
    onOpenGitHubIssue: (url: String) -> Unit,
    onCopyReport: (label: String, text: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(type) { mutableStateOf("") }
    var description by remember(type) { mutableStateOf("") }
    var includeDiagnostics by remember(type) { mutableStateOf(type == FeedbackType.BUG) }

    val diagnosticsText = remember(trackingSource, diagnostics) {
        FeedbackHelper.buildDiagnosticsSummary(
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            trackingSource = trackingSource,
            diagnostics = diagnostics
        )
    }

    val isBug = type == FeedbackType.BUG
    val heading = if (isBug) "Report a Bug" else "Send Feedback"
    val defaultTitle = if (isBug) "[Bug] " else "[Feedback] "

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(heading, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isBug) "Short summary" else "Topic") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isBug) "What happened / steps to reproduce" else "Your idea or suggestion") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeDiagnostics, onCheckedChange = { includeDiagnostics = it })
                    Text("Include app & tracking diagnostics (no personal data)", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        val body = FeedbackHelper.buildMarkdownBody(type, description, includeDiagnostics, diagnosticsText)
                        val full = "$defaultTitle${title.trim()}\n\n$body"
                        onCopyReport(heading, full)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Copy Report to Clipboard")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val issueTitle = "$defaultTitle${title.trim().ifBlank { if (isBug) "Issue report" else "Suggestion" }}"
                    val body = FeedbackHelper.buildMarkdownBody(type, description, includeDiagnostics, diagnosticsText)
                    val url = FeedbackHelper.buildGitHubIssueUrl(githubRepo, type, issueTitle, body)
                    if (url != null) {
                        onOpenGitHubIssue(url)
                        onDismiss()
                    } else {
                        onCopyReport(heading, "$issueTitle\n\n$body")
                    }
                }
            ) {
                Text("Open on GitHub")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ManageCategoriesDialog(
    categories: List<String>,
    onAddCategory: (String) -> Boolean,
    onRemoveCategory: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    var newCategory by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shoe Categories", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it; note = null },
                        label = { Text("New category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (onAddCategory(newCategory)) {
                                newCategory = ""
                                note = null
                            } else {
                                note = "Enter a unique category name."
                            }
                        },
                        modifier = Modifier.padding(top = 6.dp)
                    ) { Text("Add") }
                }
                note?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(modifier = Modifier.height(10.dp))
                categories.forEachIndexed { index, cat ->
                    if (index > 0) Divider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(cat, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        IconButton(
                            enabled = categories.size > 1,
                            onClick = { onRemoveCategory(cat) }
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Remove $cat",
                                tint = if (categories.size > 1) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
