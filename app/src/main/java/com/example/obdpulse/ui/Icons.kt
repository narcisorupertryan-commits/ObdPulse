package com.example.obdpulse.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppIcon {
    OVERVIEW, DIAGNOSTICS, SERVICE, TOOLS, TRIPS, SETTINGS,
    LOCK, SCAN, CLEAR, HUD, CHECK, ACK, CLOSE, PHOTO, THEME, SEARCH,
    PLAY, EYE, EYE_OFF, CHEVRON_DOWN, CHEVRON_UP, EDIT, BATTERY, STEERING, DPF, OIL, INFO, BRAKE, THERMO
}

/** Draws one app icon on a 24 x 24 grid. All icons use the same stroke weight. */
@Composable
fun AppIconView(
    icon: AppIcon,
    tint: Color,
    modifier: Modifier = Modifier,
    strokeWeight: Float = 2.1f
) {
    Canvas(modifier = modifier) {
        drawGlyph(icon, tint, strokeWeight)
    }
}

private fun DrawScope.drawGlyph(icon: AppIcon, color: Color, strokeWeight: Float) {
    val u = size.minDimension / 24f
    val sw = strokeWeight * u
    val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun o(x: Float, y: Float) = Offset(x * u, y * u)
    fun l(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, o(x1, y1), o(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)
    fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, style: Stroke = stroke) =
        drawArc(color, start, sweep, false, o(cx - r, cy - r), Size(r * 2 * u, r * 2 * u), style = style)
    fun circle(cx: Float, cy: Float, r: Float, style: Stroke? = stroke) {
        if (style == null) drawCircle(color, radius = r * u, center = o(cx, cy))
        else drawCircle(color, radius = r * u, center = o(cx, cy), style = style)
    }

    when (icon) {
        AppIcon.OVERVIEW -> {
            arc(12f, 13f, 7f, 140f, 260f)
            l(12f, 13f, 16.5f, 9f)
            circle(12f, 13f, 1.6f, null)
        }
        AppIcon.DIAGNOSTICS -> {
            val p = Path().apply {
                moveTo(12f * u, 3f * u)
                lineTo(22f * u, 20f * u)
                lineTo(2f * u, 20f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            l(12f, 9f, 12f, 14f)
            circle(12f, 17f, 0.9f, null)
        }
        AppIcon.SERVICE -> {
            // Wrench: handle and open head.
            l(5f, 19f, 14f, 10f)
            arc(16f, 8f, 4.2f, 100f, 250f, Stroke(width = sw * 1.15f, cap = StrokeCap.Round))
        }
        AppIcon.TOOLS -> {
            l(3f, 6f, 21f, 6f)
            l(3f, 12f, 21f, 12f)
            l(3f, 18f, 21f, 18f)
            circle(9f, 6f, 2f, null)
            circle(15f, 12f, 2f, null)
            circle(7f, 18f, 2f, null)
        }
        AppIcon.TRIPS -> {
            val p = Path().apply {
                moveTo(4f * u, 18f * u)
                lineTo(9f * u, 10f * u)
                lineTo(15f * u, 14f * u)
                lineTo(20f * u, 5f * u)
            }
            drawPath(p, color, style = stroke)
            circle(4f, 18f, 1.8f, null)
            circle(20f, 5f, 1.8f, null)
        }
        AppIcon.SETTINGS -> {
            circle(12f, 12f, 3f)
            circle(12f, 12f, 6.5f)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val c = kotlin.math.cos(a).toFloat()
                val s = kotlin.math.sin(a).toFloat()
                l(12f + c * 6.5f, 12f + s * 6.5f, 12f + c * 9f, 12f + s * 9f)
            }
        }
        AppIcon.LOCK -> {
            drawRoundRect(
                color, o(5f, 11f), Size(14f * u, 9f * u), CornerRadius(2f * u, 2f * u), style = stroke
            )
            drawArc(color, 180f, 180f, false, o(8f, 5f), Size(8f * u, 12f * u), style = stroke)
        }
        AppIcon.SCAN, AppIcon.SEARCH -> {
            circle(10f, 10f, 6f)
            l(14.5f, 14.5f, 20f, 20f)
        }
        AppIcon.CLEAR -> {
            l(4f, 6f, 20f, 6f)
            l(9f, 6f, 9.5f, 3.5f)
            l(9.5f, 3.5f, 14.5f, 3.5f)
            l(14.5f, 3.5f, 15f, 6f)
            drawRoundRect(color, o(6.5f, 8f), Size(11f * u, 12f * u), CornerRadius(1.5f * u, 1.5f * u), style = stroke)
            l(10f, 11f, 10f, 17f)
            l(14f, 11f, 14f, 17f)
        }
        AppIcon.HUD -> {
            drawRoundRect(color, o(3f, 6f), Size(18f * u, 12f * u), CornerRadius(2f * u, 2f * u), style = stroke)
            l(7f, 14.5f, 10f, 14.5f)
            l(7f, 9.5f, 13f, 9.5f)
            l(14f, 14.5f, 17f, 14.5f)
        }
        AppIcon.CHECK -> {
            val p = Path().apply {
                moveTo(5f * u, 12f * u)
                lineTo(10f * u, 17f * u)
                lineTo(19f * u, 7f * u)
            }
            drawPath(p, color, style = stroke)
        }
        AppIcon.ACK -> {
            circle(12f, 12f, 9f)
            val p = Path().apply {
                moveTo(7.5f * u, 12f * u)
                lineTo(10.8f * u, 15.3f * u)
                lineTo(16.5f * u, 9f * u)
            }
            drawPath(p, color, style = stroke)
        }
        AppIcon.CLOSE -> {
            l(6f, 6f, 18f, 18f)
            l(18f, 6f, 6f, 18f)
        }
        AppIcon.PHOTO -> {
            drawRoundRect(color, o(3f, 5f), Size(18f * u, 14f * u), CornerRadius(2f * u, 2f * u), style = stroke)
            circle(8f, 10f, 1.5f, null)
            val p = Path().apply {
                moveTo(5f * u, 17f * u)
                lineTo(10f * u, 12f * u)
                lineTo(13f * u, 15f * u)
                lineTo(16f * u, 11f * u)
                lineTo(20f * u, 16f * u)
            }
            drawPath(p, color, style = stroke)
        }
        AppIcon.THEME -> {
            circle(12f, 12f, 8f)
            drawArc(color, 90f, -180f, true, o(4f, 4f), Size(16f * u, 16f * u))
        }
        AppIcon.PLAY -> {
            val p = Path().apply {
                moveTo(8f * u, 5f * u)
                lineTo(19f * u, 12f * u)
                lineTo(8f * u, 19f * u)
                close()
            }
            drawPath(p, color, style = Stroke(width = sw, join = StrokeJoin.Round))
        }
        AppIcon.EYE, AppIcon.EYE_OFF -> {
            val p = Path().apply {
                moveTo(2f * u, 12f * u)
                quadraticTo(12f * u, 3f * u, 22f * u, 12f * u)
                quadraticTo(12f * u, 21f * u, 2f * u, 12f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            circle(12f, 12f, 3f)
            if (icon == AppIcon.EYE_OFF) l(4f, 4f, 20f, 20f)
        }
        AppIcon.CHEVRON_DOWN -> {
            val p = Path().apply {
                moveTo(6f * u, 9f * u)
                lineTo(12f * u, 15f * u)
                lineTo(18f * u, 9f * u)
            }
            drawPath(p, color, style = stroke)
        }
        AppIcon.CHEVRON_UP -> {
            val p = Path().apply {
                moveTo(6f * u, 15f * u)
                lineTo(12f * u, 9f * u)
                lineTo(18f * u, 15f * u)
            }
            drawPath(p, color, style = stroke)
        }
        AppIcon.EDIT -> {
            val p = Path().apply {
                moveTo(4f * u, 20f * u)
                lineTo(5f * u, 15.5f * u)
                lineTo(16f * u, 4.5f * u)
                lineTo(19.5f * u, 8f * u)
                lineTo(8.5f * u, 19f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            l(13.5f, 7f, 17f, 10.5f)
        }
        AppIcon.BATTERY -> {
            drawRoundRect(color, o(2.5f, 7f), Size(17f * u, 10f * u), CornerRadius(2f * u, 2f * u), style = stroke)
            drawRoundRect(color, o(20.5f, 10f), Size(1.8f * u, 4f * u), CornerRadius(0.8f * u, 0.8f * u), style = Stroke(width = sw * 0.7f))
            l(7f, 12f, 11f, 12f)
            l(9f, 10f, 9f, 14f)
            l(13.5f, 12f, 17f, 12f)
        }
        AppIcon.STEERING -> {
            circle(12f, 12f, 8.5f)
            circle(12f, 12f, 2.2f)
            l(3.5f, 12f, 9.8f, 12f)
            l(14.2f, 12f, 20.5f, 12f)
            l(12f, 14.2f, 12f, 20.5f)
        }
        AppIcon.DPF -> {
            drawRoundRect(color, o(5f, 4f), Size(14f * u, 16f * u), CornerRadius(2f * u, 2f * u), style = stroke)
            l(8f, 8.5f, 16f, 8.5f)
            l(8f, 12f, 16f, 12f)
            l(8f, 15.5f, 16f, 15.5f)
        }
        AppIcon.INFO -> {
            circle(12f, 12f, 8.5f)
            l(12f, 11f, 12f, 16.5f)
            circle(12f, 8f, 1.1f, null)
        }
        AppIcon.BRAKE -> {
            circle(12f, 12f, 8.5f)
            circle(12f, 12f, 3.2f)
            arc(12f, 12f, 5.8f, -35f, 70f, Stroke(width = sw * 1.3f, cap = StrokeCap.Round))
        }
        AppIcon.THERMO -> {
            l(12f, 4.5f, 12f, 13.5f)
            circle(12f, 16f, 2.6f)
            l(15f, 7f, 17f, 7f)
            l(15f, 10f, 17f, 10f)
        }
        AppIcon.OIL -> {
            val p = Path().apply {
                moveTo(12f * u, 3f * u)
                quadraticTo(19f * u, 12f * u, 12f * u, 19.5f * u)
                quadraticTo(5f * u, 12f * u, 12f * u, 3f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            arc(12f, 13.5f, 3.2f, 20f, 110f, Stroke(width = sw * 0.8f, cap = StrokeCap.Round))
        }
    }
}

/** Square icon button with press animation. Shows no text. */
@Composable
fun IconAction(
    icon: AppIcon,
    label: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, tween(110), label = "iconScale")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, tween(160), label = "iconAlpha")
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(size / 3))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        AppIconView(icon = icon, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Wide icon-only action button (for example Scan or Clear). */
@Composable
fun WideIconAction(
    icon: AppIcon,
    label: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(110), label = "wideScale")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, tween(160), label = "wideAlpha")
    Box(
        modifier = modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(15.dp))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        AppIconView(icon = icon, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Navigation tab: icon only, animated color, scale and underline. */
@Composable
internal fun TabIconButton(
    icon: AppIcon,
    label: String,
    selected: Boolean,
    palette: Palette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) palette.blue else palette.card,
        animationSpec = tween(220),
        label = "tabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) textOn(bg) else palette.muted,
        animationSpec = tween(220),
        label = "tabFg"
    )
    val scale by animateFloatAsState(if (selected) 1.08f else 1f, tween(220), label = "tabScale")
    val indicator by animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "tabDot")
    Box(
        modifier = modifier
            .size(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        AppIconView(icon = icon, tint = fg, modifier = Modifier.size(22.dp))
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(width = 12.dp * indicator, height = 2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(fg.copy(alpha = indicator))
        )
    }
}

