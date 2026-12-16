package com.kysmonitor.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kysmonitor.app.data.prefs.ThemeMode

object KysColors {
    val AccentLight = Color(0xFF176B59)
    val AccentDark = Color(0xFF69C5AC)

    val SuccessFgLight = Color(0xFF137A4F)
    val SuccessBgLight = Color(0xFFE9F7EF)
    val SuccessFgDark = Color(0xFF63D49C)
    val SuccessBgDark = Color(0xFF123425)

    val FailFgLight = Color(0xFFB42318)
    val FailBgLight = Color(0xFFFFF0EE)
    val FailFgDark = Color(0xFFF28B82)
    val FailBgDark = Color(0xFF3A1715)

    val AppealFgLight = Color(0xFF6941C6)
    val AppealBgLight = Color(0xFFF3EFFF)
    val AppealFgDark = Color(0xFFC0ADFF)
    val AppealBgDark = Color(0xFF29213F)

    val EvalFgLight = Color(0xFF996A00)
    val EvalBgLight = Color(0xFFFFF7DD)
    val EvalFgDark = Color(0xFFF0C76B)
    val EvalBgDark = Color(0xFF382E14)
}

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF176B59),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5F4EF),
    onPrimaryContainer = Color(0xFF0B3D32),
    secondary = Color(0xFF3B665A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCECE6),
    onSecondaryContainer = Color(0xFF15362D),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF16221D),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16221D),
    surfaceVariant = Color(0xFFEEF3F0),
    onSurfaceVariant = Color(0xFF5A6A62),
    outline = Color(0xFFD0DDD6),
    error = Color(0xFFB42318),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFF0EE),
    onErrorContainer = Color(0xFF7A140D),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF69C5AC),
    onPrimary = Color(0xFF082E25),
    primaryContainer = Color(0xFF17372E),
    onPrimaryContainer = Color(0xFFA9E8D6),
    secondary = Color(0xFFA4CFC2),
    onSecondary = Color(0xFF10332A),
    secondaryContainer = Color(0xFF1F3831),
    onSecondaryContainer = Color(0xFFC8EADF),
    background = Color(0xFF0D1210),
    onBackground = Color(0xFFEDF4EF),
    surface = Color(0xFF151B18),
    onSurface = Color(0xFFEDF4EF),
    surfaceVariant = Color(0xFF202A25),
    onSurfaceVariant = Color(0xFF9DAEA5),
    outline = Color(0xFF2F3E37),
    error = Color(0xFFF28B82),
    onError = Color(0xFF4F100C),
    errorContainer = Color(0xFF3A1715),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun statusPillColors(statusKey: String, darkTheme: Boolean): Pair<Color, Color> {
    return when (statusKey) {
        "success" -> if (darkTheme) KysColors.SuccessBgDark to KysColors.SuccessFgDark else KysColors.SuccessBgLight to KysColors.SuccessFgLight
        "fail" -> if (darkTheme) KysColors.FailBgDark to KysColors.FailFgDark else KysColors.FailBgLight to KysColors.FailFgLight
        "appeal" -> if (darkTheme) KysColors.AppealBgDark to KysColors.AppealFgDark else KysColors.AppealBgLight to KysColors.AppealFgLight
        "winner" -> (if (darkTheme) KysColors.AccentDark else KysColors.AccentLight) to (if (darkTheme) Color(0xFF082E25) else Color.White)
        "applied" -> if (darkTheme) Color(0xFF202A25) to Color(0xFFEDF4EF) else Color(0xFFEEF3F0) to Color(0xFF16221D)
        else -> if (darkTheme) KysColors.EvalBgDark to KysColors.EvalFgDark else KysColors.EvalBgLight to KysColors.EvalFgLight
    }
}

@Composable
fun KysMonitorTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
