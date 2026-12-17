package com.alifinance.paymaster.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.ThemeMode

val IncomeColor = Color(0xFF2E7D32)
val IncomeColorDark = Color(0xFF81C784)
val ExpenseColor = Color(0xFFC62828)
val ExpenseColorDark = Color(0xFFEF9A9A)

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B6E5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA2F2DF),
    onPrimaryContainer = Color(0xFF00201B),
    secondary = Color(0xFF4A635D),
    secondaryContainer = Color(0xFFCCE8E0),
    tertiary = Color(0xFF436278),
    tertiaryContainer = Color(0xFFC8E6FF),
    background = Color(0xFFF7FAF8),
    surface = Color(0xFFF7FAF8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF86D6C3),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005045),
    onPrimaryContainer = Color(0xFFA2F2DF),
    secondary = Color(0xFFB1CCC4),
    secondaryContainer = Color(0xFF334B45),
    tertiary = Color(0xFFABCAE4),
    tertiaryContainer = Color(0xFF2B4A5F),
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
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalSemantic provides if (dark) Semantic(IncomeColorDark, ExpenseColorDark) else Semantic(IncomeColor, ExpenseColor),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
