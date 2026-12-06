package com.rinox.videoplayer.player

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class OnlineSubtitleItem(
    val id: String,
    val fileName: String,
    val languageName: String,
    val languageCode: String,
    val sizeLabel: String,
    val sourceSite: String,
    val downloadUrl: String
)

object OnlineSubtitleEngine {

    val TRANSLATE_LANGUAGES = listOf(
        "bn" to "Bengali (বাংলা) [bn]",
        "en" to "English [en]",
        "hi" to "Hindi (हिन्दी) [hi]",
        "ko" to "Korean (한국어) [ko]",
        "ja" to "Japanese (日本語) [ja]",
        "es" to "Spanish [es]",
        "ar" to "Arabic [ar]",
        "ur" to "Urdu [ur]",
        "ta" to "Tamil [ta]",
        "te" to "Telugu [te]",
        "id" to "Indonesian [id]",
        "fr" to "French [fr]",
        "de" to "German [de]",
        "ru" to "Russian [ru]",
        "tr" to "Turkish [tr]"
    )

    val SEARCH_LANGUAGES = listOf(
        "all" to "All Languages",
        "en" to "English [en]",
        "bn" to "Bengali [bn]",
        "hi" to "Hindi [hi]",
        "ko" to "Korean [ko]",
        "ja" to "Japanese [ja]",
        "es" to "Spanish [es]",
        "ar" to "Arabic [ar]"
    )
        fun extractCleanSearchQuery(rawFileName: String): String {
        var name = rawFileName.substringBeforeLast('.')
        name = name.replace(Regex("^(MovieLinkBD\\.com|MLSBD|MLWBD|BollyFlix|Vegamovies|HDHub4u)[\\s._-]*", RegexOption.IGNORE_CASE), "")
        val noisePattern = Regex(
            "(1080p|720p|480p|2160p|4K|WEB-DL|WEBRip|BluRay|BRRip|HDRip|HDTV|x264|x265|HEVC|H\\.264|H\\.265|AV1|10bit|AAC|DDP5\\.1|DD5\\.1|AC3|DTS|Dual|Hindi|Korean|English|ESub|MSub|HC|UNRATED|EXTENDED|\\[.*?\\]|\\(.*?\\)).*",
            RegexOption.IGNORE_CASE
        )
        name = name.replace(noisePattern, "")
        name = name.replace('.', ' ').replace('_', ' ').replace(Regex("\\s+"), " ").trim(' ', '-', '.')
        return name.ifEmpty { rawFileName.substringBeforeLast('.') }
    }

    suspend fun searchAllSources(
        query: String,
        langCode: String = "all"
    ): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        coroutineScope {
            val wyzieDeferred = async { searchWyzieAggregator(cleanQuery, langCode) }
            val openSubDeferred = async { searchOpenSubtitlesRest(cleanQuery, langCode) }

            val combined = mutableListOf<OnlineSubtitleItem>()
            combined.addAll(wyzieDeferred.await())
            combined.addAll(openSubDeferred.await())

            combined.distinctBy { "${it.fileName.lowercase()}_${it.sourceSite}" }
        }
    }
        private fun searchWyzieAggregator(query: String, langCode: String): List<OnlineSubtitleItem> {
        val results = mutableListOf<OnlineSubtitleItem>()
        try {
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val base = "https://sub.wyzie.ru/search?q=$encodedQ"
            val fullUrl = if (langCode != "all" && langCode.isNotEmpty()) "$base&language=$langCode" else base

            val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", "RinoxPlayer/2.0 Android")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val dlUrl = obj.optString("url", "")
                    if (dlUrl.isEmpty()) continue
                    val display = obj.optString("display", "").ifEmpty {
                        obj.optString("fileName", "$query.srt")
                    }
                    val finalFileName = if (display.endsWith(".srt", true) || display.endsWith(".vtt", true) || display.endsWith(".ass", true)) {
                        display
                    } else {
                        "$display.srt"
                    }
                    val lCode = obj.optString("language", "en")
                    val lName = obj.optString("languageName", "").ifEmpty {
                        Locale.forLanguageTag(lCode).getDisplayLanguage(Locale.ENGLISH).ifEmpty { lCode.uppercase() }
                    }
                    val source = obj.optString("source", "MultiSub")
                    results.add(
                        OnlineSubtitleItem(
                            id = "wyzie_${i}_${finalFileName.hashCode()}",
                            fileName = finalFileName,
                            languageName = "$lName [$lCode]",
                            languageCode = lCode,
                            sizeLabel = source,
                            sourceSite = source,
                            downloadUrl = dlUrl
                        )
                    )
                }
            }
            conn.disconnect()
        } catch (_: Exception) {}
        return results
        }
            private fun searchOpenSubtitlesRest(query: String, langCode: String): List<OnlineSubtitleItem> {
        val results = mutableListOf<OnlineSubtitleItem>()
        try {
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val osLang = when (langCode) {
                "en" -> "eng"
                "bn" -> "ben"
                "hi" -> "hin"
                "ko" -> "kor"
                "ja" -> "jpn"
                "es" -> "spa"
                "ar" -> "ara"
                else -> "all"
            }
            val base = "https://rest.opensubtitles.org/search/query-$encodedQ"
            val fullUrl = if (osLang != "all") "$base/sublanguageid-$osLang" else base

            val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", "TemporaryUserAgent")
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                for (i in 0 until arr.length().coerceAtMost(35)) {
                    val obj = arr.getJSONObject(i)
                    val dlUrl = obj.optString("SubDownloadLink", "")
                    if (dlUrl.isEmpty()) continue
                    val fName = obj.optString("SubFileName", "$query.srt")
                    val lName = obj.optString("LanguageName", "English")
                    val iso = obj.optString("ISO639", "en")
                    val sizeBytes = obj.optLong("SubSize", 0L)
                    val sizeKb = if (sizeBytes > 0L) "${(sizeBytes / 1024L).coerceAtLeast(1L)} kB" else "SRT"
                    results.add(
                        OnlineSubtitleItem(
                            id = "os_${obj.optString("IDSubtitleFile", i.toString())}",
                            fileName = fName,
                            languageName = "$lName [$iso]",
                            languageCode = iso,
                            sizeLabel = sizeKb,
                            sourceSite = "OpenSubtitles",
                            downloadUrl = dlUrl
                        )
                    )
                }
            }
            conn.disconnect()
        } catch (_: Exception) {}
        return results
            }
                suspend fun downloadSubtitleToCache(
        context: Context,
        item: OnlineSubtitleItem
    ): File? = withContext(Dispatchers.IO) {
        try {
            val subDir = File(context.cacheDir, "online_subtitles").apply {
                if (!exists()) mkdirs()
            }
            val safeName = item.fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .let { if (it.endsWith(".gz", true)) it.removeSuffix(".gz") else it }
                .let { if (it.contains('.')) it else "$it.srt" }

            val outFile = File(subDir, safeName)
            val conn = (URL(item.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TemporaryUserAgent")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }

            val rawBytes = conn.inputStream.use { it.readBytes() }
            conn.disconnect()
            if (rawBytes.isEmpty()) return@withContext null

            val finalBytes = when {
                rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte() -> {
                    GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
                }
                rawBytes.size >= 4 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte() -> {
                    var extracted: ByteArray? = null
                    ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && (entry.name.endsWith(".srt", true) || entry.name.endsWith(".vtt", true) || entry.name.endsWith(".ass", true))) {
                                extracted = zis.readBytes()
                                break
                            }
                            entry = zis.nextEntry
                        }
                    }
                    extracted ?: rawBytes
                }
                else -> rawBytes
            }

            outFile.writeBytes(finalBytes)
            if (outFile.exists() && outFile.length() > 10L) outFile else null
        } catch (_: Exception) {
            null
        }
                }
                    suspend fun translateSubtitleFile(
        context: Context,
        sourceFile: File,
        targetLangCode: String,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists() || !sourceFile.canRead()) return@withContext null
            val rawText = sourceFile.readText(Charsets.UTF_8)
            if (rawText.isBlank()) return@withContext null

            val blocks = rawText.replace("\r\n", "\n").split("\n\n")
            val dialogueIndices = mutableListOf<Int>()
            val dialogueTexts = mutableListOf<String>()

            blocks.forEachIndexed { idx, block ->
                val lines = block.trim().lines()
                if (lines.size >= 3 && lines[1].contains("-->")) {
                    val captionBody = lines.drop(2).joinToString(" ").replace(Regex("<[^>]*>"), "").trim()
                    if (captionBody.isNotEmpty()) {
                        dialogueIndices.add(idx)
                        dialogueTexts.add(captionBody)
                    }
                }
            }

            if (dialogueTexts.isEmpty()) return@withContext null

            val translatedMap = HashMap<Int, String>(dialogueTexts.size)
            val batchSize = 18
            val totalBatches = ((dialogueTexts.size + batchSize - 1) / batchSize).coerceAtLeast(1)

            for (b in 0 until totalBatches) {
                val start = b * batchSize
                val end = minOf(start + batchSize, dialogueTexts.size)
                val slice = dialogueTexts.subList(start, end)
                val joinedPayload = slice.joinToString("\n|||\n")
                val translatedBatch = translateTextChunk(joinedPayload, targetLangCode)
                val splitBack = translatedBatch.split(Regex("\\s*\\|\\|\\|\\s*"))

                for (k in slice.indices) {
                    val origIdx = dialogueIndices[start + k]
                    translatedMap[origIdx] = splitBack.getOrNull(k)?.trim()?.ifEmpty { slice[k] } ?: slice[k]
                }
                val pct = (((b + 1) * 100) / totalBatches).coerceIn(1, 99)
                withContext(Dispatchers.Main) { onProgress(pct) }
            }
                        val rebuiltBlocks = blocks.mapIndexed { idx, block ->
                val trans = translatedMap[idx]
                if (trans != null) {
                    val lines = block.trim().lines()
                    "${lines[0]}\n${lines[1]}\n$trans"
                } else {
                    block
                }
            }

            val subDir = File(context.cacheDir, "online_subtitles").apply {
                if (!exists()) mkdirs()
            }
            val baseName = sourceFile.nameWithoutExtension.take(45)
            val outFile = File(subDir, "${baseName}_AI_${targetLangCode}.srt")
            outFile.writeText(rebuiltBlocks.joinToString("\n\n"), Charsets.UTF_8)

            withContext(Dispatchers.Main) { onProgress(100) }
            if (outFile.exists() && outFile.length() > 10L) outFile else null
        } catch (_: Exception) {
            null
        }
                    }
                        private fun translateTextChunk(text: String, targetLang: String): String {
        try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val apiUrl = "https://" + "translate." + "googleapis." + "com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode == 200) {
                val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val outer = JSONArray(resp)
                val sentences = outer.getJSONArray(0)
                val sb = StringBuilder()
                for (i in 0 until sentences.length()) {
                    val seg = sentences.getJSONArray(i).optString(0, "")
                    sb.append(seg)
                }
                val res = sb.toString()
                if (res.isNotBlank()) return res
            } else {
                conn.disconnect()
            }
        } catch (_: Exception) {}

        try {
            val encoded = URLEncoder.encode(text.take(480), "UTF-8")
            val fallbackUrl = "https://api.mymemory.translated.net/get?q=$encoded&langpair=en|$targetLang"
            val conn = (URL(fallbackUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode == 200) {
                val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()
                val json = JSONObject(resp)
                val translated = json.optJSONObject("responseData")?.optString("translatedText", "") ?: ""
                if (translated.isNotBlank()) return translated
            } else {
                conn.disconnect()
            }
        } catch (_: Exception) {}

        return text
    }
}
