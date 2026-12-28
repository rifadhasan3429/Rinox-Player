package com.rinox.videoplayer.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.os.BatteryManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Rational
import android.util.TypedValue
import android.view.PixelCopy
import android.view.SurfaceView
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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
import androidx.core.content.ContextCompat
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class PlayerRightSheet {
    NONE, MAIN_MENU, AUDIO, SUBTITLES, SUB_STYLE, SPEED, SLEEP, EQUALIZER
}

private enum class ActiveEdgeHud {
    NONE, VOLUME, BRIGHTNESS
}

private fun createAmoledVividPaint(): android.graphics.Paint {
    val satMatrix = android.graphics.ColorMatrix().apply { setSaturation(1.30f) }
    val contrast = 1.11f
    val translate = (-0.5f * contrast + 0.5f) * 255f
    val contrastMatrix = android.graphics.ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.postConcat(contrastMatrix)
    return android.graphics.Paint().apply {
        colorFilter = android.graphics.ColorMatrixColorFilter(satMatrix)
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
                if (vividColorEnabled) {
                    sv.setLayerType(View.LAYER_TYPE_HARDWARE, vividPaint)
                } else {
                    sv.setLayerType(View.LAYER_TYPE_NONE, null)
                }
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
    subOffsetY: Float,
    onSubtitleDragged: (Float, Float) -> Unit,
    onSubtitlePinched: (Float) -> Unit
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
    var hasActiveCues by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = subOffsetX
                translationY = subOffsetY
            }
    ) {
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
                            hasActiveCues = cueGroup.cues.isNotEmpty()
                            subtitleView.visibility = if (cueGroup.cues.isEmpty()) View.GONE else View.VISIBLE
                        }
                    })
                    val initialCues = boundPlayer.currentCues.cues
                    subtitleView.setCues(initialCues)
                    hasActiveCues = initialCues.isNotEmpty()
                    subtitleView.visibility = if (initialCues.isEmpty()) View.GONE else View.VISIBLE
                    subtitleView.setTag(Int.MAX_VALUE, boundPlayer)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (hasActiveCues && controlsOverlayActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 110.dp)
                    .width(260.dp)
                    .height(68.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (abs(zoom - 1f) > 0.01f) {
                                onSubtitlePinched(zoom)
                            }
                            onSubtitleDragged(pan.x, pan.y)
                        }
                    }
            )
        }
    }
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

@Composable
private fun TopStatusTelemetryPill(
    liveFps: Int,
    showClock: Boolean,
    showBattery: Boolean,
    showFps: Boolean
) {
    if (!showClock && !showBattery && !showFps) return
    val context = LocalContext.current
    var clockText by remember { mutableStateOf("") }
    var batteryPct by remember { mutableIntStateOf(100) }

    LaunchedEffect(showClock, showBattery) {
        val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        while (true) {
            if (showClock) {
                clockText = fmt.format(Date())
            }
            if (showBattery && bm != null) {
                batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(1, 100)
            }
            delay(15_000L)
        }
    }

    val parts = buildList {
        if (showClock && clockText.isNotEmpty()) add(clockText)
        if (showBattery) add("$batteryPct%")
        if (showFps) add("${liveFps} FPS")
    }.joinToString(" • ")

    if (parts.isNotEmpty()) {
        Box(
            modifier = Modifier
                .liquidGlassSurface(shape = CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = parts,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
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
        playbackSpeed, vividColorEnabled, nightModeEnabled, playerDarkMode, backgroundPlayEnabled,
        shuffleEnabled, loopMode, seekBarFlat, showRemainingTime,
        dynamicSubSizeSp, subTextColorIndex, subBgOpacity, subEdgeStyle, subBottomPaddingFraction, subEmbeddedStylesEnabled
    ) {
        delay(350L)
        playerStatePrefs.edit()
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

    LaunchedEffect(videoKey, aspectIndex, subtitlesDisabled, audioDisabled, subOffsetX, subOffsetY) {
        delay(350L)
        playerStatePrefs.edit()
            .putInt("aspect_$videoKey", aspectIndex)
            .putBoolean("sub_off_$videoKey", subtitlesDisabled)
            .putBoolean("aud_off_$videoKey", audioDisabled)
            .putFloat("sub_ox_$videoKey", subOffsetX)
            .putFloat("sub_oy_$videoKey", subOffsetY)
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
                        feedbackState.show("Screenshot saved", Icons.Rounded.CameraAlt)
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

    fun refreshTracks() {
        audioTracks = engine.getAudioTracks()
        subTracks = engine.getSubtitleTracks()
    }

    fun applyVolumeFloat(newVolPct: Float, showHud: Boolean = true) {
        val clamped = newVolPct.coerceIn(0f, 200f)
        smoothVolumeState.floatValue = clamped
        val volInt = clamped.roundToInt()
        isMuted = volInt == 0

        val sysTarget = ((clamped.coerceAtMost(100f) / 100f) * maxSystemVol).roundToInt().coerceIn(0, maxSystemVol)
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, sysTarget, 0)
        } catch (_: Exception) {}

        engine.applySmoothVolume(volInt)

        if (showHud) {
            activeEdgeHudState.value = ActiveEdgeHud.VOLUME
            edgeHudVisibleState.value = true
            edgeHudDismissTrigger += 1
        }
    }
    fun applyBrightnessFloat(newBrightPct: Float, showHud: Boolean = true) {
        val clamped = newBrightPct.coerceIn(1f, 100f)
        smoothBrightnessState.floatValue = clamped
        activity?.window?.let { win ->
            win.attributes = win.attributes.apply {
                screenBrightness = (clamped / 100f).coerceIn(0.01f, 1.0f)
            }
        }
        settingsManager.savePlayerBrightness(clamped)
        if (showHud) {
            activeEdgeHudState.value = ActiveEdgeHud.BRIGHTNESS
            edgeHudVisibleState.value = true
            edgeHudDismissTrigger += 1
        }
    }

    DisposableEffect(Unit) {
        val volReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION" && !isEdgeDragging) {
                    val curSys = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val sysPct = ((curSys * 100f) / maxSystemVol).coerceIn(0f, 100f)
                    if (smoothVolumeState.floatValue <= 100f || sysPct < 99f) {
                        smoothVolumeState.floatValue = sysPct
                        isMuted = curSys == 0
                        engine.applySmoothVolume(sysPct.roundToInt())
                        activeEdgeHudState.value = ActiveEdgeHud.VOLUME
                        edgeHudVisibleState.value = true
                        edgeHudDismissTrigger += 1
                    }
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        ContextCompat.registerReceiver(context, volReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            try {
                context.unregisterReceiver(volReceiver)
            } catch (_: Exception) {}
        }
    }
    fun applySavedTrackPreferences() {
        val p = activePlayer ?: return
        if (subtitlesDisabled) {
            engine.disableTrackType(C.TRACK_TYPE_TEXT)
        } else {
            val savedSubId = playerStatePrefs.getString("sub_id_$videoKey", null)
            if (savedSubId != null) {
                val found = engine.getSubtitleTracks().find { it.id == savedSubId }
                if (found != null) {
                    engine.selectTrack(C.TRACK_TYPE_TEXT, found.groupIndex, found.trackIndex)
                }
            }
        }
        if (audioDisabled) {
            engine.disableTrackType(C.TRACK_TYPE_AUDIO)
        } else {
            val savedAudId = playerStatePrefs.getString("aud_id_$videoKey", null)
            if (savedAudId != null) {
                val found = engine.getAudioTracks().find { it.id == savedAudId }
                if (found != null) {
                    engine.selectTrack(C.TRACK_TYPE_AUDIO, found.groupIndex, found.trackIndex)
                }
            }
        }
        p.setPlaybackSpeed(playbackSpeed)
        p.repeatMode = if (loopMode == 1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        refreshTracks()
    }

    fun playNextInPlaylist() {
        if (playlist.isEmpty()) return
        if (shuffleEnabled && playlist.size > 1) {
            val candidates = playlist.indices.filter { it != currentIndex }
            currentIndex = candidates.random()
        } else if (currentIndex + 1 < playlist.size) {
            currentIndex += 1
        } else if (loopMode == 2) {
            currentIndex = 0
        } else {
            exitPlayerCleanly()
        }
    }

    fun playPreviousInPlaylist() {
        if (currentPosState.longValue > 4000L) {
            activePlayer?.seekTo(0L)
        } else if (currentIndex > 0) {
            currentIndex -= 1
        } else {
            activePlayer?.seekTo(0L)
        }
    }
    fun bootPlayerForCurrentVideo(targetDecoder: String, customStartPosMs: Long? = null) {
        playbackErrorMessage = null
        abPointAMs = -1L
        abPointBMs = -1L
        engine.resetRecoveryState()

        val posPrefs = context.getSharedPreferences("rinox_positions", Context.MODE_PRIVATE)
        val savedPos = if (settings.resumePlayback) posPrefs.getLong(currentVideo.path, 0L) else 0L
        val validResumePos = if (savedPos > 5000L && (currentVideo.durationMs <= 0L || savedPos < currentVideo.durationMs - 10_000L)) {
            savedPos
        } else 0L

        if (customStartPosMs == null && validResumePos > 5000L) {
            resumeBannerPosMs = validResumePos
            showResumeBanner = true
        } else {
            showResumeBanner = false
        }

        val startAt = customStartPosMs ?: 0L
        val player = engine.buildPlayer(
            decoderMode = targetDecoder,
            smoothPerformanceMode = settings.smoothPerformanceMode,
            pauseOnHeadphoneUnplug = settings.pauseOnUnplug,
            knownDurationMs = currentVideo.durationMs,
            onErrorFallback = { nextDec ->
                decoderMode = nextDec
                feedbackState.show("Auto-switching to $nextDec Decoder", Icons.Rounded.Memory)
                bootPlayerForCurrentVideo(nextDec, currentPosState.longValue)
            },
            onIoGlitchRecover = { lastSafePos ->
                val recoverAt = (lastSafePos + 1500L).coerceAtMost((durationState.longValue - 500L).coerceAtLeast(0L))
                feedbackState.show("Recovered stream glitch", Icons.Rounded.Refresh)
                engine.prepareMedia(currentVideo.uri, currentVideo.path, recoverAt, settings.autoLoadSubtitles, customSubUri, customSubName, preferDirectFileUri = false)
            },
            onDamagedOpeningSkipped = { jumpedPosMs ->
                currentPosState.longValue = jumpedPosMs
                feedbackState.show("Skipped damaged opening (${FormatUtils.formatDuration(jumpedPosMs)})", Icons.Rounded.FastForward)
            },
            onFatalError = { errMsg ->
                playbackErrorMessage = errMsg
                isPlaying = false
            },
            onVideoEnded = {
                settingsManager.markVideoWatched(currentVideo.path)
                posPrefs.edit().remove(currentVideo.path).apply()
                playNextInPlaylist()
            },
            onTracksChanged = {
                applySavedTrackPreferences()
            }
        )

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    videoAspectRatio = (videoSize.width * par) / videoSize.height.toFloat()
                }
            }
        })

        activePlayer = player
        var initialSubUri: Uri? = customSubUri
        var initialSubName: String? = customSubName
        if (initialSubUri == null && currentVideo.path.isNotEmpty()) {
            val savedOnlinePrefs = context.getSharedPreferences("rinox_saved_online_subs", Context.MODE_PRIVATE)
            val savedPath = savedOnlinePrefs.getString("sub_path_${currentVideo.path.hashCode()}", null)
            if (!savedPath.isNullOrEmpty()) {
                val savedFile = File(savedPath)
                if (savedFile.exists() && savedFile.length() > 10L) {
                    initialSubUri = Uri.fromFile(savedFile)
                    initialSubName = savedFile.name
                    activeLocalSubFile = savedFile
                }
            }
        }
        engine.prepareMedia(currentVideo.uri, currentVideo.path, startAt, settings.autoLoadSubtitles, initialSubUri, initialSubName)
        engine.applySmoothVolume(if (isMuted) 0 else smoothVolumeState.floatValue.roundToInt())
        applyBrightnessFloat(smoothBrightnessState.floatValue, showHud = false)
        settingsManager.saveLastPlayedPath(currentVideo.path)
    }

    LaunchedEffect(currentIndex) {
        customSubUri = null
        customSubName = null
        activeLocalSubFile = null
        isFullDisplayOverscan = false
        decoderMode = settings.defaultDecoder
        subtitlesDisabled = playerStatePrefs.getBoolean("sub_off_$videoKey", false)
        audioDisabled = playerStatePrefs.getBoolean("aud_off_$videoKey", false)
        aspectIndex = playerStatePrefs.getInt("aspect_$videoKey", 0).coerceIn(0, 3)
        zoomScaleState.floatValue = playerStatePrefs.getFloat("zoom_$videoKey", 1f).coerceIn(0.5f, 4.0f)
        panXState.floatValue = playerStatePrefs.getFloat("panx_$videoKey", 0f)
        panYState.floatValue = playerStatePrefs.getFloat("pany_$videoKey", 0f)
        subOffsetX = playerStatePrefs.getFloat("sub_ox_$videoKey", 0f)
        subOffsetY = playerStatePrefs.getFloat("sub_oy_$videoKey", 0f)
        bootPlayerForCurrentVideo(decoderMode)
    }

    LaunchedEffect(showResumeBanner) {
        if (showResumeBanner) {
            delay(6500L)
            showResumeBanner = false
        }
    }

    LaunchedEffect(activePlayer) {
        while (activePlayer != null) {
            val p = activePlayer
            if (p != null) {
                val cur = p.currentPosition.coerceAtLeast(0L)
                val dur = p.duration.coerceAtLeast(currentVideo.durationMs).coerceAtLeast(1L)
                currentPosState.longValue = cur
                durationState.longValue = dur
                isPlaying = p.isPlaying

                val fmtFps = p.videoFormat?.frameRate ?: 0f
                if (fmtFps > 1f && fmtFps <= 240f) {
                    liveFps = fmtFps.roundToInt()
                }

                if (abPointAMs >= 0L && abPointBMs > abPointAMs + 500L && cur >= abPointBMs) {
                    p.seekTo(abPointAMs)
                }

                if (cur > 3000L && cur < dur - 5000L && settings.resumePlayback) {
                    context.getSharedPreferences("rinox_positions", Context.MODE_PRIVATE)
                        .edit().putLong(currentVideo.path, cur).apply()
                }
            }
            delay(500L)
        }
    }

    LaunchedEffect(sleepTimerMinutes) {
        if (sleepTimerMinutes > 0) {
            sleepRemainingSec = sleepTimerMinutes * 60
            while (sleepRemainingSec > 0 && sleepTimerMinutes > 0) {
                delay(1000L)
                sleepRemainingSec -= 1
            }
            if (sleepTimerMinutes > 0 && sleepRemainingSec <= 0) {
                sleepTimerMinutes = 0
                activePlayer?.pause()
                isPlaying = false
                feedbackState.show("Sleep timer paused playback", Icons.Rounded.Bedtime)
            }
        } else {
            sleepRemainingSec = 0
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, activeRightSheet) {
        if (controlsVisible && isPlaying && activeRightSheet == PlayerRightSheet.NONE && !isInPipMode) {
            delay(4000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(lockIconVisible, isLocked) {
        if (isLocked && lockIconVisible) {
            delay(3000L)
            lockIconVisible = false
        }
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            try {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT
                }
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.hide(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } catch (_: Exception) {}
        }
        onDispose {
            exitPlayerCleanly()
        }
    }

    DisposableEffect(isPlaying) {
        val window = activity?.window
        if (isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {}
    }

    DisposableEffect(lifecycleOwner, backgroundPlayEnabled, isInPipMode, currentVideo.displayName) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode) {
                if (backgroundPlayEnabled) {
                    isSurfaceDetachedForBg = true
                    surfaceViewRef?.let { activePlayer?.clearVideoSurfaceView(it) }
                    BackgroundAudioService.activeEngineRef = engine
                    BackgroundAudioService.onServiceStopPlayback = {
                        isPlaying = false
                        isSurfaceDetachedForBg = false
                    }
                    val started = BackgroundAudioService.start(context, currentVideo.displayName)
                    if (started) {
                        activePlayer?.playWhenReady = true
                        activePlayer?.play()
                    } else {
                        isSurfaceDetachedForBg = false
                        activePlayer?.pause()
                        isPlaying = false
                    }
                } else {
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
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler {
        when {
            showAiTranslateDialog -> showAiTranslateDialog = false
            showOnlineSubDialog -> showOnlineSubDialog = false
            showInAppSubBrowser -> showInAppSubBrowser = false
            activeRightSheet != PlayerRightSheet.NONE -> activeRightSheet = PlayerRightSheet.NONE
            isLocked -> {
                lockIconVisible = true
                feedbackState.show("Screen Locked. Tap lock icon to unlock.", Icons.Rounded.Lock)
            }
            else -> exitPlayerCleanly()
        }
    }

    val currentResizeMode = aspectModes[aspectIndex].first

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { viewportSize = it }
    ) {
        IsolatedVideoSurfaceLayer(
            boundPlayer = activePlayer,
            boundAspect = videoAspectRatio,
            boundResizeMode = currentResizeMode,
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
            subOffsetY = subOffsetY,
            onSubtitleDragged = { dx, dy ->
                subOffsetX += dx
                subOffsetY += dy
            },
            onSubtitlePinched = { zoom ->
                dynamicSubSizeSp = (dynamicSubSizeSp * zoom).coerceIn(10f, 54f)
            }
        )

        if (nightModeEnabled) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x45FF8F00))
            )
        }

        if (!isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked) {
                        if (!isLocked) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (zoomScaleState.floatValue * zoom).coerceIn(0.5f, 4.0f)
                                if (abs(nextScale - zoomScaleState.floatValue) > 0.005f) {
                                    isFullDisplayOverscan = false
                                    zoomScaleState.floatValue = nextScale
                                    zoomHudText = "Zoom ${(nextScale * 100).roundToInt()}%"
                                    zoomHudTriggerId += 1
                                }
                                if (zoomScaleState.floatValue > 1.01f) {
                                    panXState.floatValue += pan.x
                                    panYState.floatValue += pan.y
                                } else {
                                    panXState.floatValue = 0f
                                    panYState.floatValue = 0f
                                }
                            }
                        }
                    }
                    .pointerInput(isLocked, settings.enableEdgeSwipes) {
                        if (!isLocked && settings.enableEdgeSwipes) {
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val totalW = size.width.toFloat().coerceAtLeast(1f)
                                val totalH = size.height.toFloat().coerceAtLeast(1f)
                                val startX = firstDown.position.x
                                val startY = firstDown.position.y
                                val isLeftEdge = startX < totalW * 0.42f
                                val isRightEdge = startX > totalW * 0.58f
                                var gestureMode = 0
                                var startVal = 0f

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activePointers = event.changes.filter { it.pressed }
                                    if (activePointers.isEmpty() || activePointers.size > 1) {
                                        if (gestureMode != 0) {
                                            isEdgeDragging = false
                                            edgeHudDismissTrigger += 1
                                        }
                                        break
                                    }
                                    val ch = activePointers.first()
                                    val dx = ch.position.x - startX
                                    val dy = ch.position.y - startY

                                    if (gestureMode == 0 && (abs(dx) > 22f || abs(dy) > 22f)) {
                                        if (abs(dy) > abs(dx) * 1.25f) {
                                            if (isRightEdge) {
                                                gestureMode = 1
                                                startVal = smoothVolumeState.floatValue
                                                isEdgeDragging = true
                                            } else if (isLeftEdge) {
                                                gestureMode = 2
                                                startVal = smoothBrightnessState.floatValue
                                                isEdgeDragging = true
                                            }
                                        } else {
                                            gestureMode = -1
                                        }
                                    }

                                    if (gestureMode == 1) {
                                        ch.consume()
                                        val deltaPct = (-dy / (totalH * 0.65f)) * 100f
                                        applyVolumeFloat(startVal + deltaPct, showHud = true)
                                    } else if (gestureMode == 2) {
                                        ch.consume()
                                        val deltaPct = (-dy / (totalH * 0.65f)) * 100f
                                        applyBrightnessFloat(startVal + deltaPct, showHud = true)
                                    }
                                }
                            }
                        }
                    }

                    .pointerInput(isLocked, settings.seekStepSeconds) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (activeRightSheet != PlayerRightSheet.NONE) {
                                    activeRightSheet = PlayerRightSheet.NONE
                                    return@detectTapGestures
                                }
                                if (isLocked) {
                                    lockIconVisible = !lockIconVisible
                                    return@detectTapGestures
                                }
                                val now = System.currentTimeMillis()
                                val isDoubleTapWindow = (now - lastTapTimestamp) < 420L && accumulatedSeekSec != 0
                                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                if (isDoubleTapWindow) {
                                    val isRightSide = offset.x > widthPx / 2f
                                    val step = if (isRightSide) settings.seekStepSeconds else -settings.seekStepSeconds
                                    accumulatedSeekSec += step
                                    lastTapTimestamp = now
                                    val targetMs = (currentPosState.longValue + step * 1000L).coerceIn(0L, durationState.longValue)
                                    activePlayer?.seekTo(targetMs)
                                    currentPosState.longValue = targetMs
                                    isTapSeekHud = true
                                    hudText = if (accumulatedSeekSec > 0) "+${accumulatedSeekSec}s" else "${accumulatedSeekSec}s"
                                    scope.launch {
                                        val snap = lastTapTimestamp
                                        delay(750L)
                                        if (lastTapTimestamp == snap) {
                                            accumulatedSeekSec = 0
                                            hudText = null
                                            isTapSeekHud = false
                                        }
                                    }
                                } else {
                                    accumulatedSeekSec = 0
                                    controlsVisible = !controlsVisible
                                }
                            },
                                onDoubleTap = { offset ->
                                if (!isLocked) {
                                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                    val isRightSide = offset.x > widthPx / 2f
                                    val step = if (isRightSide) settings.seekStepSeconds else -settings.seekStepSeconds
                                    accumulatedSeekSec = step
                                    lastTapTimestamp = System.currentTimeMillis()
                                    val targetMs = (currentPosState.longValue + step * 1000L).coerceIn(0L, durationState.longValue)
                                    activePlayer?.seekTo(targetMs)
                                    currentPosState.longValue = targetMs
                                    isTapSeekHud = true
                                    hudText = if (accumulatedSeekSec > 0) "+${accumulatedSeekSec}s" else "${accumulatedSeekSec}s"
                                    scope.launch {
                                        val snap = lastTapTimestamp
                                        delay(750L)
                                        if (lastTapTimestamp == snap) {
                                            accumulatedSeekSec = 0
                                            hudText = null
                                            isTapSeekHud = false
                                        }
                                    }
                                }
                            },

                            onLongPress = {
                                if (!isLocked && activePlayer != null) {
                                    is2xHolding = true
                                    activePlayer?.setPlaybackSpeed(2.0f)
                                    isTapSeekHud = false
                                    hudText = "2.0x Speed"
                                }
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
            visible = zoomHudVisible && zoomHudText != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
        ) {
            Box(
                modifier = Modifier
                    .liquidGlassSurface(shape = CircleShape, active = true)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    text = zoomHudText ?: "",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (hudText != null && !isInPipMode) {
            val isRightSeek = isTapSeekHud && hudText!!.startsWith("+")
            val isLeftSeek = isTapSeekHud && hudText!!.startsWith("-")
            Box(
                modifier = Modifier
                    .align(
                        when {
                            isRightSeek -> Alignment.CenterEnd
                            isLeftSeek -> Alignment.CenterStart
                            else -> Alignment.Center
                        }
                    )
                    .padding(horizontal = if (isTapSeekHud) 34.dp else 0.dp)
                    .liquidGlassSurface(shape = CircleShape, active = true)
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text(text = hudText!!, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (showResumeBanner && !isInPipMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = if (controlsVisible) 136.dp else 28.dp)
                    .liquidGlassSurface(shape = CircleShape, active = true)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "Continue from ${FormatUtils.formatDuration(resumeBannerPosMs)}?",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "RESUME",
                    color = RinoxCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        activePlayer?.seekTo(resumeBannerPosMs)
                        currentPosState.longValue = resumeBannerPosMs
                        showResumeBanner = false
                    }
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = Color.LightGray,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { showResumeBanner = false }
                )
            }
        }
        if (isLocked && lockIconVisible && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .size(46.dp)
                    .liquidGlassSurface(shape = CircleShape, active = true)
                    .clickable {
                        isLocked = false
                        controlsVisible = true
                        feedbackState.show("Screen Unlocked", Icons.Rounded.LockOpen)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = RinoxCyan, modifier = Modifier.size(22.dp))
            }
        }

        if (!isLocked && controlsVisible && !isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .liquidGlassSurface(shape = CircleShape)
                            .clickable { exitPlayerCleanly() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentVideo.displayName,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                shadow = Shadow(color = Color.Black, blurRadius = 8f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                            TopStatusTelemetryPill(
                            liveFps = liveFps,
                            showClock = playerStatePrefs.getBoolean("show_clock", true),
                            showBattery = playerStatePrefs.getBoolean("show_battery", true),
                            showFps = playerStatePrefs.getBoolean("show_fps", true)
                        )                         
                    }
                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MxRoundTextButton(
                            text = decoderMode,
                            active = decoderMode != "HW",
                            onClick = {
                                val next = when (decoderMode) {
                                    "HW" -> "HW+"
                                    "HW+" -> "SW"
                                    else -> "HW"
                                }
                                decoderMode = next
                                feedbackState.show("Decoder: $next", Icons.Rounded.Memory)
                                bootPlayerForCurrentVideo(next, currentPosState.longValue)
                            }
                        )

                        MxRoundCircleButton(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            active = audioTracks.any { it.isSelected } && !audioDisabled,
                            onClick = {
                                refreshTracks()
                                activeRightSheet = PlayerRightSheet.AUDIO
                            }
                        )

                        MxRoundCircleButton(
                            icon = Icons.Rounded.Subtitles,
                            active = (subTracks.any { it.isSelected } || customSubUri != null) && !subtitlesDisabled,
                            onClick = {
                                refreshTracks()
                                activeRightSheet = PlayerRightSheet.SUBTITLES
                            }
                        )

                        MxRoundCircleButton(
                            icon = Icons.Rounded.MoreVert,
                            active = activeRightSheet == PlayerRightSheet.MAIN_MENU,
                            onClick = {
                                refreshTracks()
                                activeRightSheet = PlayerRightSheet.MAIN_MENU
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .liquidGlassSurface(shape = CircleShape, active = quickRowExpanded)
                            .clickable { quickRowExpanded = !quickRowExpanded },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (quickRowExpanded) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                            contentDescription = "Expand Quick Tools",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = quickRowExpanded,
                        enter = fadeIn() + slideInHorizontally { -it / 2 },
                        exit = fadeOut() + slideOutHorizontally { -it / 2 },
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.CameraAlt,
                                    label = "Screenshot",
                                    onClick = { captureScreenshot() }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Contrast,
                                    label = "AMOLED",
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
                                    icon = Icons.Rounded.Headphones,
                                    label = "Background",
                                    active = backgroundPlayEnabled,
                                    onClick = {
                                        backgroundPlayEnabled = !backgroundPlayEnabled
                                        if (!backgroundPlayEnabled) {
                                            isSurfaceDetachedForBg = false
                                            BackgroundAudioService.stop(context)
                                        }
                                        feedbackState.show(
                                            if (backgroundPlayEnabled) "Background Audio ON" else "Background Audio OFF",
                                            Icons.Rounded.Headphones
                                        )
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    textOverride = "${String.format(Locale.US, "%.1f", playbackSpeed)}x",
                                    label = "Speed",
                                    active = playbackSpeed != 1.0f,
                                    onClick = { activeRightSheet = PlayerRightSheet.SPEED }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.ScreenRotation,
                                    label = "Rotate",
                                    onClick = {
                                        val isLand = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                        activity?.requestedOrientation = if (isLand) {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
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
                                    icon = Icons.Rounded.GraphicEq,
                                    label = "Equalizer",
                                    active = selectedEqPreset >= 0,
                                    onClick = { activeRightSheet = PlayerRightSheet.EQUALIZER }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = if (loopMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    label = if (loopMode == 1) "Loop One" else if (loopMode == 2) "Loop All" else "Loop",
                                    active = loopMode != 0,
                                    onClick = {
                                        loopMode = (loopMode + 1) % 3
                                        activePlayer?.repeatMode = if (loopMode == 1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                        val msg = when (loopMode) {
                                            1 -> "Loop Current Video"
                                            2 -> "Loop All Playlist"
                                            else -> "Loop Off"
                                        }
                                        feedbackState.show(msg, Icons.Rounded.Repeat)
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Bedtime,
                                    label = if (sleepTimerMinutes > 0) "${sleepRemainingSec / 60}m" else "Sleep",
                                    active = sleepTimerMinutes > 0,
                                    onClick = { activeRightSheet = PlayerRightSheet.SLEEP }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.NightsStay,
                                    label = "Night",
                                    active = nightModeEnabled,
                                    onClick = {
                                        nightModeEnabled = !nightModeEnabled
                                        feedbackState.show(
                                            if (nightModeEnabled) "Night Eye Filter ON" else "Night Eye Filter OFF",
                                            Icons.Rounded.NightsStay
                                        )
                                    }
                                )
                            }
                            item {
                                MxLabeledCircleItem(
                                    icon = Icons.Rounded.Shuffle,
                                    label = "Shuffle",
                                    active = shuffleEnabled,
                                    onClick = {
                                        shuffleEnabled = !shuffleEnabled
                                        feedbackState.show(
                                            if (shuffleEnabled) "Shuffle ON" else "Shuffle OFF",
                                            Icons.Rounded.Shuffle
                                        )
                                    }
                                )
                            }
                            item {
                                val abLabel = when {
                                    abPointAMs < 0L -> "A-B"
                                    abPointBMs < 0L -> "Set B"
                                    else -> "Clear A-B"
                                }
                                MxLabeledCircleItem(
                                    textOverride = "A-B",
                                    label = abLabel,
                                    active = abPointAMs >= 0L,
                                    onClick = {
                                        val cur = currentPosState.longValue
                                        when {
                                            abPointAMs < 0L -> {
                                                abPointAMs = cur
                                                feedbackState.show("Point A set: ${FormatUtils.formatDuration(cur)}", Icons.Rounded.Repeat)
                                            }
                                            abPointBMs < 0L -> {
                                                if (cur > abPointAMs + 500L) {
                                                    abPointBMs = cur
                                                    feedbackState.show("A-B Loop Active", Icons.Rounded.Repeat)
                                                } else {
                                                    feedbackState.show("Point B must be after Point A", Icons.Rounded.ErrorOutline, error = true)
                                                }
                                            }
                                            else -> {
                                                abPointAMs = -1L
                                                abPointBMs = -1L
                                                feedbackState.show("A-B Loop Cleared", Icons.Rounded.Repeat)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                val safeDur = durationState.longValue.coerceAtLeast(1L)
                val safePos = currentPosState.longValue.coerceIn(0L, safeDur)
                val rightTimeText = if (showRemainingTime) {
                    "-${FormatUtils.formatDuration((safeDur - safePos).coerceAtLeast(0L))}"
                } else {
                    FormatUtils.formatDuration(safeDur)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = FormatUtils.formatDuration(safePos),
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = Shadow(color = Color.Black, blurRadius = 6f)
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = safePos.toFloat(),
                        onValueChange = { newVal ->
                            val target = newVal.toLong()
                            currentPosState.longValue = target
                            activePlayer?.seekTo(target)
                        },
                        valueRange = 0f..safeDur.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = if (seekBarFlat) Color.Transparent else RinoxCyan,
                            activeTrackColor = RinoxCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = rightTimeText,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            shadow = Shadow(color = Color.Black, blurRadius = 6f)
                        ),
                        modifier = Modifier.clickable {
                            showRemainingTime = !showRemainingTime
                        }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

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
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock Screen", tint = Color.White, modifier = Modifier.size(19.dp))
                    }

                    Row(
                        modifier = Modifier
                            .widthIn(min = 216.dp)
                            .liquidGlassSurface(shape = CircleShape)
                            .padding(horizontal = 24.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { playPreviousInPlaylist() }
                        )
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier
                                .size(36.dp)
                                .clickable {
                                    val p = activePlayer ?: return@clickable
                                    if (p.isPlaying) {
                                        p.pause()
                                    } else {
                                        p.playWhenReady = true
                                        p.play()
                                    }
                                }
                        )
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable { playNextInPlaylist() }
                        )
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
                                .liquidGlassSurface(shape = CircleShape, active = aspectIndex != 0 && !isFullDisplayOverscan)
                                .clickable {
                                    isFullDisplayOverscan = false
                                    aspectIndex = (aspectIndex + 1) % aspectModes.size
                                    zoomScaleState.floatValue = 1f
                                    panXState.floatValue = 0f
                                    panYState.floatValue = 0f
                                    feedbackState.show("Aspect: ${aspectModes[aspectIndex].second}", Icons.Rounded.AspectRatio)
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
                                            val aspect = Rational(16, 9)
                                            val params = PictureInPictureParams.Builder()
                                                .setAspectRatio(aspect)
                                                .build()
                                            activity?.enterPictureInPictureMode(params)
                                        } catch (_: Exception) {
                                            feedbackState.show("PiP not supported on this device", Icons.Rounded.ErrorOutline, error = true)
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = activeRightSheet != PlayerRightSheet.NONE && !isInPipMode,
            enter = fadeIn() + slideInHorizontally { it },
            exit = fadeOut() + slideOutHorizontally { it },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(292.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 12.dp, horizontal = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeRightSheet != PlayerRightSheet.MAIN_MENU) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { activeRightSheet = PlayerRightSheet.MAIN_MENU }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    val sheetTitle = when (activeRightSheet) {
                        PlayerRightSheet.MAIN_MENU -> "Player Controls"
                        PlayerRightSheet.AUDIO -> "Audio Track"
                        PlayerRightSheet.SUBTITLES -> "Subtitles"
                        PlayerRightSheet.SUB_STYLE -> "Subtitle Style"
                        PlayerRightSheet.SPEED -> "Playback Speed"
                        PlayerRightSheet.SLEEP -> "Sleep Timer"
                        PlayerRightSheet.EQUALIZER -> "Audio Equalizer"
                        else -> ""
                    }
                    Text(
                        text = sheetTitle,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.LightGray,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { activeRightSheet = PlayerRightSheet.NONE }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeRightSheet) {
                        PlayerRightSheet.MAIN_MENU -> {
                            PanelActionRow(
                                icon = Icons.Rounded.Contrast,
                                label = "AMOLED Color: ${if (vividColorEnabled) "ON" else "OFF"}"
                            ) {
                                vividColorEnabled = !vividColorEnabled
                                feedbackState.show(
                                    if (vividColorEnabled) "AMOLED Color Boost ON" else "Standard Color",
                                    Icons.Rounded.Contrast
                                )
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.Headphones,
                                label = "Background Audio: ${if (backgroundPlayEnabled) "ON" else "OFF"}"
                            ) {
                                backgroundPlayEnabled = !backgroundPlayEnabled
                                if (!backgroundPlayEnabled) {
                                    isSurfaceDetachedForBg = false
                                    BackgroundAudioService.stop(context)
                                }
                                feedbackState.show(
                                    if (backgroundPlayEnabled) "Background Audio ON" else "Background Audio OFF",
                                    Icons.Rounded.Headphones
                                )
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.NightsStay,
                                label = "Night Eye Filter: ${if (nightModeEnabled) "ON" else "OFF"}"
                            ) {
                                nightModeEnabled = !nightModeEnabled
                                feedbackState.show(
                                    if (nightModeEnabled) "Night Eye Filter ON" else "Night Eye Filter OFF",
                                    Icons.Rounded.NightsStay
                                )
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.LinearScale,
                                label = "Seekbar Style: ${if (seekBarFlat) "Flat" else "Standard"}"
                            ) {
                                seekBarFlat = !seekBarFlat
                                feedbackState.show(
                                    if (seekBarFlat) "Flat Seekbar" else "Standard Seekbar",
                                    Icons.Rounded.LinearScale
                                )
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.Speed,
                                label = "Playback Speed (${String.format(Locale.US, "%.2f", playbackSpeed)}x)"
                            ) {
                                activeRightSheet = PlayerRightSheet.SPEED
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.GraphicEq,
                                label = "Equalizer"
                            ) {
                                activeRightSheet = PlayerRightSheet.EQUALIZER
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.Bedtime,
                                label = "Sleep Timer"
                            ) {
                                activeRightSheet = PlayerRightSheet.SLEEP
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.Subtitles,
                                label = "Subtitle Style & Sync"
                            ) {
                                activeRightSheet = PlayerRightSheet.SUB_STYLE
                            }
                        }
                        PlayerRightSheet.AUDIO -> {
                            SelectableOptionRow(
                                label = "Disable Audio",
                                selected = audioDisabled
                            ) {
                                audioDisabled = true
                                engine.disableTrackType(C.TRACK_TYPE_AUDIO)
                                feedbackState.show("Audio Disabled", Icons.AutoMirrored.Rounded.VolumeOff)
                            }
                            audioTracks.forEach { track ->
                                SelectableOptionRow(
                                    label = track.label,
                                    selected = track.isSelected && !audioDisabled
                                ) {
                                    audioDisabled = false
                                    playerStatePrefs.edit().putString("aud_id_$videoKey", track.id).apply()
                                    engine.selectTrack(C.TRACK_TYPE_AUDIO, track.groupIndex, track.trackIndex)
                                    refreshTracks()
                                    feedbackState.show("Audio: ${track.label}", Icons.AutoMirrored.Rounded.VolumeUp)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Audio Sync: ${audioSyncOffsetMs} ms",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        audioSyncOffsetMs -= 100L
                                        feedbackState.show("Audio Delay: ${audioSyncOffsetMs}ms", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("-0.1s", color = Color.White, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        audioSyncOffsetMs = 0L
                                        feedbackState.show("Audio Delay Reset", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reset", color = RinoxCyan, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        audioSyncOffsetMs += 100L
                                        feedbackState.show("Audio Delay: +${audioSyncOffsetMs}ms", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("+0.1s", color = Color.White, fontSize = 12.sp) }
                            }
                        }
                        PlayerRightSheet.SUBTITLES -> {
                            PanelActionRow(icon = Icons.Rounded.Folder, label = "Browse Device Subtitles") {
                                activeRightSheet = PlayerRightSheet.NONE
                                showInAppSubBrowser = true
                            }
                            PanelActionRow(icon = Icons.Rounded.FolderOpen, label = "System File Picker") {
                                activeRightSheet = PlayerRightSheet.NONE
                                subPickerLauncher.launch(arrayOf("*/*"))
                            }
                            PanelActionRow(icon = Icons.Rounded.CloudDownload, label = "Download Online Subtitles") {
                                activeRightSheet = PlayerRightSheet.NONE
                                showOnlineSubDialog = true
                            }
                            PanelActionRow(icon = Icons.Rounded.Translate, label = "AI Translate Subtitle") {
                                activeRightSheet = PlayerRightSheet.NONE
                                showAiTranslateDialog = true
                            }
                            PanelActionRow(icon = Icons.Rounded.Tune, label = "Subtitle Style & Sync") {
                                activeRightSheet = PlayerRightSheet.SUB_STYLE
                            }
                            SelectableOptionRow(
                                label = "Disable Subtitles",
                                selected = subtitlesDisabled
                            ) {
                                subtitlesDisabled = true
                                engine.disableTrackType(C.TRACK_TYPE_TEXT)
                                feedbackState.show("Subtitles Off", Icons.Rounded.SubtitlesOff)
                            }
                            subTracks.forEach { track ->
                                SelectableOptionRow(
                                    label = track.label,
                                    selected = track.isSelected && !subtitlesDisabled
                                ) {
                                    subtitlesDisabled = false
                                    playerStatePrefs.edit().putString("sub_id_$videoKey", track.id).apply()
                                    engine.selectTrack(C.TRACK_TYPE_TEXT, track.groupIndex, track.trackIndex)
                                    refreshTracks()
                                    feedbackState.show("Subtitle: ${track.label}", Icons.Rounded.Subtitles)
                                }
                            }
                        }
                        PlayerRightSheet.SUB_STYLE -> {
                            Text("Font Size: ${dynamicSubSizeSp.roundToInt()} sp", color = Color.White, fontSize = 12.5.sp)
                            Slider(
                                value = dynamicSubSizeSp,
                                onValueChange = { dynamicSubSizeSp = it },
                                valueRange = 12f..48f,
                                colors = SliderDefaults.colors(thumbColor = RinoxCyan, activeTrackColor = RinoxCyan)
                            )
                            Text("Vertical Position", color = Color.White, fontSize = 12.5.sp)
                            Slider(
                                value = subBottomPaddingFraction,
                                onValueChange = { subBottomPaddingFraction = it },
                                valueRange = 0.02f..0.40f,
                                colors = SliderDefaults.colors(thumbColor = RinoxCyan, activeTrackColor = RinoxCyan)
                            )
                            Text("Background Opacity: ${(subBgOpacity * 100).roundToInt()}%", color = Color.White, fontSize = 12.5.sp)
                            Slider(
                                value = subBgOpacity,
                                onValueChange = { subBgOpacity = it },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = RinoxCyan, activeTrackColor = RinoxCyan)
                            )
                            val colorNames = listOf("White", "Yellow", "Cyan", "Green", "Magenta")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(colorNames.size) { idx ->
                                    FilterChip(
                                        selected = subTextColorIndex == idx,
                                        onClick = { subTextColorIndex = idx },
                                        label = { Text(colorNames[idx], fontSize = 10.sp) }
                                    )
                                }
                            }
                            Text(
                                text = "Subtitle Sync: ${subSyncOffsetMs} ms",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        subSyncOffsetMs -= 100L
                                        feedbackState.show("Sub Delay: ${subSyncOffsetMs}ms", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("-0.1s", color = Color.White, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        subSyncOffsetMs = 0L
                                        feedbackState.show("Sub Delay Reset", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reset", color = RinoxCyan, fontSize = 12.sp) }
                                OutlinedButton(
                                    onClick = {
                                        subSyncOffsetMs += 100L
                                        feedbackState.show("Sub Delay: +${subSyncOffsetMs}ms", Icons.Rounded.Sync)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("+0.1s", color = Color.White, fontSize = 12.sp) }
                            }
                            PanelActionRow(
                                icon = Icons.Rounded.RestartAlt,
                                label = "Reset Subtitle Position"
                            ) {
                                subOffsetX = 0f
                                subOffsetY = 0f
                                subBottomPaddingFraction = 0.08f
                                feedbackState.show("Subtitle Position Reset", Icons.Rounded.RestartAlt)
                            }
                        }
                        PlayerRightSheet.SPEED -> {
                            val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
                            presets.forEach { spd ->
                                SelectableOptionRow(
                                    label = "${spd}x",
                                    selected = abs(playbackSpeed - spd) < 0.01f
                                ) {
                                    playbackSpeed = spd
                                    activePlayer?.setPlaybackSpeed(spd)
                                    feedbackState.show("Speed: ${spd}x", Icons.Rounded.Speed)
                                }
                            }
                        }

                        PlayerRightSheet.SLEEP -> {
                            val options = listOf(0 to "Off", 15 to "15 Minutes", 30 to "30 Minutes", 45 to "45 Minutes", 60 to "60 Minutes", 90 to "90 Minutes")
                            options.forEach { (mins, label) ->
                                SelectableOptionRow(
                                    label = label,
                                    selected = sleepTimerMinutes == mins
                                ) {
                                    sleepTimerMinutes = mins
                                    feedbackState.show(
                                        if (mins == 0) "Sleep Timer Off" else "Sleep Timer: $label",
                                        Icons.Rounded.Bedtime
                                    )
                                }
                            }
                        }

                        PlayerRightSheet.EQUALIZER -> {
                            val eqPresets = remember(activePlayer) { engine.getEqualizerPresets() }
                            SelectableOptionRow(
                                label = "Flat / Off",
                                selected = selectedEqPreset < 0
                            ) {
                                selectedEqPreset = -1
                                engine.applyEqualizerPreset(-1)
                                feedbackState.show("Equalizer Off", Icons.Rounded.GraphicEq)
                            }
                            eqPresets.forEachIndexed { idx, name ->
                                SelectableOptionRow(
                                    label = name,
                                    selected = selectedEqPreset == idx
                                ) {
                                    selectedEqPreset = idx
                                    engine.applyEqualizerPreset(idx)
                                    feedbackState.show("EQ: $name", Icons.Rounded.GraphicEq)
                                }
                            }
                        }

                        else -> {}
                    }
                }
            }
        }
        if (showInAppSubBrowser) {
            var currentBrowseDir by remember {
                mutableStateOf(
                    File(currentVideo.path).parentFile
                        ?: Environment.getExternalStorageDirectory()
                )
            }
            val subExts = remember { setOf("srt", "vtt", "ass", "ssa", "ttml", "xml", "sub", "smi") }
            val dirEntries = remember(currentBrowseDir) {
                val items = currentBrowseDir.listFiles()?.toList().orEmpty()
                val dirs = items.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase(Locale.US) }
                val files = items.filter { it.isFile && it.extension.lowercase(Locale.US) in subExts }.sortedBy { it.name.lowercase(Locale.US) }
                dirs + files
            }

            Dialog(
                onDismissRequest = { showInAppSubBrowser = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxHeight(0.80f)
                        .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = RinoxCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Select Subtitle File",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showInAppSubBrowser = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.LightGray)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val parent = currentBrowseDir.parentFile
                        if (parent != null && parent.canRead()) {
                            OutlinedButton(onClick = { currentBrowseDir = parent }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Up", color = Color.White, fontSize = 12.sp)
                            }
                        }
                        Text(
                            text = currentBrowseDir.absolutePath,
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (dirEntries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No subtitle files in this folder", color = Color.Gray, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(dirEntries, key = { it.absolutePath }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
                                        .clickable {
                                            if (entry.isDirectory) {
                                                currentBrowseDir = entry
                                            } else {
                                                activeLocalSubFile = entry
                                                customSubUri = Uri.fromFile(entry)
                                                customSubName = entry.name
                                                subtitlesDisabled = false
                                                playerStatePrefs.edit().putBoolean("sub_off_$videoKey", false).apply()
                                                val pos = activePlayer?.currentPosition ?: currentPosState.longValue
                                                engine.prepareMedia(currentVideo.uri, currentVideo.path, pos, true, customSubUri, customSubName)
                                                showInAppSubBrowser = false
                                                feedbackState.show("Loaded: ${entry.name}", Icons.Rounded.Subtitles)
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Subtitles,
                                        contentDescription = null,
                                        tint = if (entry.isDirectory) Color(0xFFFFD54F) else RinoxCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = entry.name,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showOnlineSubDialog) {
            var searchText by remember { mutableStateOf(OnlineSubtitleEngine.extractCleanSearchQuery(currentVideo.displayName)) }
            var selectedLang by remember { mutableStateOf("all") }
            var isSearching by remember { mutableStateOf(false) }
            var isDownloading by remember { mutableStateOf(false) }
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
                onDismissRequest = { if (!isDownloading) showOnlineSubDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxHeight(0.82f)
                        .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = RinoxCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Smart Subtitle Search", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { if (!isDownloading) showOnlineSubDialog = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.LightGray)
                        }
                    }

                    if (videoIdentity != null) {
                        val tags = buildList {
                            videoIdentity?.seasonEpisodeTag?.let { add(it) }
                            videoIdentity?.year?.let { add(it) }
                            if (videoIdentity?.movieHash != null) add("Hash Ready")
                        }.joinToString(" • ")
                        if (tags.isNotEmpty()) {
                            Text("Detected: $tags", color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            singleLine = true,
                            placeholder = { Text("Movie or series title...", fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (!isSearching && searchText.trim().isNotEmpty()) {
                                    isSearching = true
                                    scope.launch {
                                        onlineSubResults = OnlineSubtitleEngine.searchAllSources(
                                            query = searchText,
                                            langCode = selectedLang,
                                            videoIdentity = videoIdentity
                                        )
                                        isSearching = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                        ) {
                            Text(if (isSearching) "..." else "Search", color = Color.White)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(OnlineSubtitleEngine.SEARCH_LANGUAGES) { (code, label) ->
                            FilterChip(
                                selected = selectedLang == code,
                                onClick = { selectedLang = code },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isSearching || isDownloading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = RinoxCyan)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    if (isDownloading) "Downloading & syncing subtitle..." else "Matching exact hash & release...",
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {

                        val list = onlineSubResults ?: emptyList()
                        if (list.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Tap Search to find matched subtitles", color = Color.Gray, fontSize = 13.sp)
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(list, key = { it.id }) { subItem ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
                                            .clickable {
                                                isDownloading = true
                                                scope.launch {
                                                    val downloaded = OnlineSubtitleEngine.downloadSubtitleToCache(
                                                        context = context,
                                                        item = subItem,
                                                        linkedVideoPath = currentVideo.path
                                                    )
                                                    isDownloading = false
                                                    if (downloaded != null) {
                                                        activeLocalSubFile = downloaded
                                                        customSubUri = Uri.fromFile(downloaded)
                                                        customSubName = subItem.fileName
                                                        subtitlesDisabled = false
                                                        val pos = activePlayer?.currentPosition ?: currentPosState.longValue
                                                        engine.prepareMedia(currentVideo.uri, currentVideo.path, pos, true, customSubUri, customSubName)
                                                        showOnlineSubDialog = false
                                                        feedbackState.show("Applied: ${subItem.languageName}", Icons.Rounded.Subtitles)
                                                    } else {
                                                        feedbackState.show("Subtitle download failed", Icons.Rounded.ErrorOutline, error = true)
                                                    }
                                                }
                                            }
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = subItem.fileName,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(subItem.languageName, color = RinoxCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            Text("• ${subItem.sourceSite}", color = Color.LightGray, fontSize = 11.sp)
                                            if (subItem.matchReason.isNotEmpty()) {
                                                Text("• ${subItem.matchReason}", color = Color(0xFF69F0AE), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAiTranslateDialog) {
            val sourceSub = findMatchingExternalSubFile()
            Dialog(onDismissRequest = { showAiTranslateDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("AI Subtitle Translator", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    if (sourceSub == null) {
                        Text(
                            "Load or download an external .srt subtitle first to translate it.",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = { showAiTranslateDialog = false }, modifier = Modifier.align(Alignment.End)) {
                            Text("OK", color = RinoxCyan)
                        }
                    } else {
                        Text("Select target language:", color = Color.LightGray, fontSize = 12.5.sp)
                        LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(OnlineSubtitleEngine.TRANSLATE_LANGUAGES) { (code, label) ->
                                SelectableOptionRow(label = label, selected = false) {
                                    showAiTranslateDialog = false
                                    isTranslatingSub = true
                                    isAiPillMinimized = false
                                    translateProgressPct = 1
                                    scope.launch {
                                        val translated = OnlineSubtitleEngine.translateSubtitleFile(
                                            context = context,
                                            sourceFile = sourceSub,
                                            targetLangCode = code,
                                            onProgress = { pct -> translateProgressPct = pct },
                                            onPartialReady = { partialFile ->
                                                customSubUri = Uri.fromFile(partialFile)
                                                customSubName = partialFile.name
                                                val pos = activePlayer?.currentPosition ?: currentPosState.longValue
                                                engine.prepareMedia(currentVideo.uri, currentVideo.path, pos, true, customSubUri, customSubName)
                                            }
                                        )
                                        isTranslatingSub = false
                                        if (translated != null) {
                                            activeLocalSubFile = translated
                                            customSubUri = Uri.fromFile(translated)
                                            customSubName = translated.name
                                            val pos = activePlayer?.currentPosition ?: currentPosState.longValue
                                            engine.prepareMedia(currentVideo.uri, currentVideo.path, pos, true, customSubUri, customSubName)
                                            feedbackState.show("Translated to $label", Icons.Rounded.Translate)
                                        } else {
                                            feedbackState.show("Translation failed", Icons.Rounded.ErrorOutline, error = true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isTranslatingSub && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 64.dp, end = 14.dp)
                    .offset { IntOffset(aiPillOffsetX.roundToInt(), aiPillOffsetY.roundToInt()) }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            aiPillOffsetX += dragAmount.x
                            aiPillOffsetY += dragAmount.y
                        }
                    }
                    .liquidGlassSurface(shape = CircleShape, active = true)
                    .clickable { isAiPillMinimized = !isAiPillMinimized }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = RinoxCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    if (!isAiPillMinimized) {
                        Text(
                            text = "AI Translating $translateProgressPct%",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandLess,
                            contentDescription = "Minimize",
                            tint = Color.LightGray,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "$translateProgressPct%",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        playbackErrorMessage?.let { errMsg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xDD000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .liquidGlassSurface(shape = RoundedCornerShape(22.dp), darkGlass = true)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(42.dp))
                    Text("Playback Error", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(errMsg, color = Color.LightGray, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { exitPlayerCleanly() }) {
                            Text("Close", color = Color.White)
                        }
                        Button(
                            onClick = {
                                val nextDec = if (decoderMode == "HW") "SW" else "HW+"
                                decoderMode = nextDec
                                bootPlayerForCurrentVideo(nextDec, currentPosState.longValue)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                        ) {
                            Text("Retry with SW", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
