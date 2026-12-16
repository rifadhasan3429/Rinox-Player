package com.rinox.videoplayer.utils

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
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
    private const val DOWNLOAD_TIMEOUT_MS = 30L * 60L * 1000L
    private const val POLL_INTERVAL_MS = 500L
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    private fun getLatestReleaseApiUrl(): String =
        "https://api.github.com/repos/$GITHUB_USER/$REPO_NAME/releases/latest"

    private fun getFallbackReleasesPageUrl(): String =
        "https://github.com/$GITHUB_USER/$REPO_NAME/releases/latest"

    fun getCurrentAppVersion(context: Context): String {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            packageInfo.versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }
    }

    suspend fun checkForUpdate(context: Context): GitHubReleaseInfo? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(getLatestReleaseApiUrl()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "RinoxPlayer-Android")
            }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext null
            }

            val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(jsonText)
            val tagName = json.optString("tag_name", "").trim()
            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()

            // Accept stable numeric versions only; ignore malformed or prerelease tags.
            if (!remoteVersion.matches(Regex("\\d+(\\.\\d+){1,3}"))) {
                return@withContext null
            }

            val supportedAbis = Build.SUPPORTED_ABIS.map { it.lowercase() }
            val assets = json.optJSONArray("assets") ?: return@withContext null
            val apkAssets = mutableListOf<Pair<String, String>>()

            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) &&
                    downloadUrl.startsWith("https://", ignoreCase = true)
                ) {
                    apkAssets += name to downloadUrl
                }
            }

            // Choose only an APK matching an ABI supported by this device.
            // Never fall back to an arbitrary APK from the release.
            val selectedAsset = supportedAbis.firstNotNullOfOrNull { abi ->
                apkAssets.firstOrNull { (name, _) ->
                    name.contains(abi, ignoreCase = true)
                }
            } ?: apkAssets.firstOrNull { (name, _) ->
                name.contains("universal", ignoreCase = true)
            }

            val currentVersion = getCurrentAppVersion(context)
            if (selectedAsset != null && isNewerVersion(remoteVersion, currentVersion)) {
                GitHubReleaseInfo(
                    tagName = tagName,
                    versionName = remoteVersion,
                    releaseNotes = json.optString(
                        "body",
                        "Bug fixes and performance improvements."
                    ),
                    apkDownloadUrl = selectedAsset.second,
                    apkFileName = selectedAsset.first,
                    htmlPageUrl = json.optString("html_url", getFallbackReleasesPageUrl())
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val remoteParts = remote.split('.').map { it.toLongOrNull() ?: return false }
        val localParts = local.removePrefix("v").removePrefix("V")
            .split('.').map { it.toLongOrNull() ?: 0L }
        val maxParts = maxOf(remoteParts.size, localParts.size)

        for (index in 0 until maxParts) {
            val remotePart = remoteParts.getOrElse(index) { 0L }
            val localPart = localParts.getOrElse(index) { 0L }
            if (remotePart > localPart) return true
            if (remotePart < localPart) return false
        }
        return false
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Please allow Rinox Player to install unknown apps in Settings.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    suspend fun downloadAndInstallInApp(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit,
        onFinished: (Boolean, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank() || !downloadUrl.startsWith("https://", true)) {
            withContext(Dispatchers.Main) {
                onFinished(false, "No compatible APK found in the latest release.")
            }
            return@withContext
        }

        var downloadId = -1L
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (downloadManager == null) {
            withContext(Dispatchers.Main) {
                onFinished(false, "Android Download Manager is unavailable.")
            }
            return@withContext
        }

        try {
            val baseDirectory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: throw IllegalStateException("App download storage is unavailable.")
            val updatesDirectory = File(baseDirectory, "updates")
            if (!updatesDirectory.exists() && !updatesDirectory.mkdirs()) {
                throw IllegalStateException("Could not create the update folder.")
            }

            val safeVersion = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val fileName = "RinoxPlayer_v$safeVersion.apk"
            val destinationFile = File(updatesDirectory, fileName)
            if (destinationFile.exists() && !destinationFile.delete()) {
                throw IllegalStateException("Could not prepare the update file.")
            }

            val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
                setTitle("Updating Rinox Player")
                setDescription("Downloading v${release.versionName}...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                setMimeType(APK_MIME_TYPE)
                setDestinationInExternalFilesDir(
                    context,
                    Environment.DIRECTORY_DOWNLOADS,
                    "updates/$fileName"
                )
            }

            downloadId = downloadManager.enqueue(request)
            val startedAt = System.currentTimeMillis()
            var completed = false
            var failureMessage = "Update download failed. Please try again."

            while (!completed) {
                if (System.currentTimeMillis() - startedAt > DOWNLOAD_TIMEOUT_MS) {
                    failureMessage = "Update download timed out. Please try again."
                    break
                }

                val cursor: android.database.Cursor? = downloadManager.query(
                    DownloadManager.Query().setFilterById(downloadId)
                )

                if (cursor == null) {
                    failureMessage = "Could not check the download status."
                    break
                }

                cursor.use {
                    if (!it.moveToFirst()) {
                        failureMessage = "The download task could not be found."
                        completed = true
                    } else {
                        val statusIndex = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        val downloadedIndex = it.getColumnIndex(
                            DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
                        )
                        val totalIndex = it.getColumnIndex(
                            DownloadManager.COLUMN_TOTAL_SIZE_BYTES
                        )
                        val reasonIndex = it.getColumnIndex(DownloadManager.COLUMN_REASON)

                        val status = if (statusIndex >= 0) it.getInt(statusIndex)
                            else DownloadManager.STATUS_FAILED
                        val downloaded = if (downloadedIndex >= 0) it.getLong(downloadedIndex) else 0L
                        val total = if (totalIndex >= 0) it.getLong(totalIndex) else 0L

                        if (total > 0L) {
                            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                            withContext(Dispatchers.Main) { onProgress(percent) }
                        }

                        when (status) {
                            DownloadManager.STATUS_SUCCESSFUL -> completed = true
                            DownloadManager.STATUS_FAILED -> {
                                val reason = if (reasonIndex >= 0) it.getInt(reasonIndex) else -1
                                failureMessage = "Update download failed (error $reason)."
                                completed = true
                            }
                        }
                    }
                }

                if (!completed) delay(POLL_INTERVAL_MS)
            }

            val downloadSucceeded = completed && destinationFile.exists() &&
                destinationFile.length() > 100_000L

            withContext(Dispatchers.Main) {
                if (downloadSucceeded) {
                    onProgress(100)
                    onFinished(true, "Download complete. Opening installer...")
                    launchApkInstaller(context, destinationFile)
                } else {
                    onFinished(false, failureMessage)
                }
            }
        } catch (cancelled: CancellationException) {
            if (downloadId != -1L) downloadManager.remove(downloadId)
            throw cancelled
        } catch (error: Exception) {
            withContext(Dispatchers.Main) {
                onFinished(false, error.message ?: "Unable to download the update.")
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            Toast.makeText(context, "Update APK file is missing.", Toast.LENGTH_LONG).show()
            return
        }

        if (!canInstallUnknownApps(context)) {
            Toast.makeText(
                context,
                "Allow Rinox Player to install unknown apps, then tap Install again.",
                Toast.LENGTH_LONG
            ).show()
            openInstallPermissionSettings(context)
            return
        }

        try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Unable to open the installer. Please try again.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
