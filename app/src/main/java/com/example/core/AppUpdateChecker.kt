package com.example.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val currentVersion: String,
    val latestTag: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val isUpdateAvailable: Boolean
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpdateAvailable(val info: AppUpdateInfo, val dialogDismissed: Boolean = false) : AppUpdateState
    data class UpToDate(val info: AppUpdateInfo) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

/**
 * Checks GitHub Releases (`releases/latest` — latest stable release tag only)
 * for updates to https://github.com/Andreydr0id/Hasuap.
 */
object AppUpdateChecker {
    const val GITHUB_REPO_URL = "https://github.com/Andreydr0id/Hasuap"
    const val GITHUB_RELEASES_PAGE = "https://github.com/Andreydr0id/Hasuap/releases/latest"
    const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/Andreydr0id/Hasuap/releases/latest"

    private const val MAX_RESPONSE_BYTES = 512 * 1024

    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(
        currentVersion: String,
        proxyPort: Int? = null
    ): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        val useProxy = proxyPort != null && proxyPort in 1024..65535
        if (useProxy) {
            val viaProxy = runCatching { fetchLatestRelease(currentVersion, proxyPort) }
            if (viaProxy.isSuccess) return@withContext viaProxy
        }
        runCatching { fetchLatestRelease(currentVersion, null) }
    }

    private fun fetchLatestRelease(currentVersion: String, proxyPort: Int?): AppUpdateInfo {
        val client = if (proxyPort != null && proxyPort in 1024..65535) {
            baseClient.newBuilder()
                .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort)))
                .build()
        } else {
            baseClient
        }
        val req = Request.Builder()
            .url(GITHUB_LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Hasuap/${normalizeVersionTag(currentVersion)}")
            .build()

        client.newCall(req).execute().use { resp ->
            if (resp.code == 404) {
                return AppUpdateInfo(
                    currentVersion = currentVersion,
                    latestTag = normalizeVersionTag(currentVersion).let { "v$it" },
                    releaseTitle = "",
                    releaseNotes = "",
                    releaseUrl = GITHUB_RELEASES_PAGE,
                    apkDownloadUrl = null,
                    isUpdateAvailable = false
                )
            }
            if (!resp.isSuccessful) {
                error("GitHub API HTTP ${resp.code}")
            }
            val stream = resp.body?.byteStream() ?: error("Empty GitHub API response")
            val buf = ByteArray(4096)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) error("GitHub API response too large")
                out.write(buf, 0, n)
            }
            val bodyText = out.toByteArray().toString(Charsets.UTF_8)
            return parseLatestReleaseJson(bodyText, currentVersion)
                ?: error("No published release tag found")
        }
    }

    fun parseLatestReleaseJson(jsonText: String, currentVersion: String): AppUpdateInfo? {
        val json = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
            return null
        }
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank()) return null

        val releaseUrl = json.optString("html_url").trim().ifBlank { GITHUB_RELEASES_PAGE }
        val title = json.optString("name").trim().ifBlank { tag }
        val notes = json.optString("body").trim().take(1200)

        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            val apkUrls = mutableListOf<String>()
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val url = asset.optString("browser_download_url").trim()
                if (url.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    apkUrls.add(url)
                }
            }
            apkUrl = apkUrls.firstOrNull { it.contains("universal", ignoreCase = true) }
                ?: apkUrls.firstOrNull { it.contains("arm64", ignoreCase = true) }
                ?: apkUrls.firstOrNull()
        }

        return AppUpdateInfo(
            currentVersion = currentVersion,
            latestTag = tag,
            releaseTitle = title,
            releaseNotes = notes,
            releaseUrl = releaseUrl,
            apkDownloadUrl = apkUrl,
            isUpdateAvailable = isNewerVersion(tag, currentVersion)
        )
    }

    fun normalizeVersionTag(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        val cleanLatest = normalizeVersionTag(latestTag)
        val cleanCurrent = normalizeVersionTag(currentVersion)
        if (cleanLatest.isBlank() || cleanCurrent.isBlank()) return false
        // Ignore pre-release suffixes like -alpha, -beta, -rc
        if (cleanLatest.contains('-')) return false

        val latestParts = cleanLatest.substringBefore('+').split('.')
            .map { it.toIntOrNull() ?: return false }
        val currentParts = cleanCurrent.substringBefore('-').substringBefore('+').split('.')
            .map { it.toIntOrNull() ?: 0 }

        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }
}
