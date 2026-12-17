package dev.glassshell.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

data class GlassStyle(val strength: Float, val accent: Color)

val LocalGlass = compositionLocalOf { GlassStyle(0.6f, Color(0xFF6E7BFF)) }

/** Frosted-glass panel: tinted translucent fill + light rim. Cheap (no offscreen blur). */
fun Modifier.glass(shape: Shape, style: GlassStyle, emphasis: Float = 1f): Modifier {
    val s = style.strength.coerceIn(0f, 1f) * emphasis
    val tint = lerp(Color.White, style.accent, 0.18f)
    return this
        .background(
            Brush.verticalGradient(
                listOf(tint.copy(alpha = 0.10f + 0.16f * s), Color.White.copy(alpha = 0.04f + 0.08f * s))
            ),
            shape,
        )
        .background(Color.Black.copy(alpha = 0.10f + 0.18f * s), shape)
        .border(
            1.dp,
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.06f)),
                start = Offset.Zero, end = Offset.Infinite,
            ),
            shape,
        )
}

val OnWallpaperShadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 8f)

@Composable
fun onWallpaper(style: TextStyle): TextStyle = style.copy(color = Color.White, shadow = OnWallpaperShadow)
