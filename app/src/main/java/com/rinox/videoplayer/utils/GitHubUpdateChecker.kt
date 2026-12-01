package com.rinox.videoplayer.utils

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val htmlPageUrl: String
)

object GitHubUpdateChecker {

    private const val GITHUB_USER = "rifadhasan3429"
    private const val REPO_NAME = "Rinox-Player"

    private fun getLatestReleaseApiUrl(): String {
        return "https://api.github.com/repos/$GITHUB_USER/$REPO_NAME/releases/latest"
    }

    private fun getFallbackReleasesPageUrl(): String {
        return "https://github.com/$GITHUB_USER/$REPO_NAME/releases/latest"
    }

    fun getCurrentAppVersion(context: Context): String {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }
    suspend fun checkForUpdate(context: Context): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val url = URL(getLatestReleaseApiUrl())
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RinoxPlayer-Android")
            }

            if (conn.responseCode != 200) {
                conn.disconnect()
                return@withContext null
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val cleanRemoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            val releaseNotes = json.optString("body", "Bug fixes and performance improvements.")
            val htmlUrl = json.optString("html_url", getFallbackReleasesPageUrl())

            val supportedAbis = Build.SUPPORTED_ABIS.map { it.lowercase() }
            val primaryAbi = supportedAbis.firstOrNull() ?: "arm64-v8a"

            var matchedApkUrl: String? = null
            var matchedApkName: String? = null
            var fallbackApkUrl: String? = null
            var fallbackApkName: String? = null

            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        val dlUrl = asset.optString("browser_download_url", "")
                        if (fallbackApkUrl == null && dlUrl.isNotEmpty()) {
                            fallbackApkUrl = dlUrl
                            fallbackApkName = name
                        }
                        if (name.contains(primaryAbi, ignoreCase = true) && dlUrl.isNotEmpty()) {
                            matchedApkUrl = dlUrl
                            matchedApkName = name
                            break
                        }
                    }
                }
            }

            val finalUrl = matchedApkUrl ?: fallbackApkUrl
            val finalName = matchedApkName ?: fallbackApkName
            val currentVersion = getCurrentAppVersion(context)

            if (cleanRemoteVersion.isNotEmpty() && isNewerVersion(cleanRemoteVersion, currentVersion)) {
                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = cleanRemoteVersion,
                    releaseNotes = releaseNotes,
                    apkDownloadUrl = finalUrl,
                    apkFileName = finalName,
                    htmlPageUrl = htmlUrl
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
    private fun isNewerVersion(remote: String, local: String): Boolean {
        return try {
            val rParts = remote.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
            val lParts = local.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
            val maxLen = maxOf(rParts.size, lParts.size)
            for (i in 0 until maxLen) {
                val r = rParts.getOrElse(i) { 0 }
                val l = lParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            false
        } catch (_: Exception) {
            remote != local
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "Please enable 'Install unknown apps' in Settings", Toast.LENGTH_LONG).show()
            }
        }
    }
    suspend fun downloadAndInstallInApp(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit,
        onFinished: (Boolean, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrEmpty()) {
            withContext(Dispatchers.Main) {
                onFinished(false, "No compatible APK found in release.")
            }
            return@withContext
        }

        try {
            val updatesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates").apply {
                if (!exists()) mkdirs()
                listFiles()?.forEach { it.delete() }
            }
            val fileName = "RinoxPlayer_v${release.versionName}.apk"
            val destFile = File(updatesDir, fileName)

            val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
                setTitle("Updating Rinox Player")
                setDescription("Downloading v${release.versionName}...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                setDestinationUri(Uri.fromFile(destFile))
                setMimeType("application/vnd.android.package-archive")
            }

            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val downloadId = dm.enqueue(request)

            var downloading = true
            var success = false

            while (downloading) {
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor: Cursor? = dm.query(query)
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)

                    val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else DownloadManager.STATUS_FAILED
                    val downloaded = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
                    val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else 0L

                    if (total > 0L) {
                        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                        withContext(Dispatchers.Main) { onProgress(pct) }
                    }

                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        downloading = false
                        success = true
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        downloading = false
                        success = false
                    }
                }
                cursor?.close()
                if (downloading) delay(350L)
            }

            withContext(Dispatchers.Main) {
                if (success && destFile.exists() && destFile.length() > 100_000L) {
                    onProgress(100)
                    onFinished(true, "Download complete! Launching installer...")
                    launchApkInstaller(context, destFile)
                } else {
                    onFinished(false, "Update download failed. Please check your internet.")
                }
            }
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                onFinished(false, "Unable to download update.")
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open installer. Check Unknown Apps permission.", Toast.LENGTH_LONG).show()
        }
    }
}
