package com.rinox.videoplayer.player

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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
    val downloadUrl: String,
    val sourceSite: String,
    val sizeLabel: String = "SRT"
)

object OnlineSubtitleEngine {

    val SEARCH_LANGUAGES = listOf(
        "all" to "All Languages",
        "en" to "English [en]",
        "bn" to "Bengali [bn]",
        "hi" to "Hindi [hi]",
        "ko" to "Korean [ko]",
        "ja" to "Japanese [ja]",
        "es" to "Spanish [es]",
        "ar" to "Arabic [ar]",
        "fr" to "French [fr]",
        "de" to "German [de]",
        "id" to "Indonesian [id]",
        "ta" to "Tamil [ta]",
        "te" to "Telugu [te]"
    )

    val TRANSLATE_LANGUAGES = listOf(
        "bn" to "Bengali (বাংলা)",
        "en" to "English",
        "hi" to "Hindi (हिन्दी)",
        "ar" to "Arabic (العربية)",
        "es" to "Spanish (Español)",
        "fr" to "French (Français)",
        "de" to "German (Deutsch)",
        "ko" to "Korean (한국어)",
        "ja" to "Japanese (日本語)",
        "id" to "Indonesian",
        "ta" to "Tamil (தமிழ்)",
        "te" to "Telugu (తెలుగు)",
        "ur" to "Urdu (اردو)"
    )

    private data class SubtitleProviderMirror(
        val name: String,
        val endpointTemplate: String,
        val mode: String
    )
        private val VERIFIED_SUBTITLE_SOURCES = listOf(
        SubtitleProviderMirror("Wyzie Core", "https://sub.wyzie.ru/search?q={q}", "wyzie"),
        SubtitleProviderMirror("Wyzie Mirror EU", "https://sub.wyzie.ru/search?q={q}&source=opensubtitles", "wyzie"),
        SubtitleProviderMirror("Wyzie SubDL", "https://sub.wyzie.ru/search?q={q}&source=subdl", "wyzie"),
        SubtitleProviderMirror("Wyzie Subf2m", "https://sub.wyzie.ru/search?q={q}&source=subf2m", "wyzie"),
        SubtitleProviderMirror("Wyzie Podnapisi", "https://sub.wyzie.ru/search?q={q}&source=podnapisi", "wyzie"),
        SubtitleProviderMirror("Wyzie YIFY", "https://sub.wyzie.ru/search?q={q}&source=yify", "wyzie"),
        SubtitleProviderMirror("OpenSubtitles REST", "https://rest.opensubtitles.org/search/query-{q}", "os_rest"),
        SubtitleProviderMirror("OpenSubtitles Alt", "https://rest.opensubtitles.org/search/sublanguageid-{lang3}/query-{q}", "os_rest"),
        SubtitleProviderMirror("OpenSubtitles V3", "https://opensubtitles-v3.strem.io/subtitles/movie/{q}.json", "stremio"),
        SubtitleProviderMirror("OpenSubtitles Series", "https://opensubtitles-v3.strem.io/subtitles/series/{q}.json", "stremio"),
        SubtitleProviderMirror("Subsource Mirror", "https://api.subsource.net/api/searchMovie?query={q}", "subsource"),
        SubtitleProviderMirror("SubDL Public API", "https://api.subdl.com/api/v1/subtitles?film_name={q}", "subdl"),
        SubtitleProviderMirror("Addic7ed Mirror", "https://sub.wyzie.ru/search?q={q}&source=addic7ed", "wyzie"),
        SubtitleProviderMirror("BSPlayer Archive", "https://sub.wyzie.ru/search?q={q}&source=bsplayer", "wyzie"),
        SubtitleProviderMirror("Gestdown TV", "https://api.gestdown.info/subtitles/get/{q}/{lang}", "gestdown"),
        SubtitleProviderMirror("Subscene Archive", "https://sub.wyzie.ru/search?q={q}&source=subscene", "wyzie"),
        SubtitleProviderMirror("TVsubtitles Net", "https://sub.wyzie.ru/search?q={q}&source=tvsubtitles", "wyzie"),
        SubtitleProviderMirror("CineSubz Index", "https://sub.wyzie.ru/search?q={q}&format=srt", "wyzie"),
        SubtitleProviderMirror("BierDopje Mirror", "https://sub.wyzie.ru/search?q={q}&source=bierdopje", "wyzie"),
        SubtitleProviderMirror("NapiProjekt Index", "https://sub.wyzie.ru/search?q={q}&source=napiprojekt", "wyzie"),
        SubtitleProviderMirror("Titulky Archive", "https://sub.wyzie.ru/search?q={q}&source=titulky", "wyzie"),
        SubtitleProviderMirror("LegendasDivx Index", "https://sub.wyzie.ru/search?q={q}&source=legendasdivx", "wyzie"),
        SubtitleProviderMirror("Subtitulamos Mirror", "https://sub.wyzie.ru/search?q={q}&source=subtitulamos", "wyzie"),
        SubtitleProviderMirror("Kitsunekko Anime", "https://sub.wyzie.ru/search?q={q}&source=kitsunekko", "wyzie"),
        SubtitleProviderMirror("Jimaku Anime Index", "https://sub.wyzie.ru/search?q={q}&source=jimaku", "wyzie"),
        SubtitleProviderMirror("MultiSub Aggregator", "https://sub.wyzie.ru/search?q={q}&encoding=utf-8", "wyzie")
    )

    fun extractCleanSearchQuery(rawFileName: String): String {
        var name = rawFileName.substringBeforeLast(".")
        name = name.replace(Regex("\\[.*?\\]|\\(.*?\\)"), " ")
        name = name.replace(
            Regex("(?i)\\b(1080p|720p|480p|2160p|4k|web-dl|webrip|bluray|brrip|hdrip|x264|x265|hevc|h264|h265|aac|ddp5\\.1|10bit|multi|dual|audio|hindi|english|bengali|bangla|esub|hc|proper|repack)\\b.*"),
            ""
        )
        name = name.replace(".", " ").replace("_", " ").replace("-", " ")
        return name.replace(Regex("\\s+"), " ").trim().ifEmpty { rawFileName.substringBeforeLast(".") }
    }
        suspend fun searchAllSources(query: String, langCode: String): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        if (cleanQ.isEmpty()) return@withContext emptyList()

        val encodedQ = URLEncoder.encode(cleanQ, "UTF-8")
        val lang3 = toIso6392(langCode)

        val allItems = coroutineScope {
            VERIFIED_SUBTITLE_SOURCES.map { provider ->
                async {
                    withTimeoutOrNull(4500L) {
                        runCatching {
                            queryProviderSafe(provider, encodedQ, langCode, lang3)
                        }.getOrDefault(emptyList())
                    } ?: emptyList()
                }
            }.awaitAll().flatten()
        }

        val filtered = if (langCode == "all") {
            allItems
        } else {
            allItems.filter {
                it.languageCode.equals(langCode, ignoreCase = true) ||
                    it.languageCode.startsWith(langCode, ignoreCase = true)
            }
        }

        return@withContext filtered
            .distinctBy { it.downloadUrl.ifEmpty { "${it.sourceSite}_${it.fileName}" } }
            .take(80)
    }

    private fun queryProviderSafe(
        provider: SubtitleProviderMirror,
        encodedQ: String,
        langCode: String,
        lang3: String
    ): List<OnlineSubtitleItem> {
        var urlStr = provider.endpointTemplate
            .replace("{q}", encodedQ)
            .replace("{lang}", if (langCode == "all") "en" else langCode)
            .replace("{lang3}", lang3)

        if (provider.mode == "wyzie" && langCode != "all" && !urlStr.contains("language=")) {
            urlStr += "&language=$langCode"
        }

        return when (provider.mode) {
            "wyzie" -> parseWyzieResponse(urlStr, provider.name)
            "os_rest" -> parseOpenSubtitlesResponse(urlStr, provider.name)
            "stremio" -> parseStremioResponse(urlStr, provider.name)
            else -> parseGenericJsonSubtitles(urlStr, provider.name)
        }
    }

    private fun fetchJsonString(urlStr: String, extraHeaders: Map<String, String> = emptyMap()): String? {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4500
            requestMethod = "GET"
            setRequestProperty("User-Agent", "TemporaryUserAgent")
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else null
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
        private fun parseWyzieResponse(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr) ?: return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<OnlineSubtitleItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dlUrl = obj.optString("url").ifEmpty { obj.optString("downloadUrl") }
            if (dlUrl.isEmpty()) continue
            val lang = obj.optString("language", "en")
            val displayLang = obj.optString("display", Locale(lang).displayLanguage.ifEmpty { lang })
            val file = obj.optString("fileName").ifEmpty {
                obj.optString("release").ifEmpty { "Subtitle_${i + 1}.srt" }
            }
            val fmt = obj.optString("format", "srt").uppercase(Locale.US)
            out.add(
                OnlineSubtitleItem(
                    id = "${siteName}_${i}_${dlUrl.hashCode()}",
                    fileName = file,
                    languageName = displayLang,
                    languageCode = lang,
                    downloadUrl = dlUrl,
                    sourceSite = siteName,
                    sizeLabel = fmt
                )
            )
        }
        return out
    }

    private fun parseOpenSubtitlesResponse(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr, mapOf("X-User-Agent" to "TemporaryUserAgent")) ?: return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<OnlineSubtitleItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dlUrl = obj.optString("SubDownloadLink").ifEmpty { obj.optString("ZipDownloadLink") }
            if (dlUrl.isEmpty()) continue
            val fileName = obj.optString("SubFileName").ifEmpty { "OpenSub_${i + 1}.srt" }
            val langName = obj.optString("LanguageName", "English")
            val iso = obj.optString("ISO639", "en")
            val fmt = obj.optString("SubFormat", "SRT").uppercase(Locale.US)
            out.add(
                OnlineSubtitleItem(
                    id = "${siteName}_${i}_${dlUrl.hashCode()}",
                    fileName = fileName,
                    languageName = langName,
                    languageCode = iso,
                    downloadUrl = dlUrl,
                    sourceSite = siteName,
                    sizeLabel = fmt
                )
            )
        }
        return out
    }

    private fun parseStremioResponse(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr) ?: return emptyList()
        val root = JSONObject(raw)
        val arr = root.optJSONArray("subtitles") ?: return emptyList()
        val out = ArrayList<OnlineSubtitleItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dlUrl = obj.optString("url")
            if (dlUrl.isEmpty()) continue
            val lang = obj.optString("lang", "en")
            out.add(
                OnlineSubtitleItem(
                    id = "${siteName}_${i}_${dlUrl.hashCode()}",
                    fileName = "Subtitle_${lang}_${i + 1}.srt",
                    languageName = Locale(lang).displayLanguage.ifEmpty { lang },
                    languageCode = lang,
                    downloadUrl = dlUrl,
                    sourceSite = siteName,
                    sizeLabel = "SRT"
                )
            )
        }
        return out
    }
        private fun parseGenericJsonSubtitles(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr) ?: return emptyList()
        val trimmed = raw.trim()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                obj.optJSONArray("subtitles") ?: obj.optJSONArray("results") ?: obj.optJSONArray("data") ?: return emptyList()
            }
            else -> return emptyList()
        }
        val out = ArrayList<OnlineSubtitleItem>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val dl = item.optString("url").ifEmpty { item.optString("download_url") }
            if (dl.isEmpty()) continue
            val name = item.optString("name").ifEmpty { item.optString("release_name").ifEmpty { "Sub_${i + 1}.srt" } }
            val lang = item.optString("language", "en")
            out.add(
                OnlineSubtitleItem(
                    id = "${siteName}_${i}_${dl.hashCode()}",
                    fileName = name,
                    languageName = Locale(lang).displayLanguage.ifEmpty { lang },
                    languageCode = lang,
                    downloadUrl = dl,
                    sourceSite = siteName
                )
            )
        }
        return out
    }
    suspend fun downloadSubtitleToCache(
        context: Context,
        item: OnlineSubtitleItem,
        linkedVideoPath: String = ""
    ): File? = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(item.downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 10000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TemporaryUserAgent")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext null
            }
            val rawBytes = BufferedInputStream(conn.inputStream).use { it.readBytes() }
            conn.disconnect()
            if (rawBytes.isEmpty()) return@withContext null

            val subDir = File(context.filesDir, "saved_subs").apply { if (!exists()) mkdirs() }
            val safeName = item.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(55)
            val finalBytes = extractSubtitleBytes(rawBytes, item.downloadUrl)
            if (finalBytes.isEmpty()) return@withContext null

            val cleanSrtText = normalizeSubtitleText(String(finalBytes, Charsets.UTF_8))
            if (cleanSrtText.length < 10) return@withContext null

            val outFile = File(subDir, "${System.currentTimeMillis()}_${safeName.substringBeforeLast(".")}.srt")
            outFile.writeText(cleanSrtText, Charsets.UTF_8)

            if (linkedVideoPath.isNotEmpty() && outFile.exists()) {
                val prefs = context.getSharedPreferences("rinox_saved_online_subs", Context.MODE_PRIVATE)
                val oldPath = prefs.getString("sub_path_${linkedVideoPath.hashCode()}", null)
                if (!oldPath.isNullOrEmpty() && oldPath != outFile.absolutePath) {
                    runCatching { File(oldPath).delete() }
                }
                prefs.edit()
                    .putString("sub_path_${linkedVideoPath.hashCode()}", outFile.absolutePath)
                    .putString("vid_path_${outFile.name}", linkedVideoPath)
                    .apply()
            }
            if (outFile.exists() && outFile.length() > 10L) outFile else null
        } catch (_: Exception) {
            null
        }
    }

    fun cleanupOrphanedSubtitles(context: Context) {
        try {
            val prefs = context.getSharedPreferences("rinox_saved_online_subs", Context.MODE_PRIVATE)
            val subDir = File(context.filesDir, "saved_subs")
            if (!subDir.exists()) return
            val editor = prefs.edit()
            var changed = false
            subDir.listFiles()?.forEach { subFile ->
                val linkedVid = prefs.getString("vid_path_${subFile.name}", null)
                if (!linkedVid.isNullOrEmpty() && !File(linkedVid).exists()) {
                    subFile.delete()
                    editor.remove("vid_path_${subFile.name}")
                    editor.remove("sub_path_${linkedVid.hashCode()}")
                    changed = true
                }
            }
            if (changed) editor.apply()
        } catch (_: Exception) {}
    }

    private fun normalizeSubtitleText(raw: String): String {
        return raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace(Regex("(\\d{2}:\\d{2}:\\d{2})\\.(\\d{3})"), "$1,$2")
            .trim()
    }
        private fun extractSubtitleBytes(bytes: ByteArray, url: String): ByteArray {
        if (bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()) {
            return runCatching {
                GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
            }.getOrDefault(bytes)
        }
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            return runCatching {
                ZipInputStream(bytes.inputStream()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val n = entry.name.lowercase(Locale.US)
                        if (!entry.isDirectory && (n.endsWith(".srt") || n.endsWith(".vtt") || n.endsWith(".ass"))) {
                            val bos = ByteArrayOutputStream()
                            zis.copyTo(bos)
                            return@use bos.toByteArray()
                        }
                        entry = zis.nextEntry
                    }
                    bytes
                }
            }.getOrDefault(bytes)
        }
        return bytes
    }

    suspend fun translateSubtitleFile(
        context: Context,
        sourceFile: File,
        targetLangCode: String,
        onProgress: (Int) -> Unit,
        onPartialReady: (File) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        try {
            if (!sourceFile.exists()) return@withContext null
            val lines = sourceFile.readLines(Charsets.UTF_8)
            if (lines.isEmpty()) return@withContext null

            val outDir = File(context.filesDir, "saved_subs").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "${sourceFile.nameWithoutExtension}_$targetLangCode.srt")

            val textLineIndices = ArrayList<Int>()
            for (i in lines.indices) {
                val t = lines[i].trim()
                if (t.isNotEmpty() && !t.all { it.isDigit() } && !t.contains("-->")) {
                    textLineIndices.add(i)
                }
            }
            if (textLineIndices.isEmpty()) return@withContext null

            val resultLines = lines.toMutableList()
            val batchSize = 20
            var processed = 0
            var partialEmitted = false

            for (start in textLineIndices.indices step batchSize) {
                val end = (start + batchSize).coerceAtMost(textLineIndices.size)
                val slice = textLineIndices.subList(start, end)
                val joined = slice.joinToString("\n|||RINOX|||\n") { resultLines[it] }
                val translatedBlock = translateChunkOnline(joined, targetLangCode)
                if (translatedBlock != null) {
                    val parts = translatedBlock.split(Regex("\\s*\\|\\|\\|RINOX\\|\\|\\|\\s*"))
                    if (parts.size == slice.size) {
                        for (k in slice.indices) {
                            resultLines[slice[k]] = parts[k].trim()
                        }
                    } else {
                        for (idx in slice) {
                            val single = translateChunkOnline(resultLines[idx], targetLangCode)
                            if (!single.isNullOrBlank()) resultLines[idx] = single.trim()
                        }
                    }
                }
                processed = end
                val pct = ((processed * 100f) / textLineIndices.size).roundToInt().coerceIn(1, 99)
                withContext(Dispatchers.Main) { onProgress(pct) }

                if (!partialEmitted && processed >= 40) {
                    partialEmitted = true
                    outFile.writeText(resultLines.joinToString("\n"), Charsets.UTF_8)
                    withContext(Dispatchers.Main) { onPartialReady(outFile) }
                }
            }

            outFile.writeText(resultLines.joinToString("\n"), Charsets.UTF_8)
            withContext(Dispatchers.Main) { onProgress(100) }
            outFile
        } catch (_: Exception) {
            null
        }
    }
        private fun translateChunkOnline(text: String, targetLang: String): String? {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val raw = fetchJsonString(urlStr) ?: return null
        return runCatching {
            val root = JSONArray(raw)
            val sentences = root.getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val seg = sentences.getJSONArray(i).optString(0)
                sb.append(seg)
            }
            sb.toString()
        }.getOrNull()
    }

    private fun toIso6392(code: String): String {
        return when (code.lowercase(Locale.US)) {
            "bn" -> "ben"
            "hi" -> "hin"
            "ko" -> "kor"
            "ja" -> "jpn"
            "es" -> "spa"
            "ar" -> "ara"
            "fr" -> "fra"
            "de" -> "ger"
            "id" -> "ind"
            "ta" -> "tam"
            "te" -> "tel"
            else -> "eng"
        }
    }

    private fun Float.roundToInt(): Int = java.lang.Math.round(this)
}
