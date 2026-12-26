package com.example.obdpulse.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.obdpulse.obd.DashboardBackground

internal data class Palette(
    val bg: Color,
    val bgTop: Color,
    val card: Color,
    val cardSoft: Color,
    val text: Color,
    val muted: Color,
    val brand: Color,
    val blue: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val alertCard: Color,
    val warnCard: Color
)

internal val LightPalette = Palette(
    bg = Color(0xFFEEF3F7),
    bgTop = Color(0xFFF8FBFD),
    card = Color.White,
    cardSoft = Color(0xFFE4EDF4),
    text = Color(0xFF0B1620),
    muted = Color(0xFF506477),
    brand = Color(0xFF0F172A),
    blue = Color(0xFF0369A1),
    green = Color(0xFF15803D),
    amber = Color(0xFFB45309),
    red = Color(0xFFB91C1C),
    alertCard = Color(0xFFFEF2F2),
    warnCard = Color(0xFFFFF7E6)
)

internal val DarkPalette = Palette(
    bg = Color(0xFF0A131A),
    bgTop = Color(0xFF1A2C37),
    card = Color(0xFF15232D),
    cardSoft = Color(0xFF1E303C),
    text = Color(0xFFF4F8FB),
    muted = Color(0xFF9FB3C1),
    brand = Color.White,
    blue = Color(0xFF7DD3FC),
    green = Color(0xFF4ADE80),
    amber = Color(0xFFFBBF24),
    red = Color(0xFFF87171),
    alertCard = Color(0xFF35191B),
    warnCard = Color(0xFF302812)
)

private fun gradientColors(background: DashboardBackground, dark: Boolean): List<Color> = when (background) {
    DashboardBackground.OCEAN -> if (dark) {
        listOf(Color(0xFF123A5C), Color(0xFF0A2236), Color(0xFF061320))
    } else {
        listOf(Color(0xFFE3F1FC), Color(0xFFC6E2F7), Color(0xFFB3D7F2))
    }
    DashboardBackground.SUNSET -> if (dark) {
        listOf(Color(0xFF4A2436), Color(0xFF2A1424), Color(0xFF160B14))
    } else {
        listOf(Color(0xFFFFE9D9), Color(0xFFFFD2B8), Color(0xFFF7C0A6))
    }
    DashboardBackground.FOREST -> if (dark) {
        listOf(Color(0xFF163D2C), Color(0xFF0C2419), Color(0xFF06130D))
    } else {
        listOf(Color(0xFFE1F3E7), Color(0xFFC4E6D0), Color(0xFFB2DCBF))
    }
    else -> if (dark) {
        listOf(Color(0xFF1A2C37), Color(0xFF0A131A), Color(0xFF0A131A))
    } else {
        listOf(Color(0xFFF8FBFD), Color(0xFFEEF3F7), Color(0xFFEEF3F7))
    }
}

/**
 * Shows the selected dashboard background behind the dashboard content.
 * [scrim] sets how strongly the background is blended into the theme, so the
 * cards and text stay readable. 0 = clear background, 0.9 = almost solid.
 */
@Composable
internal fun DashboardBackdrop(
    background: DashboardBackground,
    photoPath: String?,
    dark: Boolean,
    scrim: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val photo = remember(photoPath) {
        if (photoPath == null) {
            null
        } else {
            runCatching { BitmapFactory.decodeFile(photoPath)?.asImageBitmap() }.getOrNull()
        }
    }
    val blend = scrim.coerceIn(0f, 0.9f)
    Box(modifier = modifier.fillMaxSize()) {
        if (background == DashboardBackground.PHOTO && photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Dashboard background photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (dark) Color.Black.copy(alpha = blend) else Color.White.copy(alpha = blend))
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(gradientColors(background, dark)))
            )
            val themeColor = if (dark) Color(0xFF0A131A) else Color(0xFFEEF3F7)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(themeColor.copy(alpha = blend * 0.45f))
            )
        }
        content()
    }
}
