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
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import com.alifinance.paymaster.R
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
/**
 * Window backgrounds. Each image was generated for this app by tools/backgrounds (same colour moods
 * as Paymaster's themes, none of its artwork). The two colours are a gradient drawn underneath,
 * used while the image loads and in places that only need a hint of the theme.
 */
enum class PmBackground(@DrawableRes val image: Int, @DrawableRes val thumb: Int, top: Long, bottom: Long) {
    GREEN(R.drawable.pm_bg_green, R.drawable.pm_bg_green_thumb, 0xFF447d69, 0xFF305574),
    LIME(R.drawable.pm_bg_lime, R.drawable.pm_bg_lime_thumb, 0xFF275218, 0xFF668226),
    BLUE(R.drawable.pm_bg_blue, R.drawable.pm_bg_blue_thumb, 0xFF125586, 0xFF1b6091),
    TURQUOISE(R.drawable.pm_bg_turquoise, R.drawable.pm_bg_turquoise_thumb, 0xFF1553bc, 0xFF1655c7),
    VIOLET(R.drawable.pm_bg_violet, R.drawable.pm_bg_violet_thumb, 0xFF5b46a6, 0xFF7665ad),
    DENIM(R.drawable.pm_bg_denim, R.drawable.pm_bg_denim_thumb, 0xFF275782, 0xFF76698f),
    FLAME(R.drawable.pm_bg_flame, R.drawable.pm_bg_flame_thumb, 0xFFbd542a, 0xFFb83f32),
    MOTION(R.drawable.pm_bg_motion, R.drawable.pm_bg_motion_thumb, 0xFF060a65, 0xFF720832),
    WAVES(R.drawable.pm_bg_waves, R.drawable.pm_bg_waves_thumb, 0xFF844371, 0xFF8f476b),
    RADIAL_BRONZE(R.drawable.pm_bg_radial_bronze, R.drawable.pm_bg_radial_bronze_thumb, 0xFF7a4665, 0xFF7a4e2f),
    RADIAL_CERULEAN(R.drawable.pm_bg_radial_cerulean, R.drawable.pm_bg_radial_cerulean_thumb, 0xFF5d6a96, 0xFF3e4e82),
    RADIAL_EGGPLANT(R.drawable.pm_bg_radial_eggplant, R.drawable.pm_bg_radial_eggplant_thumb, 0xFF4f5d77, 0xFF493d6b),
    RADIAL_INDIGO(R.drawable.pm_bg_radial_indigo, R.drawable.pm_bg_radial_indigo_thumb, 0xFF514d8b, 0xFF452a74),
    RADIAL_PLUM(R.drawable.pm_bg_radial_plum, R.drawable.pm_bg_radial_plum_thumb, 0xFF7a4665, 0xFF774661),
    RADIAL_REDVIOLET(R.drawable.pm_bg_radial_redviolet, R.drawable.pm_bg_radial_redviolet_thumb, 0xFF7a4a5f, 0xFF683f51),
    RADIAL_STEELBLUE(R.drawable.pm_bg_radial_steelblue, R.drawable.pm_bg_radial_steelblue_thumb, 0xFF4a557a, 0xFF3f4868),
    DARK_1(R.drawable.pm_bg_dark_1, R.drawable.pm_bg_dark_1_thumb, 0xFF3a3d40, 0xFF35373a),
    DARK_2(R.drawable.pm_bg_dark_2, R.drawable.pm_bg_dark_2_thumb, 0xFF292a2a, 0xFF292a2a),
    DARK_3(R.drawable.pm_bg_dark_3, R.drawable.pm_bg_dark_3_thumb, 0xFF2b2d2f, 0xFF26292a),
    DARK_4(R.drawable.pm_bg_dark_4, R.drawable.pm_bg_dark_4_thumb, 0xFF414241, 0xFF434443),
    DARK_5(R.drawable.pm_bg_dark_5, R.drawable.pm_bg_dark_5_thumb, 0xFF4e5154, 0xFF4b4e51),
    DARK_6(R.drawable.pm_bg_dark_6, R.drawable.pm_bg_dark_6_thumb, 0xFF4e4e4e, 0xFF525353),
    DARK_7(R.drawable.pm_bg_dark_7, R.drawable.pm_bg_dark_7_thumb, 0xFF404142, 0xFF3d3e3f),
    DARK_8(R.drawable.pm_bg_dark_8, R.drawable.pm_bg_dark_8_thumb, 0xFF525458, 0xFF434448);

    val colors: List<Color> = listOf(Color(top), Color(bottom))

    fun brush(width: Float, height: Float): Brush = Brush.verticalGradient(colors, startY = 0f, endY = height)

    companion object {
        /** Earlier versions stored other names; they map to the closest current theme. */
        private val aliases = mapOf("AMETHYST" to VIOLET, "PLUM" to RADIAL_PLUM, "GRAPHITE" to DARK_1, "CHARCOAL" to DARK_2)
        fun of(name: String?): PmBackground = entries.firstOrNull { it.name == name } ?: aliases[name] ?: GREEN
    }
}

/** The selected background, decoded once for the whole app. */
val LocalPmBackgroundImage = staticCompositionLocalOf<ImageBitmap?> { null }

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
    val background = PmBackground.of(settings.background)
    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalPm provides pm,
        LocalPmBackground provides background,
        LocalPmBackgroundImage provides ImageBitmap.imageResource(background.image),
        LocalSemantic provides Semantic(pm.income, pm.expense),
    ) {
        val r = androidx.compose.foundation.shape.RoundedCornerShape(PmDimens.cardRadius)
        MaterialTheme(colorScheme = scheme, typography = typography(pm), shapes = androidx.compose.material3.Shapes(extraSmall = r, small = r, medium = r, large = r, extraLarge = r), content = content)
    }
}
