package com.rinox.videoplayer.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Rational
import android.util.TypedValue
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.rinox.videoplayer.data.AppSettings
import com.rinox.videoplayer.data.SettingsManager
import com.rinox.videoplayer.data.VideoItem
import com.rinox.videoplayer.player.BackgroundAudioService
import com.rinox.videoplayer.player.OnlineSubtitleEngine
import com.rinox.videoplayer.player.OnlineSubtitleItem
import com.rinox.videoplayer.player.RinoxPlayerEngine
import com.rinox.videoplayer.player.TrackInfoItem
import com.rinox.videoplayer.player.VideoIdentity
import com.rinox.videoplayer.ui.theme.DarkCard
import com.rinox.videoplayer.ui.theme.RinoxBlue
import com.rinox.videoplayer.ui.theme.RinoxCyan
import com.rinox.videoplayer.utils.FormatUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlayerRightSheet {
    NONE, MAIN_MENU, AUDIO, SUBTITLES, SUB_STYLE, SPEED, SLEEP, EQUALIZER
}

private enum class ActiveEdgeHud {
    NONE, VOLUME, BRIGHTNESS
}

private fun createAmoledVividPaint(): Paint {
    val satMatrix = ColorMatrix().apply { setSaturation(1.28f) }
    val contrast = 1.10f
    val translate = (-0.5f * contrast + 0.5f) * 255f
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.postConcat(contrastMatrix)
    return Paint().apply {
        colorFilter = ColorMatrixColorFilter(satMatrix)
    }
}
@OptIn(UnstableApi::class)
@Composable
private fun IsolatedVideoSurfaceLayer(
    boundPlayer: ExoPlayer?,
    boundAspect: Float,
    boundResizeMode: Int,
    zoomScaleState: State<Float>,
    panXState: State<Float>,
    panYState: State<Float>,
    vividColorEnabled: Boolean,
    isSurfaceDetachedForBg: Boolean,
    onSurfaceReady: (SurfaceView) -> Unit
) {
    val vividPaint = remember { createAmoledVividPaint() }

    if (vividColorEnabled) {
        AndroidView(
            factory = { ctx ->
                val aspectFrame = AspectRatioFrameLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.Gravity.CENTER
                    )
                    setAspectRatio(boundAspect)
                    resizeMode = boundResizeMode
                }
                val textureView = TextureView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isOpaque = true
                    setLayerType(View.LAYER_TYPE_HARDWARE, vividPaint)
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            if (!isSurfaceDetachedForBg) {
                                boundPlayer?.setVideoTextureView(this@apply)
                            }
                        }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            boundPlayer?.clearVideoTextureView(this@apply)
                            return true
                        }
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
                aspectFrame.addView(textureView)
                aspectFrame
            },

            update = { aspectFrame ->
                aspectFrame.setAspectRatio(boundAspect)
                aspectFrame.resizeMode = boundResizeMode
                val tv = aspectFrame.getChildAt(0) as? TextureView
                if (tv != null) {
                    tv.setLayerType(View.LAYER_TYPE_HARDWARE, vividPaint)
                    if (boundPlayer != null && !isSurfaceDetachedForBg) {
                        if (aspectFrame.getTag(Int.MAX_VALUE) !== boundPlayer) {
                            boundPlayer.setVideoTextureView(tv)
                            aspectFrame.setTag(Int.MAX_VALUE, boundPlayer)
                        }
                    } else if (isSurfaceDetachedForBg) {
                        aspectFrame.setTag(Int.MAX_VALUE, null)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = zoomScaleState.value
                    scaleX = s
                    scaleY = s
                    translationX = panXState.value
                    translationY = panYState.value
                }
        )
    } else {
        AndroidView(
            factory = { ctx ->
                val aspectFrame = AspectRatioFrameLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.Gravity.CENTER
                    )
                    setAspectRatio(boundAspect)
                    resizeMode = boundResizeMode
                }
                val surfaceView = SurfaceView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setZOrderOnTop(false)
                    setZOrderMediaOverlay(false)
                }
                onSurfaceReady(surfaceView)
                aspectFrame.addView(surfaceView)
                aspectFrame
            },
            update = { aspectFrame ->
                aspectFrame.setAspectRatio(boundAspect)
                aspectFrame.resizeMode = boundResizeMode
                val sv = aspectFrame.getChildAt(0) as? SurfaceView
                if (sv != null) {
                    onSurfaceReady(sv)
                    if (boundPlayer != null && !isSurfaceDetachedForBg) {
                        if (aspectFrame.getTag(Int.MAX_VALUE) !== boundPlayer) {
                            boundPlayer.setVideoSurfaceView(sv)
                            aspectFrame.setTag(Int.MAX_VALUE, boundPlayer)
                        }
                    } else if (isSurfaceDetachedForBg) {
                        aspectFrame.setTag(Int.MAX_VALUE, null)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = zoomScaleState.value
                    scaleX = s
                    scaleY = s
                    translationX = panXState.value
                    translationY = panYState.value
                }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun IsolatedSubtitleLayer(
    boundPlayer: ExoPlayer?,
    dynamicSubSizeSp: Float,
    subTextColorIndex: Int,
    subBgOpacity: Float,
    subEdgeStyle: Int,
    subBottomPaddingFraction: Float,
    controlsOverlayActive: Boolean,
    subEmbeddedStylesEnabled: Boolean,
    subOffsetX: Float,
    subOffsetY: Float
) {
    val subColorInt = when (subTextColorIndex) {
        1 -> AndroidColor.YELLOW
        2 -> AndroidColor.CYAN
        3 -> AndroidColor.GREEN
        4 -> AndroidColor.MAGENTA
        else -> AndroidColor.WHITE
    }
    val subBgColorInt = AndroidColor.argb((subBgOpacity * 255).roundToInt().coerceIn(0, 255), 0, 0, 0)
    val subEdgeType = when (subEdgeStyle) {
        0 -> CaptionStyleCompat.EDGE_TYPE_NONE
        2 -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        else -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
    }
    val effectiveSubPadding = if (controlsOverlayActive) {
        (subBottomPaddingFraction + 0.18f).coerceAtMost(0.55f)
    } else {
        subBottomPaddingFraction
    }

    AndroidView(
        factory = { ctx ->
            SubtitleView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setViewType(SubtitleView.VIEW_TYPE_CANVAS)
                visibility = View.GONE
                setApplyEmbeddedStyles(subEmbeddedStylesEnabled)
                setApplyEmbeddedFontSizes(subEmbeddedStylesEnabled)
                setBottomPaddingFraction(effectiveSubPadding)
                setStyle(
                    CaptionStyleCompat(
                        subColorInt,
                        subBgColorInt,
                        AndroidColor.TRANSPARENT,
                        subEdgeType,
                        AndroidColor.BLACK,
                        null
                    )
                )
                setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, dynamicSubSizeSp)
            }
        },
        update = { subtitleView ->
            subtitleView.setApplyEmbeddedStyles(subEmbeddedStylesEnabled)
            subtitleView.setApplyEmbeddedFontSizes(subEmbeddedStylesEnabled)
            subtitleView.setBottomPaddingFraction(effectiveSubPadding)
            subtitleView.setStyle(
                CaptionStyleCompat(
                    subColorInt,
                    subBgColorInt,
                    AndroidColor.TRANSPARENT,
                    subEdgeType,
                    AndroidColor.BLACK,
                    null
                )
            )
            subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, dynamicSubSizeSp)
            if (boundPlayer != null && subtitleView.getTag(Int.MAX_VALUE) !== boundPlayer) {
                boundPlayer.addListener(object : Player.Listener {
                    override fun onCues(cueGroup: CueGroup) {
                        subtitleView.setCues(cueGroup.cues)
                        subtitleView.visibility = if (cueGroup.cues.isEmpty()) View.GONE else View.VISIBLE
                    }
                })
                val initialCues = boundPlayer.currentCues.cues
                subtitleView.setCues(initialCues)
                subtitleView.visibility = if (initialCues.isEmpty()) View.GONE else View.VISIBLE
                subtitleView.setTag(Int.MAX_VALUE, boundPlayer)
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = subOffsetX
                translationY = subOffsetY
            }
    )
}
@Composable
private fun BoxScope.IsolatedEdgeHudLayer(
    activeEdgeHudState: State<ActiveEdgeHud>,
    edgeHudVisibleState: State<Boolean>,
    smoothVolumeState: State<Float>,
    smoothBrightnessState: State<Float>,
    isMuted: Boolean,
    isInPipMode: Boolean
) {
    val activeHud = activeEdgeHudState.value
    val visible = edgeHudVisibleState.value
    val vol = smoothVolumeState.value
    val bright = smoothBrightnessState.value

    AnimatedVisibility(
        visible = visible && activeHud == ActiveEdgeHud.VOLUME && !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 18.dp)
    ) {
        VerticalEdgeSliderHud(
            icon = if (isMuted || vol <= 0.5f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            valuePercent = if (isMuted) 0f else vol,
            maxPercent = 200f,
            accentColor = RinoxCyan
        )
    }

    AnimatedVisibility(
        visible = visible && activeHud == ActiveEdgeHud.BRIGHTNESS && !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 18.dp)
    ) {
        VerticalEdgeSliderHud(
            icon = Icons.Rounded.BrightnessHigh,
            valuePercent = bright,
            maxPercent = 100f,
            accentColor = Color(0xFFFFD54F)
        )
    }
}
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    playlist: List<VideoItem>,
    initialIndex: Int,
    settings: AppSettings,
    settingsManager: SettingsManager,
    accentColor: Color,
    isInPipMode: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val playerStatePrefs = remember { context.getSharedPreferences("rinox_player_persist_v1", Context.MODE_PRIVATE) }
    val feedbackState = rememberPlayerFeedbackState()

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (playlist.size - 1).coerceAtLeast(0))) }
    val currentVideo = playlist.getOrNull(currentIndex) ?: return
    val videoKey = remember(currentVideo.path) { currentVideo.path.hashCode().toString() }

    val engine = remember { RinoxPlayerEngine(context) }
    var activePlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var surfaceViewRef by remember { mutableStateOf<SurfaceView?>(null) }
    var isSurfaceDetachedForBg by remember { mutableStateOf(false) }
    var decoderMode by remember { mutableStateOf(settings.defaultDecoder) }
    var isPlaying by remember { mutableStateOf(true) }
    val currentPosState = remember { mutableLongStateOf(0L) }
    val durationState = remember { mutableLongStateOf(currentVideo.durationMs.coerceAtLeast(1L)) }
    var controlsVisible by remember { mutableStateOf(true) }
    var quickRowExpanded by remember { mutableStateOf(false) }
    var activeRightSheet by remember { mutableStateOf(PlayerRightSheet.NONE) }
    var showInAppSubBrowser by remember { mutableStateOf(false) }
    var showOnlineSubDialog by remember { mutableStateOf(false) }
    var onlineSubResults by remember { mutableStateOf<List<OnlineSubtitleItem>?>(null) }
    var showAiTranslateDialog by remember { mutableStateOf(false) }
    var isTranslatingSub by remember { mutableStateOf(false) }
    var translateProgressPct by remember { mutableIntStateOf(0) }
    var isAiPillMinimized by remember { mutableStateOf(false) }
    var aiPillOffsetX by remember { mutableFloatStateOf(0f) }
    var aiPillOffsetY by remember { mutableFloatStateOf(0f) }
    var activeLocalSubFile by remember { mutableStateOf<File?>(null) }
    var isLocked by remember { mutableStateOf(false) }
    var lockIconVisible by remember { mutableStateOf(false) }
    var backgroundPlayEnabled by remember { mutableStateOf(playerStatePrefs.getBoolean("bg_play", false)) }
    var vividColorEnabled by remember { mutableStateOf(playerStatePrefs.getBoolean("vivid_color", true)) }
    var nightModeEnabled by remember { mutableStateOf(playerStatePrefs.getBoolean("night_mode", false)) }
    var playerDarkMode by remember { mutableStateOf(playerStatePrefs.getBoolean("player_dark_mode", false)) }
    var shuffleEnabled by remember { mutableStateOf(playerStatePrefs.getBoolean("shuffle", false)) }
    var playbackSpeed by remember { mutableFloatStateOf(playerStatePrefs.getFloat("speed", 1.0f).coerceIn(0.25f, 4.0f)) }
    var is2xHolding by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var loopMode by remember { mutableIntStateOf(playerStatePrefs.getInt("loop_mode", 0)) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepRemainingSec by remember { mutableIntStateOf(0) }

    var abPointAMs by remember { mutableLongStateOf(-1L) }
    var abPointBMs by remember { mutableLongStateOf(-1L) }

    var resumeBannerPosMs by remember { mutableLongStateOf(0L) }
    var showResumeBanner by remember { mutableStateOf(false) }

    var seekBarFlat by remember { mutableStateOf(playerStatePrefs.getBoolean("seek_flat", false)) }
    var showRemainingTime by remember { mutableStateOf(playerStatePrefs.getBoolean("show_rem", true)) }

    var playbackErrorMessage by remember { mutableStateOf<String?>(null) }
    var videoAspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var isFullDisplayOverscan by remember { mutableStateOf(false) }
    var preOverscanAspectIndex by remember { mutableIntStateOf(0) }
    var preOverscanZoom by remember { mutableFloatStateOf(1f) }
    var preOverscanPanX by remember { mutableFloatStateOf(0f) }
    var preOverscanPanY by remember { mutableFloatStateOf(0f) }

    var customSubUri by remember { mutableStateOf<Uri?>(null) }
    var customSubName by remember { mutableStateOf<String?>(null) }
    var dynamicSubSizeSp by remember { mutableFloatStateOf(playerStatePrefs.getFloat("sub_size", settings.subFontSize.toFloat()).coerceIn(10f, 54f)) }
    var subTextColorIndex by remember { mutableIntStateOf(playerStatePrefs.getInt("sub_color", 0)) }
    var subBgOpacity by remember { mutableFloatStateOf(playerStatePrefs.getFloat("sub_bg", 0.45f)) }
    var subEdgeStyle by remember { mutableIntStateOf(playerStatePrefs.getInt("sub_edge", 1)) }
    var subBottomPaddingFraction by remember { mutableFloatStateOf(playerStatePrefs.getFloat("sub_pad", 0.08f)) }
    var subEmbeddedStylesEnabled by remember { mutableStateOf(playerStatePrefs.getBoolean("sub_embed", false)) }
    var subSyncOffsetMs by remember { mutableLongStateOf(0L) }
    var audioSyncOffsetMs by remember { mutableLongStateOf(0L) }
    var subOffsetX by remember { mutableFloatStateOf(playerStatePrefs.getFloat("sub_ox_$videoKey", 0f)) }
    var subOffsetY by remember { mutableFloatStateOf(playerStatePrefs.getFloat("sub_oy_$videoKey", 0f)) }
    var subtitlesDisabled by remember { mutableStateOf(playerStatePrefs.getBoolean("sub_off_$videoKey", false)) }
    var audioDisabled by remember { mutableStateOf(playerStatePrefs.getBoolean("aud_off_$videoKey", false)) }
    val subPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            try {
                val cachedCopy = File(context.cacheDir, "picked_sub_${System.currentTimeMillis()}.srt")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    cachedCopy.outputStream().use { output -> input.copyTo(output) }
                }
                if (cachedCopy.exists() && cachedCopy.length() > 10L) {
                    activeLocalSubFile = cachedCopy
                }
            } catch (_: Exception) {}
            customSubUri = uri
            customSubName = uri.lastPathSegment ?: "External Subtitle"
            subtitlesDisabled = false
            playerStatePrefs.edit().putBoolean("sub_off_$videoKey", false).apply()
            val resumeAt = activePlayer?.currentPosition ?: currentPosState.longValue
            engine.prepareMedia(currentVideo.uri, currentVideo.path, resumeAt, true, customSubUri, customSubName)
            feedbackState.show("Subtitle Loaded: $customSubName", Icons.Rounded.Subtitles)
        }
    }

    val aspectModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Stretch",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Crop",
        AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to "100%"
    )
    var aspectIndex by remember { mutableIntStateOf(playerStatePrefs.getInt("aspect_$videoKey", 0).coerceIn(0, 3)) }

    val zoomScaleState = remember { mutableFloatStateOf(playerStatePrefs.getFloat("zoom_$videoKey", 1f).coerceIn(0.5f, 4.0f)) }
    val panXState = remember { mutableFloatStateOf(playerStatePrefs.getFloat("panx_$videoKey", 0f)) }
    val panYState = remember { mutableFloatStateOf(playerStatePrefs.getFloat("pany_$videoKey", 0f)) }
    var liveFps by remember { mutableIntStateOf((currentVideo.fps?.roundToInt() ?: 30).coerceAtLeast(24)) }

    LaunchedEffect(isFullDisplayOverscan, viewportSize, videoAspectRatio) {
        if (isFullDisplayOverscan && viewportSize.width > 0 && viewportSize.height > 0 && videoAspectRatio > 0.05f) {
            val vw = viewportSize.width.toFloat()
            val vh = viewportSize.height.toFloat()
            val screenAspect = vw / vh
            val coverRatio = if (videoAspectRatio > screenAspect) {
                videoAspectRatio / screenAspect
            } else {
                screenAspect / videoAspectRatio
            }
            aspectIndex = 0
            zoomScaleState.floatValue = (coverRatio * 1.02f).coerceIn(1.02f, 4.0f)
            panXState.floatValue = 0f
            panYState.floatValue = 0f
        }
    }
    LaunchedEffect(
        videoKey, aspectIndex, zoomScaleState.floatValue, panXState.floatValue, panYState.floatValue,
        subtitlesDisabled, audioDisabled, subOffsetX, subOffsetY,
        playbackSpeed, vividColorEnabled, nightModeEnabled, playerDarkMode, backgroundPlayEnabled,
        shuffleEnabled, loopMode, seekBarFlat, showRemainingTime,
        dynamicSubSizeSp, subTextColorIndex, subBgOpacity, subEdgeStyle, subBottomPaddingFraction, subEmbeddedStylesEnabled
    ) {
        delay(300L)
        playerStatePrefs.edit()
            .putInt("aspect_$videoKey", aspectIndex)
            .putFloat("zoom_$videoKey", zoomScaleState.floatValue)
            .putFloat("panx_$videoKey", panXState.floatValue)
            .putFloat("pany_$videoKey", panYState.floatValue)
            .putBoolean("sub_off_$videoKey", subtitlesDisabled)
            .putBoolean("aud_off_$videoKey", audioDisabled)
            .putFloat("sub_ox_$videoKey", subOffsetX)
            .putFloat("sub_oy_$videoKey", subOffsetY)
            .putFloat("speed", playbackSpeed)
            .putBoolean("vivid_color", vividColorEnabled)
            .putBoolean("night_mode", nightModeEnabled)
            .putBoolean("player_dark_mode", playerDarkMode)
            .putBoolean("bg_play", backgroundPlayEnabled)
            .putBoolean("shuffle", shuffleEnabled)
            .putInt("loop_mode", loopMode)
            .putBoolean("seek_flat", seekBarFlat)
            .putBoolean("show_rem", showRemainingTime)
            .putFloat("sub_size", dynamicSubSizeSp)
            .putInt("sub_color", subTextColorIndex)
            .putFloat("sub_bg", subBgOpacity)
            .putInt("sub_edge", subEdgeStyle)
            .putFloat("sub_pad", subBottomPaddingFraction)
            .putBoolean("sub_embed", subEmbeddedStylesEnabled)
            .apply()
    }

    var accumulatedSeekSec by remember { mutableIntStateOf(0) }
    var lastTapTimestamp by remember { mutableLongStateOf(0L) }
    var hudText by remember { mutableStateOf<String?>(null) }
    var isTapSeekHud by remember { mutableStateOf(false) }

    val activeEdgeHudState = remember { mutableStateOf(ActiveEdgeHud.NONE) }
    val edgeHudVisibleState = remember { mutableStateOf(false) }
    var isEdgeDragging by remember { mutableStateOf(false) }
    var edgeHudDismissTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(edgeHudDismissTrigger, isEdgeDragging) {
        if (!isEdgeDragging && edgeHudDismissTrigger > 0) {
            edgeHudVisibleState.value = true
            delay(1500L)
            edgeHudVisibleState.value = false
            delay(220L)
            if (!edgeHudVisibleState.value) {
                activeEdgeHudState.value = ActiveEdgeHud.NONE
            }
        }
    }

    var zoomHudText by remember { mutableStateOf<String?>(null) }
    var zoomHudVisible by remember { mutableStateOf(false) }
    var zoomHudTriggerId by remember { mutableIntStateOf(0) }

    LaunchedEffect(zoomHudTriggerId) {
        if (zoomHudTriggerId > 0) {
            zoomHudVisible = true
            delay(1600L)
            zoomHudVisible = false
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val smoothVolumeState = remember {
        mutableFloatStateOf(((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f) / maxSystemVol).coerceIn(0f, 100f))
    }
    val smoothBrightnessState = remember {
        val savedPct = settingsManager.getSavedPlayerBrightness()
        val initialPct = if (savedPct in 1f..100f) {
            savedPct
        } else {
            val sysVal = try {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            } catch (_: Exception) {
                128
            }
            ((sysVal / 255f) * 100f).coerceIn(1f, 100f)
        }
        mutableFloatStateOf(initialPct)
    }

    var selectedEqPreset by remember { mutableIntStateOf(-1) }
    var audioTracks by remember { mutableStateOf<List<TrackInfoItem>>(emptyList()) }
    var subTracks by remember { mutableStateOf<List<TrackInfoItem>>(emptyList()) }
    fun isHeadsetConnected(): Boolean {
        return try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
            }
        } catch (_: Exception) {
            false
        }
    }

    DisposableEffect(settings.autoHeadphonePlay, settings.pauseOnUnplug) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (settings.autoHeadphonePlay && isHeadsetConnected()) {
                    backgroundPlayEnabled = true
                    feedbackState.show("Headphone Connected: Background Mode Ready", Icons.Rounded.Headphones)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                if (!isHeadsetConnected() && settings.pauseOnUnplug) {
                    activePlayer?.pause()
                    isPlaying = false
                    feedbackState.show("Headphone Disconnected: Paused", Icons.Rounded.Headphones)
                }
            }
        }
        runCatching { audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        onDispose {
            runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        }
    }

    fun restoreSystemWindowState() {
        val window = activity?.window ?: return
        try {
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.colorMode = ActivityInfo.COLOR_MODE_DEFAULT
            }
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = !settings.isDarkTheme
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } catch (_: Exception) {}
    }
    fun exitPlayerCleanly() {
        isSurfaceDetachedForBg = false
        restoreSystemWindowState()
        BackgroundAudioService.stop(context)
        activePlayer = null
        engine.release()
        onClose()
    }

    fun findMatchingExternalSubFile(): File? {
        activeLocalSubFile?.let { if (it.exists() && it.canRead()) return it }
        if (currentVideo.path.isEmpty()) return null
        return try {
            val videoFile = File(currentVideo.path)
            val parent = videoFile.parentFile ?: return null
            val base = videoFile.nameWithoutExtension
            val exts = listOf("srt", "vtt", "ass", "ssa")
            exts.firstNotNullOfOrNull { ext ->
                val f = File(parent, "$base.$ext")
                if (f.exists() && f.canRead()) f else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun captureScreenshot() {
        val sv = surfaceViewRef
        if (sv == null || sv.width <= 0 || sv.height <= 0 || !sv.holder.surface.isValid) {
            feedbackState.show("Unable to capture frame", Icons.Rounded.ErrorOutline, error = true)
            return
        }
        try {
            val bmp = Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(sv, bmp, { copyResult ->
                if (copyResult == PixelCopy.SUCCESS) {
                    try {
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "RinoxPlayer")
                        if (!dir.exists()) dir.mkdirs()
                        val file = File(dir, "Rinox_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(file).use { out ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
                        }
                        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                        feedbackState.show("Screenshot saved to Pictures/RinoxPlayer", Icons.Rounded.CameraAlt)
                    } catch (_: Exception) {
                        feedbackState.show("Screenshot save failed", Icons.Rounded.ErrorOutline, error = true)
                    }
                } else {
                    feedbackState.show("Unable to capture frame", Icons.Rounded.ErrorOutline, error = true)
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            feedbackState.show("Screenshot failed", Icons.Rounded.ErrorOutline, error = true)
        }
    }
    LaunchedEffect(Unit) {
        val savedPct = settingsManager.getSavedPlayerBrightness()
        if (savedPct in 1f..100f) {
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = savedPct / 100f
            }
        }
    }

    LaunchedEffect(controlsVisible, isLocked, isInPipMode) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (controlsVisible && !isLocked && !isInPipMode) {
            controller.show(WindowInsetsCompat.Type.statusBars())
            controller.hide(WindowInsetsCompat.Type.navigationBars())
            controller.isAppearanceLightStatusBars = false
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    LaunchedEffect(sleepTimerMinutes) {
        if (sleepTimerMinutes > 0) {
            sleepRemainingSec = sleepTimerMinutes * 60
            while (sleepRemainingSec > 0) {
                delay(1000L)
                sleepRemainingSec -= 1
            }
            activePlayer?.pause()
            isPlaying = false
            sleepTimerMinutes = 0
            feedbackState.show("Sleep Timer: Playback Paused", Icons.Rounded.Bedtime)
        } else {
            sleepRemainingSec = 0
        }
    }

    LaunchedEffect(showResumeBanner) {
        if (showResumeBanner) {
            delay(5000L)
            showResumeBanner = false
        }
    }
    DisposableEffect(Unit) {
        val mediaSession = MediaSession(context, "RinoxPlayerMediaGuard").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    }
                    if (keyEvent != null && (
                                keyEvent.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
                                keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                                keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY ||
                                keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
                            )
                    ) {
                        return true
                    }
                    return super.onMediaButtonEvent(mediaButtonIntent)
                }
            })
            val state = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE
                )
                .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                .build()
            setPlaybackState(state)
            isActive = true
        }
        onDispose {
            try {
                mediaSession.isActive = false
                mediaSession.release()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(currentVideo.path) {
        OnlineSubtitleEngine.cleanupOrphanedSubtitles(context)
        isFullDisplayOverscan = false
        zoomScaleState.floatValue = playerStatePrefs.getFloat("zoom_$videoKey", 1f).coerceIn(0.5f, 4.0f)
        panXState.floatValue = playerStatePrefs.getFloat("panx_$videoKey", 0f)
        panYState.floatValue = playerStatePrefs.getFloat("pany_$videoKey", 0f)
        subOffsetX = playerStatePrefs.getFloat("sub_ox_$videoKey", 0f)
        subOffsetY = playerStatePrefs.getFloat("sub_oy_$videoKey", 0f)
        subSyncOffsetMs = playerStatePrefs.getLong("sub_sync_$videoKey", 0L)
        subtitlesDisabled = playerStatePrefs.getBoolean("sub_off_$videoKey", false)
        audioDisabled = playerStatePrefs.getBoolean("aud_off_$videoKey", false)
        aspectIndex = playerStatePrefs.getInt("aspect_$videoKey", 0).coerceIn(0, 3)
        val savedSubPrefs = context.getSharedPreferences("rinox_saved_online_subs", Context.MODE_PRIVATE)
        val savedSubPath = savedSubPrefs.getString("sub_path_$videoKey", null)
        val savedFile = if (!savedSubPath.isNullOrEmpty()) File(savedSubPath) else null
        if (savedFile != null && savedFile.exists() && savedFile.length() > 10L) {
            activeLocalSubFile = savedFile
            customSubUri = Uri.fromFile(savedFile)
            customSubName = savedFile.name
        } else {
            customSubUri = null
            customSubName = null
            activeLocalSubFile = null
        }

        playbackErrorMessage = null
        abPointAMs = -1L; abPointBMs = -1L
        engine.resetRecoveryState()
        liveFps = (currentVideo.fps?.roundToInt() ?: 30).coerceAtLeast(24)
        durationState.longValue = currentVideo.durationMs.coerceAtLeast(1L)
        if (currentVideo.width > 0 && currentVideo.height > 0) {
            videoAspectRatio = currentVideo.width.toFloat() / currentVideo.height.toFloat()
        }
        activity?.requestedOrientation = if (currentVideo.height > currentVideo.width && currentVideo.width > 0) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    LaunchedEffect(isLocked, lockIconVisible) {
        if (isLocked && lockIconVisible) {
            delay(2000L)
            lockIconVisible = false
        }
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        BackgroundAudioService.activeEngineRef = engine
        BackgroundAudioService.onServiceStopPlayback = {
            isPlaying = false
            isSurfaceDetachedForBg = false
        }
        onDispose {
            restoreSystemWindowState()
            BackgroundAudioService.stop(context)
            BackgroundAudioService.activeEngineRef = null
            BackgroundAudioService.onServiceStopPlayback = null
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activePlayer = null
            engine.release()
        }
    }
    DisposableEffect(lifecycleOwner, backgroundPlayEnabled, currentVideo.displayName) {
        val observer = LifecycleEventObserver { _, event ->
            val inPip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                activity?.isInPictureInPictureMode == true
            } else false
            val inMultiWindow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                activity?.isInMultiWindowMode == true
            } else false

            if (event == Lifecycle.Event.ON_STOP && !inPip && !inMultiWindow) {
                if (backgroundPlayEnabled && (activePlayer?.isPlaying == true || activePlayer?.playWhenReady == true)) {
                    isSurfaceDetachedForBg = true
                    surfaceViewRef?.let { activePlayer?.clearVideoSurfaceView(it) }
                    val started = BackgroundAudioService.start(context, currentVideo.displayName)
                    if (started) {
                        activePlayer?.playWhenReady = true
                        activePlayer?.play()
                    } else {
                        isSurfaceDetachedForBg = false
                        activePlayer?.pause()
                        isPlaying = false
                    }
                } else if (!backgroundPlayEnabled) {
                    activePlayer?.pause()
                    isPlaying = false
                }
            } else if (event == Lifecycle.Event.ON_START) {
                if (isSurfaceDetachedForBg) {
                    isSurfaceDetachedForBg = false
                    surfaceViewRef?.let { sv ->
                        if (sv.holder.surface.isValid) {
                            activePlayer?.setVideoSurfaceView(sv)
                        }
                    }
                }
                BackgroundAudioService.stop(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentVideo.path, decoderMode) {
        val savedPos = if (settings.resumePlayback) {
            context.getSharedPreferences("rinox_positions", Context.MODE_PRIVATE)
                .getLong(currentVideo.path, 0L)
        } else 0L

        if (savedPos > 5000L) {
            resumeBannerPosMs = savedPos
            showResumeBanner = true
        } else {
            showResumeBanner = false
        }

        val builtPlayer = engine.buildPlayer(
            decoderMode = decoderMode,
            smoothPerformanceMode = settings.smoothPerformanceMode,
            pauseOnHeadphoneUnplug = settings.pauseOnUnplug,
            knownDurationMs = currentVideo.durationMs,
            onErrorFallback = { fallbackMode ->
                decoderMode = fallbackMode
                feedbackState.show("Switched to $fallbackMode Decoder", Icons.Rounded.Memory)
            },
            onIoGlitchRecover = { resumePosMs ->
                engine.prepareMedia(
                    uri = currentVideo.uri,
                    videoPath = currentVideo.path,
                    startPositionMs = resumePosMs,
                    autoLoadSubtitles = settings.autoLoadSubtitles && !subtitlesDisabled,
                    customSubUri = customSubUri,
                    customSubName = customSubName,
                    preferDirectFileUri = false
                )
            },
            onDamagedOpeningSkipped = { jumpedPosMs ->
                currentPosState.longValue = jumpedPosMs
                feedbackState.show("Skipped damaged opening (${FormatUtils.formatDuration(jumpedPosMs)})", Icons.Rounded.FastForward)
            },
            onFatalError = { reason ->
                playbackErrorMessage = reason
            },
            onVideoEnded = {
                context.getSharedPreferences("rinox_positions", Context.MODE_PRIVATE)
                    .edit().remove(currentVideo.path).apply()
                when {
                    loopMode == 1 -> {
                        activePlayer?.seekTo(0L)
                        activePlayer?.play()
                    }
                    shuffleEnabled && playlist.size > 1 -> {
                        currentIndex = (playlist.indices - currentIndex).random()
                    }
                    currentIndex + 1 < playlist.size -> currentIndex += 1
                    loopMode == 2 && playlist.isNotEmpty() -> currentIndex = 0
                    else -> exitPlayerCleanly()
                }
            },

            onTracksChanged = {
                audioTracks = engine.getAudioTracks()
                subTracks = engine.getSubtitleTracks()
                if (subtitlesDisabled) {
                    engine.disableTrackType(C.TRACK_TYPE_TEXT)
                }
                if (audioDisabled) {
                    engine.disableTrackType(C.TRACK_TYPE_AUDIO)
                }
                val vf = engine.exoPlayer?.videoFormat
                val detectedFps = vf?.frameRate?.roundToInt() ?: 0
                if (detectedFps > 0 && detectedFps != liveFps) liveFps = detectedFps
                if (vf != null && vf.width > 0 && vf.height > 0) {
                    val nextAspect = (vf.width * vf.pixelWidthHeightRatio) / vf.height.toFloat()
                    if (abs(nextAspect - videoAspectRatio) > 0.005f) {
                        videoAspectRatio = nextAspect
                    }
                }
            }
        )
        activePlayer = builtPlayer
        engine.prepareMedia(currentVideo.uri, currentVideo.path, savedPos, settings.autoLoadSubtitles && !subtitlesDisabled, customSubUri, customSubName)
        if (subtitlesDisabled) engine.disableTrackType(C.TRACK_TYPE_TEXT)
        if (audioDisabled) engine.disableTrackType(C.TRACK_TYPE_AUDIO)
        builtPlayer.setPlaybackSpeed(playbackSpeed)
        engine.applySmoothVolume(if (isMuted) 0 else smoothVolumeState.floatValue.roundToInt())
        if (selectedEqPreset >= 0) engine.applyEqualizerPreset(selectedEqPreset)
        settingsManager.markVideoWatched(currentVideo.path)
        settingsManager.saveLastPlayedPath(currentVideo.path)
    }

    LaunchedEffect(currentVideo.path) {
        val posPrefs = context.getSharedPreferences("rinox_positions", Context.MODE_PRIVATE)
        var lastSavedTick = 0L
        while (true) {
            delay(250L)
            activePlayer?.let { p ->
                val playingNow = p.isPlaying
                if (playingNow != isPlaying) isPlaying = playingNow
                val pos = p.currentPosition.coerceAtLeast(0L)
                currentPosState.longValue = pos
                val dur = p.duration
                if (dur > 0L && dur != durationState.longValue) durationState.longValue = dur

                if (abPointAMs >= 0L && abPointBMs > abPointAMs && pos >= abPointBMs) {
                    p.seekTo(abPointAMs)
                }

                val vs: VideoSize = p.videoSize
                if (vs.width > 0 && vs.height > 0) {
                    val nextAspect = (vs.width * vs.pixelWidthHeightRatio) / vs.height.toFloat()
                    if (abs(nextAspect - videoAspectRatio) > 0.005f) {
                        videoAspectRatio = nextAspect
                    }
                }
                if (playingNow && pos > 2000L && abs(pos - lastSavedTick) >= 1500L) {
                    lastSavedTick = pos
                    posPrefs.edit().putLong(currentVideo.path, pos).apply()
                }
            }
            if (hudText != null && System.currentTimeMillis() - lastTapTimestamp > 700L && isTapSeekHud) {
                accumulatedSeekSec = 0
                hudText = null
                isTapSeekHud = false
            }
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, activeRightSheet, showInAppSubBrowser, showOnlineSubDialog, showAiTranslateDialog) {
        if (controlsVisible && isPlaying && activeRightSheet == PlayerRightSheet.NONE && !showInAppSubBrowser && !showOnlineSubDialog && !showAiTranslateDialog) {
            delay(3800L)
            controlsVisible = false
        }
    }

    BackHandler {
        when {
            showAiTranslateDialog && isTranslatingSub -> isAiPillMinimized = true
            showAiTranslateDialog -> showAiTranslateDialog = false
            onlineSubResults != null -> onlineSubResults = null
            showOnlineSubDialog -> showOnlineSubDialog = false
            showInAppSubBrowser -> showInAppSubBrowser = false
            activeRightSheet != PlayerRightSheet.NONE -> activeRightSheet = PlayerRightSheet.NONE
            isLocked -> lockIconVisible = true
            else -> exitPlayerCleanly()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewportSize = it }
    ) {
        IsolatedVideoSurfaceLayer(
            boundPlayer = activePlayer,
            boundAspect = videoAspectRatio,
            boundResizeMode = aspectModes[aspectIndex].first,
            zoomScaleState = zoomScaleState,
            panXState = panXState,
            panYState = panYState,
            vividColorEnabled = vividColorEnabled,
            isSurfaceDetachedForBg = isSurfaceDetachedForBg,
            onSurfaceReady = { sv -> surfaceViewRef = sv }
        )

        IsolatedSubtitleLayer(
            boundPlayer = activePlayer,
            dynamicSubSizeSp = dynamicSubSizeSp,
            subTextColorIndex = subTextColorIndex,
            subBgOpacity = subBgOpacity,
            subEdgeStyle = subEdgeStyle,
            subBottomPaddingFraction = subBottomPaddingFraction,
            controlsOverlayActive = controlsVisible && !isLocked && !isInPipMode,
            subEmbeddedStylesEnabled = subEmbeddedStylesEnabled,
            subOffsetX = subOffsetX,
            subOffsetY = subOffsetY
        )

        if (nightModeEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x14FF9E40))
            )
        }

        if (playerDarkMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x4D000000))
            )
        }

        if (isLocked && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { lockIconVisible = !lockIconVisible })
                    }
            )
        }

        if (!isLocked && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (zoom != 1f || abs(zoomScaleState.floatValue - 1f) > 0.02f) {
                                isFullDisplayOverscan = false
                                val oldScale = zoomScaleState.floatValue
                                val newScale = (oldScale * zoom).coerceIn(0.5f, 4.0f)
                                val scaleFactor = newScale / oldScale
                                val focalX = centroid.x - (w / 2f)
                                val focalY = centroid.y - (h / 2f)

                                isTapSeekHud = false
                                edgeHudVisibleState.value = false
                                activeEdgeHudState.value = ActiveEdgeHud.NONE
                                if (abs(newScale - 1f) <= 0.03f && zoom < 1f) {
                                    zoomScaleState.floatValue = 1f
                                    panXState.floatValue = 0f
                                    panYState.floatValue = 0f
                                    zoomHudText = "100%"
                                    zoomHudTriggerId += 1
                                } else {
                                    val nextPanX = (panXState.floatValue - focalX) * scaleFactor + focalX + pan.x
                                    val nextPanY = (panYState.floatValue - focalY) * scaleFactor + focalY + pan.y
                                    val maxPanX = ((w * newScale) - w).coerceAtLeast(0f) / 2f + (w * 0.15f)
                                    val maxPanY = ((h * newScale) - h).coerceAtLeast(0f) / 2f + (h * 0.15f)
                                    zoomScaleState.floatValue = newScale
                                    panXState.floatValue = nextPanX.coerceIn(-maxPanX, maxPanX)
                                    panYState.floatValue = nextPanY.coerceIn(-maxPanY, maxPanY)
                                    zoomHudText = "${(newScale * 100).roundToInt()}%"
                                    zoomHudTriggerId += 1
                                }
                            }
                        }
                    }

                    .pointerInput(currentVideo.path, settings.seekStepSeconds) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (activeRightSheet != PlayerRightSheet.NONE) {
                                    activeRightSheet = PlayerRightSheet.NONE
                                    return@detectTapGestures
                                }
                                val now = System.currentTimeMillis()
                                val widthPx = size.width.toFloat()
                                if (now - lastTapTimestamp < 650L && (offset.x < widthPx * 0.35f || offset.x > widthPx * 0.65f)) {
                                    val dir = if (offset.x > widthPx * 0.65f) 1 else -1
                                    val nextAcc = (accumulatedSeekSec + dir * settings.seekStepSeconds)
                                        .coerceIn(-100 * settings.seekStepSeconds, 100 * settings.seekStepSeconds)
                                    accumulatedSeekSec = nextAcc
                                    lastTapTimestamp = now
                                    val targetPos = ((activePlayer?.currentPosition ?: 0L) + dir * settings.seekStepSeconds * 1000L)
                                        .coerceIn(0L, durationState.longValue)
                                    activePlayer?.seekTo(targetPos)
                                    currentPosState.longValue = targetPos
                                    isTapSeekHud = true
                                    edgeHudVisibleState.value = false
                                    activeEdgeHudState.value = ActiveEdgeHud.NONE
                                    hudText = if (accumulatedSeekSec > 0) "+${accumulatedSeekSec}s" else "${accumulatedSeekSec}s"
                                } else {
                                    hudText = null
                                    isTapSeekHud = false
                                    edgeHudVisibleState.value = false
                                    activeEdgeHudState.value = ActiveEdgeHud.NONE
                                    lastTapTimestamp = now
                                    accumulatedSeekSec = 0
                                    controlsVisible = !controlsVisible
                                }
                            },
                            onDoubleTap = { offset ->
                                val widthPx = size.width.toFloat()
                                lastTapTimestamp = System.currentTimeMillis()
                                if (offset.x > widthPx * 0.65f) {
                                    accumulatedSeekSec = (accumulatedSeekSec + settings.seekStepSeconds)
                                        .coerceAtMost(100 * settings.seekStepSeconds)
                                    val targetPos = ((activePlayer?.currentPosition ?: 0L) + settings.seekStepSeconds * 1000L)
                                        .coerceIn(0L, durationState.longValue)
                                    activePlayer?.seekTo(targetPos)
                                    currentPosState.longValue = targetPos
                                    isTapSeekHud = true
                                    edgeHudVisibleState.value = false
                                    activeEdgeHudState.value = ActiveEdgeHud.NONE
                                    hudText = "+${accumulatedSeekSec}s"

                                } else if (offset.x < widthPx * 0.35f) {
                                    accumulatedSeekSec = (accumulatedSeekSec - settings.seekStepSeconds)
                                        .coerceAtLeast(-100 * settings.seekStepSeconds)
                                    val targetPos = ((activePlayer?.currentPosition ?: 0L) - settings.seekStepSeconds * 1000L)
                                        .coerceIn(0L, durationState.longValue)
                                    activePlayer?.seekTo(targetPos)
                                    currentPosState.longValue = targetPos
                                    isTapSeekHud = true
                                    edgeHudVisibleState.value = false
                                    activeEdgeHudState.value = ActiveEdgeHud.NONE
                                    hudText = "${accumulatedSeekSec}s"
                                } else {
                                    activePlayer?.let { p -> if (p.isPlaying) p.pause() else p.play() }
                                }
                            },
                            onLongPress = {
                                is2xHolding = true
                                isTapSeekHud = false
                                edgeHudVisibleState.value = false
                                activeEdgeHudState.value = ActiveEdgeHud.NONE
                                activePlayer?.setPlaybackSpeed(2.0f)
                                hudText = "2.0x Speed"
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (is2xHolding) {
                                    is2xHolding = false
                                    activePlayer?.setPlaybackSpeed(playbackSpeed)
                                    hudText = null
                                }
                            }
                        )
                    }

                    .pointerInput(settings.enableEdgeSwipes) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startX = down.position.x
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            var totalDx = 0f
                            var totalDy = 0f
                            var lockedMode = 0
                            var lastAppliedSysVol = -1
                            var lastAppliedEngineVol = -1
                            var brightnessChanged = false
                            var lastSeekDispatchTime = 0L
                            var pendingSeekPos = -1L

                            fun finishEdgeGesture() {
                                if (lockedMode != 0) {
                                    hudText = null
                                    if (lockedMode == 1 || lockedMode == 2) {
                                        isEdgeDragging = false
                                        edgeHudDismissTrigger += 1
                                    }
                                    if (brightnessChanged) settingsManager.savePlayerBrightness(smoothBrightnessState.floatValue)
                                    if (lockedMode == 3 && pendingSeekPos >= 0L) {
                                        activePlayer?.seekTo(pendingSeekPos)
                                        currentPosState.longValue = pendingSeekPos
                                    }
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } > 1) {
                                    finishEdgeGesture()
                                    break
                                }
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) {
                                    finishEdgeGesture()
                                    break
                                }
                                val dx = change.position.x - change.previousPosition.x
                                val dy = change.position.y - change.previousPosition.y
                                totalDx += dx
                                totalDy += dy

                                if (lockedMode == 0 && (abs(totalDx) > 14f || abs(totalDy) > 14f)) {
                                    lockedMode = if (abs(totalDx) >= abs(totalDy)) {
                                        3
                                    } else if (settings.enableEdgeSwipes && startX < w * 0.5f) {
                                        1
                                    } else if (settings.enableEdgeSwipes) {
                                        2
                                    } else {
                                        3
                                    }
                                }

                                if (lockedMode != 0) {
                                    change.consume()
                                    isTapSeekHud = false
                                    when (lockedMode) {
                                        1 -> {
                                            val nextBright = (smoothBrightnessState.floatValue + (-dy / h) * 100f).coerceIn(1f, 100f)
                                            smoothBrightnessState.floatValue = nextBright
                                            brightnessChanged = true
                                            activity?.window?.attributes = activity?.window?.attributes?.apply {
                                                screenBrightness = nextBright / 100f
                                            }
                                            isEdgeDragging = true
                                            activeEdgeHudState.value = ActiveEdgeHud.BRIGHTNESS
                                            edgeHudVisibleState.value = true
                                            hudText = null
                                        }
                                        2 -> {
                                            val nextVol = (smoothVolumeState.floatValue + (-dy / h) * 160f).coerceIn(0f, 200f)
                                            smoothVolumeState.floatValue = nextVol
                                            val volInt = nextVol.roundToInt()
                                            val sysVol = ((volInt.coerceAtMost(100) * maxSystemVol) / 100)
                                            if (sysVol != lastAppliedSysVol) {
                                                lastAppliedSysVol = sysVol
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, sysVol, 0)
                                            }
                                            if (volInt != lastAppliedEngineVol) {
                                                lastAppliedEngineVol = volInt
                                                engine.applySmoothVolume(if (isMuted) 0 else volInt)
                                            }
                                            isEdgeDragging = true
                                            activeEdgeHudState.value = ActiveEdgeHud.VOLUME
                                            edgeHudVisibleState.value = true
                                            hudText = null
                                        }
                                        3 -> {
                                            edgeHudVisibleState.value = false
                                            activeEdgeHudState.value = ActiveEdgeHud.NONE
                                            val basePos = if (pendingSeekPos >= 0L) pendingSeekPos else currentPosState.longValue
                                            val seekDeltaMs = ((dx / w) * 45000L).toLong()
                                            val newPos = (basePos + seekDeltaMs).coerceIn(0L, durationState.longValue)
                                            pendingSeekPos = newPos
                                            currentPosState.longValue = newPos
                                            hudText = FormatUtils.formatDuration(newPos)
                                            val nowMs = System.currentTimeMillis()
                                            if (nowMs - lastSeekDispatchTime >= 45L) {
                                                lastSeekDispatchTime = nowMs
                                                activePlayer?.seekTo(newPos)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            )
        }

        IsolatedEdgeHudLayer(
            activeEdgeHudState = activeEdgeHudState,
            edgeHudVisibleState = edgeHudVisibleState,
            smoothVolumeState = smoothVolumeState,
            smoothBrightnessState = smoothBrightnessState,
            isMuted = isMuted,
            isInPipMode = isInPipMode
        )

        LiquidGlassFeedbackPill(
            feedbackState = feedbackState,
            isInPipMode = isInPipMode
        )

        AnimatedVisibility(
            visible = zoomHudVisible && zoomHudText != null && activeEdgeHudState.value == ActiveEdgeHud.NONE && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .liquidGlassSurface(shape = RoundedCornerShape(14.dp), darkGlass = true)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = zoomHudText ?: "",
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(color = Color.Black, blurRadius = 8f)
                    )
                )
            }
        }

        if (hudText != null && activeEdgeHudState.value == ActiveEdgeHud.NONE && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .then(
                        if (isTapSeekHud) Modifier else Modifier
                            .liquidGlassSurface(shape = RoundedCornerShape(14.dp), darkGlass = true)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
            ) {
                Text(
                    text = hudText!!,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = if (isTapSeekHud) 24.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(color = Color.Black, blurRadius = 8f)
                    )
                )
            }
        }

        AnimatedVisibility(
            visible = isLocked && lockIconVisible && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .liquidGlassSurface(shape = CircleShape, darkGlass = true)
                    .clickable {
                        isLocked = false
                        controlsVisible = true
                        feedbackState.show("Screen Unlocked", Icons.Rounded.LockOpen)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .liquidGlassSurface(shape = CircleShape)
                                .clickable { exitPlayerCleanly() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        Text(
                            text = currentVideo.displayName,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            lineHeight = 17.sp,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), blurRadius = 8f)),
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        )

                        Row(
                            modifier = Modifier
                                .liquidGlassSurface(shape = CircleShape)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { activeRightSheet = PlayerRightSheet.AUDIO }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = "Audio", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { activeRightSheet = PlayerRightSheet.SUBTITLES }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Subtitles, contentDescription = "Subtitles", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Text(
                                text = decoderMode,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        val nextDec = when (decoderMode) {
                                            "HW" -> "HW+"
                                            "HW+" -> "SW"
                                            else -> "HW"
                                        }
                                        decoderMode = nextDec
                                        feedbackState.show("Decoder: $nextDec", Icons.Rounded.Memory)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 5.dp)
                            )
                            IconButton(
                                onClick = {
                                    activeRightSheet = if (activeRightSheet == PlayerRightSheet.MAIN_MENU) {
                                        PlayerRightSheet.NONE
                                    } else {
                                        PlayerRightSheet.MAIN_MENU
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (!quickRowExpanded) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MxRoundCircleButton(
                                icon = Icons.Rounded.DarkMode,
                                active = playerDarkMode,
                                onClick = {
                                    playerDarkMode = !playerDarkMode
                                    feedbackState.show(if (playerDarkMode) "Dark Mode ON" else "Dark Mode OFF", Icons.Rounded.DarkMode)
                                }
                            )
                            MxRoundCircleButton(
                                icon = Icons.Rounded.Tune,
                                active = selectedEqPreset >= 0,
                                onClick = { activeRightSheet = PlayerRightSheet.EQUALIZER }
                            )
                            MxRoundTextButton(
                                text = "${playbackSpeed.toString().removeSuffix(".0")}X",
                                active = playbackSpeed != 1.0f,
                                onClick = { activeRightSheet = PlayerRightSheet.SPEED }
                            )
                            MxRoundCircleButton(
                                icon = Icons.Rounded.CropFree,
                                showBadgeDot = true,
                                onClick = { captureScreenshot() }
                            )
                            MxRoundCircleButton(
                                icon = Icons.Rounded.Headphones,
                                active = backgroundPlayEnabled,
                                onClick = {
                                    backgroundPlayEnabled = !backgroundPlayEnabled
                                    if (!backgroundPlayEnabled) {
                                        isSurfaceDetachedForBg = false
                                        BackgroundAudioService.stop(context)
                                    }
                                    feedbackState.show(
                                        if (backgroundPlayEnabled) "Background Play ON" else "Background Play OFF",
                                        Icons.Rounded.Headphones
                                    )
                                }
                            )
                            MxRoundCircleButton(
                                icon = Icons.Rounded.ChevronRight,
                                onClick = { quickRowExpanded = true }
                            )
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(start = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.ChevronLeft,
                                    label = "Collapse",
                                    onClick = { quickRowExpanded = false }
                                )
                            }

                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.DarkMode,
                                    label = "Dark Mode",
                                    active = playerDarkMode,
                                    onClick = {
                                        playerDarkMode = !playerDarkMode
                                        feedbackState.show(if (playerDarkMode) "Dark Mode ON" else "Dark Mode OFF", Icons.Rounded.DarkMode)
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Contrast,
                                    label = "AMOLED\nColor",
                                    active = vividColorEnabled,
                                    onClick = {
                                        vividColorEnabled = !vividColorEnabled
                                        feedbackState.show(
                                            if (vividColorEnabled) "AMOLED Color Boost ON" else "Standard Color",
                                            Icons.Rounded.Contrast
                                        )
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.NightlightRound,
                                    label = "Night Mode",
                                    active = nightModeEnabled,
                                    onClick = {
                                        nightModeEnabled = !nightModeEnabled
                                        feedbackState.show(if (nightModeEnabled) "Night Mode ON" else "Night Mode OFF", Icons.Rounded.NightlightRound)
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Tune,
                                    label = "Equalizer",
                                    active = selectedEqPreset >= 0,
                                    onClick = { activeRightSheet = PlayerRightSheet.EQUALIZER }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    textOverride = "${playbackSpeed.toString().removeSuffix(".0")}X",
                                    label = "Speed",
                                    active = playbackSpeed != 1.0f,
                                    onClick = { activeRightSheet = PlayerRightSheet.SPEED }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.CropFree,
                                    label = "Screenshot",
                                    showBadgeDot = true,
                                    onClick = { captureScreenshot() }
                                )
                            }

                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Headphones,
                                    label = "Background\nPlay",
                                    active = backgroundPlayEnabled,
                                    onClick = {
                                        backgroundPlayEnabled = !backgroundPlayEnabled
                                        if (!backgroundPlayEnabled) {
                                            isSurfaceDetachedForBg = false
                                            BackgroundAudioService.stop(context)
                                        }
                                        feedbackState.show(
                                            if (backgroundPlayEnabled) "Background Play ON" else "Background Play OFF",
                                            Icons.Rounded.Headphones
                                        )
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.ScreenRotation,
                                    label = "Screen\nRotation",
                                    onClick = {
                                        activity?.requestedOrientation =
                                            if (activity?.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.TextFields,
                                    label = "Sub ${dynamicSubSizeSp.roundToInt()}sp",
                                    active = true,
                                    onClick = { activeRightSheet = PlayerRightSheet.SUB_STYLE }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Shuffle,
                                    label = "Shuffle",
                                    active = shuffleEnabled,
                                    onClick = {
                                        shuffleEnabled = !shuffleEnabled
                                        feedbackState.show(if (shuffleEnabled) "Shuffle ON" else "Shuffle OFF", Icons.Rounded.Shuffle)
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Repeat,
                                    label = when (loopMode) { 1 -> "Loop 1"; 2 -> "Loop All"; else -> "Loop" },
                                    active = loopMode > 0,
                                    onClick = {
                                        loopMode = (loopMode + 1) % 3
                                        val msg = when (loopMode) { 1 -> "Loop One"; 2 -> "Loop All"; else -> "Loop Off" }
                                        feedbackState.show(msg, Icons.Rounded.Repeat)
                                    }
                                )
                            }

                            item {
                                MxLabeledCircleItem(
                                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = "Mute",
                                    active = isMuted,
                                    onClick = {
                                        isMuted = !isMuted
                                        engine.applySmoothVolume(if (isMuted) 0 else smoothVolumeState.floatValue.roundToInt())
                                        feedbackState.show(
                                            if (isMuted) "Muted" else "Unmuted",
                                            if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp
                                        )
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Timer,
                                    label = if (sleepRemainingSec > 0) "${(sleepRemainingSec + 59) / 60}m" else "Sleep Timer",
                                    active = sleepRemainingSec > 0,
                                    onClick = { activeRightSheet = PlayerRightSheet.SLEEP }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.SyncAlt,
                                    label = when {
                                        abPointAMs < 0L -> "A - B\nRepeat"
                                        abPointBMs < 0L -> "Set B"
                                        else -> "A-B ON"
                                    },
                                    active = abPointAMs >= 0L,
                                    onClick = {
                                        when {
                                            abPointAMs < 0L -> {
                                                abPointAMs = currentPosState.longValue
                                                feedbackState.show("Point A set", Icons.Rounded.SyncAlt)
                                            }
                                            abPointBMs < 0L -> {
                                                if (currentPosState.longValue > abPointAMs + 1000L) {
                                                    abPointBMs = currentPosState.longValue
                                                    feedbackState.show("A-B Repeat Active", Icons.Rounded.SyncAlt)
                                                }
                                            }
                                            else -> {
                                                abPointAMs = -1L; abPointBMs = -1L
                                                feedbackState.show("A-B Repeat Cleared", Icons.Rounded.SyncAlt)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }


                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showResumeBanner && resumeBannerPosMs > 5000L) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.Start)
                                .padding(start = 4.dp, bottom = 2.dp)
                                .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { showResumeBanner = false }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Continue from where you stopped. ",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "START OVER",
                                color = RinoxCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable {
                                    activePlayer?.seekTo(0L)
                                    currentPosState.longValue = 0L
                                    showResumeBanner = false
                                }
                            )
                        }
                    }

                    IsolatedPlayerSeekBar(
                        currentPosState = currentPosState,
                        durationState = durationState,
                        seekBarFlat = seekBarFlat,
                        showRemainingTime = showRemainingTime,
                        onSeek = { pos ->
                            currentPosState.longValue = pos
                            activePlayer?.seekTo(pos)
                        },
                        onToggleRemaining = { showRemainingTime = !showRemainingTime }
                    )


                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .liquidGlassSurface(shape = CircleShape)
                                .clickable {
                                    isLocked = true
                                    lockIconVisible = true
                                    controlsVisible = false
                                    feedbackState.show("Screen Locked", Icons.Rounded.Lock)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Lock", tint = Color.White, modifier = Modifier.size(19.dp))
                        }

                        Row(
                            modifier = Modifier
                                .widthIn(min = 216.dp)
                                .liquidGlassSurface(shape = CircleShape)
                                .padding(horizontal = 20.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (currentIndex > 0) currentIndex -= 1 },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            IconButton(
                                onClick = { activePlayer?.let { if (it.isPlaying) it.pause() else it.play() } },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "PlayPause",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            IconButton(
                                onClick = { if (currentIndex + 1 < playlist.size) currentIndex += 1 },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }


                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoFullDisplayButton(
                                active = isFullDisplayOverscan,
                                onClick = {
                                    if (!isFullDisplayOverscan) {
                                        preOverscanAspectIndex = aspectIndex
                                        preOverscanZoom = zoomScaleState.floatValue
                                        preOverscanPanX = panXState.floatValue
                                        preOverscanPanY = panYState.floatValue
                                        isFullDisplayOverscan = true
                                        feedbackState.show("Auto Full-Display (+2% Overscan)", Icons.Rounded.Fullscreen)
                                    } else {
                                        isFullDisplayOverscan = false
                                        aspectIndex = preOverscanAspectIndex
                                        zoomScaleState.floatValue = preOverscanZoom
                                        panXState.floatValue = preOverscanPanX
                                        panYState.floatValue = preOverscanPanY
                                        feedbackState.show("Restored Original Fit", Icons.Rounded.FullscreenExit)
                                    }
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .liquidGlassSurface(shape = CircleShape)
                                    .clickable {
                                        isFullDisplayOverscan = false
                                        zoomScaleState.floatValue = 1f
                                        panXState.floatValue = 0f
                                        panYState.floatValue = 0f
                                        aspectIndex = (aspectIndex + 1) % aspectModes.size
                                        feedbackState.show(aspectModes[aspectIndex].second, Icons.Rounded.AspectRatio)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect Ratio", tint = Color.White, modifier = Modifier.size(19.dp))
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .liquidGlassSurface(shape = CircleShape)
                                        .clickable {
                                            try {
                                                val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                                                activity?.enterPictureInPictureMode(params)
                                            } catch (_: Exception) {}
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }


        AnimatedVisibility(
            visible = activeRightSheet != PlayerRightSheet.NONE && !isInPipMode,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .width(295.dp)
                    .fillMaxHeight()
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                        darkGlass = true
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                val sheetTitle = when (activeRightSheet) {
                    PlayerRightSheet.MAIN_MENU -> "Player Menu"
                    PlayerRightSheet.AUDIO -> "Audio Track"
                    PlayerRightSheet.SUBTITLES -> "Subtitle"
                    PlayerRightSheet.SUB_STYLE -> "Subtitle Style & Position"
                    PlayerRightSheet.SPEED -> "Playback Speed"
                    PlayerRightSheet.SLEEP -> "Sleep Timer"
                    PlayerRightSheet.EQUALIZER -> "Audio Equalizer"
                    PlayerRightSheet.NONE -> ""
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeRightSheet != PlayerRightSheet.MAIN_MENU) {
                        IconButton(
                            onClick = { activeRightSheet = PlayerRightSheet.MAIN_MENU },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = sheetTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { activeRightSheet = PlayerRightSheet.NONE }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))


                when (activeRightSheet) {
                    PlayerRightSheet.MAIN_MENU -> {
                        Text("Display", color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PanelActionRow(Icons.Rounded.Contrast, if (vividColorEnabled) "AMOLED Color: ON" else "AMOLED Color: OFF") {
                            vividColorEnabled = !vividColorEnabled
                            feedbackState.show(
                                if (vividColorEnabled) "AMOLED Color Boost ON" else "Standard Color",
                                Icons.Rounded.Contrast
                            )
                        }
                        PanelActionRow(Icons.Rounded.AspectRatio, "Aspect: ${aspectModes[aspectIndex].second}") {
                            isFullDisplayOverscan = false
                            zoomScaleState.floatValue = 1f
                            panXState.floatValue = 0f
                            panYState.floatValue = 0f
                            aspectIndex = (aspectIndex + 1) % aspectModes.size
                        }
                        PanelActionRow(Icons.Rounded.LinearScale, if (seekBarFlat) "Seek Bar: Flat" else "Seek Bar: Round") {
                            seekBarFlat = !seekBarFlat
                        }
                        PanelActionRow(Icons.Rounded.Schedule, if (showRemainingTime) "Time: Remaining" else "Time: Total") {
                            showRemainingTime = !showRemainingTime
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            PanelActionRow(Icons.Rounded.PictureInPictureAlt, "Pop-up / PiP Mode") {
                                activeRightSheet = PlayerRightSheet.NONE
                                try {
                                    val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                                    activity?.enterPictureInPictureMode(params)
                                } catch (_: Exception) {}
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                        Text("Audio & Subtitles", color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PanelActionRow(Icons.Rounded.MusicNote, "Audio Track") {
                            activeRightSheet = PlayerRightSheet.AUDIO
                        }
                        PanelActionRow(Icons.Rounded.Tune, "Equalizer") {
                            activeRightSheet = PlayerRightSheet.EQUALIZER
                        }
                        PanelActionRow(Icons.Rounded.Subtitles, "Subtitle Track & Open") {
                            activeRightSheet = PlayerRightSheet.SUBTITLES
                        }
                        PanelActionRow(Icons.Rounded.TextFields, "Subtitle Size, Style & Position") {
                            activeRightSheet = PlayerRightSheet.SUB_STYLE
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                        Text("Tools", color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        PanelActionRow(Icons.Rounded.Timer, "Sleep Timer") {
                            activeRightSheet = PlayerRightSheet.SLEEP
                        }
                        PanelActionRow(Icons.Rounded.Speed, "Playback Speed (${playbackSpeed}x)") {
                            activeRightSheet = PlayerRightSheet.SPEED
                        }
                    }


                    PlayerRightSheet.AUDIO -> {
                        if (audioTracks.isEmpty()) {
                            SelectableOptionRow(
                                label = "Audio track #1 - Default",
                                selected = !audioDisabled,
                                onClick = {
                                    audioDisabled = false
                                    activeRightSheet = PlayerRightSheet.NONE
                                }
                            )
                        } else {
                            audioTracks.forEach { tr ->
                                SelectableOptionRow(
                                    label = tr.label,
                                    selected = !audioDisabled && tr.isSelected,
                                    onClick = {
                                        audioDisabled = false
                                        engine.selectTrack(C.TRACK_TYPE_AUDIO, tr.groupIndex, tr.trackIndex)
                                        audioTracks = audioTracks.map {
                                            it.copy(isSelected = it.groupIndex == tr.groupIndex && it.trackIndex == tr.trackIndex)
                                        }
                                        activeRightSheet = PlayerRightSheet.NONE
                                    }
                                )
                            }
                        }
                        SelectableOptionRow(
                            label = "Disable",
                            selected = audioDisabled,
                            onClick = {
                                audioDisabled = true
                                engine.disableTrackType(C.TRACK_TYPE_AUDIO)
                                activeRightSheet = PlayerRightSheet.NONE
                            }
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                        PanelActionRow(
                            icon = Icons.Rounded.Memory,
                            label = "Decoder Mode: $decoderMode"
                        ) {
                            decoderMode = when (decoderMode) {
                                "HW" -> "HW+"
                                "HW+" -> "SW"
                                else -> "HW"
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sync", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    audioSyncOffsetMs -= 100L
                                    activePlayer?.let { it.seekTo((it.currentPosition - 100L).coerceAtLeast(0L)) }
                                },
                                modifier = Modifier.size(30.dp)
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "Minus", tint = RinoxCyan, modifier = Modifier.size(16.dp)) }
                            Text(
                                text = String.format(Locale.US, "%.2fs", audioSyncOffsetMs / 1000.0),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    audioSyncOffsetMs += 100L
                                    activePlayer?.let { it.seekTo((it.currentPosition + 100L).coerceAtMost(durationState.longValue)) }
                                },
                                modifier = Modifier.size(30.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Plus", tint = RinoxCyan, modifier = Modifier.size(16.dp)) }
                        }
                    }


                    PlayerRightSheet.SPEED -> {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { spd ->
                            SelectableOptionRow(
                                label = "${spd}x",
                                selected = abs(playbackSpeed - spd) < 0.01f,
                                onClick = {
                                    playbackSpeed = spd
                                    activePlayer?.setPlaybackSpeed(spd)
                                    activeRightSheet = PlayerRightSheet.NONE
                                }
                            )
                        }
                    }

                    PlayerRightSheet.SLEEP -> {
                        listOf(0 to "Off", 15 to "15 Minutes", 30 to "30 Minutes", 45 to "45 Minutes", 60 to "60 Minutes").forEach { (mins, label) ->
                            SelectableOptionRow(
                                label = label,
                                selected = sleepTimerMinutes == mins,
                                onClick = {
                                    sleepTimerMinutes = mins
                                    activeRightSheet = PlayerRightSheet.NONE
                                    feedbackState.show(if (mins == 0) "Sleep Timer Off" else "Sleep Timer: $label", Icons.Rounded.Timer)
                                }
                            )
                        }
                    }

                    PlayerRightSheet.EQUALIZER -> {
                        val presets = remember { engine.getEqualizerPresets() }
                        SelectableOptionRow(
                            label = "Off (Normal)",
                            selected = selectedEqPreset == -1,
                            onClick = {
                                selectedEqPreset = -1
                                engine.applyEqualizerPreset(-1)
                            }
                        )
                        presets.forEachIndexed { idx, name ->
                            SelectableOptionRow(
                                label = name,
                                selected = selectedEqPreset == idx,
                                onClick = {
                                    selectedEqPreset = idx
                                    engine.applyEqualizerPreset(idx)
                                }
                            )
                        }
                    }


                    PlayerRightSheet.SUBTITLES -> {
                        subTracks.forEach { tr ->
                            SelectableOptionRow(
                                label = tr.label,
                                selected = !subtitlesDisabled && tr.isSelected,
                                onClick = {
                                    subtitlesDisabled = false
                                    engine.selectTrack(C.TRACK_TYPE_TEXT, tr.groupIndex, tr.trackIndex)
                                    subTracks = subTracks.map {
                                        it.copy(isSelected = it.groupIndex == tr.groupIndex && it.trackIndex == tr.trackIndex)
                                    }
                                    activeRightSheet = PlayerRightSheet.NONE
                                }
                            )
                        }
                        SelectableOptionRow(
                            label = "Disable Subtitles",
                            selected = subtitlesDisabled,
                            onClick = {
                                subtitlesDisabled = true
                                engine.disableTrackType(C.TRACK_TYPE_TEXT)
                                activeRightSheet = PlayerRightSheet.NONE
                            }
                        )

                        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                        PanelActionRow(Icons.Rounded.FolderOpen, "Open") {
                            activeRightSheet = PlayerRightSheet.NONE
                            showInAppSubBrowser = true
                        }
                        PanelActionRow(Icons.Rounded.Language, "Online subtitles") {
                            activeRightSheet = PlayerRightSheet.NONE
                            onlineSubResults = null
                            showOnlineSubDialog = true
                        }
                        PanelActionRow(Icons.Rounded.Translate, "AI Subtitle Translation") {
                            activeRightSheet = PlayerRightSheet.NONE
                            showAiTranslateDialog = true
                        }
                        PanelActionRow(Icons.Rounded.TextFields, "Size, Style & Position") {
                            activeRightSheet = PlayerRightSheet.SUB_STYLE
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sync", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    subSyncOffsetMs -= 100L
                                    playerStatePrefs.edit().putLong("sub_sync_$videoKey", subSyncOffsetMs).apply()
                                    activePlayer?.let { it.seekTo((it.currentPosition - 100L).coerceAtLeast(0L)) }
                                },
                                modifier = Modifier.size(30.dp)
                            ) { Icon(Icons.Rounded.Remove, contentDescription = "Minus", tint = RinoxCyan, modifier = Modifier.size(16.dp)) }
                            Text(
                                text = String.format(Locale.US, "%.2fs", subSyncOffsetMs / 1000.0),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(
                                onClick = {
                                    subSyncOffsetMs += 100L
                                    playerStatePrefs.edit().putLong("sub_sync_$videoKey", subSyncOffsetMs).apply()
                                    activePlayer?.let { it.seekTo((it.currentPosition + 100L).coerceAtMost(durationState.longValue)) }
                                },
                                modifier = Modifier.size(30.dp)
                            ) { Icon(Icons.Rounded.Add, contentDescription = "Plus", tint = RinoxCyan, modifier = Modifier.size(16.dp)) }
                        }
                    }


                    PlayerRightSheet.SUB_STYLE -> {
                        Text("Position (Left / Right / Up / Down)", color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { subOffsetX = (subOffsetX - 30f).coerceAtLeast(-450f) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) { Icon(Icons.Rounded.KeyboardArrowLeft, contentDescription = "Left", tint = Color.White) }
                            OutlinedButton(
                                onClick = { subOffsetY = (subOffsetY - 30f).coerceAtLeast(-550f) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", tint = Color.White) }
                            OutlinedButton(
                                onClick = { subOffsetX = 0f; subOffsetY = 0f },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = "Center", tint = RinoxCyan, modifier = Modifier.size(16.dp)) }
                            OutlinedButton(
                                onClick = { subOffsetY = (subOffsetY + 30f).coerceAtMost(120f) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", tint = Color.White) }
                            OutlinedButton(
                                onClick = { subOffsetX = (subOffsetX + 30f).coerceAtMost(450f) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) { Icon(Icons.Rounded.KeyboardArrowRight, contentDescription = "Right", tint = Color.White) }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Size: ${dynamicSubSizeSp.roundToInt()}sp", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { dynamicSubSizeSp = (dynamicSubSizeSp - 2f).coerceAtLeast(10f) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("-2", fontSize = 11.sp) }
                            Spacer(modifier = Modifier.width(4.dp))
                            OutlinedButton(onClick = { dynamicSubSizeSp = (dynamicSubSizeSp + 2f).coerceAtMost(54f) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+2", fontSize = 11.sp) }
                        }
                        Slider(value = dynamicSubSizeSp, onValueChange = { dynamicSubSizeSp = it }, valueRange = 10f..54f)

                        Text("Bottom Margin: ${(subBottomPaddingFraction * 100).roundToInt()}%", color = Color.LightGray, fontSize = 11.sp)
                        Slider(value = subBottomPaddingFraction, onValueChange = { subBottomPaddingFraction = it }, valueRange = 0.02f..0.45f)

                        Text("Text Color", color = Color.LightGray, fontSize = 11.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            val colorNames = listOf("White", "Yellow", "Cyan", "Green", "Pink")
                            items(colorNames.size) { idx ->
                                FilterChip(
                                    selected = subTextColorIndex == idx,
                                    onClick = { subTextColorIndex = idx },
                                    label = { Text(colorNames[idx], fontSize = 10.sp) }
                                )
                            }
                        }

                        Text("Background Opacity: ${(subBgOpacity * 100).roundToInt()}%", color = Color.LightGray, fontSize = 11.sp)
                        Slider(value = subBgOpacity, onValueChange = { subBgOpacity = it }, valueRange = 0f..1f)

                        Text("Border / Shadow", color = Color.LightGray, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("None", "Shadow", "Outline").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = subEdgeStyle == idx,
                                    onClick = { subEdgeStyle = idx },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("ASS/SSA Embedded Styles", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Switch(checked = subEmbeddedStylesEnabled, onCheckedChange = { subEmbeddedStylesEnabled = it })
                        }
                    }

                    PlayerRightSheet.NONE -> {}
                }
            }
        }
    }


    if (showOnlineSubDialog) {
        var searchText by remember(currentVideo.displayName) {
            mutableStateOf(OnlineSubtitleEngine.extractCleanSearchQuery(currentVideo.displayName))
        }
        var selectedLangCode by remember { mutableStateOf("all") }
        var isSearchingOnline by remember { mutableStateOf(false) }
        var selectedOnlineItem: OnlineSubtitleItem? by remember { mutableStateOf(null) }
        var isDownloadingSub by remember { mutableStateOf(false) }
        var videoIdentity: VideoIdentity? by remember { mutableStateOf(null) }

        LaunchedEffect(currentVideo.path) {
            videoIdentity = OnlineSubtitleEngine.buildVideoIdentity(
                fileName = currentVideo.displayName,
                filePath = currentVideo.path,
                fileSizeBytes = currentVideo.sizeBytes,
                durationMs = currentVideo.durationMs
            )
        }

        Dialog(
            onDismissRequest = {
                if (!isSearchingOnline && !isDownloadingSub) {
                    showOnlineSubDialog = false
                    onlineSubResults = null
                }
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .heightIn(max = 345.dp)
                    .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Language, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (onlineSubResults == null) "Get subtitles online" else "Online Subtitles",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            showOnlineSubDialog = false
                            onlineSubResults = null
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.LightGray, modifier = Modifier.size(18.dp))
                    }
                }
                if (onlineSubResults == null) {
                    Text(
                        text = "Search across 27+ verified subtitle sources:",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        singleLine = true,
                        label = { Text("Movie / Series name", fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = RinoxCyan,
                            focusedBorderColor = RinoxCyan,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                            focusedLabelColor = RinoxCyan,
                            unfocusedLabelColor = Color.LightGray,
                            focusedContainerColor = Color.White.copy(alpha = 0.06f),
                            unfocusedContainerColor = Color.White.copy(alpha = 0.04f)
                        ),
                        trailingIcon = {
                            if (searchText.isNotEmpty()) {
                                IconButton(onClick = { searchText = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.LightGray, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(OnlineSubtitleEngine.SEARCH_LANGUAGES) { (code, label) ->
                            FilterChip(
                                selected = selectedLangCode == code,
                                onClick = { selectedLangCode = code },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }


                    if (isSearchingOnline) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = RinoxCyan, strokeWidth = 2.5.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Matching hash & searching sources...", color = RinoxCyan, fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showOnlineSubDialog = false }) {
                            Text("CANCEL", color = Color.LightGray, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = searchText.trim().isNotEmpty() && !isSearchingOnline,
                            onClick = {
                                isSearchingOnline = true
                                scope.launch {
                                    val found = OnlineSubtitleEngine.searchAllSources(searchText, selectedLangCode, videoIdentity)
                                    isSearchingOnline = false
                                    if (found.isEmpty()) {
                                        feedbackState.show("No subtitles found. Try shorter title!", Icons.Rounded.SearchOff)
                                    } else {
                                        onlineSubResults = found
                                        selectedOnlineItem = found.firstOrNull()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                        ) {
                            Text("SEARCH", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                } else {
                    val list = onlineSubResults!!
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .heightIn(max = 185.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(list, key = { it.id }) { subItem ->
                            val isSel = selectedOnlineItem?.id == subItem.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(shape = RoundedCornerShape(12.dp), active = isSel, darkGlass = !isSel)
                                    .clickable { selectedOnlineItem = subItem }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = subItem.fileName,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    val matchTag = if (subItem.matchReason.isNotEmpty()) " • ${subItem.matchReason}" else ""
                                    Text(
                                        text = "${subItem.languageName} • ${subItem.sizeLabel} • ${subItem.sourceSite}$matchTag",
                                        color = RinoxCyan,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = if (isSel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isSel) RinoxCyan else Color.Gray,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onlineSubResults = null }) {
                            Text("BACK", color = Color.LightGray, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = selectedOnlineItem != null && !isDownloadingSub,
                            onClick = {
                                val target = selectedOnlineItem ?: return@Button
                                isDownloadingSub = true
                                scope.launch {
                                    val savedFile = OnlineSubtitleEngine.downloadSubtitleToCache(context, target, currentVideo.path)
                                    isDownloadingSub = false
                                    if (savedFile != null) {
                                        activeLocalSubFile = savedFile
                                        customSubUri = Uri.fromFile(savedFile)
                                        customSubName = savedFile.name
                                        subtitlesDisabled = false
                                        subSyncOffsetMs = 0L
                                        playerStatePrefs.edit()
                                            .putBoolean("sub_off_$videoKey", false)
                                            .putLong("sub_sync_$videoKey", 0L)
                                            .apply()
                                        showOnlineSubDialog = false
                                        onlineSubResults = null
                                        val resumeAt = activePlayer?.currentPosition ?: currentPosState.longValue
                                        engine.prepareMedia(currentVideo.uri, currentVideo.path, resumeAt, true, customSubUri, customSubName)
                                        activePlayer?.seekTo(resumeAt)
                                        feedbackState.show("Loaded & Synced: ${savedFile.name}", Icons.Rounded.Subtitles)
                                    } else {
                                        feedbackState.show("Download failed. Try another subtitle.", Icons.Rounded.ErrorOutline, error = true)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                        ) {
                            Text(
                                text = if (isDownloadingSub) "DOWNLOADING..." else "DOWNLOAD",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }


    if (showAiTranslateDialog) {
        var targetLang by remember { mutableStateOf("bn") }
        val sourceSub = remember(activeLocalSubFile, currentVideo.path) { findMatchingExternalSubFile() }

        if (isTranslatingSub && isAiPillMinimized) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(aiPillOffsetX.roundToInt(), aiPillOffsetY.roundToInt()) }
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                aiPillOffsetX += dragAmount.x
                                aiPillOffsetY += dragAmount.y
                            }
                        }
                        .liquidGlassSurface(shape = CircleShape, active = true)
                        .clickable { isAiPillMinimized = false }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CircularProgressIndicator(
                        color = RinoxCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "AI $translateProgressPct%",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Dialog(
                onDismissRequest = {
                    if (isTranslatingSub) {
                        isAiPillMinimized = true
                    } else {
                        showAiTranslateDialog = false
                    }
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .heightIn(max = 335.dp)
                        .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("AI Subtitle Translation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        if (isTranslatingSub) {
                            IconButton(onClick = { isAiPillMinimized = true }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Minimize", tint = RinoxCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(
                            onClick = {
                                if (isTranslatingSub) isAiPillMinimized = true else showAiTranslateDialog = false
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.LightGray, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (sourceSub == null) {
                        Text(
                            text = "First download an online subtitle or open an .srt subtitle file, then tap AI Subtitle Translation to convert it into Bengali, English, or any language!",
                            color = Color.LightGray,
                            fontSize = 12.sp
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { showAiTranslateDialog = false }) {
                                Text("CLOSE", color = Color.LightGray, fontSize = 12.sp)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    showAiTranslateDialog = false
                                    onlineSubResults = null
                                    showOnlineSubDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                            ) {
                                Text("GET ONLINE SUBTITLE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Text(
                            text = "Source: ${sourceSub.name}",
                            color = RinoxCyan,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )


                        LazyColumn(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .heightIn(max = 175.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(OnlineSubtitleEngine.TRANSLATE_LANGUAGES) { (code, label) ->
                                val selected = targetLang == code
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlassSurface(shape = RoundedCornerShape(12.dp), active = selected, darkGlass = !selected)
                                        .clickable { if (!isTranslatingSub) targetLang = code }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (selected) RinoxCyan else Color.Gray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }

                        if (isTranslatingSub) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Translating with AI... $translateProgressPct%", color = RinoxCyan, fontSize = 11.sp)
                                LinearProgressIndicator(
                                    progress = { (translateProgressPct / 100f).coerceIn(0f, 1f) },
                                    color = RinoxCyan,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (isTranslatingSub) {
                                TextButton(onClick = { isAiPillMinimized = true }) {
                                    Text("MINIMIZE", color = RinoxCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                TextButton(onClick = { showAiTranslateDialog = false }) {
                                    Text("CANCEL", color = Color.LightGray, fontSize = 12.sp)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        isTranslatingSub = true
                                        isAiPillMinimized = true
                                        aiPillOffsetX = 0f
                                        aiPillOffsetY = 0f
                                        translateProgressPct = 1
                                        scope.launch {
                                            val translatedFile = OnlineSubtitleEngine.translateSubtitleFile(
                                                context = context,
                                                sourceFile = sourceSub,
                                                targetLangCode = targetLang,
                                                onProgress = { pct -> translateProgressPct = pct },
                                                onPartialReady = { partialFile ->
                                                    activeLocalSubFile = partialFile
                                                    customSubUri = Uri.fromFile(partialFile)
                                                    customSubName = partialFile.name
                                                    subtitlesDisabled = false
                                                    val resumeAt = activePlayer?.currentPosition ?: currentPosState.longValue
                                                    engine.prepareMedia(currentVideo.uri, currentVideo.path, resumeAt, true, customSubUri, customSubName)
                                                }
                                            )
                                            isTranslatingSub = false
                                            isAiPillMinimized = false
                                            if (translatedFile != null) {
                                                activeLocalSubFile = translatedFile
                                                customSubUri = Uri.fromFile(translatedFile)
                                                customSubName = translatedFile.name
                                                subtitlesDisabled = false
                                                showAiTranslateDialog = false
                                                val resumeAt = activePlayer?.currentPosition ?: currentPosState.longValue
                                                engine.prepareMedia(currentVideo.uri, currentVideo.path, resumeAt, true, customSubUri, customSubName)
                                                feedbackState.show("AI Translation Complete!", Icons.Rounded.Translate)
                                            } else {
                                                feedbackState.show("Translation failed. Check internet or .srt format.", Icons.Rounded.ErrorOutline, error = true)
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                                ) {
                                    Text("TRANSLATE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }


    if (showInAppSubBrowser) {
        val videoParentDir = remember(currentVideo.path, currentVideo.folderPath) {
            val fromPath = if (currentVideo.path.isNotEmpty()) File(currentVideo.path).parentFile else null
            val fromFolder = if (currentVideo.folderPath.isNotEmpty()) File(currentVideo.folderPath) else null
            when {
                fromPath != null && fromPath.exists() -> fromPath
                fromFolder != null && fromFolder.exists() -> fromFolder
                else -> Environment.getExternalStorageDirectory()
            }
        }
        var currentDir by remember { mutableStateOf(videoParentDir) }
        val allowedExts = remember { setOf("srt", "ass", "ssa", "vtt", "ttml", "xml", "dfxp", "sub", "smi", "sami", "stl") }
        val entries = remember(currentDir) {
            val children = try {
                currentDir.listFiles()?.toList() ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            val dirs = children.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
            val subs = children.filter { it.isFile && it.extension.lowercase() in allowedExts }.sortedBy { it.name.lowercase() }
            dirs + subs
        }

        Dialog(
            onDismissRequest = { showInAppSubBrowser = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .heightIn(max = 315.dp)
                    .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .liquidGlassSurface(shape = RoundedCornerShape(10.dp), active = true),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(17.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Open subtitle file", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = currentDir.absolutePath,
                            color = RinoxCyan,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { showInAppSubBrowser = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.LightGray, modifier = Modifier.size(18.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    listOf(
                        "Video Folder" to videoParentDir,
                        "Downloads" to dlDir,
                        "Internal" to Environment.getExternalStorageDirectory()
                    ).forEach { (chipLabel, targetDir) ->
                        val active = currentDir.absolutePath == targetDir.absolutePath
                        Box(
                            modifier = Modifier
                                .liquidGlassSurface(shape = CircleShape, active = active)
                                .clickable { if (targetDir.exists()) currentDir = targetDir }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(chipLabel, color = if (active) RinoxCyan else Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }


                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val parentDir = currentDir.parentFile
                    if (parentDir != null) {
                        item(key = "folder_up") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(shape = RoundedCornerShape(10.dp), active = true)
                                    .clickable { currentDir = parentDir }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.DriveFolderUpload, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("(Folder up)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (entries.isEmpty()) {
                        item(key = "empty_msg") {
                            Text(
                                text = "No subtitle files in this folder",
                                color = Color.Gray,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                            )
                        }
                    } else {
                        items(entries, key = { it.absolutePath }) { entry ->
                            val isDir = entry.isDirectory
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlassSurface(shape = RoundedCornerShape(10.dp), darkGlass = true)
                                    .clickable {
                                        if (isDir) {
                                            currentDir = entry
                                        } else {
                                            showInAppSubBrowser = false
                                            activeLocalSubFile = entry
                                            customSubUri = Uri.fromFile(entry)
                                            customSubName = entry.name
                                            subtitlesDisabled = false
                                            val resumeAt = activePlayer?.currentPosition ?: currentPosState.longValue
                                            engine.prepareMedia(currentVideo.uri, currentVideo.path, resumeAt, true, customSubUri, customSubName)
                                            feedbackState.show("Subtitle Loaded: ${entry.name}", Icons.Rounded.Subtitles)
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isDir) Icons.Rounded.Folder else Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = if (isDir) RinoxBlue else Color(0xFFFFD54F),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = entry.name,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!isDir) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(RinoxCyan.copy(alpha = 0.18f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = entry.extension.uppercase(Locale.US),
                                            color = RinoxCyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showInAppSubBrowser = false }) {
                        Text("Cancel", color = Color.LightGray, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            showInAppSubBrowser = false
                            subPickerLauncher.launch(arrayOf("*/*"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("System Picker", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (playbackErrorMessage != null) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = DarkCard,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFEF5350))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Playback Error", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text("Can't play this video because:\n$playbackErrorMessage", color = Color.LightGray, fontSize = 14.sp)
            },
            confirmButton = {
                TextButton(onClick = { playbackErrorMessage = null; decoderMode = "SW" }) {
                    Text("Retry (SW)", color = RinoxCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    playbackErrorMessage = null
                    exitPlayerCleanly()
                }) {
                    Text("Close", color = Color(0xFFEF5350))
                }
            }
        )
    }
}

@Composable
private fun IsolatedPlayerSeekBar(
    currentPosState: State<Long>,
    durationState: State<Long>,
    seekBarFlat: Boolean,
    showRemainingTime: Boolean,
    onSeek: (Long) -> Unit,
    onToggleRemaining: () -> Unit
) {
    val currentPosMs = currentPosState.value
    val durationMs = durationState.value
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(FormatUtils.formatDuration(currentPosMs), color = Color.White, fontSize = 12.sp)
        Slider(
            value = currentPosMs.toFloat(),
            onValueChange = { pos -> onSeek(pos.toLong()) },
            valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
            colors = SliderDefaults.colors(
                thumbColor = if (seekBarFlat) Color.Transparent else Color(0xFF42A5F5),
                activeTrackColor = Color(0xFF42A5F5),
                inactiveTrackColor = Color.White.copy(alpha = 0.35f)
            ),
            modifier = Modifier.weight(1f).height(26.dp).padding(horizontal = 10.dp)
        )
        val rightTimeText = if (showRemainingTime) {
            "-${FormatUtils.formatDuration((durationMs - currentPosMs).coerceAtLeast(0L))}"
        } else {
            FormatUtils.formatDuration(durationMs)
        }
        Text(
            text = rightTimeText,
            color = Color.White,
            fontSize = 12.sp,
            modifier = Modifier.clickable { onToggleRemaining() }
        )
    }
}
