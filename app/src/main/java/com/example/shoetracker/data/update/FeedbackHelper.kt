package com.example.shoetracker.data.update

import com.example.shoetracker.data.health.TrackingDiagnostics
import java.net.URLEncoder

enum class FeedbackType(val label: String, val githubLabel: String) {
    BUG("bug", "bug"),
    FEEDBACK("feedback", "enhancement")
}

object FeedbackHelper {

    /** Builds a privacy-safe diagnostic summary containing no emails, account IDs, or health counts. */
    fun buildDiagnosticsSummary(
        appVersion: String,
        androidRelease: String,
        sdkInt: Int,
        deviceModel: String,
        trackingSource: String,
        diagnostics: TrackingDiagnostics
    ): String {
        return buildString {
            appendLine("- App version: $appVersion")
            appendLine("- Android: $androidRelease (API $sdkInt)")
            appendLine("- Device: $deviceModel")
            appendLine("- Tracking mode: $trackingSource")
            appendLine("- Health Connect: available=${diagnostics.hcAvailable}, updateReq=${diagnostics.hcUpdateRequired}, stepsPerm=${diagnostics.hasHcSteps}, distPerm=${diagnostics.hasHcDistance}")
            appendLine("- Step sensor: hardware=${diagnostics.hasSensorHardware}, activityPerm=${diagnostics.hasActivityPermission}")
        }.trimEnd()
    }

    fun buildMarkdownBody(
        type: FeedbackType,
        description: String,
        includeDiagnostics: Boolean,
        diagnosticsSummary: String
    ): String {
        val heading = if (type == FeedbackType.BUG) "## Bug Description" else "## Feedback / Suggestion"
        return buildString {
            appendLine(heading)
            appendLine(description.trim().ifBlank { "(Describe what happened or what you'd like to see)" })
            if (includeDiagnostics && diagnosticsSummary.isNotBlank()) {
                appendLine()
                appendLine("## Diagnostics")
                appendLine(diagnosticsSummary)
            }
        }.trimEnd()
    }

    fun buildGitHubIssueUrl(
        repoInput: String,
        type: FeedbackType,
        title: String,
        body: String
    ): String? {
        val slug = GitHubUpdateManager.normalizeRepoSlug(repoInput) ?: return null
        val encodedTitle = URLEncoder.encode(title.trim(), "UTF-8")
        val encodedBody = URLEncoder.encode(body, "UTF-8")
        val encodedLabel = URLEncoder.encode(type.githubLabel, "UTF-8")
        return "https://github.com/$slug/issues/new?labels=$encodedLabel&title=$encodedTitle&body=$encodedBody"
    }
}
