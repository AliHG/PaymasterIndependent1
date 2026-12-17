package com.alifinance.paymaster.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.ThemeMode

val IncomeColor = Color(0xFF2E7D32)
val IncomeColorDark = Color(0xFF81C784)
val ExpenseColor = Color(0xFFC62828)
val ExpenseColorDark = Color(0xFFEF9A9A)

// Paymaster-inspired palette: deep violet chrome, pale blue-grey surfaces and teal accents.
// Keep the palette deterministic across devices; Android dynamic colors would change the brand.
private val LightColors = lightColorScheme(
    primary = Color(0xFF4B2C78),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDF8),
    onPrimaryContainer = Color(0xFF271044),
    secondary = Color(0xFF559C8B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7EEE8),
    onSecondaryContainer = Color(0xFF123D34),
    tertiary = Color(0xFF31566A),
    tertiaryContainer = Color(0xFFD7EAF2),
    background = Color(0xFFF1F4F6),
    onBackground = Color(0xFF263D4B),
    surface = Color(0xFFF8FAFB),
    onSurface = Color(0xFF263D4B),
    surfaceVariant = Color(0xFFE7EDF0),
    onSurfaceVariant = Color(0xFF536873),
    outline = Color(0xFFCAD5DA),
    outlineVariant = Color(0xFFDCE4E8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD3B7F4),
    onPrimary = Color(0xFF35165D),
    primaryContainer = Color(0xFF4B2C78),
    onPrimaryContainer = Color(0xFFE9DDF8),
    secondary = Color(0xFF9DD7C9),
    onSecondary = Color(0xFF123D34),
    secondaryContainer = Color(0xFF28594E),
    onSecondaryContainer = Color(0xFFD7EEE8),
    tertiary = Color(0xFFA8D0E2),
    tertiaryContainer = Color(0xFF31566A),
    background = Color(0xFF17131D),
    surface = Color(0xFF211C28),
    surfaceVariant = Color(0xFF342E3B),
    onSurface = Color(0xFFF0EAF5),
    onSurfaceVariant = Color(0xFFC9BDCF),
    outline = Color(0xFF655B6D),
)

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }

data class Semantic(val income: Color, val expense: Color)

val LocalSemantic = staticCompositionLocalOf { Semantic(IncomeColor, ExpenseColor) }

@Composable
fun PaymasterTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (dark) DarkColors else LightColors
    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalSemantic provides if (dark) Semantic(IncomeColorDark, ExpenseColorDark) else Semantic(IncomeColor, ExpenseColor),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
