package com.example.shoetracker.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    data class UpToDate(val checkedVersion: String) : UpdateState()
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateState()
    data class Downloading(val release: GitHubReleaseInfo, val progressPercent: Int) : UpdateState()
    data class ReadyToInstall(val release: GitHubReleaseInfo, val apkFile: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

class GitHubUpdateManager(private val context: Context) {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 20_000
        private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

        fun normalizeRepoSlug(raw: String): String? {
            val cleaned = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trimEnd('/')
                .removeSuffix(".git")
            return if (REPO_SLUG_REGEX.matches(cleaned)) cleaned else null
        }

        fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
            val (remoteParts, remotePre) = parseVersion(remoteTag)
            val (currentParts, currentPre) = parseVersion(currentVersion)
            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r != c) return r > c
            }
            // Equal numeric base: stable release beats prerelease
            return remotePre.isEmpty() && currentPre.isNotEmpty()
        }

        private fun parseVersion(raw: String): Pair<List<Int>, String> {
            val trimmed = raw.trim().removePrefix("v").removePrefix("V")
            val split = trimmed.split("-", limit = 2)
            val numeric = split[0].split(".").map { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
            val prerelease = if (split.size > 1) split[1] else ""
            return Pair(numeric, prerelease)
        }

        fun parseReleaseJson(json: String): GitHubReleaseInfo? {
            return try {
                val obj = JsonParser.parseString(json).asJsonObject
                val tagName = obj.get("tag_name")?.asString ?: return null
                val versionName = tagName.removePrefix("v").removePrefix("V")
                val body = obj.get("body")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val htmlUrl = obj.get("html_url")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val assets = obj.getAsJsonArray("assets") ?: return null
                val apkAsset = assets.mapNotNull { el ->
                    val asset = el.asJsonObject
                    val name = asset.get("name")?.asString ?: return@mapNotNull null
                    val url = asset.get("browser_download_url")?.asString ?: return@mapNotNull null
                    val size = asset.get("size")?.asLong ?: 0L
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        Triple(name, url, size)
                    } else null
                }.firstOrNull() ?: return null

                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = versionName,
                    releaseNotes = body.ifBlank { "No release notes provided." },
                    apkDownloadUrl = apkAsset.second,
                    apkFileName = apkAsset.first,
                    apkSizeBytes = apkAsset.third,
                    htmlUrl = htmlUrl
                )
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun checkForUpdate(repoInput: String, currentVersion: String): UpdateState =
        withContext(Dispatchers.IO) {
            val slug = normalizeRepoSlug(repoInput)
                ?: return@withContext UpdateState.Error("Invalid GitHub repo. Use format: owner/repo")

            val url = URL("https://api.github.com/repos/$slug/releases/latest")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ShoeTracker-Android/$currentVersion")
            }

            try {
                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                    return@withContext UpdateState.Error("No published release found for $slug")
                }
                if (code !in 200..299) {
                    return@withContext UpdateState.Error("GitHub returned HTTP $code")
                }

                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val release = parseReleaseJson(body)
                    ?: return@withContext UpdateState.Error("Latest release does not contain an APK asset")

                if (isNewerVersion(release.tagName, currentVersion)) {
                    UpdateState.UpdateAvailable(release)
                } else {
                    UpdateState.UpToDate(currentVersion)
                }
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Failed to check for updates")
            } finally {
                connection.disconnect()
            }
        }

    suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply {
            if (exists()) {
                listFiles()?.forEach { it.delete() }
            } else {
                mkdirs()
            }
        }
        val safeName = release.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destFile = File(updatesDir, safeName)

        val connection = (URL(release.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = 30_000
            setRequestProperty("Accept", "application/octet-stream")
            setRequestProperty("User-Agent", "ShoeTracker-Android")
        }

        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(Exception("Download failed (HTTP $code)"))
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastReported = -1

            connection.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val percent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastReported) {
                                lastReported = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }
            onProgress(100)
            Result.success(destFile)
        } catch (e: Exception) {
            destFile.delete()
            Result.failure(e)
        } finally {
            connection.disconnect()
        }
    }

    fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createInstallIntent(apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
