package com.huntertraffic.cams.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF00658E),
    secondary = Color(0xFFB25E00),
    tertiary = Color(0xFF2E7D32),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FD0FF),
    secondary = Color(0xFFFFB870),
    tertiary = Color(0xFF8BD68F),
)

@Composable
fun HunterTrafficTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

object Severity {
    val incident = Color(0xFFD32F2F)
    val roadwork = Color(0xFFF57C00)
    val flood = Color(0xFF1976D2)
    val fire = Color(0xFFB71C1C)
    val event = Color(0xFF7B1FA2)
}
