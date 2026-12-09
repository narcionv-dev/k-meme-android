package com.kkabi.kmeme.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 앱 색. 밤에는 다크 모드, 낮에는 라이트 모드로 시스템 설정을 따라간다.
 * 짤 이미지는 밝게 그려지므로 다크 모드에서도 카드 위에서 잘 보이게 표면색을 조금 밝게 둔다.
 */
private val LightColors = lightColorScheme(
    primary = Color(0xFFF08C00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE8A8),
    onPrimaryContainer = Color(0xFF3B2A00),
    secondary = Color(0xFF6B4EFF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7DEFF),
    onSecondaryContainer = Color(0xFF1E0B4A),
    background = Color(0xFFFFFBF2),
    onBackground = Color(0xFF221F17),
    surface = Color.White,
    onSurface = Color(0xFF221F17),
    surfaceVariant = Color(0xFFF3EDE1),
    onSurfaceVariant = Color(0xFF6C6559),
    outline = Color(0xFFE2D9C6),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB74D),
    onPrimary = Color(0xFF3B2A00),
    primaryContainer = Color(0xFF5A3E00),
    onPrimaryContainer = Color(0xFFFFE8A8),
    secondary = Color(0xFFB9A6FF),
    onSecondary = Color(0xFF21104F),
    secondaryContainer = Color(0xFF3A2A70),
    onSecondaryContainer = Color(0xFFE7DEFF),
    background = Color(0xFF14120E),
    onBackground = Color(0xFFEDE7DA),
    surface = Color(0xFF201D18),
    onSurface = Color(0xFFEDE7DA),
    surfaceVariant = Color(0xFF2C2822),
    onSurfaceVariant = Color(0xFFB5AD9E),
    outline = Color(0xFF443E35),
)

@Composable
fun KMemeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
