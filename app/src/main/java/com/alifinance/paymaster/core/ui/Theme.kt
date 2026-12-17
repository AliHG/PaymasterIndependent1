package com.alifinance.paymaster.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.ThemeMode

/*
 * Design tokens. Values follow the Paymaster 9.5 look (white 4dp cards on a full-window
 * gradient, dark-blue text, green income, purple expenses, turquoise accent, 42dp rows).
 * They are measured from its resources and reimplemented here; no artwork is reused.
 */

@Immutable
data class PmColors(
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val card: Color,
    val listItem: Color,
    val divider: Color,
    val accent: Color,
    val income: Color,
    val expense: Color,
    val transfer: Color,
    val edit: Color,
    val delete: Color,
    val warning: Color,
    val search: Color,
    val tabChecked: Color,
    val key: Color,
    val keyPressed: Color,
    val keyOperator: Color,
    val keyText: Color,
    val onBackground: Color,
    val onBackgroundMuted: Color,
    val chrome: Color,
    val dark: Boolean,
)

val LightPm = PmColors(
    text = Color(0xFF134763), textSecondary = Color(0xFF3E708C), textMuted = Color(0xFF898989),
    card = Color.White, listItem = Color(0xFFEBF0F3), divider = Color(0xFFD5DEE4),
    accent = Color(0xFF1BA19C), income = Color(0xFF479B7F), expense = Color(0xFF64118F), transfer = Color(0xFF3E708C),
    edit = Color(0xFFFFAE00), delete = Color(0xFFB10060), warning = Color(0xFFC58920),
    search = Color(0xFF4FC39A), tabChecked = Color(0xFF49836A),
    key = Color(0xFFC0CED8), keyPressed = Color(0xFFE0E6EB), keyOperator = Color(0xFF819BAF), keyText = Color(0xFF134763),
    onBackground = Color.White, onBackgroundMuted = Color(0xCCFFFFFF), chrome = Color(0x33000000), dark = false,
)

val DarkPm = PmColors(
    text = Color(0xFF8DC3E2), textSecondary = Color(0xFF509CC6), textMuted = Color(0xFF9A9A9A),
    card = Color(0xFF282828), listItem = Color(0xFF1F1F22), divider = Color(0xFF3E4B58),
    accent = Color(0xFF1BA19C), income = Color(0xFF5DCEAB), expense = Color(0xFFA659E4), transfer = Color(0xFF509CC6),
    edit = Color(0xFFFFAE00), delete = Color(0xFFE0407F), warning = Color(0xFFDBC84B),
    search = Color(0xFF4FC39A), tabChecked = Color(0xFF5DCEAB),
    key = Color(0xFF3E3C4A), keyPressed = Color(0xFF55536A), keyOperator = Color(0xFF2C2A36), keyText = Color(0xFFDDE6EE),
    onBackground = Color.White, onBackgroundMuted = Color(0xB3FFFFFF), chrome = Color(0x55000000), dark = true,
)

/** Fixed sizes, from Paymaster's dimens: rows 42dp, section headers 43dp, cards with 4dp corners. */
object PmDimens {
    val row = 42.dp
    val sectionHeader = 43.dp
    val toolbar = 48.dp
    val cardRadius = 4.dp
    val cardInset = 8.dp
    val icon = 22.dp
    val keyRow = 51.dp
    val currencyCell = 64.dp
}

/** Full-window backgrounds the user can pick, like Paymaster's background themes. */
enum class PmBackground(val stops: List<Long>, val radial: Boolean = false) {
    GREEN(listOf(0xFF468167, 0xFF457C6F, 0xFF2C5A7C, 0xFF28567A)),
    AMETHYST(listOf(0xFF2B1B55, 0xFF4A2A7E, 0xFF5B3391, 0xFF2E1C5C)),
    BLUE(listOf(0xFF0C34A3, 0xFF2A8FDF, 0xFF3091E0, 0xFF1144BA)),
    TURQUOISE(listOf(0xFF14375D, 0xFF1D8DBF, 0xFF3487B9, 0xFF195C86)),
    VIOLET(listOf(0xFF4E3DA7, 0xFF674CA9, 0xFF7F67B1, 0xFF7F69B1)),
    DENIM(listOf(0xFF0A517F, 0xFF416693, 0xFF506695, 0xFF8F698E)),
    PLUM(listOf(0xFF6B3A69, 0xFFB76E8A, 0xFFB16A7E, 0xFF823F6B)),
    FLAME(listOf(0xFFBB4F2B, 0xFFD26F2E, 0xFFDC7A3B, 0xFFB53836)),
    LIME(listOf(0xFF1F4617, 0xFF33601D, 0xFF597A29, 0xFF6A8220)),
    MOTION(listOf(0xFF04095D, 0xFF16107A, 0xFF6C136F, 0xFF6A091C)),
    GRAPHITE(listOf(0xFF27282A, 0xFF333438, 0xFF565759, 0xFF454547)),
    CHARCOAL(listOf(0xFF121318, 0xFF4C5155, 0xFF585858, 0xFF6A6E6F)),
    RADIAL_INDIGO(listOf(0xFF454C9D, 0xFF473275, 0xFF442372), radial = true),
    RADIAL_CERULEAN(listOf(0xFF616E9A, 0xFF47578B, 0xFF334681), radial = true),
    RADIAL_EGGPLANT(listOf(0xFF54647D, 0xFF423F6C, 0xFF3E3166), radial = true),
    RADIAL_PLUM(listOf(0xFF824A63, 0xFF743E5E, 0xFF6E3D52), radial = true),
    RADIAL_BRONZE(listOf(0xFF8A5236, 0xFF7B442F, 0xFF6E4332), radial = true),
    RADIAL_STEELBLUE(listOf(0xFF4D597F, 0xFF404B6B, 0xFF3A415D), radial = true);

    val colors: List<Color> get() = stops.map { Color(it) }

    fun brush(width: Float, height: Float): Brush = if (radial) {
        Brush.radialGradient(colors, center = Offset(width / 2f, height * 0.4f), radius = maxOf(width, height) * 0.75f)
    } else {
        Brush.verticalGradient(colors, startY = 0f, endY = height)
    }

    /** Swatch shown in the picker. */
    fun swatch(): Brush = if (radial) Brush.radialGradient(colors) else Brush.verticalGradient(colors)

    companion object {
        fun of(name: String?): PmBackground = entries.firstOrNull { it.name == name } ?: GREEN
    }
}

val LocalAppSettings = staticCompositionLocalOf { AppSettings() }
val LocalPm = staticCompositionLocalOf { LightPm }
val LocalPmBackground = staticCompositionLocalOf { PmBackground.GREEN }

/** Kept for existing call sites: amount colours. */
data class Semantic(val income: Color, val expense: Color)

val LocalSemantic = staticCompositionLocalOf { Semantic(LightPm.income, LightPm.expense) }

/** Roboto (the platform default), sized like Paymaster: 17sp row titles, 15sp details, 12sp captions. */
private fun typography(pm: PmColors): Typography {
    val base = TextStyle(fontFamily = FontFamily.SansSerif)
    return Typography(
        displaySmall = base.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
        headlineMedium = base.copy(fontSize = 28.sp, fontWeight = FontWeight.Normal),
        headlineSmall = base.copy(fontSize = 22.sp, fontWeight = FontWeight.Normal),
        titleLarge = base.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
        titleMedium = base.copy(fontSize = 17.sp, fontWeight = FontWeight.Normal),
        titleSmall = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        bodyLarge = base.copy(fontSize = 17.sp),
        bodyMedium = base.copy(fontSize = 15.sp),
        bodySmall = base.copy(fontSize = 12.sp),
        labelLarge = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        labelMedium = base.copy(fontSize = 12.sp),
        labelSmall = base.copy(fontSize = 11.sp),
    )
}

@Composable
fun PaymasterTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val pm = if (dark) DarkPm else LightPm
    // Material components are tuned so that, by default, they already look like Paymaster's.
    val scheme = if (dark) {
        darkColorScheme(
            primary = pm.accent, onPrimary = Color.White, primaryContainer = Color(0xFF145F5C), onPrimaryContainer = Color.White,
            secondary = pm.income, onSecondary = Color.White, secondaryContainer = Color(0xFF2E4A5C), onSecondaryContainer = pm.text,
            tertiary = pm.expense, background = Color.Transparent, onBackground = pm.onBackground,
            surface = pm.card, onSurface = pm.text, surfaceVariant = pm.listItem, onSurfaceVariant = pm.textSecondary,
            surfaceContainer = pm.card, surfaceContainerLow = pm.card, surfaceContainerHigh = pm.card, surfaceContainerHighest = pm.listItem,
            outline = pm.divider, outlineVariant = pm.divider, error = pm.delete,
        )
    } else {
        lightColorScheme(
            primary = pm.accent, onPrimary = Color.White, primaryContainer = Color(0xFFD3EFEE), onPrimaryContainer = pm.text,
            secondary = pm.income, onSecondary = Color.White, secondaryContainer = pm.listItem, onSecondaryContainer = pm.text,
            tertiary = pm.expense, background = Color.Transparent, onBackground = pm.onBackground,
            surface = pm.card, onSurface = pm.text, surfaceVariant = pm.listItem, onSurfaceVariant = pm.textSecondary,
            surfaceContainer = pm.card, surfaceContainerLow = pm.card, surfaceContainerHigh = pm.card, surfaceContainerHighest = pm.listItem,
            outline = pm.divider, outlineVariant = pm.divider, error = pm.delete,
        )
    }
    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalPm provides pm,
        LocalPmBackground provides PmBackground.of(settings.background),
        LocalSemantic provides Semantic(pm.income, pm.expense),
    ) {
        val r = androidx.compose.foundation.shape.RoundedCornerShape(PmDimens.cardRadius)
        MaterialTheme(colorScheme = scheme, typography = typography(pm), shapes = androidx.compose.material3.Shapes(extraSmall = r, small = r, medium = r, large = r, extraLarge = r), content = content)
    }
}
