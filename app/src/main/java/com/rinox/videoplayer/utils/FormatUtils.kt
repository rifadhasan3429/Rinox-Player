package com.rinox.videoplayer.utils

import android.content.Context
import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.File
import java.util.Locale

object FormatUtils {
    private val thumbCache = object : LruCache<String, Bitmap>(60) {}

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun getVideoThumbnail(context: Context, path: String): Bitmap? {
        thumbCache.get(path)?.let { return it }
        if (path.isBlank()) return null

        var bitmap: Bitmap? = null
        try {
            bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(File(path), Size(320, 180), null)
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(path, MediaStore.Images.Thumbnails.MINI_KIND)
            }
        } catch (_: Exception) {
            // Some containers/codecs are not handled by ThumbnailUtils; try the retriever below.
        }

        if (bitmap == null) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(path)
                // Try a few nearby sync-frame positions; some files have no frame at 1.5 seconds.
                val timestamps = longArrayOf(1_500_000L, 0L, 5_000_000L)
                for (timeUs in timestamps) {
                    bitmap = try {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } catch (_: Exception) {
                        null
                    }
                    if (bitmap != null) break
                }
            } catch (_: Exception) {
                bitmap = null
            } finally {
                try { retriever.release() } catch (_: Exception) { }
            }
        }

        if (bitmap != null) thumbCache.put(path, bitmap)
        return bitmap
    }
}
