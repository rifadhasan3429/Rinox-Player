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
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class VideoIdentity(
    val cleanTitle: String,
    val year: String?,
    val seasonEpisodeTag: String?,
    val releaseTokens: Set<String>,
    val movieHash: String?,
    val fileSizeBytes: Long,
    val durationMs: Long
)

data class OnlineSubtitleItem(
    val id: String,
    val fileName: String,
    val languageName: String,
    val languageCode: String,
    val downloadUrl: String,
    val sourceSite: String,
    val sizeLabel: String = "SRT",
    val matchScore: Int = 0,
    val matchReason: String = ""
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
        SubtitleProviderMirror("OpenSubtitles Hash", "https://rest.opensubtitles.org/search/moviehash-{hash}/moviebytesize-{bytes}", "os_hash"),
        SubtitleProviderMirror("OpenSubtitles REST", "https://rest.opensubtitles.org/search/query-{q}", "os_rest"),
        SubtitleProviderMirror("OpenSubtitles Alt", "https://rest.opensubtitles.org/search/sublanguageid-{lang3}/query-{q}", "os_rest"),
        SubtitleProviderMirror("OpenSubtitles V3", "https://opensubtitles-v3.strem.io/subtitles/movie/{q}.json", "stremio"),
        SubtitleProviderMirror("OpenSubtitles Series", "https://opensubtitles-v3.strem.io/subtitles/series/{q}.json", "stremio"),
        SubtitleProviderMirror("BanglaSubtitle.com", "https://banglasubtitle.com/wp-json/wp/v2/posts?search={q}&per_page=10", "banglasub"),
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

    suspend fun buildVideoIdentity(
        fileName: String,
        filePath: String,
        fileSizeBytes: Long,
        durationMs: Long
    ): VideoIdentity = withContext(Dispatchers.IO) {
        val base = fileName.substringBeforeLast(".")
        val yearMatch = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(base)?.value
        val epMatch = Regex("(?i)\\b(S\\d{1,2}E\\d{1,2}|\\d{1,2}x\\d{1,2})\\b").find(base)?.value?.uppercase(Locale.US)
        val tokens = tokenizeReleaseString(base)
        val file = if (filePath.isNotEmpty()) File(filePath) else null
        val actualSize = if (file != null && file.exists()) file.length() else fileSizeBytes
        val hash = if (file != null && file.exists() && file.canRead() && actualSize >= 131072L) {
            computeOpenSubtitlesHash(file, actualSize)
        } else null
        VideoIdentity(
            cleanTitle = extractCleanSearchQuery(fileName),
            year = yearMatch,
            seasonEpisodeTag = epMatch,
            releaseTokens = tokens,
            movieHash = hash,
            fileSizeBytes = actualSize,
            durationMs = durationMs
        )
    }
    private fun tokenizeReleaseString(raw: String): Set<String> {
        return raw.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun computeOpenSubtitlesHash(file: File, fileSize: Long): String? {
        return try {
            val chunkSize = 65536L
            var hash = fileSize
            RandomAccessFile(file, "r").use { raf ->
                val headBytes = ByteArray(chunkSize.toInt())
                raf.seek(0L)
                raf.readFully(headBytes)
                val headBuf = ByteBuffer.wrap(headBytes).order(ByteOrder.LITTLE_ENDIAN)
                while (headBuf.remaining() >= 8) {
                    hash += headBuf.long
                }
                val tailBytes = ByteArray(chunkSize.toInt())
                raf.seek((fileSize - chunkSize).coerceAtLeast(0L))
                raf.readFully(tailBytes)
                val tailBuf = ByteBuffer.wrap(tailBytes).order(ByteOrder.LITTLE_ENDIAN)
                while (tailBuf.remaining() >= 8) {
                    hash += tailBuf.long
                }
            }
            String.format(Locale.US, "%016x", hash)
        } catch (_: Exception) {
            null
        }
    }

    private fun scoreSubtitleCandidate(
        item: OnlineSubtitleItem,
        identity: VideoIdentity?,
        queryTokens: Set<String>
    ): OnlineSubtitleItem {
        if (identity == null) return item
        val candTokens = tokenizeReleaseString(item.fileName)
        val reasons = mutableListOf<String>()
        var score = 0

        if (item.matchReason == "Exact Hash Match") {
            score += 120
            reasons.add("Exact Hash Match")
        }

        val overlap = queryTokens.intersect(candTokens)
        if (queryTokens.isNotEmpty()) {
            val ratio = overlap.size.toFloat() / queryTokens.size.toFloat()
            score += (ratio * 45f).toInt()
            if (ratio >= 0.7f) reasons.add("Title Match")
        }

        val ep = identity.seasonEpisodeTag
        if (ep != null) {
            if (item.fileName.contains(ep, ignoreCase = true)) {
                score += 35
                reasons.add("Episode $ep")
            } else {
                score -= 25
            }
        }

        val yr = identity.year
        if (yr != null && candTokens.contains(yr)) {
            score += 15
            reasons.add(yr)
        }

        val releaseOverlap = identity.releaseTokens.intersect(candTokens) - queryTokens
        if (releaseOverlap.isNotEmpty()) {
            score += (releaseOverlap.size * 8).coerceAtMost(24)
            reasons.add("Release Sync")
        }

        val label = reasons.distinct().take(2).joinToString(" • ").ifEmpty { "Title Search" }
        return item.copy(matchScore = score.coerceAtLeast(0), matchReason = label)
    }
    suspend fun searchAllSources(
        query: String,
        langCode: String,
        videoIdentity: VideoIdentity? = null
    ): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        if (cleanQ.isEmpty()) return@withContext emptyList()

        val encodedQ = URLEncoder.encode(cleanQ, "UTF-8")
        val lang3 = toIso6392(langCode)
        val queryTokens = tokenizeReleaseString(cleanQ)

        val allItems = coroutineScope {
            VERIFIED_SUBTITLE_SOURCES.map { provider ->
                async {
                    withTimeoutOrNull(4500L) {
                        runCatching {
                            queryProviderSafe(provider, encodedQ, langCode, lang3, videoIdentity)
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
            .map { scoreSubtitleCandidate(it, videoIdentity, queryTokens) }
            .sortedByDescending { it.matchScore }
            .take(80)
    }

    private fun queryProviderSafe(
        provider: SubtitleProviderMirror,
        encodedQ: String,
        langCode: String,
        lang3: String,
        identity: VideoIdentity?
    ): List<OnlineSubtitleItem> {
        if (provider.mode == "os_hash") {
            val hash = identity?.movieHash ?: return emptyList()
            val bytes = identity.fileSizeBytes
            if (bytes <= 0L) return emptyList()
            val hashUrl = provider.endpointTemplate
                .replace("{hash}", hash)
                .replace("{bytes}", bytes.toString())
            return parseOpenSubtitlesResponse(hashUrl, provider.name, isHashMatch = true)
        }

        if (provider.mode == "banglasub" && langCode != "all" && langCode != "bn") {
            return emptyList()
        }

        var urlStr = provider.endpointTemplate
            .replace("{q}", encodedQ)
            .replace("{lang}", if (langCode == "all") "en" else langCode)
            .replace("{lang3}", lang3)

        if (provider.mode == "wyzie" && langCode != "all" && !urlStr.contains("language=")) {
            urlStr += "&language=$langCode"
        }

        return when (provider.mode) {
            "wyzie" -> parseWyzieResponse(urlStr, provider.name)
            "os_rest" -> parseOpenSubtitlesResponse(urlStr, provider.name, isHashMatch = false)
            "stremio" -> parseStremioResponse(urlStr, provider.name)
            "banglasub" -> parseBanglaSubtitleResponse(urlStr, provider.name)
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

    private fun parseBanglaSubtitleResponse(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr) ?: return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<OnlineSubtitleItem>()
        val fileRegex = Regex("""href=["'](https?://[^"']+\.(?:srt|zip|ass|vtt))["']""", RegexOption.IGNORE_CASE)
        for (i in 0 until arr.length()) {
            val post = arr.optJSONObject(i) ?: continue
            val postTitle = post.optJSONObject("title")?.optString("rendered")
                ?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()
            val contentHtml = post.optJSONObject("content")?.optString("rendered").orEmpty()
            val matchedUrls = fileRegex.findAll(contentHtml).map { it.groupValues[1] }.distinct().toList()
            matchedUrls.forEachIndexed { mIdx, dlUrl ->
                val cleanTitle = (postTitle.ifEmpty { "Bangla_Subtitle_${i + 1}" }) +
                    if (matchedUrls.size > 1) "_Part${mIdx + 1}.srt" else ".srt"
                val extLabel = dlUrl.substringAfterLast('.', "SRT").uppercase(Locale.US).take(4)
                out.add(
                    OnlineSubtitleItem(
                        id = "${siteName}_${i}_${mIdx}_${dlUrl.hashCode()}",
                        fileName = cleanTitle,
                        languageName = "Bengali",
                        languageCode = "bn",
                        downloadUrl = dlUrl,
                        sourceSite = siteName,
                        sizeLabel = extLabel
                    )
                )
            }
        }
        return out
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

    private fun parseBanglaSubtitleResponse(urlStr: String, siteName: String): List<OnlineSubtitleItem> {
        val raw = fetchJsonString(urlStr) ?: return emptyList()
        val arr = JSONArray(raw)
        val out = ArrayList<OnlineSubtitleItem>()
        val fileRegex = Regex("""href=["'](https?://[^"']+\.(?:srt|zip|ass|vtt))["']""", RegexOption.IGNORE_CASE)
        for (i in 0 until arr.length()) {
            val post = arr.optJSONObject(i) ?: continue
            val postTitle = post.optJSONObject("title")?.optString("rendered")
                ?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()
            val contentHtml = post.optJSONObject("content")?.optString("rendered").orEmpty()
            val matchedUrls = fileRegex.findAll(contentHtml).map { it.groupValues[1] }.distinct().toList()
            matchedUrls.forEachIndexed { mIdx, dlUrl ->
                val cleanTitle = (postTitle.ifEmpty { "Bangla_Subtitle_${i + 1}" }) +
                    if (matchedUrls.size > 1) "_Part${mIdx + 1}.srt" else ".srt"
                val extLabel = dlUrl.substringAfterLast('.', "SRT").uppercase(Locale.US).take(4)
                out.add(
                    OnlineSubtitleItem(
                        id = "${siteName}_${i}_${mIdx}_${dlUrl.hashCode()}",
                        fileName = cleanTitle,
                        languageName = "Bengali",
                        languageCode = "bn",
                        downloadUrl = dlUrl,
                        sourceSite = siteName,
                        sizeLabel = extLabel
                    )
                )
            }
        }
        return out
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
    private fun parseOpenSubtitlesResponse(
        urlStr: String,
        siteName: String,
        isHashMatch: Boolean = false
    ): List<OnlineSubtitleItem> {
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
                    sizeLabel = fmt,
                    matchReason = if (isHashMatch) "Exact Hash Match" else ""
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
