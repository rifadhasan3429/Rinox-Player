package com.rinox.videoplayer.utils

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.File
import java.util.Locale

object FormatUtils {
    // Cache by approximate memory usage instead of entry count to avoid retaining
    // dozens of full-resolution frames from high-resolution/10-bit videos.
    private val thumbCache = object : LruCache<String, Bitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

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

    /**
     * Attempts Android's content thumbnail provider, ThumbnailUtils, then
     * MediaMetadataRetriever at several sync-frame timestamps. The final two
     * paths matter because some providers return null for HEVC Main10/MKV files.
     * Actual 10-bit decoding still depends on codecs available on the device.
     */
    fun getVideoThumbnail(context: Context, path: String, uri: Uri? = null): Bitmap? {
        val cacheKey = path.takeIf { it.isNotBlank() } ?: uri?.toString() ?: return null
        thumbCache.get(cacheKey)?.let { return it }

        val bitmap = tryContentThumbnail(context, uri)
            ?: tryFileThumbnail(path)
            ?: tryRetrieverThumbnail(context, path, uri)
            ?: return null

        val safeBitmap = resizeForCache(bitmap)
        thumbCache.put(cacheKey, safeBitmap)
        return safeBitmap
    }

    private fun tryContentThumbnail(context: Context, uri: Uri?): Bitmap? {
        if (uri == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            context.contentResolver.loadThumbnail(uri, Size(320, 180), null)
        } catch (_: Exception) {
            null
        }
    }

    private fun tryFileThumbnail(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = try { File(path) } catch (_: Exception) { return null }
        if (!file.isFile || !file.canRead()) return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(file, Size(320, 180), null)
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(path, MediaStore.Images.Thumbnails.MINI_KIND)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun tryRetrieverThumbnail(context: Context, path: String, uri: Uri?): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            var sourceReady = false
            if (uri != null) {
                sourceReady = try {
                    retriever.setDataSource(context, uri)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (!sourceReady && path.isNotBlank()) {
                sourceReady = try {
                    retriever.setDataSource(path)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            if (!sourceReady) return null

            val durationUs = try {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L)?.times(1_000L) ?: 0L
            } catch (_: Exception) {
                0L
            }
            val candidates = linkedSetOf(1_500_000L, 0L, 5_000_000L, 10_000_000L, 20_000_000L)
            if (durationUs > 0L) {
                candidates.add((durationUs / 4L).coerceAtLeast(0L))
                candidates.add((durationUs / 2L).coerceAtLeast(0L))
            }

            for (timeUs in candidates) {
                val frame = try {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    null
                }
                if (frame != null) return frame
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun resizeForCache(bitmap: Bitmap): Bitmap {
        val maxWidth = 640
        val maxHeight = 360
        val scale = minOf(
            1f,
            maxWidth.toFloat() / bitmap.width.coerceAtLeast(1),
            maxHeight.toFloat() / bitmap.height.coerceAtLeast(1)
        )
        if (scale >= 1f) return bitmap
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        return scaled
    }
}
