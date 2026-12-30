package com.rinox.videoplayer.player

import android.app.ActivityManager
import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer as VlcMediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.Locale

data class TrackInfoItem(
    val id: String,
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

@OptIn(UnstableApi::class)
class RinoxPlayerEngine(private val context: Context) {

    var exoPlayer: ExoPlayer? = null
        private set
    private var libVlc: LibVLC? = null
    var vlcPlayer: VlcMediaPlayer? = null
        private set
    private var attachedVlcLayout: VLCVideoLayout? = null
    private var vlcLastKnownDurationMs: Long = 0L
    private var vlcIsPlayingState: Boolean = false
    private var vlcTracksNotified: Boolean = false

    private var trackSelector: DefaultTrackSelector? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var nativeEqualizer: Equalizer? = null
    var activeDecoderMode: String = "HW"
        private set
    private var ioRecoveryAttempts: Int = 0
    private var openingSkipAttemptIndex: Int = 0
    private val openingSkipProbesMs = longArrayOf(3_000L, 6_000L, 10_000L, 15_000L)

    private var diagSeekCmdAtMs: Long = 0L
    private var diagSeekDiscAtMs: Long = 0L
    private var diagSeekReadyAtMs: Long = 0L
    private var diagPendingReport: Boolean = false
    var onSeekDiagMeasured: ((String) -> Unit)? = null

    val isVlcActive: Boolean
        get() = activeDecoderMode == "VLC" && vlcPlayer != null

    fun markSeekStart() {
        val now = SystemClock.elapsedRealtime()
        diagSeekCmdAtMs = now
        diagSeekDiscAtMs = 0L
        diagSeekReadyAtMs = 0L
        diagPendingReport = true
    }

    fun resetRecoveryState() {
        ioRecoveryAttempts = 0
        openingSkipAttemptIndex = 0
    }
    fun trySkipDamagedOpeningSegment(knownDurationMs: Long): Long? {
        val player = exoPlayer ?: return null
        if (openingSkipAttemptIndex >= openingSkipProbesMs.size) return null
        val candidatePos = openingSkipProbesMs[openingSkipAttemptIndex]
        val safeMax = if (knownDurationMs > 20_000L) (knownDurationMs / 3L).coerceAtMost(30_000L) else 0L
        if (safeMax <= 2_500L || candidatePos > safeMax) return null
        openingSkipAttemptIndex += 1
        return try {
            player.setSeekParameters(SeekParameters.NEXT_SYNC)
            player.seekTo(candidatePos)
            player.prepare()
            player.playWhenReady = true
            candidatePos
        } catch (_: Exception) {
            null
        }
    }

    fun detectSubtitleMimeType(fileNameOrUri: String): String {
        val lower = fileNameOrUri.lowercase()
        return when {
            lower.endsWith(".vtt") || lower.endsWith(".webvtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            lower.endsWith(".ttml") || lower.endsWith(".xml") || lower.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML
            lower.endsWith(".sub") -> MimeTypes.APPLICATION_SUBRIP
            lower.endsWith(".smi") || lower.endsWith(".sami") -> "application/x-sami"
            lower.endsWith(".stl") -> MimeTypes.APPLICATION_CEA608
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    private fun isLowMemoryDevice(): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            if (am != null) {
                val memInfo = ActivityManager.MemoryInfo()
                am.getMemoryInfo(memInfo)
                am.isLowRamDevice || memInfo.totalMem < 3_500_000_000L
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun formatTrackDisplayName(
        trackType: @C.TrackType Int,
        indexOneBased: Int,
        format: Format
    ): String {
        val rawLang = format.language?.trim().orEmpty()
        val langName = if (rawLang.isNotEmpty() && rawLang != "und") {
            val display = Locale.forLanguageTag(rawLang).getDisplayLanguage(Locale.ENGLISH)
            if (display.isNotBlank() && !display.equals(rawLang, ignoreCase = true)) {
                display.replaceFirstChar { it.uppercaseChar() }
            } else {
                rawLang.uppercase(Locale.US)
            }
        } else ""

        val rawLabel = format.label?.trim().orEmpty()
        val prefix = if (trackType == C.TRACK_TYPE_AUDIO) "Audio track #$indexOneBased" else "Subtitle #$indexOneBased"
        return when {
            rawLabel.isNotEmpty() && langName.isNotEmpty() && !rawLabel.contains(langName, ignoreCase = true) ->
                "$prefix - $rawLabel ($langName)"
            rawLabel.isNotEmpty() && rawLabel.length > 3 ->
                "$prefix - $rawLabel"
            langName.isNotEmpty() ->
                "$prefix - $langName"
            rawLabel.isNotEmpty() ->
                "$prefix - ${rawLabel.uppercase(Locale.US)}"
            else -> prefix
        }
    }

    private fun buildFriendlyCodecError(error: PlaybackException, videoFormat: Format?, audioFormat: Format?): String {
        val vCodec = videoFormat?.sampleMimeType ?: "unknown"
        val aCodec = audioFormat?.sampleMimeType ?: "unknown"
        val res = if (videoFormat != null && videoFormat.width > 0) "${videoFormat.width}x${videoFormat.height}" else ""
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Video file is missing, moved, or storage permission was revoked."
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "Hardware/Software decoder cannot decode stream ($vCodec $res / $aCodec) [${error.errorCodeName}]."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "Corrupted or unsupported media container format [${error.errorCodeName}]."
            else ->
                "${error.localizedMessage ?: "Playback interrupted"} (${error.errorCodeName})"
        }
    }
    fun attachVlcSurface(layout: VLCVideoLayout?) {
        attachedVlcLayout = layout
        val vp = vlcPlayer ?: return
        try {
            if (layout != null) {
                if (!vp.vlcVout.areViewsAttached()) {
                    vp.attachViews(layout, null, true, false)
                }
            } else {
                if (vp.vlcVout.areViewsAttached()) {
                    vp.detachViews()
                }
            }
        } catch (_: Exception) {}
    }

    fun buildPlayer(
        decoderMode: String,
        smoothPerformanceMode: Boolean = false,
        pauseOnHeadphoneUnplug: Boolean = true,
        knownDurationMs: Long = 0L,
        onErrorFallback: (String) -> Unit,
        onIoGlitchRecover: (Long) -> Unit,
        onDamagedOpeningSkipped: (Long) -> Unit,
        onFatalError: (String) -> Unit,
        onVideoEnded: () -> Unit,
        onTracksChanged: () -> Unit
    ): ExoPlayer? {
        release()
        activeDecoderMode = decoderMode

        if (decoderMode == "VLC") {
            vlcLastKnownDurationMs = knownDurationMs.coerceAtLeast(1L)
            vlcIsPlayingState = false
            vlcTracksNotified = false
            val vlcArgs = arrayListOf(
                "--no-drop-late-frames",
                "--no-skip-frames",
                "--file-caching=600",
                "--network-caching=1000",
                "--avcodec-fast",
                "--avcodec-threads=0",
                "--aout=opensles"
            )
            val vlc = LibVLC(context, vlcArgs)
            val mp = VlcMediaPlayer(vlc)
            mp.setEventListener { event ->
                when (event.type) {
                    VlcMediaPlayer.Event.Playing -> {
                        vlcIsPlayingState = true
                        val d = mp.length
                        if (d > 0L) vlcLastKnownDurationMs = d
                        if (!vlcTracksNotified) {
                            vlcTracksNotified = true
                            Handler(Looper.getMainLooper()).post { onTracksChanged() }
                        }
                        if (diagPendingReport && diagSeekCmdAtMs > 0L) {
                            diagPendingReport = false
                            val totalMs = SystemClock.elapsedRealtime() - diagSeekCmdAtMs
                            val summary = "[VLC|universal] Total:${totalMs}ms | FastSeek"
                            Handler(Looper.getMainLooper()).post { onSeekDiagMeasured?.invoke(summary) }
                        }
                    }
                    VlcMediaPlayer.Event.Paused -> {
                        vlcIsPlayingState = false
                    }
                    VlcMediaPlayer.Event.TimeChanged -> {
                        if (diagPendingReport && diagSeekCmdAtMs > 0L && event.timeChanged > 0L) {
                            diagPendingReport = false
                            val totalMs = SystemClock.elapsedRealtime() - diagSeekCmdAtMs
                            val summary = "[VLC|universal] Total:${totalMs}ms | FastSeek"
                            Handler(Looper.getMainLooper()).post { onSeekDiagMeasured?.invoke(summary) }
                        }
                    }
                    VlcMediaPlayer.Event.EndReached -> {
                        vlcIsPlayingState = false
                        Handler(Looper.getMainLooper()).post { onVideoEnded() }
                    }
                    VlcMediaPlayer.Event.EncounteredError -> {
                        vlcIsPlayingState = false
                        Handler(Looper.getMainLooper()).post {
                            onFatalError("LibVLC could not decode this media file.")
                        }
                    }
                }
            }
            libVlc = vlc
            vlcPlayer = mp
            attachedVlcLayout?.let { attachVlcSurface(it) }
            return null
        }
        val extMode = when (decoderMode) {
            "SW" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            "HW+" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }

        val renderersFactory = NextRenderersFactory(context)
            .setExtensionRendererMode(extMode)
            .setEnableDecoderFallback(true)
            .forceEnableMediaCodecAsynchronousQueueing()
            .setAllowedVideoJoiningTimeMs(150L)

        val lowRam = isLowMemoryDevice()
        val minBufMs = if (lowRam) 6_000 else 10_000
        val maxBufMs = if (lowRam) 22_000 else 40_000
        val playbackStartMs = if (smoothPerformanceMode) 700 else 450
        val rebufferMs = 150

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBufMs, maxBufMs, playbackStartMs, rebufferMs)
            .setBackBuffer(15_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val selector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setPreferredTextLanguage("en")
                .setSelectUndeterminedTextLanguage(true)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .build()
        }
        trackSelector = selector

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(selector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(pauseOnHeadphoneUnplug)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .setSeekParameters(SeekParameters.PREVIOUS_SYNC)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    val now = SystemClock.elapsedRealtime()
                    if (diagPendingReport && diagSeekDiscAtMs == 0L) {
                        diagSeekDiscAtMs = now
                    }
                    Log.d(
                        "RinoxSeekTrace",
                        "seek complete old=${oldPosition.positionMs} new=${newPosition.positionMs} state=${player.playbackState} isPlaying=${player.isPlaying}"
                    )
                }
            }

            override fun onRenderedFirstFrame() {
                val now = SystemClock.elapsedRealtime()
                if (diagPendingReport && diagSeekCmdAtMs > 0L) {
                    diagPendingReport = false
                    val totalMs = now - diagSeekCmdAtMs
                    val discMs = if (diagSeekDiscAtMs > 0L) (diagSeekDiscAtMs - diagSeekCmdAtMs) else -1L
                    val readyMs = if (diagSeekReadyAtMs > 0L) (diagSeekReadyAtMs - diagSeekCmdAtMs) else -1L
                    val frameWaitMs = if (diagSeekReadyAtMs > 0L) (now - diagSeekReadyAtMs) else -1L
                    val vCodec = player.videoFormat?.sampleMimeType?.substringAfter("/") ?: "?"
                    val summary = "[$activeDecoderMode|$vCodec] Total:${totalMs}ms | Disc:${discMs}ms | Ready:${readyMs}ms | Frame:${frameWaitMs}ms"
                    Log.d("RinoxSeekTrace", summary)
                    onSeekDiagMeasured?.invoke(summary)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val now = SystemClock.elapsedRealtime()
                if (playbackState == Player.STATE_READY) {
                    if (diagPendingReport && diagSeekReadyAtMs == 0L) {
                        diagSeekReadyAtMs = now
                    }
                    ioRecoveryAttempts = 0
                    player.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
                } else if (playbackState == Player.STATE_ENDED) {
                    onVideoEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val curPos = player.currentPosition.coerceAtLeast(0L)
                val effectiveDur = if (player.duration > 0L) player.duration else knownDurationMs
                val isOpeningCorruptCandidate = curPos < 15_000L && effectiveDur > 20_000L && (
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                    )

                if (isOpeningCorruptCandidate) {
                    val jumpedTo = trySkipDamagedOpeningSegment(effectiveDur)
                    if (jumpedTo != null) {
                        onDamagedOpeningSkipped(jumpedTo)
                        return
                    }
                }

                val isIoError = error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED

                if (isIoError && ioRecoveryAttempts < 3) {
                    ioRecoveryAttempts += 1
                    onIoGlitchRecover(curPos)
                    return
                }

                when (activeDecoderMode) {
                    "HW" -> onErrorFallback("HW+")
                    "HW+" -> onErrorFallback("SW")
                    "SW" -> onErrorFallback("VLC")
                    else -> {
                        onFatalError(buildFriendlyCodecError(error, player.videoFormat, player.audioFormat))
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                onTracksChanged()
            }
        })

        exoPlayer = player
        return player
    }
    fun prepareMedia(
        uri: Uri,
        videoPath: String,
        startPositionMs: Long,
        autoLoadSubtitles: Boolean,
        customSubUri: Uri? = null,
        customSubName: String? = null,
        preferDirectFileUri: Boolean = true
    ) {
        if (activeDecoderMode == "VLC") {
            val vlc = libVlc ?: return
            val mp = vlcPlayer ?: return
            val media = if (videoPath.isNotEmpty() && File(videoPath).exists()) {
                Media(vlc, videoPath)
            } else {
                Media(vlc, uri)
            }
            media.setHWDecoderEnabled(true, false)
            media.addOption(":input-fast-seek")
            if (customSubUri != null && customSubUri.scheme == "file" && customSubUri.path != null) {
                media.addOption(":sub-file=${customSubUri.path}")
            }
            mp.media = media
            media.release()
            attachedVlcLayout?.let { attachVlcSurface(it) }
            mp.play()
            if (startPositionMs > 0L) {
                mp.time = startPositionMs
            }
            return
        }

        val player = exoPlayer ?: return
        val subConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()

        if (customSubUri != null) {
            val subIdentifier = customSubName ?: customSubUri.toString()
            val mime = detectSubtitleMimeType(subIdentifier)
            subConfigs.add(
                MediaItem.SubtitleConfiguration.Builder(customSubUri)
                    .setMimeType(mime)
                    .setLanguage("und")
                    .setLabel(customSubName ?: "Selected Subtitle")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
                    .build()
            )
        }

        if (autoLoadSubtitles && videoPath.isNotEmpty()) {
            try {
                val videoFile = File(videoPath)
                val parent = videoFile.parentFile
                val base = videoFile.nameWithoutExtension
                val supportedExts = listOf("srt", "ass", "ssa", "vtt", "ttml", "xml", "dfxp", "sub", "smi", "sami", "stl")
                supportedExts.forEach { ext ->
                    val subFile = File(parent, "$base.$ext")
                    if (subFile.exists() && subFile.canRead()) {
                        subConfigs.add(
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subFile))
                                .setMimeType(detectSubtitleMimeType(subFile.name))
                                .setLanguage("und")
                                .setLabel("External ${ext.uppercase()}")
                                .setSelectionFlags(if (subConfigs.isEmpty()) C.SELECTION_FLAG_DEFAULT else 0)
                                .build()
                        )
                    }
                }
                parent?.listFiles()?.forEach { candidate ->
                    val cName = candidate.name
                    val cExt = candidate.extension.lowercase()
                    if (candidate.isFile && cName.startsWith("$base.", ignoreCase = true) && cExt in supportedExts) {
                        val alreadyAdded = subConfigs.any { it.uri == Uri.fromFile(candidate) }
                        if (!alreadyAdded) {
                            subConfigs.add(
                                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(candidate))
                                    .setMimeType(detectSubtitleMimeType(cName))
                                    .setLanguage("und")
                                    .setLabel(cName.removePrefix("$base."))
                                    .setSelectionFlags(if (subConfigs.isEmpty()) C.SELECTION_FLAG_DEFAULT else 0)
                                    .build()
                            )
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        trackSelector?.let { sel ->
            sel.parameters = sel.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }

        val resolvedMediaUri = if (preferDirectFileUri && videoPath.isNotEmpty()) {
            val localFile = File(videoPath)
            if (localFile.exists() && localFile.canRead()) Uri.fromFile(localFile) else uri
        } else {
            uri
        }

        val mediaItem = MediaItem.Builder()
            .setUri(resolvedMediaUri)
            .setSubtitleConfigurations(subConfigs)
            .build()

        player.setMediaItem(mediaItem)
        if (startPositionMs > 0L) {
            player.seekTo(startPositionMs)
        }
        player.prepare()
        player.playWhenReady = true
    }
    fun seekToPosition(positionMs: Long) {
        if (isVlcActive) {
            vlcPlayer?.time = positionMs.coerceAtLeast(0L)
        } else {
            exoPlayer?.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    fun getCurrentPositionMs(): Long {
        return if (isVlcActive) {
            (vlcPlayer?.time ?: 0L).coerceAtLeast(0L)
        } else {
            (exoPlayer?.currentPosition ?: 0L).coerceAtLeast(0L)
        }
    }

    fun getDurationMs(): Long {
        return if (isVlcActive) {
            val len = vlcPlayer?.length ?: 0L
            if (len > 0L) len else vlcLastKnownDurationMs
        } else {
            exoPlayer?.duration ?: 0L
        }
    }

    fun isCurrentlyPlaying(): Boolean {
        return if (isVlcActive) {
            vlcPlayer?.isPlaying == true || vlcIsPlayingState
        } else {
            exoPlayer?.isPlaying == true
        }
    }

    fun playMedia() {
        if (isVlcActive) {
            vlcPlayer?.play()
        } else {
            exoPlayer?.play()
        }
    }

    fun pauseMedia() {
        if (isVlcActive) {
            vlcPlayer?.pause()
        } else {
            exoPlayer?.pause()
        }
    }

    fun setPlaybackRate(speed: Float) {
        if (isVlcActive) {
            vlcPlayer?.rate = speed
        } else {
            exoPlayer?.setPlaybackSpeed(speed)
        }
    }

    fun applySmoothVolume(volumePercent: Int) {
        if (isVlcActive) {
            vlcPlayer?.volume = volumePercent.coerceIn(0, 200)
            return
        }
        val player = exoPlayer ?: return
        try {
            if (volumePercent <= 100) {
                player.volume = (volumePercent / 100f).coerceIn(0f, 1f)
                loudnessEnhancer?.enabled = false
            } else {
                player.volume = 1.0f
                val sessionId = player.audioSessionId
                if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                    if (loudnessEnhancer == null) {
                        loudnessEnhancer = LoudnessEnhancer(sessionId)
                    }
                    val gainMb = ((volumePercent - 100) * 12).coerceIn(0, 1200)
                    loudnessEnhancer?.setTargetGain(gainMb)
                    loudnessEnhancer?.enabled = true
                }
            }
        } catch (_: Exception) {}
    }

    fun getEqualizerPresets(): List<String> {
        val player = exoPlayer ?: return listOf("Normal", "Bass Boost", "Cinema", "Pop", "Rock", "Vocal")
        return try {
            val sessionId = player.audioSessionId
            if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                if (nativeEqualizer == null) nativeEqualizer = Equalizer(0, sessionId)
                val count = nativeEqualizer!!.numberOfPresets.toInt()
                (0 until count).map { nativeEqualizer!!.getPresetName(it.toShort()) }
            } else {
                listOf("Normal", "Bass Boost", "Cinema", "Pop", "Rock", "Vocal")
            }
        } catch (_: Exception) {
            listOf("Normal", "Bass Boost", "Cinema", "Pop", "Rock", "Vocal")
        }
    }

    fun applyEqualizerPreset(presetIndex: Int) {
        val player = exoPlayer ?: return
        try {
            val sessionId = player.audioSessionId
            if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
            if (nativeEqualizer == null) {
                nativeEqualizer = Equalizer(0, sessionId)
            }
            if (presetIndex < 0) {
                nativeEqualizer?.enabled = false
            } else {
                nativeEqualizer?.usePreset(presetIndex.toShort())
                nativeEqualizer?.enabled = true
            }
        } catch (_: Exception) {}
    }

    fun getAudioTracks(): List<TrackInfoItem> {
        if (isVlcActive) {
            val vp = vlcPlayer ?: return emptyList()
            val curId = vp.audioTrack
            return vp.audioTracks?.mapIndexed { idx, desc ->
                TrackInfoItem(
                    id = "vlc-a-${desc.id}",
                    label = desc.name ?: "Audio track #${idx + 1}",
                    groupIndex = 0,
                    trackIndex = desc.id,
                    isSelected = desc.id == curId
                )
            } ?: emptyList()
        }
        return getTracks(C.TRACK_TYPE_AUDIO)
    }

    fun getSubtitleTracks(): List<TrackInfoItem> {
        if (isVlcActive) {
            val vp = vlcPlayer ?: return emptyList()
            val curId = vp.spuTrack
            return vp.spuTracks?.mapIndexed { idx, desc ->
                TrackInfoItem(
                    id = "vlc-s-${desc.id}",
                    label = desc.name ?: "Subtitle #${idx + 1}",
                    groupIndex = 0,
                    trackIndex = desc.id,
                    isSelected = desc.id == curId
                )
            } ?: emptyList()
        }
        return getTracks(C.TRACK_TYPE_TEXT)
    }

    fun getTracks(trackType: @C.TrackType Int): List<TrackInfoItem> {
        val player = exoPlayer ?: return emptyList()
        val result = mutableListOf<TrackInfoItem>()
        player.currentTracks.groups.forEachIndexed { gIdx, group ->
            if (group.type == trackType) {
                for (tIdx in 0 until group.length) {
                    val format = group.getTrackFormat(tIdx)
                    val label = formatTrackDisplayName(trackType, result.size + 1, format)
                    result.add(
                        TrackInfoItem(
                            id = "$gIdx-$tIdx",
                            label = label,
                            groupIndex = gIdx,
                            trackIndex = tIdx,
                            isSelected = group.isTrackSelected(tIdx)
                        )
                    )
                }
            }
        }
        return result
    }

    fun selectTrack(trackType: @C.TrackType Int, groupIndex: Int, trackIndex: Int) {
        if (isVlcActive) {
            val vp = vlcPlayer ?: return
            if (trackType == C.TRACK_TYPE_AUDIO) vp.audioTrack = trackIndex
            else if (trackType == C.TRACK_TYPE_TEXT) vp.spuTrack = trackIndex
            return
        }
        val player = exoPlayer ?: return
        val selector = trackSelector ?: return
        val groups = player.currentTracks.groups
        if (groupIndex in groups.indices) {
            val targetGroup = groups[groupIndex].mediaTrackGroup
            selector.parameters = selector.buildUponParameters()
                .setTrackTypeDisabled(trackType, false)
                .setOverrideForType(TrackSelectionOverride(targetGroup, trackIndex))
                .build()
        }
    }

    fun disableTrackType(trackType: @C.TrackType Int) {
        if (isVlcActive) {
            val vp = vlcPlayer ?: return
            if (trackType == C.TRACK_TYPE_AUDIO) vp.audioTrack = -1
            else if (trackType == C.TRACK_TYPE_TEXT) vp.spuTrack = -1
            return
        }
        val selector = trackSelector ?: return
        selector.parameters = selector.buildUponParameters()
            .setTrackTypeDisabled(trackType, true)
            .build()
    }

    fun release() {
        try {
            vlcPlayer?.stop()
            if (vlcPlayer?.vlcVout?.areViewsAttached() == true) {
                vlcPlayer?.detachViews()
            }
            vlcPlayer?.release()
            vlcPlayer = null
        } catch (_: Exception) {}
        try {
            libVlc?.release()
            libVlc = null
        } catch (_: Exception) {}
        try {
            nativeEqualizer?.enabled = false
            nativeEqualizer?.release()
            nativeEqualizer = null
        } catch (_: Exception) {}
        try {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        } catch (_: Exception) {}
        try {
            exoPlayer?.stop()
            exoPlayer?.release()
            exoPlayer = null
        } catch (_: Exception) {}
    }
}
