package com.example.obdpulse.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Opening screen. It shows one drawn push button and no text. The button
 * glows, breathes, and pushes in when tapped; a ring sweeps while the engine
 * starts, then the dashboard opens.
 */
@Composable
fun KeySwitchScreen(onUnlock: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var starting by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val progress = remember { Animatable(0f) }
    val push = remember { Animatable(1f) }
    val wave = remember { Animatable(1f) }

    val transition = rememberInfiniteTransition(label = "start")
    val glow by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "glow"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "breathe"
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
        label = "spin"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !starting) 0.94f else 1f,
        animationSpec = tween(110),
        label = "pressScale"
    )
    val startScale by animateFloatAsState(
        targetValue = if (starting) 0.97f else 1f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "startScale"
    )

    fun startEngine() {
        if (starting) return
        starting = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            launch {
                push.snapTo(0.90f)
                push.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            }
            launch {
                wave.snapTo(0f)
                wave.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            }
            progress.animateTo(1f, tween(1150, easing = FastOutSlowInEasing))
            onUnlock()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF162A34), Color(0xFF0A151C), Color(0xFF04090D))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .graphicsLayer {
                    val s = push.value * pressScale * startScale * breathe
                    scaleX = s
                    scaleY = s
                }
                .semantics { contentDescription = "Start button" }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = ::startEngine
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val outer = size.minDimension * 0.46f

                // Red halo behind the bezel.
                val halo = if (starting) 0.6f + 0.4f * glow else glow * 0.75f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            Color(0xFFEF233C).copy(alpha = 0.50f * halo),
                            Color(0xFFEF233C).copy(alpha = 0.16f * halo),
                            Color.Transparent
                        ),
                        center = c,
                        radius = outer * 1.18f
                    ),
                    radius = outer * 1.18f,
                    center = c
                )

                // Bezel and fine tick marks.
                drawCircle(Color(0xFF1A2A33), radius = outer, center = c)
                drawCircle(Color(0xFF304956), radius = outer, center = c, style = Stroke(width = outer * 0.055f))
                for (i in 0 until 36) {
                    val a = Math.toRadians(i * 10.0)
                    val cosA = kotlin.math.cos(a).toFloat()
                    val sinA = kotlin.math.sin(a).toFloat()
                    val r1 = outer * 0.79f
                    val r2 = outer * 0.85f
                    drawLine(
                        color = Color(0x44FFFFFF),
                        start = Offset(c.x + cosA * r1, c.y + sinA * r1),
                        end = Offset(c.x + cosA * r2, c.y + sinA * r2),
                        strokeWidth = outer * 0.012f,
                        cap = StrokeCap.Round
                    )
                }

                // Button face.
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF432023), Color(0xFF200D10), Color(0xFF0A0507)),
                        center = Offset(c.x, c.y - outer * 0.12f),
                        radius = outer * 0.8f
                    ),
                    radius = outer * 0.72f,
                    center = c
                )
                drawCircle(
                    color = Color(0xFF5A3036),
                    radius = outer * 0.72f,
                    center = c,
                    style = Stroke(width = outer * 0.025f)
                )

                // Power glyph.
                val glyph = Color(if (starting) 0xFFFF5A5F else 0xFFD7E3EA)
                val gr = outer * 0.30f
                drawArc(
                    color = glyph,
                    startAngle = -55f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(c.x - gr, c.y - gr),
                    size = Size(gr * 2f, gr * 2f),
                    style = Stroke(width = outer * 0.075f, cap = StrokeCap.Round)
                )
                drawLine(
                    color = glyph,
                    start = Offset(c.x, c.y - gr * 1.35f),
                    end = Offset(c.x, c.y - gr * 0.15f),
                    strokeWidth = outer * 0.075f,
                    cap = StrokeCap.Round
                )

                // Click wave.
                if (wave.value < 1f) {
                    drawCircle(
                        color = Color(0xFFEF4444).copy(alpha = 0.8f * (1f - wave.value)),
                        radius = outer * (0.9f + 0.3f * wave.value),
                        center = c,
                        style = Stroke(width = outer * 0.04f * (1f - wave.value) + 1.5f)
                    )
                }

                // Progress arc and spinner while starting.
                if (starting) {
                    val ringTopLeft = Offset(c.x - outer * 0.93f, c.y - outer * 0.93f)
                    val ringSize = Size(outer * 1.86f, outer * 1.86f)
                    drawArc(
                        color = Color(0xFFEF4444),
                        startAngle = -90f,
                        sweepAngle = 360f * progress.value,
                        useCenter = false,
                        topLeft = ringTopLeft,
                        size = ringSize,
                        style = Stroke(width = outer * 0.05f, cap = StrokeCap.Round)
                    )
                    rotate(degrees = spin, pivot = c) {
                        drawArc(
                            color = Color(0x99FCA5A5),
                            startAngle = 0f,
                            sweepAngle = 60f,
                            useCenter = false,
                            topLeft = ringTopLeft,
                            size = ringSize,
                            style = Stroke(width = outer * 0.05f, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}
