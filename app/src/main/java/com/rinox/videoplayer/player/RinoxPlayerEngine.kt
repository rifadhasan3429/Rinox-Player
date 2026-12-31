package com.rinox.videoplayer.player

import android.app.ActivityManager
import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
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
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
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
class RinoxPlayerEngine(private val context: Context) {

    var exoPlayer: ExoPlayer? = null
        private set
    private var trackSelector: DefaultTrackSelector? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var nativeEqualizer: Equalizer? = null
    var activeDecoderMode: String = "HW"
        private set
    private var ioRecoveryAttempts: Int = 0
    private var glitchAnchorPosMs: Long = -1L
    private var lastRecoveredAtMs: Long = 0L
    private val corruptSkipOffsetsMs = longArrayOf(
        1_000L, 2_000L, 3_000L, 4_000L, 5_000L, 6_000L, 7_000L, 8_000L, 9_000L, 10_000L,
        30_000L, 40_000L, 50_000L, 60_000L, 70_000L, 80_000L, 90_000L, 100_000L, 110_000L, 120_000L,
        130_000L, 140_000L, 150_000L, 160_000L, 170_000L, 180_000L, 190_000L, 200_000L, 210_000L, 220_000L,
        230_000L, 240_000L, 250_000L, 260_000L, 270_000L, 280_000L, 290_000L, 300_000L, 310_000L, 320_000L,
        330_000L, 340_000L, 350_000L, 360_000L, 370_000L, 380_000L, 390_000L, 400_000L, 410_000L, 420_000L,
        430_000L, 440_000L, 450_000L, 460_000L, 470_000L, 480_000L, 490_000L, 500_000L, 510_000L, 520_000L,
        530_000L, 540_000L, 550_000L, 560_000L, 570_000L, 580_000L, 590_000L, 600_000L, 610_000L, 620_000L,
        630_000L, 640_000L, 650_000L, 660_000L, 670_000L, 680_000L, 690_000L, 700_000L, 710_000L, 720_000L,
        730_000L, 740_000L, 750_000L, 760_000L, 770_000L, 780_000L, 790_000L, 800_000L, 810_000L, 820_000L,
        830_000L, 840_000L, 850_000L, 860_000L, 870_000L, 880_000L, 890_000L, 900_000L, 910_000L, 920_000L,
        930_000L, 940_000L, 950_000L, 960_000L, 970_000L, 980_000L, 990_000L, 1_000_000L, 1_010_000L, 1_020_000L,
        1_030_000L, 1_040_000L, 1_050_000L, 1_060_000L, 1_070_000L, 1_080_000L, 1_090_000L, 1_100_000L, 1_110_000L, 1_120_000L,
        1_130_000L, 1_140_000L, 1_150_000L, 1_160_000L, 1_170_000L, 1_180_000L, 1_190_000L, 1_200_000L, 1_210_000L, 1_220_000L,
        1_230_000L, 1_240_000L, 1_250_000L, 1_260_000L, 1_270_000L, 1_280_000L, 1_290_000L, 1_300_000L, 1_310_000L, 1_320_000L,
        1_330_000L, 1_340_000L, 1_350_000L, 1_360_000L, 1_370_000L, 1_380_000L, 1_390_000L, 1_400_000L, 1_410_000L, 1_420_000L,
        1_430_000L, 1_440_000L, 1_450_000L, 1_460_000L, 1_470_000L, 1_480_000L, 1_490_000L, 1_500_000L, 1_510_000L, 1_520_000L,
        1_530_000L, 1_540_000L, 1_550_000L, 1_560_000L, 1_570_000L, 1_580_000L, 1_590_000L, 1_600_000L, 1_610_000L, 1_620_000L,
        1_630_000L, 1_640_000L, 1_650_000L, 1_660_000L, 1_670_000L, 1_680_000L, 1_690_000L, 1_700_000L, 1_710_000L, 1_720_000L,
        1_730_000L, 1_740_000L, 1_750_000L, 1_760_000L, 1_770_000L, 1_780_000L, 1_790_000L, 1_800_000L
    )
    private var openingSkipAttemptIndex: Int = 0
    private val openingSkipProbesMs = longArrayOf(3_000L, 6_000L, 10_000L, 15_000L)

    fun resetRecoveryState() {
        ioRecoveryAttempts = 0
        glitchAnchorPosMs = -1L
        lastRecoveredAtMs = 0L
        openingSkipAttemptIndex = 0
    }

    /** Called immediately before an intentional user seek. Keeps stale corruption
     * recovery state from influencing the next normal seek or later I/O error.
     */
    fun markSeekStart() {
        ioRecoveryAttempts = 0
        glitchAnchorPosMs = -1L
        lastRecoveredAtMs = 0L
        exoPlayer?.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
    }

    /** Reuses the already assigned MediaItem after a recoverable playback error.
     * Avoids rebuilding the media source and rescanning subtitle configurations.
     */
    fun recoverFromIoGlitch(positionMs: Long) {
        val player = exoPlayer ?: return
        try {
            player.setSeekParameters(SeekParameters.NEXT_SYNC)
            player.seekTo(positionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = true
            Log.w("RinoxSeekTrace", "recovery re-prepare same media at=${positionMs.coerceAtLeast(0L)}")
        } catch (e: Exception) {
            Log.e("RinoxSeekTrace", "same-media recovery failed", e)
        }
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
            .forceEnableMediaCodecAsynchronousQueueing()
            .setAllowedVideoJoiningTimeMs(50L)

        val lowRam = isLowMemoryDevice()
        val minBufMs = if (lowRam) 6_000 else 10_000
        val maxBufMs = if (lowRam) 22_000 else 40_000
        val playbackStartMs = if (smoothPerformanceMode) 500 else 300
        val rebufferMs = 100

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBufMs, maxBufMs, playbackStartMs, rebufferMs)
            .setBackBuffer(15_000, true)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        val mediaSourceFactory = DefaultMediaSourceFactory(context, extractorsFactory)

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
            .setMediaSourceFactory(mediaSourceFactory)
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
                    Log.d(
                        "RinoxSeekTrace",
                        "seek complete old=${oldPosition.positionMs} new=${newPosition.positionMs} state=${player.playbackState} isPlaying=${player.isPlaying}"
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.d(
                    "RinoxSeekTrace",
                    "playbackState=$playbackState position=${player.currentPosition} isPlaying=${player.isPlaying} playWhenReady=${player.playWhenReady}"
                )
                if (playbackState == Player.STATE_READY) {
                    if (ioRecoveryAttempts > 0) {
                        lastRecoveredAtMs = SystemClock.elapsedRealtime()
                    }
                    player.setSeekParameters(SeekParameters.PREVIOUS_SYNC)
                } else if (playbackState == Player.STATE_ENDED) {
                    onVideoEnded()
                }
            }

            override fun onIsLoadingChanged(isLoading: Boolean) {
                Log.d(
                    "RinoxSeekTrace",
                    "isLoading=$isLoading state=${player.playbackState} position=${player.currentPosition}"
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                val curPos = player.currentPosition.coerceAtLeast(0L)
                val effectiveDur = if (player.duration > 0L) player.duration else knownDurationMs
                val now = SystemClock.elapsedRealtime()

                if (ioRecoveryAttempts > 0 && lastRecoveredAtMs > 0L && (now - lastRecoveredAtMs) > 3_000L) {
                    ioRecoveryAttempts = 0
                    glitchAnchorPosMs = -1L
                    lastRecoveredAtMs = 0L
                }

                val isOpeningCorruptCandidate = curPos < 15_000L && glitchAnchorPosMs < 0L && effectiveDur > 20_000L && (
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

                val isRecoverableMidStreamError =
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                        (curPos > 15_000L && error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED)

                if (isRecoverableMidStreamError && ioRecoveryAttempts < corruptSkipOffsetsMs.size) {
                    if (glitchAnchorPosMs < 0L) {
                        glitchAnchorPosMs = curPos
                    }
                    val skipOffset = corruptSkipOffsetsMs[ioRecoveryAttempts]
                    ioRecoveryAttempts += 1
                    val nextTargetPos = glitchAnchorPosMs + skipOffset

                    if (effectiveDur > 15_000L && nextTargetPos >= (effectiveDur - 10_000L)) {
                        resetRecoveryState()
                        onVideoEnded()
                        return
                    }

                    player.setSeekParameters(SeekParameters.NEXT_SYNC)
                    onIoGlitchRecover(nextTargetPos)
                    return
                }

                resetRecoveryState()
                when (activeDecoderMode) {
                    "HW" -> onErrorFallback("HW+")
                    "HW+" -> onErrorFallback("SW")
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

