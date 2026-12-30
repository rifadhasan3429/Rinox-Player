package com.rinox.videoplayer.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rinox.videoplayer.utils.GitHubReleaseInfo
import com.rinox.videoplayer.ui.theme.RinoxBlue

@Composable
fun PremiumUpdateDialog(
    release: GitHubReleaseInfo,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    accentColor: Color = RinoxBlue
) {
    val surface = MaterialTheme.colorScheme.surface
    val mainText = MaterialTheme.colorScheme.onSurface
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Card(
            modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
        ) {
            Column {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .background(Brush.linearGradient(listOf(
                            accentColor.copy(alpha = 0.24f),
                            accentColor.copy(alpha = 0.08f),
                            surface
                        )))
                        .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                                    .background(accentColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = accentColor, modifier = Modifier.size(25.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("RINOX PLAYER", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                                Text("Software Update", color = mainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(color = accentColor.copy(alpha = 0.14f), shape = CircleShape) {
                            Text(
                                "NEW VERSION  •  ${release.tagName}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.35.sp
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("A better Rinox experience is ready.", color = mainText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Update to the latest version to get the improvements and fixes.",
                        color = secondaryText, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    if (release.releaseNotes.isNotBlank()) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("WHAT'S NEW", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                                Text(
                                    release.releaseNotes, color = secondaryText, fontSize = 12.sp, lineHeight = 17.sp,
                                    maxLines = 5, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("Later", color = secondaryText, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onUpdate, modifier = Modifier.weight(1.5f).height(48.dp),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Update now", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PremiumUpdateProgressDialog(progress: Int, accentColor: Color = RinoxBlue) {
    val safeProgress = progress.coerceIn(0, 100)
    val surface = MaterialTheme.colorScheme.surface
    val mainText = MaterialTheme.colorScheme.onSurface
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.9f).widthIn(max = 390.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = surface),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("UPDATING RINOX PLAYER", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.1.sp)
                        Text("Downloading update", color = mainText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    "Please keep Rinox Player open while the update is downloading.",
                    color = secondaryText, fontSize = 13.sp, lineHeight = 19.sp
                )
                LinearProgressIndicator(
                    progress = { safeProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    color = accentColor, trackColor = accentColor.copy(alpha = 0.13f)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloading APK", color = secondaryText, fontSize = 12.sp)
                    Text("$safeProgress%", color = accentColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
