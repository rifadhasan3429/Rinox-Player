package com.rinox.videoplayer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.rinox.videoplayer.data.*
import com.rinox.videoplayer.ui.components.*
import com.rinox.videoplayer.ui.screens.AccentPalette
import com.rinox.videoplayer.ui.screens.SettingsScreen
import com.rinox.videoplayer.ui.screens.VideoPlayerScreen
import com.rinox.videoplayer.ui.theme.*
import com.rinox.videoplayer.utils.FormatUtils
import com.rinox.videoplayer.utils.GitHubReleaseInfo
import com.rinox.videoplayer.utils.GitHubUpdateChecker
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
class MainActivity : ComponentActivity() {

    private var isInPipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val modes = display?.supportedModes
                val maxMode = modes?.maxByOrNull { it.refreshRate }
                if (maxMode != null) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = maxMode.modeId
                    }
                }
            } catch (_: Exception) {}
        }

        val externalUri: Uri? = intent?.data

        setContent {
            val context = LocalContext.current
            val view = LocalView.current
            val settingsManager = remember { SettingsManager(context) }
            var settings: AppSettings by remember { mutableStateOf(settingsManager.loadSettings()) }

            val isDark = settings.isDarkTheme
            val accentColor = AccentPalette.getOrElse(settings.accentIndex) { RinoxBlue }
            
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    WindowCompat.setDecorFitsSystemWindows(window, true)
                    window.statusBarColor = if (isDark) android.graphics.Color.parseColor("#0A0D12") else android.graphics.Color.parseColor("#F6F8FB")
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                }
            }
            

          RinoxPlayerTheme(darkTheme = isDark, accentColor = accentColor) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (isDark) DarkBg else LightBg
                ) {
                    RinoxAppContent(
                        settingsManager = settingsManager,
                        settings = settings,
                        onSettingsUpdated = { updated: AppSettings ->
                            settings = updated
                            settingsManager.saveSettings(updated)
                        },
                        isDark = isDark,
                        accentColor = accentColor,
                        isInPipMode = isInPipModeState,
                        initialExternalUri = externalUri
                    )
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RinoxAppContent(
    settingsManager: SettingsManager,
    settings: AppSettings,
    onSettingsUpdated: (AppSettings) -> Unit,
    isDark: Boolean,
    accentColor: Color,
    isInPipMode: Boolean,
    initialExternalUri: Uri?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repository = remember { VideoRepository(context) }

    var hasPermission by remember { mutableStateOf(checkStoragePermission(context)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkStoragePermission(context)
    }

    var availableUpdate by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableIntStateOf(0) }
    var pendingInstallRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    LaunchedEffect(Unit) {
        delay(2000L)
        val rel = GitHubUpdateChecker.checkForUpdate(context)
        if (rel != null) {
            availableUpdate = rel
        }
    }

    var showSignature by remember { mutableStateOf(true) }
    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            showSignature = true
            delay(3500L)
            showSignature = false
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "sigShine")
    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = -250f,
        targetValue = 750f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer"
    )
    var viewMode by remember {
        mutableStateOf(
            try {
                BrowserViewMode.valueOf(settingsManager.getSavedViewModeName())
            } catch (_: Exception) {
                BrowserViewMode.ALL_FOLDERS
            }
        )
    }
    var layoutMode by remember {
        mutableStateOf(if (settings.isGridView) BrowserLayoutMode.GRID else BrowserLayoutMode.LIST)
    }
    var sortOption by remember {
        mutableStateOf(
            try {
                SortOption.valueOf(settingsManager.getSavedSortOptionName())
            } catch (_: Exception) {
                SortOption.TITLE
            }
        )
    }
    var sortDirection by remember {
        mutableStateOf(
            try {
                SortDirection.valueOf(settingsManager.getSavedSortDirectionName())
            } catch (_: Exception) {
                SortDirection.ASCENDING
            }
        )
    }
    var cardFields by remember {
        mutableStateOf(
            BrowserCardFields(
                showSize = settings.showVideoSize,
                showFps = settings.showVideoFps,
                showNewTag = settings.showNewBadge
            )
        )
    }
    var showViewSortDialog by remember { mutableStateOf(false) }

    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeScreen by remember { mutableIntStateOf(0) }
    var openedFolder by remember { mutableStateOf<VideoFolder?>(null) }

    var folders by remember { mutableStateOf<List<VideoFolder>>(emptyList()) }
    var allVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var privateVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var initialSyncDone by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedVideoPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedFolderPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var batchCopyVideos by remember { mutableStateOf<List<VideoItem>?>(null) }
    var batchMoveVideos by remember { mutableStateOf<List<VideoItem>?>(null) }
    var batchCopyFolders by remember { mutableStateOf<List<VideoFolder>?>(null) }
    var batchMoveFolders by remember { mutableStateOf<List<VideoFolder>?>(null) }
    var batchProgressText by remember { mutableStateOf<String?>(null) }
    var activeBatchJob by remember { mutableStateOf<Job?>(null) }
    var activePlaylist by remember { mutableStateOf<List<VideoItem>?>(null) }
    var activeIndex by remember { mutableIntStateOf(0) }

    var isPrivacyUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinUnlockError by remember { mutableStateOf<String?>(null) }
    var videoToRename by remember { mutableStateOf<VideoItem?>(null) }
    var videoToCopy by remember { mutableStateOf<VideoItem?>(null) }
    var videoToMove by remember { mutableStateOf<VideoItem?>(null) }
    var videoToDelete by remember { mutableStateOf<VideoItem?>(null) }
    var videoProperties by remember { mutableStateOf<VideoItem?>(null) }

    var folderToRename by remember { mutableStateOf<VideoFolder?>(null) }
    var folderToCopy by remember { mutableStateOf<VideoFolder?>(null) }
    var folderToMove by remember { mutableStateOf<VideoFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<VideoFolder?>(null) }
    var folderProperties by remember { mutableStateOf<VideoFolder?>(null) }
    var availableTargetDirs by remember { mutableStateOf<List<File>>(emptyList()) }

    fun clearSelection() {
        isSelectionMode = false
        selectedVideoPaths = emptySet()
        selectedFolderPaths = emptySet()
    }

    fun formatBatchSummary(actionLabel: String, res: BatchOperationResult): String {
        return when {
            res.cancelled -> "$actionLabel cancelled (${res.succeededCount} done)"
            res.failedCount == 0 -> "$actionLabel ${res.succeededCount} item(s)"
            res.succeededCount == 0 -> "$actionLabel failed (${res.failedCount} item(s))"
            else -> "$actionLabel: ${res.succeededCount} succeeded, ${res.failedCount} failed"
        }
    }

    fun applyInMemorySort() {
        if (allVideos.isEmpty()) return
        val sortedVids = repository.sortVideos(allVideos, sortOption, sortDirection)
        allVideos = sortedVids
        val folderMap = sortedVids.groupBy { it.folderPath }
        val rawFolders = folderMap.map { (fPath, vids) ->
            val fName = vids.firstOrNull()?.folderName ?: File(fPath).name
            val sortedFolderVids = repository.sortVideos(vids, sortOption, sortDirection)
            VideoFolder(
                name = fName,
                path = fPath,
                videos = sortedFolderVids,
                totalSizeBytes = sortedFolderVids.sumOf { it.sizeBytes },
                hasUnwatched = sortedFolderVids.any { !it.isWatched }
            )
        }
        val sortedFlds = repository.sortFolders(rawFolders, sortOption, sortDirection)
        folders = sortedFlds
        if (openedFolder != null) {
            openedFolder = sortedFlds.find { it.path == openedFolder?.path }
        }
    }
    fun refreshMedia(silent: Boolean = false, userPullRefresh: Boolean = false) {
        if (!hasPermission) return
        scope.launch {
            if (userPullRefresh) {
                isManualRefreshing = true
            } else if (!silent && folders.isEmpty() && allVideos.isEmpty()) {
                val cached = repository.loadCachedMedia(settingsManager, sortOption, sortDirection)
                if (cached != null) {
                    folders = cached.first
                    allVideos = cached.second
                    if (openedFolder != null) {
                        openedFolder = cached.first.find { it.path == openedFolder?.path }
                    }
                    isLoading = false
                } else {
                    isLoading = true
                }
            }

            val (loadedFolders, loadedVideos) = repository.loadAllMedia(
                settings = settings,
                settingsManager = settingsManager,
                viewMode = viewMode,
                sortOption = sortOption,
                sortDirection = sortDirection
            )
            folders = loadedFolders
            allVideos = loadedVideos
            if (openedFolder != null) {
                openedFolder = loadedFolders.find { it.path == openedFolder?.path }
            }
            privateVideos = repository.loadPrivateVideos()
            if (isSelectionMode) {
                val validVidPaths = (loadedVideos + privateVideos).map { it.path }.toSet()
                val validFolderPaths = loadedFolders.map { it.path }.toSet()
                selectedVideoPaths = selectedVideoPaths.intersect(validVidPaths)
                selectedFolderPaths = selectedFolderPaths.intersect(validFolderPaths)
                if (selectedVideoPaths.isEmpty() && selectedFolderPaths.isEmpty()) {
                    isSelectionMode = false
                }
            }
            initialSyncDone = true
            if (userPullRefresh) delay(350L)
            isLoading = false
            isManualRefreshing = false
        }
    }

    val mediaDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Deleted successfully", Toast.LENGTH_SHORT).show()
            clearSelection()
            refreshMedia(silent = true)
        }
    }
    val pullRefreshConnection = remember {
        var accumulatedPull = 0f
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source == NestedScrollSource.Drag && available.y > 0f && !isManualRefreshing && !isSelectionMode) {
                    accumulatedPull += available.y
                    if (accumulatedPull > 95f) {
                        accumulatedPull = 0f
                        refreshMedia(userPullRefresh = true)
                    }
                } else {
                    accumulatedPull = 0f
                }
                return Offset.Zero
            }
        }
    }

    fun performBatchDelete(videosToRemove: List<VideoItem>) {
        if (videosToRemove.isEmpty() || activeBatchJob?.isActive == true) return
        activeBatchJob = scope.launch {
            batchProgressText = "Deleting ${videosToRemove.size} item(s)..."
            try {
                val remaining = repository.deleteMultipleVideos(videosToRemove)
                if (remaining.isEmpty()) {
                    Toast.makeText(context, "Deleted ${videosToRemove.size} item(s)", Toast.LENGTH_SHORT).show()
                    clearSelection()
                    refreshMedia(silent = true)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        val uris = remaining.map { it.uri }
                        val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, uris)
                        mediaDeleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                    } catch (_: Exception) {
                        Toast.makeText(context, "Some files could not be deleted", Toast.LENGTH_SHORT).show()
                        clearSelection()
                        refreshMedia(silent = true)
                    }
                } else {
                    val deletedCount = videosToRemove.size - remaining.size
                    Toast.makeText(context, "Deleted $deletedCount, failed ${remaining.size}", Toast.LENGTH_SHORT).show()
                    clearSelection()
                    refreshMedia(silent = true)
                }
            } finally {
                batchProgressText = null
            }
        }
    }
    DisposableEffect(hasPermission, lifecycleOwner) {
        var debounceJob: Job? = null
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                if (!hasPermission) return
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    delay(1200L)
                    refreshMedia(silent = true)
                }
            }
        }

        if (hasPermission) {
            try {
                context.contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
            } catch (_: Exception) {}
        }

        val lifeObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val permNow = checkStoragePermission(context)
                if (permNow != hasPermission) {
                    hasPermission = permNow
                }
                val pending = pendingInstallRelease
                if (pending != null && GitHubUpdateChecker.canInstallUnknownApps(context)) {
                    pendingInstallRelease = null
                    isDownloadingUpdate = true
                    updateDownloadProgress = 0
                    scope.launch {
                        GitHubUpdateChecker.downloadAndInstallInApp(
                            context = context,
                            release = pending,
                            onProgress = { pct -> updateDownloadProgress = pct },
                            onFinished = { _, msg ->
                                isDownloadingUpdate = false
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        )
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifeObserver)

        onDispose {
            debounceJob?.cancel()
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {}
            lifecycleOwner.lifecycle.removeObserver(lifeObserver)
        }
    }
    LaunchedEffect(initialExternalUri) {
        if (initialExternalUri != null) {
            val extItem = VideoItem(
                id = -1L,
                title = initialExternalUri.lastPathSegment ?: "External Video",
                displayName = initialExternalUri.lastPathSegment ?: "External Video",
                path = initialExternalUri.path ?: "",
                uri = initialExternalUri,
                folderName = "External",
                folderPath = "",
                durationMs = 0L,
                sizeBytes = 0L,
                width = 1920,
                height = 1080,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                mimeType = "video/*"
            )
            activePlaylist = listOf(extItem)
            activeIndex = 0
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && !initialSyncDone) {
            refreshMedia()
        }
    }

    LaunchedEffect(viewMode, sortOption, sortDirection) {
        if (initialSyncDone) {
            applyInMemorySort()
        }
    }

    if (activePlaylist != null) {
        VideoPlayerScreen(
            playlist = activePlaylist!!,
            initialIndex = activeIndex,
            settings = settings,
            settingsManager = settingsManager,
            accentColor = accentColor,
            isInPipMode = isInPipMode,
            onClose = {
                activePlaylist = null
                refreshMedia(silent = true)
            }
        )
        return
    }

    BackHandler(enabled = isSelectionMode || openedFolder != null || isSearchActive || activeScreen != 0) {
        when {
            isSelectionMode -> clearSelection()
            isSearchActive -> {
                isSearchActive = false
                searchQuery = ""
            }
            activeScreen != 0 -> {
                activeScreen = 0
                isPrivacyUnlocked = false
                pinInput = ""
                pinUnlockError = null
            }
            openedFolder != null -> openedFolder = null
        }
    }

    if (!hasPermission) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = RinoxBlue, modifier = Modifier.size(64.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Storage Access Required",
                color = if (isDark) Color.White else Color.Black,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Allow Rinox Player to scan, play, rename, copy, and organize your videos smoothly.",
                color = Color.Gray,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = {
                    val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                    permLauncher.launch(perms)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                        try {
                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
            ) {
                Text("Grant Storage Permission", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    if (activeScreen == 2) {
        SettingsScreen(
            settings = settings,
            onUpdateSettings = onSettingsUpdated,
            onRescanLibrary = { refreshMedia(userPullRefresh = true) },
            onBack = { activeScreen = 0 }
        )
        return
    }

    val textColor = if (isDark) Color.White else Color(0xFF111318)
    val subTextColor = if (isDark) Color(0xFF9AA3B2) else Color(0xFF5A6270)
    val chipBg = if (isDark) DarkCard else Color(0xFFEBF0F5)
    val dialogBg = if (isDark) DarkCard else Color.White

    val query = searchQuery.trim()
    val filteredFolders = remember(folders, query) {
        if (query.isEmpty()) folders
        else folders.filter { it.name.contains(query, ignoreCase = true) }
    }
    val filteredVideos = remember(allVideos, openedFolder, query) {
        val baseList = openedFolder?.videos ?: allVideos
        if (query.isEmpty()) baseList
        else baseList.filter { it.displayName.contains(query, ignoreCase = true) }
    }
    val isShowingVideosList = openedFolder != null || viewMode == BrowserViewMode.FILES || query.isNotEmpty()
    val totalSelectedCount = selectedVideoPaths.size + selectedFolderPaths.size

    val selectedVideosList = remember(selectedVideoPaths, privateVideos, filteredVideos, allVideos, activeScreen) {
        val pool = if (activeScreen == 1) privateVideos else (filteredVideos + allVideos).distinctBy { it.path }
        pool.filter { selectedVideoPaths.contains(it.path) }
    }
    val selectedFoldersList = remember(selectedFolderPaths, filteredFolders, folders) {
        val pool = (filteredFolders + folders).distinctBy { it.path }
        pool.filter { selectedFolderPaths.contains(it.path) }
    }

    val allCurrentSelected = remember(
        activeScreen, isShowingVideosList, privateVideos, filteredVideos, filteredFolders,
        selectedVideoPaths, selectedFolderPaths
    ) {
        when {
            activeScreen == 1 -> privateVideos.isNotEmpty() && selectedVideoPaths.size == privateVideos.size
            isShowingVideosList -> filteredVideos.isNotEmpty() && selectedVideoPaths.size == filteredVideos.size
            else -> filteredFolders.isNotEmpty() && selectedFolderPaths.size == filteredFolders.size
        }
    }
    val selectionActions: List<SelectionBarAction> = remember(
        activeScreen, isShowingVideosList, selectedVideosList, selectedFoldersList,
        privateVideos, filteredVideos, filteredFolders, folders
    ) {
        if (activeScreen == 1) {
            listOf(
                SelectionBarAction(
                    label = "Play",
                    icon = Icons.Rounded.PlayArrow,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        if (selectedVideosList.isNotEmpty()) {
                            activePlaylist = selectedVideosList
                            activeIndex = 0
                            clearSelection()
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Unhide",
                    icon = Icons.Rounded.LockOpen,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        val targets = selectedVideosList
                        if (targets.isNotEmpty() && activeBatchJob?.isActive != true) {
                            activeBatchJob = scope.launch {
                                batchProgressText = "Restoring 0/${targets.size}..."
                                try {
                                    val res = repository.unhideMultipleFromPrivateVault(targets) { done, total ->
                                        batchProgressText = "Restoring $done/$total..."
                                    }
                                    Toast.makeText(context, formatBatchSummary("Restored", res), Toast.LENGTH_SHORT).show()
                                    clearSelection()
                                    refreshMedia(silent = true)
                                } finally {
                                    batchProgressText = null
                                }
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Delete",
                    icon = Icons.Rounded.Delete,
                    enabled = selectedVideosList.isNotEmpty(),
                    isDestructive = true,
                    onClick = { showBatchDeleteDialog = true }
                )
            )
        } else if (isShowingVideosList) {
            listOf(
                SelectionBarAction(
                    label = "Play",
                    icon = Icons.Rounded.PlayArrow,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        if (selectedVideosList.isNotEmpty()) {
                            activePlaylist = selectedVideosList
                            activeIndex = 0
                            clearSelection()
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Copy",
                    icon = Icons.Rounded.ContentCopy,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        val targets = selectedVideosList
                        if (targets.isNotEmpty()) {
                            scope.launch {
                                availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                batchCopyVideos = targets
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Move",
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        val targets = selectedVideosList
                        if (targets.isNotEmpty()) {
                            scope.launch {
                                availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                batchMoveVideos = targets
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Privacy",
                    icon = Icons.Rounded.Lock,
                    enabled = selectedVideosList.isNotEmpty(),
                    onClick = {
                        val targets = selectedVideosList
                        if (targets.isNotEmpty() && activeBatchJob?.isActive != true) {
                            activeBatchJob = scope.launch {
                                batchProgressText = "Moving to Vault 0/${targets.size}..."
                                try {
                                    val res = repository.moveMultipleToPrivateVault(targets) { done, total ->
                                        batchProgressText = "Moving to Vault $done/$total..."
                                    }
                                    Toast.makeText(context, formatBatchSummary("Moved to Privacy Vault", res), Toast.LENGTH_SHORT).show()
                                    clearSelection()
                                    refreshMedia(silent = true)
                                } finally {
                                    batchProgressText = null
                                }
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Delete",
                    icon = Icons.Rounded.Delete,
                    enabled = selectedVideosList.isNotEmpty(),
                    isDestructive = true,
                    onClick = { showBatchDeleteDialog = true }
                )
            )
        } else {
            val allFolderVideos = selectedFoldersList.flatMap { it.videos }
            listOf(
                SelectionBarAction(
                    label = "Play All",
                    icon = Icons.Rounded.PlayArrow,
                    enabled = allFolderVideos.isNotEmpty(),
                    onClick = {
                        if (allFolderVideos.isNotEmpty()) {
                            activePlaylist = allFolderVideos
                            activeIndex = 0
                            clearSelection()
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Copy",
                    icon = Icons.Rounded.ContentCopy,
                    enabled = selectedFoldersList.isNotEmpty(),
                    onClick = {
                        val targets = selectedFoldersList
                        if (targets.isNotEmpty()) {
                            scope.launch {
                                availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                batchCopyFolders = targets
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Move",
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    enabled = selectedFoldersList.isNotEmpty(),
                    onClick = {
                        val targets = selectedFoldersList
                        if (targets.isNotEmpty()) {
                            scope.launch {
                                availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                batchMoveFolders = targets
                            }
                        }
                    }
                ),
                SelectionBarAction(
                    label = "Hide",
                    icon = Icons.Rounded.VisibilityOff,
                    enabled = selectedFoldersList.isNotEmpty(),
                    onClick = {
                        val paths = selectedFoldersList.map { it.path }
                        val hiddenCount = settingsManager.hideFoldersBatch(paths)
                        Toast.makeText(context, "Hidden $hiddenCount folder(s)", Toast.LENGTH_SHORT).show()
                        clearSelection()
                        refreshMedia(silent = true)
                    }
                ),
                SelectionBarAction(
                    label = "Delete",
                    icon = Icons.Rounded.Delete,
                    enabled = selectedFoldersList.isNotEmpty(),
                    isDestructive = true,
                    onClick = { showBatchDeleteDialog = true }
                )
            )
        }
    }
    Scaffold(
        containerColor = if (isDark) DarkBg else LightBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                if (isSelectionMode) {
                    val singleVid = selectedVideosList.singleOrNull()
                    val singleFld = selectedFoldersList.singleOrNull()
                    val canSingleAction = (activeScreen == 1 || isShowingVideosList) && singleVid != null ||
                        (!isShowingVideosList && activeScreen != 1 && singleFld != null)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(chipBg)
                            .border(1.dp, RinoxBlue.copy(alpha = 0.55f), CircleShape)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { clearSelection() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Exit Selection", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "$totalSelectedCount Selected",
                            color = textColor,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (canSingleAction) {
                            IconButton(
                                onClick = {
                                    if (activeScreen == 1 || isShowingVideosList) {
                                        if (singleVid != null) videoToRename = singleVid
                                    } else {
                                        if (singleFld != null) folderToRename = singleFld
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = RinoxBlue, modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (activeScreen == 1 || isShowingVideosList) {
                                        if (singleVid != null) videoProperties = singleVid
                                    } else {
                                        if (singleFld != null) folderProperties = singleFld
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = "Properties", tint = RinoxBlue, modifier = Modifier.size(19.dp))
                            }
                        }
                        IconButton(
                            onClick = {
                                if (activeScreen == 1) {
                                    val allPaths = privateVideos.map { it.path }.toSet()
                                    selectedVideoPaths = if (allCurrentSelected) emptySet() else allPaths
                                } else if (isShowingVideosList) {
                                    val allPaths = filteredVideos.map { it.path }.toSet()
                                    selectedVideoPaths = if (allCurrentSelected) emptySet() else allPaths
                                } else {
                                    val allPaths = filteredFolders.map { it.path }.toSet()
                                    selectedFolderPaths = if (allCurrentSelected) emptySet() else allPaths
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (allCurrentSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                                contentDescription = "Select All",
                                tint = RinoxBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else if (isSearchActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(CircleShape)
                            .background(chipBg)
                            .border(1.dp, RinoxBlue.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSearchActive = false
                                searchQuery = ""
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Search", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text("Search videos or folders...", color = subTextColor, fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = textColor, fontSize = 14.sp),
                                cursorBrush = SolidColor(RinoxBlue),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = subTextColor, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (activeScreen == 1 || openedFolder != null) {
                            IconButton(
                                onClick = {
                                    clearSelection()
                                    if (activeScreen == 1) {
                                        activeScreen = 0
                                        isPrivacyUnlocked = false
                                        pinInput = ""
                                        pinUnlockError = null
                                    } else {
                                        openedFolder = null
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = textColor)
                            }
                        }
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            val headerTitle = when {
                                activeScreen == 1 -> "Privacy Vault"
                                openedFolder != null -> openedFolder!!.name
                                viewMode == BrowserViewMode.FILES -> "All Videos"
                                else -> "Folders"
                            }
                            val isShowingIntroName = showSignature && activeScreen == 0 && openedFolder == null

                            AnimatedContent(
                                targetState = isShowingIntroName,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(550)) + slideInVertically { it / 2 })
                                        .togetherWith(fadeOut(animationSpec = tween(550)) + slideOutVertically { -it / 2 })
                                },
                                label = "HeaderIntroAnim"
                            ) { showName ->
                                if (showName) {
                                    val shineBrush = Brush.linearGradient(
                                        colors = if (isDark) {
                                            listOf(RinoxBlue, Color(0xFF80D8FF), Color.White, RinoxBlue)
                                        } else {
                                            listOf(Color(0xFF1565C0), RinoxBlue, Color(0xFF00B0FF), Color(0xFF1565C0))
                                        },
                                        start = Offset(shimmerOffset - 140f, 0f),
                                        end = Offset(shimmerOffset + 140f, 0f)
                                    )
                                    Text(
                                        text = "Crafted by Rifad Hasan",
                                        style = TextStyle(
                                            brush = shineBrush,
                                            fontSize = 14.sp,
                                            letterSpacing = (-0.4).sp,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                } else {
                                    Text(
                                        text = headerTitle,
                                        color = textColor,
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { isSearchActive = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { onSettingsUpdated(settings.copy(isDarkTheme = !isDark)) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Toggle Theme",
                                tint = textColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = { showViewSortDialog = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.GridView, contentDescription = "View & Sort", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { activeScreen = 2 }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (activeScreen == 0 && openedFolder == null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(chipBg)
                                    .clickable {
                                        isPrivacyUnlocked = false
                                        pinInput = ""
                                        pinUnlockError = null
                                        activeScreen = 1
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = subTextColor, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Privacy", color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }

                            val isAllFiles = viewMode == BrowserViewMode.FILES
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isAllFiles) RinoxBlue.copy(alpha = 0.18f) else chipBg)
                                    .clickable {
                                        val nextMode = if (isAllFiles) BrowserViewMode.ALL_FOLDERS else BrowserViewMode.FILES
                                        viewMode = nextMode
                                        settingsManager.saveBrowserViewAndSort(nextMode.name, sortOption.name, sortDirection.name)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = if (isAllFiles) RinoxBlue else subTextColor, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("All Videos", color = if (isAllFiles) RinoxBlue else textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }

                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(chipBg)
                                    .clickable { showViewSortDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = subTextColor, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(sortOption.label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (isSelectionMode) {
                MultiSelectionActionBar(
                    actions = selectionActions,
                    isDark = isDark,
                    accentColor = RinoxBlue
                )
            }
        },
        floatingActionButton = {
            if (activeScreen == 0 && allVideos.isNotEmpty() && !isSelectionMode) {
                FloatingActionButton(
                    onClick = {
                        val lastPath = settingsManager.getLastPlayedPath()
                        val targetIdx = if (!lastPath.isNullOrEmpty()) {
                            allVideos.indexOfFirst { it.path == lastPath }.coerceAtLeast(0)
                        } else 0
                        activePlaylist = allVideos
                        activeIndex = targetIdx
                    },
                    shape = CircleShape,
                    containerColor = RinoxBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume Last Video", modifier = Modifier.size(30.dp))
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(pullRefreshConnection)
        ) {
            if (activeScreen == 1) {
                if (settings.privacyPin.isEmpty() && !isPrivacyUnlocked) {
                    var setupFirstPin by remember { mutableStateOf("") }
                    var setupConfirmPin by remember { mutableStateOf("") }
                    var isSetupConfirm by remember { mutableStateOf(false) }
                    var setupError by remember { mutableStateOf<String?>(null) }

                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        PrivacyPinCard(
                            title = if (isSetupConfirm) "Confirm 4-Digit PIN" else "Create Privacy PIN",
                            subtitle = if (isSetupConfirm) "Re-enter the same 4 digits to lock your Vault"
                            else "Set a 4-digit PIN to protect your private videos",
                            pinValue = if (isSetupConfirm) setupConfirmPin else setupFirstPin,
                            errorMsg = setupError,
                            isDark = isDark,
                            accentColor = RinoxBlue,
                            onPinChange = { digits ->
                                setupError = null
                                if (!isSetupConfirm) {
                                    setupFirstPin = digits
                                    if (digits.length == 4) {
                                        setupConfirmPin = ""
                                        isSetupConfirm = true
                                    }
                                } else {
                                    setupConfirmPin = digits
                                    if (digits.length == 4) {
                                        if (digits == setupFirstPin) {
                                            onSettingsUpdated(settings.copy(privacyPin = digits))
                                            isPrivacyUnlocked = true
                                            Toast.makeText(context, "Privacy PIN set", Toast.LENGTH_SHORT).show()
                                        } else {
                                            setupError = "PINs did not match. Try again."
                                            setupFirstPin = ""
                                            setupConfirmPin = ""
                                            isSetupConfirm = false
                                        }
                                    }
                                }
                            },
                            onStartOver = if (isSetupConfirm) {
                                {
                                    setupFirstPin = ""
                                    setupConfirmPin = ""
                                    setupError = null
                                    isSetupConfirm = false
                                }
                            } else null,
                            onCancel = { activeScreen = 0 }
                        )
                    }
                } else if (!isPrivacyUnlocked) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        PrivacyPinCard(
                            title = "Unlock Privacy Vault",
                            subtitle = "Enter your 4-digit PIN to access private videos",
                            pinValue = pinInput,
                            errorMsg = pinUnlockError,
                            isDark = isDark,
                            accentColor = RinoxBlue,
                            onPinChange = { digits ->
                                pinInput = digits
                                pinUnlockError = null
                                if (digits.length == 4) {
                                    if (digits == settings.privacyPin) {
                                        isPrivacyUnlocked = true
                                        pinInput = ""
                                    } else {
                                        pinUnlockError = "Incorrect PIN. Try again."
                                        pinInput = ""
                                    }
                                }
                            },
                            onCancel = {
                                pinInput = ""
                                pinUnlockError = null
                                activeScreen = 0
                            }
                        )
                    }
                } else {
                    if (privateVideos.isEmpty()) {
                        Text("Privacy Vault is empty", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(privateVideos, key = { it.path }) { pVid ->
                                val idx = privateVideos.indexOf(pVid)
                                VideoCardItem(
                                    video = pVid,
                                    isDark = isDark,
                                    accentColor = RinoxBlue,
                                    fields = cardFields,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selectedVideoPaths.contains(pVid.path),
                                    onToggleSelect = {
                                        val next = if (selectedVideoPaths.contains(pVid.path)) selectedVideoPaths - pVid.path else selectedVideoPaths + pVid.path
                                        selectedVideoPaths = next
                                        if (next.isEmpty()) isSelectionMode = false
                                    },
                                    onEnterSelection = {
                                        isSelectionMode = true
                                        selectedVideoPaths = setOf(pVid.path)
                                    },
                                    onClick = { activePlaylist = privateVideos; activeIndex = idx },
                                    onPlay = { activePlaylist = privateVideos; activeIndex = idx },
                                    onRename = { videoToRename = pVid },
                                    onCopyTo = {},
                                    onMoveTo = {},
                                    onTogglePrivacy = {
                                        scope.launch {
                                            if (repository.unhideFromPrivateVault(pVid)) {
                                                Toast.makeText(context, "Unhidden to Gallery", Toast.LENGTH_SHORT).show()
                                                refreshMedia(silent = true)
                                            }
                                        }
                                    },
                                    onShare = { shareVideoFile(context, pVid) },
                                    onProperties = { videoProperties = pVid },
                                    onDelete = { videoToDelete = pVid }
                                )
                            }
                        }
                    }
                }
            } else {
                if (isLoading && folders.isEmpty() && allVideos.isEmpty()) {
                    CircularProgressIndicator(color = RinoxBlue, modifier = Modifier.align(Alignment.Center))
                } else if (isShowingVideosList) {
                    if (filteredVideos.isEmpty()) {
                        Text("No videos found", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
                    } else if (layoutMode == BrowserLayoutMode.GRID) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredVideos, key = { it.path }) { video ->
                                val idx = filteredVideos.indexOf(video)
                                VideoCardItem(
                                    video = video,
                                    isDark = isDark,
                                    accentColor = RinoxBlue,
                                    fields = cardFields,
                                    isGrid = true,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selectedVideoPaths.contains(video.path),
                                    onToggleSelect = {
                                        val next = if (selectedVideoPaths.contains(video.path)) selectedVideoPaths - video.path else selectedVideoPaths + video.path
                                        selectedVideoPaths = next
                                        if (next.isEmpty()) isSelectionMode = false
                                    },
                                    onEnterSelection = {
                                        isSelectionMode = true
                                        selectedVideoPaths = setOf(video.path)
                                    },
                                    onClick = { activePlaylist = filteredVideos; activeIndex = idx },
                                    onPlay = { activePlaylist = filteredVideos; activeIndex = idx },

                                    onRename = { videoToRename = video },
                                    onCopyTo = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            videoToCopy = video
                                        }
                                    },
                                    onMoveTo = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            videoToMove = video
                                        }
                                    },
                                    onTogglePrivacy = {
                                        scope.launch {
                                            if (repository.moveToPrivateVault(video)) {
                                                Toast.makeText(context, "Moved to Privacy Vault", Toast.LENGTH_SHORT).show()
                                                refreshMedia(silent = true)
                                            }
                                        }
                                    },
                                    onShare = { shareVideoFile(context, video) },
                                    onProperties = { videoProperties = video },
                                    onDelete = { videoToDelete = video }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredVideos, key = { it.path }) { video ->
                                val idx = filteredVideos.indexOf(video)
                                VideoCardItem(
                                    video = video,
                                    isDark = isDark,
                                    accentColor = RinoxBlue,
                                    fields = cardFields,
                                    isGrid = false,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selectedVideoPaths.contains(video.path),
                                    onToggleSelect = {
                                        val next = if (selectedVideoPaths.contains(video.path)) selectedVideoPaths - video.path else selectedVideoPaths + video.path
                                        selectedVideoPaths = next
                                        if (next.isEmpty()) isSelectionMode = false
                                    },
                                    onEnterSelection = {
                                        isSelectionMode = true
                                        selectedVideoPaths = setOf(video.path)
                                    },
                                    onClick = { activePlaylist = filteredVideos; activeIndex = idx },
                                    onPlay = { activePlaylist = filteredVideos; activeIndex = idx },
                                    onRename = { videoToRename = video },
                                    onCopyTo = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            videoToCopy = video
                                        }
                                    },
                                    onMoveTo = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            videoToMove = video
                                        }
                                    },
                                    onTogglePrivacy = {
                                        scope.launch {
                                            if (repository.moveToPrivateVault(video)) {
                                                Toast.makeText(context, "Moved to Privacy Vault", Toast.LENGTH_SHORT).show()
                                                refreshMedia(silent = true)
                                            }
                                        }
                                    },
                                    onShare = { shareVideoFile(context, video) },
                                    onProperties = { videoProperties = video },
                                    onDelete = { videoToDelete = video }
                                )
                            }
                        }
                    }

                } else {
                    if (filteredFolders.isEmpty()) {
                        Text("No video folders found", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredFolders, key = { it.path }) { folder ->
                                FolderCardItem(
                                    folder = folder,
                                    isDark = isDark,
                                    accentColor = RinoxBlue,
                                    showFolderDuration = settings.showFolderDuration,
                                    isSelectionMode = isSelectionMode,
                                    isSelected = selectedFolderPaths.contains(folder.path),
                                    onToggleSelect = {
                                        val next = if (selectedFolderPaths.contains(folder.path)) selectedFolderPaths - folder.path else selectedFolderPaths + folder.path
                                        selectedFolderPaths = next
                                        if (next.isEmpty()) isSelectionMode = false
                                    },
                                    onEnterSelection = {
                                        isSelectionMode = true
                                        selectedFolderPaths = setOf(folder.path)
                                    },
                                    onClick = { openedFolder = folder },
                                    onPlayAll = {
                                        if (folder.videos.isNotEmpty()) {
                                            activePlaylist = folder.videos
                                            activeIndex = 0
                                        }
                                    },
                                    onRenameFolder = { folderToRename = folder },
                                    onCopyFolder = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            folderToCopy = folder
                                        }
                                    },
                                    onMoveFolder = {
                                        scope.launch {
                                            availableTargetDirs = repository.getAvailableTargetFolders(folders)
                                            folderToMove = folder
                                        }
                                    },
                                    onHideFolder = {
                                        settingsManager.toggleExcludedFolder(folder.path)
                                        Toast.makeText(context, "Folder hidden", Toast.LENGTH_SHORT).show()
                                        refreshMedia(silent = true)
                                    },
                                    onProperties = { folderProperties = folder },
                                    onDeleteFolder = { folderToDelete = folder }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isManualRefreshing,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = dialogBg,
                    shadowElevation = 6.dp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, RinoxBlue.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = RinoxBlue,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Refreshing library...",
                            color = textColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showBatchDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteDialog = false },
            containerColor = dialogBg,
            title = { Text("Delete Selected Items?", color = textColor, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Are you sure you want to permanently delete $totalSelectedCount selected item(s)?",
                    color = subTextColor
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatchDeleteDialog = false
                    if (activeScreen == 1) {
                        val targets = privateVideos.filter { selectedVideoPaths.contains(it.path) }
                        scope.launch {
                            targets.forEach { repository.deleteVideo(it) }
                            Toast.makeText(context, "Deleted ${targets.size} private video(s)", Toast.LENGTH_SHORT).show()
                            clearSelection()
                            refreshMedia(silent = true)
                        }
                    } else if (isShowingVideosList) {
                        val targets = allVideos.filter { selectedVideoPaths.contains(it.path) }
                        performBatchDelete(targets)
                    } else {
                        val targetFolders = folders.filter { selectedFolderPaths.contains(it.path) }
                        val allTargetVideos = targetFolders.flatMap { it.videos }
                        performBatchDelete(allTargetVideos)
                    }
                }) {
                    Text("OK", color = Color(0xFFEF5350), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        )
    }

    batchCopyVideos?.let { targets ->
        TargetFolderPickerDialog(
            title = "Copy ${targets.size} Video(s) to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { batchCopyVideos = null },
            onSelectFolder = { targetDir ->
                batchCopyVideos = null
                if (activeBatchJob?.isActive != true) {
                    activeBatchJob = scope.launch {
                        batchProgressText = "Copying 0/${targets.size}..."
                        try {
                            val res = repository.copyMultipleVideos(targets, targetDir) { done, total ->
                                batchProgressText = "Copying $done/$total..."
                            }
                            Toast.makeText(context, formatBatchSummary("Copied", res), Toast.LENGTH_SHORT).show()
                            clearSelection()
                            refreshMedia(silent = true)
                        } finally {
                            batchProgressText = null
                        }
                    }
                }
            }
        )
    }

    batchMoveVideos?.let { targets ->
        TargetFolderPickerDialog(
            title = "Move ${targets.size} Video(s) to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { batchMoveVideos = null },
            onSelectFolder = { targetDir ->
                batchMoveVideos = null
                if (activeBatchJob?.isActive != true) {
                    activeBatchJob = scope.launch {
                        batchProgressText = "Moving 0/${targets.size}..."
                        try {
                            val res = repository.moveMultipleVideos(targets, targetDir) { done, total ->
                                batchProgressText = "Moving $done/$total..."
                            }
                            Toast.makeText(context, formatBatchSummary("Moved", res), Toast.LENGTH_SHORT).show()
                            clearSelection()
                            refreshMedia(silent = true)
                        } finally {
                            batchProgressText = null
                        }
                    }
                }
            }
        )
    }

    batchCopyFolders?.let { targets ->
        TargetFolderPickerDialog(
            title = "Copy ${targets.size} Folder(s) to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { batchCopyFolders = null },
            onSelectFolder = { targetDir ->
                batchCopyFolders = null
                if (activeBatchJob?.isActive != true) {
                    activeBatchJob = scope.launch {
                        batchProgressText = "Copying folders 0/${targets.size}..."
                        try {
                            val res = repository.copyMultipleFolders(targets, targetDir) { done, total ->
                                batchProgressText = "Copying folders $done/$total..."
                            }
                            Toast.makeText(context, formatBatchSummary("Copied folders", res), Toast.LENGTH_SHORT).show()
                            clearSelection()
                            refreshMedia(silent = true)
                        } finally {
                            batchProgressText = null
                        }
                    }
                }
            }
        )
    }

    batchMoveFolders?.let { targets ->
        TargetFolderPickerDialog(
            title = "Move ${targets.size} Folder(s) to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { batchMoveFolders = null },
            onSelectFolder = { targetDir ->
                batchMoveFolders = null
                if (activeBatchJob?.isActive != true) {
                    activeBatchJob = scope.launch {
                        batchProgressText = "Moving folders 0/${targets.size}..."
                        try {
                            val res = repository.moveMultipleFolders(targets, targetDir) { done, total ->
                                batchProgressText = "Moving folders $done/$total..."
                            }
                            Toast.makeText(context, formatBatchSummary("Moved folders", res), Toast.LENGTH_SHORT).show()
                            clearSelection()
                            refreshMedia(silent = true)
                        } finally {
                            batchProgressText = null
                        }
                    }
                }
            }
        )
    }

    batchProgressText?.let { progressMsg ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = dialogBg,
            title = { Text("Processing Selection", color = textColor, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = RinoxBlue, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                    Text(progressMsg, color = subTextColor, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    activeBatchJob?.cancel()
                    batchProgressText = null
                }) {
                    Text("Cancel", color = Color(0xFFEF5350))
                }
            }
        )
    }

    if (isDownloadingUpdate) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = dialogBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = RinoxBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Downloading Update...", color = textColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Please wait while Rinox Player downloads the update ($updateDownloadProgress%)", color = subTextColor, fontSize = 13.sp)
                    LinearProgressIndicator(
                        progress = { (updateDownloadProgress / 100f).coerceIn(0f, 1f) },
                        color = RinoxBlue,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {}
        )
    }

    availableUpdate?.let { rel ->
        AlertDialog(
            onDismissRequest = { availableUpdate = null },
            containerColor = dialogBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = RinoxBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("New Update Available! (${rel.tagName})", color = textColor, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("A new version of Rinox Player is available:", color = subTextColor, fontSize = 13.sp)
                    Text(rel.releaseNotes, color = textColor, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = rel
                        availableUpdate = null
                        if (!GitHubUpdateChecker.canInstallUnknownApps(context)) {
                            pendingInstallRelease = target
                            Toast.makeText(context, "Please allow 'Install unknown apps' first", Toast.LENGTH_LONG).show()
                            GitHubUpdateChecker.openInstallPermissionSettings(context)
                        } else {
                            isDownloadingUpdate = true
                            updateDownloadProgress = 0
                            scope.launch {
                                GitHubUpdateChecker.downloadAndInstallInApp(
                                    context = context,
                                    release = target,
                                    onProgress = { pct -> updateDownloadProgress = pct },
                                    onFinished = { _, msg ->
                                        isDownloadingUpdate = false
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                )
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue)
                ) {
                    Text("Update Now", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { availableUpdate = null }) {
                    Text("Later", color = Color.Gray)
                }
            }
        )
    }

    if (showViewSortDialog) {
        ViewAndSortDialog(
            currentViewMode = viewMode,
            currentLayoutMode = layoutMode,
            currentSortOption = sortOption,
            currentSortDirection = sortDirection,
            currentFields = cardFields,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { showViewSortDialog = false },
            onApply = { vMode, lMode, sOpt, sDir, flds ->
                viewMode = vMode
                layoutMode = lMode
                sortOption = sOpt
                sortDirection = sDir
                cardFields = flds
                settingsManager.saveBrowserViewAndSort(vMode.name, sOpt.name, sDir.name)
                onSettingsUpdated(
                    settings.copy(
                        isGridView = lMode == BrowserLayoutMode.GRID,
                        showVideoSize = flds.showSize,
                        showVideoFps = flds.showFps,
                        showNewBadge = flds.showNewTag
                    )
                )
            }
        )
    }

    videoToRename?.let { vid ->
        RenameItemDialog(
            title = "Rename Video",
            initialName = File(vid.path).nameWithoutExtension,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { videoToRename = null },
            onConfirm = { newName ->
                scope.launch {
                    if (repository.renameVideo(vid, newName)) {
                        Toast.makeText(context, "Renamed successfully", Toast.LENGTH_SHORT).show()
                        clearSelection()
                        refreshMedia(silent = true)
                    } else {
                        Toast.makeText(context, "Rename failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    videoToCopy?.let { vid ->
        TargetFolderPickerDialog(
            title = "Copy Video to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { videoToCopy = null },
            onSelectFolder = { targetDir ->
                scope.launch {
                    Toast.makeText(context, "Copying...", Toast.LENGTH_SHORT).show()
                    if (repository.copyVideoToFolder(vid, targetDir)) {
                        Toast.makeText(context, "Copied to ${targetDir.name}", Toast.LENGTH_SHORT).show()
                        refreshMedia(silent = true)
                    } else {
                        Toast.makeText(context, "Copy failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    videoToMove?.let { vid ->
        TargetFolderPickerDialog(
            title = "Move Video to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { videoToMove = null },
            onSelectFolder = { targetDir ->
                scope.launch {
                    if (repository.moveVideoToFolder(vid, targetDir)) {
                        Toast.makeText(context, "Moved to ${targetDir.name}", Toast.LENGTH_SHORT).show()
                        refreshMedia(silent = true)
                    } else {
                        Toast.makeText(context, "Move failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    videoToDelete?.let { vid ->
        AlertDialog(
            onDismissRequest = { videoToDelete = null },
            containerColor = dialogBg,
            title = { Text("Delete Video?", color = textColor, fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to permanently delete '${vid.displayName}'?", color = subTextColor) },
            confirmButton = {
                TextButton(onClick = {
                    val target = vid
                    videoToDelete = null
                    performBatchDelete(listOf(target))
                }) { Text("Delete", color = Color(0xFFEF5350), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { videoToDelete = null }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }

    videoProperties?.let { vid ->
        PropertiesInfoDialog(
            title = "Video Properties",
            details = listOf(
                "File Name" to vid.displayName,
                "Folder Path" to vid.folderPath,
                "Size" to FormatUtils.formatSize(vid.sizeBytes),
                "Duration" to FormatUtils.formatDuration(vid.durationMs),
                "Resolution" to "${vid.width} x ${vid.height} (${vid.resolutionLabel})",
                "Frame Rate" to vid.formattedFps,
                "Format" to vid.mimeType
            ),
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { videoProperties = null }
        )
    }

    folderToRename?.let { fld ->
        RenameItemDialog(
            title = "Rename Folder",
            initialName = fld.name,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { folderToRename = null },
            onConfirm = { newName ->
                scope.launch {
                    if (repository.renameFolder(fld, newName)) {
                        Toast.makeText(context, "Folder renamed", Toast.LENGTH_SHORT).show()
                        clearSelection()
                        refreshMedia(silent = true)
                    } else {
                        Toast.makeText(context, "Folder rename failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    folderToCopy?.let { fld ->
        TargetFolderPickerDialog(
            title = "Copy Folder '${fld.name}' to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { folderToCopy = null },
            onSelectFolder = { targetDir ->
                scope.launch {
                    Toast.makeText(context, "Copying folder...", Toast.LENGTH_SHORT).show()
                    if (repository.copyFolderTo(fld, targetDir)) {
                        Toast.makeText(context, "Folder copied", Toast.LENGTH_SHORT).show()
                        refreshMedia(silent = true)
                    }
                }
            }
        )
    }

    folderToMove?.let { fld ->
        TargetFolderPickerDialog(
            title = "Move Folder '${fld.name}' to...",
            folders = availableTargetDirs,
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { folderToMove = null },
            onSelectFolder = { targetDir ->
                scope.launch {
                    if (repository.moveFolderTo(fld, targetDir)) {
                        Toast.makeText(context, "Folder moved", Toast.LENGTH_SHORT).show()
                        refreshMedia(silent = true)
                    }
                }
            }
        )
    }

    folderToDelete?.let { fld ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            containerColor = dialogBg,
            title = { Text("Delete Folder?", color = textColor, fontWeight = FontWeight.Bold) },
            text = { Text("Delete all ${fld.videoCount} videos inside '${fld.name}' permanently?", color = subTextColor) },
            confirmButton = {
                TextButton(onClick = {
                    val target = fld
                    folderToDelete = null
                    performBatchDelete(target.videos)
                }) { Text("Delete All", color = Color(0xFFEF5350), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) { Text("Cancel", color = Color.Gray) }
            }
        )
    }

    folderProperties?.let { fld ->
        PropertiesInfoDialog(
            title = "Folder Properties",
            details = listOf(
                "Folder Name" to fld.name,
                "Path" to fld.path,
                "Total Videos" to "${fld.videoCount} videos",
                "Total Size" to FormatUtils.formatSize(fld.totalSizeBytes),
                "Total Duration" to FormatUtils.formatDuration(fld.totalDurationMs)
            ),
            isDark = isDark,
            accentColor = RinoxBlue,
            onDismiss = { folderProperties = null }
        )
    }
}

private fun checkStoragePermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

private fun shareVideoFile(context: android.content.Context, video: VideoItem) {
    try {
        val file = File(video.path)
        val shareUri = if (file.exists()) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
            video.uri
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Video"))
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to share file", Toast.LENGTH_SHORT).show()
    }
}
