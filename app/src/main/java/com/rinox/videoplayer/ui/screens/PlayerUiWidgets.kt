package com.rinox.videoplayer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rinox.videoplayer.ui.theme.RinoxCyan
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val GlassFillDefault = Color(0x2EFFFFFF)
private val GlassRimDefault = Color(0x52FFFFFF)
private val GlassFillDark = Color(0xC4101520)
private val GlassRimDark = Color(0x3DFFFFFF)
private val GlassFillActive = Color(0x3D00E5FF)
private val GlassRimActive = Color(0x9900E5FF)

@Stable
class PlayerFeedbackState {
    var message by mutableStateOf<String?>(null)
        private set
    var icon by mutableStateOf<ImageVector?>(null)
        private set
    var isError by mutableStateOf(false)
        private set
    var triggerId by mutableIntStateOf(0)
        private set

    fun show(text: String, badgeIcon: ImageVector? = null, error: Boolean = false) {
        message = text
        icon = badgeIcon
        isError = error
        triggerId += 1
    }

    fun dismiss() {
        message = null
        icon = null
        isError = false
    }
}

@Composable
fun rememberPlayerFeedbackState(): PlayerFeedbackState {
    return remember { PlayerFeedbackState() }
}
internal fun Modifier.liquidGlassSurface(
    shape: Shape,
    active: Boolean = false,
    darkGlass: Boolean = false
): Modifier {
    val fill = when {
        active -> GlassFillActive
        darkGlass -> GlassFillDark
        else -> GlassFillDefault
    }
    val rim = when {
        active -> GlassRimActive
        darkGlass -> GlassRimDark
        else -> GlassRimDefault
    }
    return this
        .clip(shape)
        .background(fill)
        .border(width = 1.dp, color = rim, shape = shape)
}

@Composable
internal fun BoxScope.LiquidGlassFeedbackPill(
    feedbackState: PlayerFeedbackState,
    isInPipMode: Boolean
) {
    val msg = feedbackState.message
    val trigger = feedbackState.triggerId
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(trigger) {
        if (trigger > 0 && !feedbackState.message.isNullOrBlank()) {
            visible = true
            delay(1850L)
            visible = false
            delay(180L)
            if (!visible) {
                feedbackState.dismiss()
            }
        }
    }

    AnimatedVisibility(
        visible = visible && !msg.isNullOrBlank() && !isInPipMode,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.94f),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 56.dp, start = 20.dp, end = 20.dp)
    ) {
        val rimBrush = Brush.horizontalGradient(
            colors = if (feedbackState.isError) {
                listOf(Color(0x99FF5252), Color(0x52FFFFFF), Color(0x99FF5252))
            } else {
                listOf(Color(0x9900E5FF), Color(0x66FFFFFF), Color(0x992196F3))
            }
        )
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xD60E1420))
                .border(width = 1.dp, brush = rimBrush, shape = CircleShape)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            feedbackState.icon?.let { ic ->
                Icon(
                    imageVector = ic,
                    contentDescription = null,
                    tint = if (feedbackState.isError) Color(0xFFFF6B6B) else RinoxCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = msg ?: "",
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
@Composable
internal fun AutoFullDisplayButton(
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .liquidGlassSurface(shape = CircleShape, active = active)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        val strokeColor = if (active) RinoxCyan else Color.White
        Canvas(modifier = Modifier.size(18.dp)) {
            val w = size.width
            val h = size.height
            val seg = w * 0.28f
            val sw = 2.dp.toPx()
            // Top-left corner
            drawLine(strokeColor, Offset(0f, 0f), Offset(seg, 0f), sw, StrokeCap.Round)
            drawLine(strokeColor, Offset(0f, 0f), Offset(0f, seg), sw, StrokeCap.Round)
            // Top-right corner
            drawLine(strokeColor, Offset(w - seg, 0f), Offset(w, 0f), sw, StrokeCap.Round)
            drawLine(strokeColor, Offset(w, 0f), Offset(w, seg), sw, StrokeCap.Round)
            // Bottom-left corner
            drawLine(strokeColor, Offset(0f, h - seg), Offset(0f, h), sw, StrokeCap.Round)
            drawLine(strokeColor, Offset(0f, h), Offset(seg, h), sw, StrokeCap.Round)
            // Bottom-right corner
            drawLine(strokeColor, Offset(w - seg, h), Offset(w, h), sw, StrokeCap.Round)
            drawLine(strokeColor, Offset(w, h - seg), Offset(w, h), sw, StrokeCap.Round)
        }
    }
}

@Composable
internal fun SelectableOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(shape = RoundedCornerShape(12.dp), active = selected, darkGlass = !selected)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) RinoxCyan else Color.White.copy(alpha = 0.65f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
@Composable
internal fun MxRoundCircleButton(
    icon: ImageVector,
    active: Boolean = false,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .liquidGlassSurface(shape = CircleShape, active = active)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) RinoxCyan else Color.White,
            modifier = Modifier.size(19.dp)
        )
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF4D4D))
            )
        }
    }
}

@Composable
internal fun MxRoundTextButton(
    text: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .liquidGlassSurface(shape = CircleShape, active = active)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) RinoxCyan else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun MxLabeledCircleItem(
    icon: ImageVector? = null,
    textOverride: String? = null,
    label: String,
    active: Boolean = false,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .liquidGlassSurface(shape = CircleShape, active = active),
            contentAlignment = Alignment.Center
        ) {
            if (textOverride != null) {
                Text(
                    text = textOverride,
                    color = if (active) RinoxCyan else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) RinoxCyan else Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF4D4D))
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
internal fun PanelActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(shape = RoundedCornerShape(12.dp), darkGlass = true)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = RinoxCyan, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun VerticalEdgeSliderHud(
    icon: ImageVector,
    valuePercent: Float,
    maxPercent: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val fraction = (valuePercent / maxPercent).coerceIn(0f, 1f)
    val effectiveAccent = if (maxPercent > 100f && valuePercent > 100.5f) {
        Color(0xFFFF3B30)
    } else {
        accentColor
    }
    Column(
        modifier = modifier
            .width(52.dp)
            .liquidGlassSurface(shape = RoundedCornerShape(18.dp), darkGlass = false)
            .padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = effectiveAccent, modifier = Modifier.size(20.dp))
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(104.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.25f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fraction)
                    .clip(CircleShape)
                    .background(effectiveAccent)
            )
        }
        Text(
            text = "${valuePercent.roundToInt()}%",
            color = if (maxPercent > 100f && valuePercent > 100.5f) Color(0xFFFF6B6B) else Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
