package com.rinox.videoplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.rinox.videoplayer.data.AppSettings
import com.rinox.videoplayer.ui.theme.*
import com.rinox.videoplayer.utils.GitHubReleaseInfo
import com.rinox.videoplayer.utils.GitHubUpdateChecker
import kotlinx.coroutines.launch

val AccentPalette = listOf(
    Color(0xFF2196F3),
    Color(0xFF00E5FF),
    Color(0xFF00E676),
    Color(0xFFFF4081),
    Color(0xFFFF9100),
    Color(0xFFB388FF)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onRescanLibrary: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var showPinDialog by remember { mutableStateOf(false) }
    var pinFirstInput by remember { mutableStateOf("") }
    var pinConfirmInput by remember { mutableStateOf("") }
    var isPinConfirmStep by remember { mutableStateOf(false) }
    var pinDialogError by remember { mutableStateOf<String?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableIntStateOf(0) }
    var pendingInstallRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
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
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bgMain = MaterialTheme.colorScheme.background
    val textMain = MaterialTheme.colorScheme.onBackground
    val textSub = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = MaterialTheme.colorScheme.surfaceVariant

    Scaffold(
        containerColor = bgMain,
        topBar = {
            TopAppBar(
                title = { Text("Pro Settings", color = textMain, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = textMain)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bgMain)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SettingsCategoryCard(title = "1. Appearance", icon = Icons.Rounded.Palette) {
                    SettingSwitchRow(
                        title = "AMOLED Dark Mode",
                        subtitle = "Turn off for clean Flagship Light (White) theme",
                        checked = settings.isDarkTheme,
                        onCheckedChange = { onUpdateSettings(settings.copy(isDarkTheme = it)) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Accent Theme Color", color = textSub, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccentPalette.forEachIndexed { idx, color ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (settings.accentIndex == idx) 3.dp else 0.dp,
                                        color = textMain,
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdateSettings(settings.copy(accentIndex = idx)) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingSwitchRow(
                        title = "Show Video Size (MB/GB)",
                        subtitle = "Display file size under video title",
                        checked = settings.showVideoSize,
                        onCheckedChange = { onUpdateSettings(settings.copy(showVideoSize = it)) }
                    )

                    SettingSwitchRow(
                        title = "Show Video FPS (30/60 FPS)",
                        subtitle = "Display frame rate badge under video title",
                        checked = settings.showVideoFps,
                        onCheckedChange = { onUpdateSettings(settings.copy(showVideoFps = it)) }
                    )
                    SettingSwitchRow(
                        title = "Show Folder Total Duration",
                        subtitle = "Show combined duration pill on folder icon",
                        checked = settings.showFolderDuration,
                        onCheckedChange = { onUpdateSettings(settings.copy(showFolderDuration = it)) }
                    )
                    SettingSwitchRow(
                        title = "Show NEW Video Tag",
                        checked = settings.showNewBadge,
                        onCheckedChange = { onUpdateSettings(settings.copy(showNewBadge = it)) }
                    )
                    SettingSwitchRow(
                        title = "Show Subtitle Badges (SRT/ASS)",
                        checked = settings.showSubtitleBadge,
                        onCheckedChange = { onUpdateSettings(settings.copy(showSubtitleBadge = it)) }
                    )
                }
            }
            item {
                SettingsCategoryCard(title = "2. Media Library & Privacy", icon = Icons.Rounded.Lock) {
                    Button(
                        onClick = onRescanLibrary,
                        colors = ButtonDefaults.buttonColors(containerColor = cardSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = RinoxBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Re-scan Storage Library", color = textMain)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            pinFirstInput = ""
                            pinConfirmInput = ""
                            isPinConfirmStep = false
                            pinDialogError = null
                            showPinDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cardSurface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Pin, contentDescription = null, tint = RinoxBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (settings.privacyPin.isEmpty()) "Set Privacy Vault 4-Digit PIN"
                            else "Reset Privacy Vault PIN",
                            color = textMain
                        )
                    }
                }
            }
            item {
                SettingsCategoryCard(title = "3. Player Controls", icon = Icons.Rounded.PlayCircle) {
                    Text("Tap-to-Seek Step: ${settings.seekStepSeconds}s", color = textMain, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 30).forEach { sec ->
                            FilterChip(
                                selected = settings.seekStepSeconds == sec,
                                onClick = { onUpdateSettings(settings.copy(seekStepSeconds = sec)) },
                                label = { Text("${sec}s") }
                            )
                        }
                    }
                    SettingSwitchRow(
                        title = "Vertical Edge Swipes",
                        subtitle = "Left edge Brightness, Right edge Volume",
                        checked = settings.enableEdgeSwipes,
                        onCheckedChange = { onUpdateSettings(settings.copy(enableEdgeSwipes = it)) }
                    )
                    SettingSwitchRow(
                        title = "Resume Playback",
                        subtitle = "Continue from last watched position",
                        checked = settings.resumePlayback,
                        onCheckedChange = { onUpdateSettings(settings.copy(resumePlayback = it)) }
                    )
                }
            }

            item {
                SettingsCategoryCard(title = "4. Hybrid Decoder Engine", icon = Icons.Rounded.Memory) {
                    Text("Default Decoder Priority: ${settings.defaultDecoder}", color = textMain, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("HW", "HW+", "SW").forEach { mode ->
                            FilterChip(
                                selected = settings.defaultDecoder == mode,
                                onClick = { onUpdateSettings(settings.copy(defaultDecoder = mode)) },
                                label = { Text(mode) }
                            )
                        }
                    }
                    SettingSwitchRow(
                        title = "Smooth Performance Mode",
                        subtitle = "Optimize frame-pacing for mid-range devices",
                        checked = settings.smoothPerformanceMode,
                        onCheckedChange = { onUpdateSettings(settings.copy(smoothPerformanceMode = it)) }
                    )
                }
            }
            item {
                SettingsCategoryCard(title = "5. Audio & Headphone", icon = Icons.Rounded.Headphones) {
                    SettingSwitchRow(
                        title = "Auto-Pause on Headphone Unplug",
                        checked = settings.pauseOnUnplug,
                        onCheckedChange = { onUpdateSettings(settings.copy(pauseOnUnplug = it)) }
                    )
                    SettingSwitchRow(
                        title = "Auto Headphone Background Mode",
                        checked = settings.autoHeadphonePlay,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoHeadphonePlay = it)) }
                    )
                }
            }
            item {
                SettingsCategoryCard(title = "6. Subtitle Engine", icon = Icons.Rounded.Subtitles) {
                    SettingSwitchRow(
                        title = "Auto-Load Matching Subtitles",
                        subtitle = "Load .srt, .ass, .ssa, .vtt automatically",
                        checked = settings.autoLoadSubtitles,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoLoadSubtitles = it)) }
                    )
                    Text("Subtitle Font Size: ${settings.subFontSize}sp", color = textMain, fontSize = 14.sp)
                    Slider(
                        value = settings.subFontSize.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(subFontSize = it.toInt())) },
                        valueRange = 12f..32f
                    )
                }
            }

            item {
                SettingsCategoryCard(title = "7. About Rinox Player & Updates", icon = Icons.Rounded.Info) {
                    val currentVer = remember { GitHubUpdateChecker.getCurrentAppVersion(context) }
                    Text("Rinox Player v$currentVer (64-Bit ARM64)", color = textMain, fontWeight = FontWeight.SemiBold)
                    Text("Crafted by Rifad Hasan • Zero-Load Engine", color = textSub, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (!isCheckingUpdate) {
                                isCheckingUpdate = true
                                scope.launch {
                                    val rel = GitHubUpdateChecker.checkForUpdate(context)
                                    isCheckingUpdate = false
                                    if (rel != null) {
                                        availableRelease = rel
                                    } else {
                                        Toast.makeText(context, "You are using the latest version!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RinoxBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isCheckingUpdate) "Checking GitHub Releases..." else "Check for Updates",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showPinDialog) {
        val pinFocusRequester = remember { FocusRequester() }
        LaunchedEffect(isPinConfirmStep) {
            runCatching { pinFocusRequester.requestFocus() }
        }
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pinFirstInput = ""
                pinConfirmInput = ""
                isPinConfirmStep = false
                pinDialogError = null
            },
            title = {
                Text(if (isPinConfirmStep) "Confirm 4-Digit Privacy PIN" else "Set 4-Digit Privacy PIN")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isPinConfirmStep) "Re-enter the same 4-digit PIN to confirm."
                        else "Enter a new 4-digit PIN for Privacy Vault.",
                        fontSize = 13.sp,
                        color = textSub
                    )
                    OutlinedTextField(
                        value = if (isPinConfirmStep) pinConfirmInput else pinFirstInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            pinDialogError = null
                            if (!isPinConfirmStep) {
                                pinFirstInput = digits
                                if (digits.length == 4) {
                                    pinConfirmInput = ""
                                    isPinConfirmStep = true
                                }
                            } else {
                                pinConfirmInput = digits
                                if (digits.length == 4) {
                                    if (digits == pinFirstInput) {
                                        onUpdateSettings(settings.copy(privacyPin = digits))
                                        showPinDialog = false
                                        pinFirstInput = ""
                                        pinConfirmInput = ""
                                        isPinConfirmStep = false
                                        Toast.makeText(context, "Privacy PIN updated", Toast.LENGTH_SHORT).show()
                                    } else {
                                        pinDialogError = "PINs did not match. Try again."
                                        pinFirstInput = ""
                                        pinConfirmInput = ""
                                        isPinConfirmStep = false
                                    }
                                }
                            }
                        },
                        label = { Text(if (isPinConfirmStep) "Confirm 4 digits" else "Enter 4 digits") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(pinFocusRequester)
                    )
                    if (pinDialogError != null) {
                        Text(pinDialogError!!, color = Color(0xFFEF5350), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = (!isPinConfirmStep && pinFirstInput.length == 4) ||
                        (isPinConfirmStep && pinConfirmInput.length == 4),
                    onClick = {
                        if (!isPinConfirmStep && pinFirstInput.length == 4) {
                            pinConfirmInput = ""
                            isPinConfirmStep = true
                        } else if (isPinConfirmStep && pinConfirmInput == pinFirstInput) {
                            onUpdateSettings(settings.copy(privacyPin = pinConfirmInput))
                            showPinDialog = false
                            pinFirstInput = ""
                            pinConfirmInput = ""
                            isPinConfirmStep = false
                            Toast.makeText(context, "Privacy PIN updated", Toast.LENGTH_SHORT).show()
                        } else {
                            pinDialogError = "PINs did not match. Try again."
                            pinFirstInput = ""
                            pinConfirmInput = ""
                            isPinConfirmStep = false
                        }
                    }
                ) { Text(if (isPinConfirmStep) "Save PIN" else "Next", color = RinoxBlue) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPinDialog = false
                    pinFirstInput = ""
                    pinConfirmInput = ""
                    isPinConfirmStep = false
                    pinDialogError = null
                }) { Text("Cancel") }
            }
        )
    }
    if (isDownloadingUpdate) {
        AlertDialog(
            onDismissRequest = {},
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = RinoxBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Downloading Update...", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Please wait while Rinox Player downloads the update ($updateDownloadProgress%)", fontSize = 13.sp, color = textSub)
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

    availableRelease?.let { rel ->
        AlertDialog(
            onDismissRequest = { availableRelease = null },
            title = { Text("New Update Available! (${rel.tagName})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("A newer version of Rinox Player is available:", fontSize = 13.sp)
                    Text(rel.releaseNotes, fontSize = 12.sp, color = textSub)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = rel
                        availableRelease = null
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
                TextButton(onClick = { availableRelease = null }) { Text("Later") }
            }
        )
    }
}

@Composable
private fun SettingsCategoryCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = RinoxBlue, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
