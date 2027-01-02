package com.rinox.videoplayer.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rinox.videoplayer.data.AppSettings
import com.rinox.videoplayer.ui.theme.*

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
    val uriHandler = LocalUriHandler.current
    var showPinDialog by remember { mutableStateOf(false) }
    var pinFirstInput by remember { mutableStateOf("") }
    var pinConfirmInput by remember { mutableStateOf("") }
    var isPinConfirmStep by remember { mutableStateOf(false) }
    var pinDialogError by remember { mutableStateOf<String?>(null) }

    val appVersion = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.210"
        } catch (_: Exception) {
            "1.0.210"
        }
    }

    val bgMain = MaterialTheme.colorScheme.background
    val textMain = MaterialTheme.colorScheme.onBackground
    val textSub = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = MaterialTheme.colorScheme.surfaceVariant

    Scaffold(
        containerColor = bgMain,
        topBar = {
            TopAppBar(
                title = { Text("Settings", color = textMain, fontWeight = FontWeight.Bold) },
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
                SettingsCategoryCard(title = "4. Hardware Decoder Engine", icon = Icons.Rounded.Memory) {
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
                SettingsCategoryCard(title = "7. About Rinox Player", icon = Icons.Rounded.Info) {
                    Text("Rinox Player v$appVersion", color = textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Open Source (GPL-3.0) • Ad-Free & Privacy Focused", color = textSub, fontSize = 12.5.sp)
                    Spacer(modifier = Modifier.height(12.dp))

                    val profileUrl = "https://github.com/rifadhasan3429/Rinox-Player"
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cardSurface,
                        border = BorderStroke(1.dp, RinoxBlue.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { uriHandler.openUri(profileUrl) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GitHubVectorLogo(tint = textMain, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Rifad Hasan",
                                color = textMain,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open GitHub",
                                tint = RinoxBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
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
}

@Composable
private fun GitHubVectorLogo(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val scale = size.minDimension / 24f
        val path = Path().apply {
            moveTo(12f * scale, 0.297f * scale)
            cubicTo(5.37f * scale, 0.297f * scale, 0f * scale, 5.67f * scale, 0f * scale, 12.297f * scale)
            cubicTo(0f * scale, 17.6f * scale, 3.438f * scale, 22.097f * scale, 8.205f * scale, 23.682f * scale)
            cubicTo(8.805f * scale, 23.795f * scale, 9.025f * scale, 23.424f * scale, 9.025f * scale, 23.105f * scale)
            cubicTo(9.025f * scale, 22.82f * scale, 9.015f * scale, 22.065f * scale, 9.01f * scale, 21.065f * scale)
            cubicTo(5.672f * scale, 21.789f * scale, 4.968f * scale, 19.455f * scale, 4.968f * scale, 19.455f * scale)
            cubicTo(4.422f * scale, 18.07f * scale, 3.633f * scale, 17.7f * scale, 3.633f * scale, 17.7f * scale)
            cubicTo(2.546f * scale, 16.956f * scale, 3.717f * scale, 16.971f * scale, 3.717f * scale, 16.971f * scale)
            cubicTo(4.922f * scale, 17.055f * scale, 5.555f * scale, 18.207f * scale, 5.555f * scale, 18.207f * scale)
            cubicTo(6.625f * scale, 20.042f * scale, 8.364f * scale, 19.512f * scale, 9.05f * scale, 19.205f * scale)
            cubicTo(9.158f * scale, 18.429f * scale, 9.467f * scale, 17.9f * scale, 9.81f * scale, 17.6f * scale)
            cubicTo(7.145f * scale, 17.3f * scale, 4.344f * scale, 16.268f * scale, 4.344f * scale, 11.67f * scale)
            cubicTo(4.344f * scale, 10.36f * scale, 4.809f * scale, 9.29f * scale, 5.579f * scale, 8.45f * scale)
            cubicTo(5.444f * scale, 8.147f * scale, 5.039f * scale, 6.927f * scale, 5.684f * scale, 5.274f * scale)
            cubicTo(5.684f * scale, 5.274f * scale, 6.689f * scale, 4.952f * scale, 8.984f * scale, 6.504f * scale)
            cubicTo(9.944f * scale, 6.237f * scale, 10.964f * scale, 6.105f * scale, 11.984f * scale, 6.098f * scale)
            cubicTo(13.004f * scale, 6.105f * scale, 14.024f * scale, 6.237f * scale, 14.984f * scale, 6.504f * scale)
            cubicTo(17.264f * scale, 4.952f * scale, 18.269f * scale, 5.274f * scale, 18.269f * scale, 5.274f * scale)
            cubicTo(18.914f * scale, 6.927f * scale, 18.509f * scale, 8.147f * scale, 18.389f * scale, 8.45f * scale)
            cubicTo(19.154f * scale, 9.29f * scale, 19.619f * scale, 10.36f * scale, 19.619f * scale, 11.67f * scale)
            cubicTo(19.619f * scale, 16.28f * scale, 16.814f * scale, 17.295f * scale, 14.144f * scale, 17.59f * scale)
            cubicTo(14.564f * scale, 17.95f * scale, 14.954f * scale, 18.686f * scale, 14.954f * scale, 19.81f * scale)
            cubicTo(14.954f * scale, 21.416f * scale, 14.939f * scale, 22.706f * scale, 14.939f * scale, 23.096f * scale)
            cubicTo(14.939f * scale, 23.411f * scale, 15.149f * scale, 23.786f * scale, 15.764f * scale, 23.666f * scale)
            cubicTo(20.565f * scale, 22.092f * scale, 24f * scale, 17.592f * scale, 24f * scale, 12.297f * scale)
            cubicTo(24f * scale, 5.67f * scale, 18.627f * scale, 0.297f * scale, 12f * scale, 0.297f * scale)
            close()
        }
        drawPath(path = path, color = tint)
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
