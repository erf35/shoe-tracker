package com.example.shoetracker.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateManagerTest {

    @Test
    fun `normalizeRepoSlug accepts slug and GitHub URLs and rejects invalid input`() {
        assertEquals("owner/repo", GitHubUpdateManager.normalizeRepoSlug("owner/repo"))
        assertEquals("owner/repo", GitHubUpdateManager.normalizeRepoSlug("https://github.com/owner/repo"))
        assertEquals("owner/repo", GitHubUpdateManager.normalizeRepoSlug("https://github.com/owner/repo.git/"))
        assertEquals("my-user/my_app.android", GitHubUpdateManager.normalizeRepoSlug("github.com/my-user/my_app.android"))
        assertNull(GitHubUpdateManager.normalizeRepoSlug(""))
        assertNull(GitHubUpdateManager.normalizeRepoSlug("just-one-segment"))
        assertNull(GitHubUpdateManager.normalizeRepoSlug("owner/repo/extra"))
    }

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(GitHubUpdateManager.isNewerVersion("v1.1.0", "1.0.0"))
        assertTrue(GitHubUpdateManager.isNewerVersion("v2.0", "v1.9.9"))
        assertTrue(GitHubUpdateManager.isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(GitHubUpdateManager.isNewerVersion("v1.1.0", "1.1.0-beta1"))
        assertFalse(GitHubUpdateManager.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubUpdateManager.isNewerVersion("v0.9.5", "1.0.0"))
        assertFalse(GitHubUpdateManager.isNewerVersion("v1.1.0-beta1", "1.1.0"))
    }

    @Test
    fun `parseReleaseJson extracts apk asset and metadata`() {
        val json = """
            {
              "tag_name": "v1.2.3",
              "body": "- Fixed step tracking\n- Redesigned UI",
              "html_url": "https://github.com/owner/repo/releases/tag/v1.2.3",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt",
                  "size": 128
                },
                {
                  "name": "ShoeTracker-v1.2.3.apk",
                  "browser_download_url": "https://example.com/ShoeTracker-v1.2.3.apk",
                  "size": 12345678
                }
              ]
            }
        """.trimIndent()

        val release = GitHubUpdateManager.parseReleaseJson(json)
        assertNotNull(release)
        assertEquals("v1.2.3", release!!.tagName)
        assertEquals("1.2.3", release.versionName)
        assertEquals("ShoeTracker-v1.2.3.apk", release.apkFileName)
        assertEquals(12345678L, release.apkSizeBytes)
        assertTrue(release.releaseNotes.contains("Fixed step tracking"))
    }

    @Test
    fun `parseReleaseJson returns null when no apk asset or invalid json`() {
        val noApkJson = """
            {
              "tag_name": "v1.2.3",
              "body": "Notes",
              "html_url": "https://github.com/owner/repo/releases/tag/v1.2.3",
              "assets": [
                {
                  "name": "source.zip",
                  "browser_download_url": "https://example.com/source.zip",
                  "size": 500
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubUpdateManager.parseReleaseJson(noApkJson))
        assertNull(GitHubUpdateManager.parseReleaseJson("{invalid"))
    }
}
