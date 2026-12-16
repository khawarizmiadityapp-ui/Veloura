package com.glassroom.music.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val hasUpdate: Boolean,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String
)

/**
 * Lightweight client-side GitHub Releases update checker for Veloura.
 * Queries the public GitHub Releases API without requiring any API key or backend changes.
 */
object AppUpdateChecker {

    private const val RELEASES_API_URL =
        "https://api.github.com/repos/khawarizmiadityapp-ui/Veloura/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun getInstalledVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.substringBefore("-")?.trim().orEmpty().ifBlank { "1.0.0" }
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    /**
     * Compares two semantic versions (e.g. "v1.2.0" vs "1.1.0-debug").
     * Returns true strictly when [remoteVersion] is newer than [currentVersion].
     */
    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteVersion)
        val currentParts = parseVersionParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".")
            .map { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 }
            .ifEmpty { listOf(0) }
    }

    suspend fun checkLatestRelease(context: Context): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val currentVer = getInstalledVersionName(context)
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Veloura-Android/$currentVer")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}"))
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext Result.failure(Exception("Empty response"))
                }

                val root = JsonParser.parseString(body).asJsonObject
                val tagName = root.get("tag_name")?.asString?.trim().orEmpty()
                val title = root.get("name")?.asString?.trim().orEmpty().ifBlank { "Veloura $tagName" }
                val notes = root.get("body")?.asString?.trim().orEmpty()
                val htmlUrl = root.get("html_url")?.asString?.trim().orEmpty().ifBlank { RELEASES_PAGE_URL }

                var apkDownloadUrl = htmlUrl
                val assets = root.getAsJsonArray("assets")
                if (assets != null) {
                    for (elem in assets) {
                        val obj = elem.asJsonObject
                        val name = obj.get("name")?.asString.orEmpty()
                        val dlUrl = obj.get("browser_download_url")?.asString.orEmpty()
                        if (name.endsWith(".apk", ignoreCase = true) && dlUrl.startsWith("http")) {
                            apkDownloadUrl = dlUrl
                            break
                        }
                    }
                }

                val cleanLatest = tagName.removePrefix("v").removePrefix("V").ifBlank { currentVer }
                val hasUpdate = tagName.isNotBlank() && isNewerVersion(tagName, currentVer)

                Result.success(
                    AppUpdateInfo(
                        currentVersion = currentVer,
                        latestVersion = cleanLatest,
                        hasUpdate = hasUpdate,
                        releaseTitle = title,
                        releaseNotes = notes,
                        downloadUrl = apkDownloadUrl,
                        releasePageUrl = htmlUrl
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
