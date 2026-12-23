package com.example.shoetracker.data.update

import com.example.shoetracker.data.health.TrackingDiagnostics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackHelperTest {

    @Test
    fun `buildGitHubIssueUrl encodes bug and feedback labels properly`() {
        val body = FeedbackHelper.buildMarkdownBody(
            type = FeedbackType.BUG,
            description = "Steps stayed at 0",
            includeDiagnostics = true,
            diagnosticsSummary = FeedbackHelper.buildDiagnosticsSummary(
                appVersion = "1.1.0 (10100)",
                androidRelease = "14",
                sdkInt = 34,
                deviceModel = "Pixel 8",
                trackingSource = "auto",
                diagnostics = TrackingDiagnostics(hcAvailable = true, hasHcSteps = true)
            )
        )
        assertTrue(body.contains("## Bug Description"))
        assertTrue(body.contains("Pixel 8"))
        assertFalse(body.contains("@")) // no emails/PII

        val bugUrl = FeedbackHelper.buildGitHubIssueUrl("erf35/shoe-tracker", FeedbackType.BUG, "[Bug] Zero steps", body)
        assertNotNull(bugUrl)
        assertTrue(bugUrl!!.startsWith("https://github.com/erf35/shoe-tracker/issues/new?labels=bug&"))

        val fbUrl = FeedbackHelper.buildGitHubIssueUrl("erf35/shoe-tracker", FeedbackType.FEEDBACK, "[Feedback] Dark widget", "Looks great")
        assertNotNull(fbUrl)
        assertTrue(fbUrl!!.contains("labels=enhancement"))

        assertNull(FeedbackHelper.buildGitHubIssueUrl("not-a-valid-repo", FeedbackType.BUG, "T", "B"))
    }
}
