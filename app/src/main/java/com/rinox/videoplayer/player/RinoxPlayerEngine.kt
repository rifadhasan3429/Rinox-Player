package com.rinox.videoplayer.player

import android.app.ActivityManager
import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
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
class RinoxPlayerEngine(context: Context) {

    private val context: Context = context.applicationContext

    var exoPlayer: ExoPlayer? = null
        private set
    private var trackSelector: DefaultTrackSelector? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var nativeEqualizer: Equalizer? = null
    var activeDecoderMode: String = "HW"
        private set
    private var ioRecoveryAttempts: Int = 0
    private var damagedOpeningRecoveryAttempts: Int = 0
    private var pendingDamagedRecoveryTargetMs: Long = C.TIME_UNSET

    private companion object {
        const val MAX_IO_RECOVERY_ATTEMPTS = 3
        const val MAX_DAMAGED_OPENING_ATTEMPTS = 4
        const val DAMAGED_OPENING_STEP_MS = 5_000L
        const val DAMAGED_OPENING_WINDOW_MS = 30_000L
    }

    fun resetIoRecoveryCount() {
        ioRecoveryAttempts = 0
    }

    fun resetRecoveryState() {
        ioRecoveryAttempts = 0
        damagedOpeningRecoveryAttempts = 0
        pendingDamagedRecoveryTargetMs = C.TIME_UNSET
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
        fun buildPlayer(
        decoderMode: String,
        smoothPerformanceMode: Boolean = false,
        onErrorFallback: (String) -> Unit,
        onIoGlitchRecover: (Long) -> Unit,
        onFatalError: (String) -> Unit,
        onVideoEnded: () -> Unit,
        onTracksChanged: () -> Unit,
        pauseOnHeadphoneUnplug: Boolean = true,
        knownDurationMs: Long = C.TIME_UNSET,
        onDamagedOpeningSkipped: (Long) -> Unit = {}
    ): ExoPlayer {
        release()
        activeDecoderMode = decoderMode

        val extMode = when (decoderMode) {
            "SW" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            "HW+" -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            else -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }

        val renderersFactory = NextRenderersFactory(context)
            .setExtensionRendererMode(extMode)
            .setEnableDecoderFallback(true)
            .setAllowedVideoJoiningTimeMs(5000L)

        val lowRam = isLowMemoryDevice()
        val minBufMs = if (lowRam) 8_000 else 15_000
        val maxBufMs = if (lowRam) 25_000 else 50_000
        val playbackStartMs = if (smoothPerformanceMode) 1_000 else 650
        val rebufferMs = if (smoothPerformanceMode) 2_000 else 1_400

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
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val isIoError = error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT

                if (isIoError) {
                    if (ioRecoveryAttempts < MAX_IO_RECOVERY_ATTEMPTS) {
                        ioRecoveryAttempts += 1
                        val resumePos = player.currentPosition.coerceAtLeast(0L)
                        onIoGlitchRecover(resumePos)
                    } else {
                        onFatalError(buildFriendlyCodecError(error, player.videoFormat, player.audioFormat))
                    }
                    return
                }

                val isMalformedContainer =
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                if (isMalformedContainer && tryRecoverDamagedOpening(player, knownDurationMs)) {
                    return
                }

                val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED

                if (isDecoderError) {
                    when (activeDecoderMode) {
                        "HW" -> onErrorFallback("HW+")
                        "HW+" -> onErrorFallback("SW")
                        else -> {
                            if (!tryRecoverDamagedOpening(player, knownDurationMs)) {
                                onFatalError(buildFriendlyCodecError(error, player.videoFormat, player.audioFormat))
                            }
                        }
                    }
                    return
                }

                onFatalError(buildFriendlyCodecError(error, player.videoFormat, player.audioFormat))
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val recoveryTarget = pendingDamagedRecoveryTargetMs
                    if (recoveryTarget != C.TIME_UNSET) {
                        pendingDamagedRecoveryTargetMs = C.TIME_UNSET
                        player.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
                        val actualPosition = player.currentPosition.coerceAtLeast(0L)
                        if (actualPosition >= recoveryTarget) {
                            onDamagedOpeningSkipped(actualPosition)
                        }
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    onVideoEnded()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                onTracksChanged()
            }
        })

        exoPlayer = player
        return player
        }
        private fun tryRecoverDamagedOpening(
        player: ExoPlayer,
        knownDurationMs: Long
    ): Boolean {
        if (knownDurationMs <= 0L || damagedOpeningRecoveryAttempts >= MAX_DAMAGED_OPENING_ATTEMPTS) {
            return false
        }

        val currentPosition = player.currentPosition.coerceAtLeast(0L)
        if (currentPosition > DAMAGED_OPENING_WINDOW_MS) return false

        val nextAttempt = damagedOpeningRecoveryAttempts + 1
        val targetPosition = maxOf(
            currentPosition + DAMAGED_OPENING_STEP_MS,
            nextAttempt * DAMAGED_OPENING_STEP_MS
        )
        if (targetPosition >= knownDurationMs - 1_000L) return false

        damagedOpeningRecoveryAttempts = nextAttempt
        pendingDamagedRecoveryTargetMs = targetPosition

        return try {
            // Seek forward to the next sync sample instead of seeking back into the damaged opening.
            player.setSeekParameters(SeekParameters.NEXT_SYNC)
            player.seekTo(targetPosition)
            player.prepare()
            player.playWhenReady = true
            true
        } catch (_: Exception) {
            pendingDamagedRecoveryTargetMs = C.TIME_UNSET
            try {
                player.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
            } catch (_: Exception) {}
            false
        }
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
        if (startPositionMs > 0L) {            player.seekTo(startPositionMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    fun applySmoothVolume(volumePercent: Int) {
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

    fun getAudioTracks(): List<TrackInfoItem> = getTracks(C.TRACK_TYPE_AUDIO)

    fun getSubtitleTracks(): List<TrackInfoItem> = getTracks(C.TRACK_TYPE_TEXT)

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
        val selector = trackSelector ?: return
        selector.parameters = selector.buildUponParameters()
            .setTrackTypeDisabled(trackType, true)
            .build()
    }

    fun release() {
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
