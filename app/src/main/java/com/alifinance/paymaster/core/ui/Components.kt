package com.alifinance.paymaster.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.common.Money
import com.alifinance.paymaster.data.ValidationException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

// --------------------------------------------------------------------------------- shell

/** Opens the navigation drawer; null where there is no drawer (tests, previews). */
val LocalDrawerOpener = compositionLocalOf<(() -> Unit)?> { null }

/** True for screens reached from the drawer: they show the menu button instead of back. */
val LocalTopLevel = compositionLocalOf { false }

/** Paints the selected full-window background behind its content. */
@Composable
fun PmBackgroundBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val bg = LocalPmBackground.current
    val image = LocalPmBackgroundImage.current
    Box(modifier.fillMaxSize().drawBehind { drawBackground(bg, image) }) { content() }
}

/** Draws [image] scaled to cover the area (centre crop), over the theme's gradient. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBackground(bg: PmBackground, image: androidx.compose.ui.graphics.ImageBitmap?) {
    drawRect(bg.brush(size.width, size.height))
    if (image == null || size.width <= 0f || size.height <= 0f) return
    val scale = maxOf(size.width / image.width, size.height / image.height)
    val srcW = (size.width / scale).toInt().coerceIn(1, image.width)
    val srcH = (size.height / scale).toInt().coerceIn(1, image.height)
    drawImage(
        image,
        srcOffset = androidx.compose.ui.unit.IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2),
        srcSize = androidx.compose.ui.unit.IntSize(srcW, srcH),
        dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
    )
}

/** Compact toolbar sitting on the background: menu or back, centred white title, actions. */
@Composable
fun PmTopBar(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val pm = LocalPm.current
    val opener = LocalDrawerOpener.current
    val showMenu = (LocalTopLevel.current || onBack == null) && opener != null
    CompositionLocalProvider(LocalContentColor provides pm.onBackground) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(PmDimens.toolbar).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                when {
                    showMenu -> IconButton(onClick = opener!!, modifier = Modifier.testTag("open_drawer")) { Icon(PmGlyph.Menu, stringResource(R.string.menu)) }
                    onBack != null -> IconButton(onClick = onBack) { Icon(PmGlyph.Back, stringResource(R.string.back)) }
                }
            }
            Text(
                title, Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = pm.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Medium,
            )
            Row(Modifier.width(48.dp * 2).height(48.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

@Composable
fun AppScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    snackbar: SnackbarHostState? = null,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    PmBackgroundBox {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = LocalPm.current.onBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { PmTopBar(title, onBack, actions) },
            bottomBar = bottomBar,
            floatingActionButton = { Box(Modifier.navigationBarsPadding()) { floatingActionButton() } },
            snackbarHost = { snackbar?.let { SnackbarHost(it) } },
            content = content,
        )
    }
}

/** White section title with an icon, drawn on the background above a card. */
@Suppress("ModifierParameter") // icon comes before modifier at every call site
@Composable
fun PmSectionHeader(title: String, icon: ImageVector? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val pm = LocalPm.current
    Row(Modifier.fillMaxWidth().heightIn(min = PmDimens.sectionHeader).then(modifier), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(icon, null, Modifier.size(PmDimens.icon), tint = pm.onBackground)
            Spacer(Modifier.width(16.dp))
        } else Spacer(Modifier.width(10.dp))
        Text(title, Modifier.weight(1f), color = pm.onBackground, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        CompositionLocalProvider(LocalContentColor provides pm.onBackground) { trailing() }
    }
}

/** Paymaster card: flat, 4dp corners, card colour. */
@Composable
fun PmCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val pm = LocalPm.current
    CompositionLocalProvider(LocalContentColor provides pm.text) {
        Column(
            modifier.fillMaxWidth().clip(RoundedCornerShape(PmDimens.cardRadius)).background(pm.card)
                .let { if (onClick != null) it.clickable(onClick = onClick) else it },
            content = content,
        )
    }
}

@Composable
fun PmDivider(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = LocalPm.current.divider)

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) PmSectionHeader(title)
        PmCard(onClick = onClick) { Column(Modifier.padding(12.dp), content = content) }
    }
}

/** Scrollable edit screen: one card holding the form rows, on the background. */
@Composable
fun PmFormColumn(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = PmDimens.cardInset, vertical = 4.dp),
    ) {
        PmCard { Column(Modifier.padding(bottom = 4.dp), content = content) }
        Spacer(Modifier.height(96.dp))
    }
}

/** Small caption inside a form card, e.g. above a colour picker. */
@Composable
fun PmCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalPm.current.textSecondary, fontSize = 13.sp, modifier = modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp))
}

/** Primary action at the bottom of a form card. */
@Composable
fun PmSaveButton(onClick: () -> Unit, enabled: Boolean = true, label: String = stringResource(R.string.save)) {
    PmButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("save")) { Text(label.uppercase()) }
}

/** A card holding form rows; each row draws its own bottom divider. */
@Composable
fun PmForm(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) PmSectionHeader(title)
        PmCard(content = content)
    }
}

/** 42dp row: label at the start, value at the end, optional chevron. */
@Composable
fun PmRow(
    label: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    value: @Composable RowScope.() -> Unit = {},
) {
    val pm = LocalPm.current
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = PmDimens.row).let { if (onClick != null) it.clickable(onClick = onClick) else it }
                .padding(start = if (leading != null) 0.dp else 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) { leading(); Spacer(Modifier.width(8.dp)) }
            Text(label, color = pm.textSecondary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp).padding(vertical = 6.dp))
            Spacer(Modifier.width(8.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                ProvideTextStyle(TextStyle(color = pm.text, fontSize = 17.sp, textAlign = TextAlign.End)) { value() }
            }
            if (chevron) Icon(PmGlyph.ChevronEnd, null, Modifier.size(20.dp), tint = pm.textSecondary)
        }
        PmDivider()
    }
}

/** Round turquoise action button, as in Paymaster. */
@Composable
fun PmFab(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FloatingActionButton(
        onClick = onClick, modifier = modifier, shape = CircleShape,
        containerColor = LocalPm.current.accent, contentColor = Color.White,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
        content = content,
    )
}

/** Flat full-width action, 4dp corners, accent colour. */
@Composable
fun PmButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = LocalPm.current.accent,
    content: @Composable RowScope.() -> Unit,
) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(PmDimens.cardRadius)).background(color.copy(alpha = alpha))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            ProvideTextStyle(TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp)) { content() }
        }
    }
}

/** Secondary action: accent outline. */
@Composable
fun PmOutlineButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val pm = LocalPm.current
    Row(
        modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(PmDimens.cardRadius))
            .border(1.dp, pm.accent.copy(alpha = if (enabled) 1f else 0.4f), RoundedCornerShape(PmDimens.cardRadius))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides pm.accent) {
            ProvideTextStyle(TextStyle(color = pm.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)) { content() }
        }
    }
}

/** Circular badge with a white glyph: account, category and transaction icons. */
@Composable
fun PmIconBadge(color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null, letter: String? = null, size: Int = 30, iconKey: String? = null) {
    val keyed = iconKey?.let { PmIconCatalog.drawables[it] }
    Box(modifier.size(size.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        when {
            keyed != null -> Icon(painterResource(keyed), null, Modifier.size((size * 0.6f).dp), tint = Color.White)
            icon != null -> Icon(icon, null, Modifier.size((size * 0.58f).dp), tint = Color.White)
            letter != null -> Text(badgeLetter(letter), color = Color.White, fontSize = (size * 0.45f).sp, fontWeight = FontWeight.Medium)
        }
    }
}

/** First meaningful letter of a name; skips the Arabic article so "الطعام" shows "ط", not "ا". */
fun badgeLetter(name: String): String {
    val t = name.trim()
    val body = if (t.startsWith("ال") && t.length > 2) t.substring(2) else t
    return body.take(1).uppercase()
}

/** Joins parts for one line, isolating each so mixed Arabic/Latin text and dates keep their own direction. */
fun isolatedJoin(parts: List<String>, separator: String = " · "): String =
    parts.filter { it.isNotBlank() }.joinToString(separator) { "\u2068$it\u2069" }

/** Rounded search field like Paymaster's, for use on cards or the background. */
@Composable
fun PmSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onBackground: Boolean = true) {
    val pm = LocalPm.current
    val textColor = if (onBackground) pm.onBackground else pm.search
    Row(
        modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(19.dp))
            .border(1.dp, if (onBackground) pm.onBackgroundMuted else pm.search, RoundedCornerShape(19.dp))
            .background(if (onBackground) Color(0x1FFFFFFF) else pm.card).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PmGlyph.Search, null, Modifier.size(18.dp), tint = textColor)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = textColor.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1)
            BasicTextField(
                value, onValueChange, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("search"),
                textStyle = TextStyle(color = textColor, fontSize = 15.sp), cursorBrush = SolidColor(textColor),
            )
        }
    }
}

/** Two-to-four option switch drawn as text tabs with an underline. */
@Composable
fun <T> PmTabs(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    tag: (T) -> String? = { null },
) {
    val pm = LocalPm.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(PmDimens.cardRadius)).background(pm.card)) {
        options.forEach { o ->
            val on = o == selected
            val en = enabled(o)
            Column(
                Modifier.weight(1f).height(PmDimens.row).selectable(selected = on, enabled = en, role = Role.Tab) { onSelect(o) }
                    .let { m -> tag(o)?.let { m.testTag(it) } ?: m },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        label(o), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                        color = when { on -> pm.tabChecked; en -> pm.textSecondary; else -> pm.textSecondary.copy(alpha = 0.4f) },
                    )
                }
                Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) pm.tabChecked else Color.Transparent))
            }
        }
    }
}

// --------------------------------------------------------------------------------- amounts and states

/** Shows an amount, respecting the "hide balances" privacy setting when [sensitive]. */
@Composable
fun AmountText(
    minor: Long,
    currency: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    sensitive: Boolean = false,
    showSign: Boolean = false,
) {
    val hide = sensitive && LocalAppSettings.current.hideBalances
    var revealed by remember { mutableStateOf(false) }
    val text = if (hide && !revealed) "••••••" else Money.format(minor, currency, showSign = showSign)
    Text(
        text,
        modifier = if (hide) modifier.clickable { revealed = !revealed } else modifier,
        color = if (color == Color.Unspecified) LocalPm.current.text else color,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun signedColor(minor: Long): Color = when {
    minor > 0 -> LocalPm.current.income
    minor < 0 -> LocalPm.current.expense
    else -> LocalPm.current.text
}

@Composable
fun EmptyState(icon: ImageVector, @StringRes title: Int, @StringRes message: Int, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val pm = LocalPm.current
    Column(modifier.fillMaxWidth().padding(PmDimens.cardInset)) {
        PmCard {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PmIconBadge(pm.accent, icon = icon, size = 56)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(title), color = pm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(message), color = pm.textSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                if (action != null) { Spacer(Modifier.height(16.dp)); action() }
            }
        }
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.testTag("loading"), color = LocalPm.current.onBackground)
    }
}

@Composable
fun ErrorState(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    val pm = LocalPm.current
    PmCard(modifier.padding(PmDimens.cardInset)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.ErrorOutline, null, Modifier.size(40.dp), tint = pm.delete)
            Spacer(Modifier.height(8.dp))
            Text(message, textAlign = TextAlign.Center, color = pm.text)
            if (onRetry != null) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry), color = pm.accent) }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = stringResource(R.string.delete),
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pm = LocalPm.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PmDimens.cardRadius),
        containerColor = pm.card,
        title = { Text(title, color = pm.text, fontSize = 19.sp) },
        text = { Text(message, color = pm.text, fontSize = 16.sp) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }, modifier = Modifier.testTag("confirm")) {
                Text(confirmLabel.uppercase(), color = if (destructive) pm.delete else pm.accent, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel).uppercase(), color = pm.accent, fontWeight = FontWeight.Medium) } },
    )
}

// --------------------------------------------------------------------------------- form rows

/** Text input as a card row: small caption above, value below. */
@Composable
fun PmTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val pm = LocalPm.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            leadingIcon?.let { CompositionLocalProvider(LocalContentColor provides pm.textSecondary) { it() }; Spacer(Modifier.width(8.dp)) }
            Column(Modifier.weight(1f)) {
                if (label != null) ProvideTextStyle(TextStyle(color = if (isError) pm.delete else pm.textSecondary, fontSize = 12.sp)) { label() }
                Box {
                    if (value.isEmpty() && placeholder != null) ProvideTextStyle(TextStyle(color = pm.textMuted, fontSize = 17.sp)) { placeholder() }
                    BasicTextField(
                        value, onValueChange, modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
                        singleLine = singleLine, minLines = minLines, keyboardOptions = keyboardOptions,
                        textStyle = TextStyle(color = pm.text, fontSize = 17.sp), cursorBrush = SolidColor(pm.accent),
                    )
                }
            }
            trailingIcon?.let { CompositionLocalProvider(LocalContentColor provides pm.textSecondary) { it() } }
        }
        PmDivider()
    }
}

/** Amount row: label, right-aligned value, currency code in its own cell (Paymaster's layout). */
@Composable
fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    currency: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    allowNegative: Boolean = false,
) {
    val pm = LocalPm.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(PmDimens.row + 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = if (isError) pm.delete else pm.textSecondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp).weight(0.45f))
            BasicTextField(
                value = value,
                onValueChange = { v -> onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' || it == '٫' || (allowNegative && it == '-') }) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(color = pm.text, fontSize = 17.sp, textAlign = TextAlign.End),
                cursorBrush = SolidColor(pm.accent),
                modifier = modifier.weight(0.55f).padding(horizontal = 8.dp),
            )
            VerticalDivider(Modifier.fillMaxHeight(), color = pm.divider)
            Box(Modifier.width(PmDimens.currencyCell).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(currency, color = pm.textMuted, fontSize = 17.sp)
            }
        }
        PmDivider()
    }
}

@Composable
fun DateField(label: String, date: LocalDate?, onDate: (LocalDate?) -> Unit, modifier: Modifier = Modifier, clearable: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    val fmt = rememberDateFormatter()
    val pm = LocalPm.current
    PmRow(
        label, modifier, onClick = { open = true }, chevron = false,
        leading = { Box(Modifier.padding(start = 12.dp)) { Icon(PmGlyph.Calendar, null, Modifier.size(PmDimens.icon), tint = pm.textSecondary) } },
    ) { Text(date?.format(fmt) ?: stringResource(R.string.none), color = if (date == null) pm.textMuted else pm.text) }
    if (open) PmDatePickerDialog(date, clearable, onDismiss = { open = false }, onDate = onDate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PmDatePickerDialog(date: LocalDate?, clearable: Boolean, onDismiss: () -> Unit, onDate: (LocalDate?) -> Unit) {
    val pm = LocalPm.current
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(PmDimens.cardRadius),
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.ok).uppercase(), color = pm.accent) }
        },
        dismissButton = {
            Row {
                if (clearable) TextButton(onClick = { onDate(null); onDismiss() }) { Text(stringResource(R.string.clear).uppercase(), color = pm.accent) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel).uppercase(), color = pm.accent) }
            }
        },
    ) { DatePicker(state) }
}

@Composable
fun rememberDateFormatter(): java.time.format.DateTimeFormatter {
    val option = LocalAppSettings.current.dateFormat
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return remember(option, locale) { option.formatter(locale) }
}

/** Picker row: shows the current value and opens a bottom sheet with the options. */
@Composable
fun <T> Selector(
    label: String,
    options: List<T>,
    selected: T?,
    display: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    noneLabel: String? = null,
    onNone: (() -> Unit)? = null,
    isError: Boolean = false,
    testTag: String? = null,
    searchable: Boolean = options.size > 12,
    leading: (@Composable (T) -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val pm = LocalPm.current
    val text = selected?.let { display(it) } ?: noneLabel.orEmpty()
    PmRow(label, modifier.let { m -> testTag?.let { m.testTag(it) } ?: m }, onClick = { open = true }) {
        Text(text, color = if (isError) pm.delete else if (selected == null) pm.textMuted else pm.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (open) {
        val labels = options.map { display(it) }
        PmPickerSheet(
            title = label, items = options, labelOf = { labels[options.indexOf(it)] }, selected = selected,
            noneLabel = if (onNone != null) noneLabel else null, searchable = searchable, leading = leading,
            onPick = { picked -> if (picked != null) onSelect(picked) else onNone?.invoke(); open = false },
            onDismiss = { open = false },
        )
    }
}

/** Bottom sheet list used by every picker (accounts, categories, currencies, periods...). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PmPickerSheet(
    title: String,
    items: List<T>,
    labelOf: (T) -> String,
    selected: T?,
    onPick: (T?) -> Unit,
    onDismiss: () -> Unit,
    noneLabel: String? = null,
    searchable: Boolean = false,
    subtitleOf: (T) -> String? = { null },
    leading: (@Composable (T) -> Unit)? = null,
) {
    val pm = LocalPm.current
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = PmDimens.cardRadius, topEnd = PmDimens.cardRadius),
        containerColor = pm.card,
        dragHandle = null,
    ) {
        Text(title, color = pm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))
        if (searchable) {
            PmSearchField(query, { query = it }, stringResource(R.string.search), Modifier.padding(horizontal = 12.dp), onBackground = false)
            Spacer(Modifier.height(8.dp))
        }
        PmDivider()
        val shown = if (query.isBlank()) items else items.filter { i ->
            labelOf(i).contains(query, true) || (subtitleOf(i)?.contains(query, true) == true)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (noneLabel != null) item { PickerRow(noneLabel, null, selected == null, null) { onPick(null) } }
            items(shown) { item ->
                PickerRow(labelOf(item), subtitleOf(item), item == selected, leading?.let { l -> { l(item) } }) { onPick(item) }
            }
        }
    }
}

@Composable
private fun PickerRow(label: String, subtitle: String?, selected: Boolean, leading: (@Composable () -> Unit)?, onClick: () -> Unit) {
    val pm = LocalPm.current
    Row(Modifier.fillMaxWidth().heightIn(min = PmDimens.row + 6.dp).clickable(onClick = onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(label, color = pm.text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, color = pm.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (selected) Icon(PmGlyph.Check, null, tint = pm.accent)
    }
    PmDivider()
}

@Composable
fun PmSwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pm = LocalPm.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = PmDimens.row + 6.dp).clickable { onChange(!checked) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(title, color = pm.text, fontSize = 16.sp)
                subtitle?.let { Text(it, color = pm.textSecondary, fontSize = 12.sp) }
            }
            Switch(
                checked, onChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = pm.accent, uncheckedTrackColor = pm.listItem, uncheckedBorderColor = pm.divider),
            )
        }
        PmDivider()
    }
}

@Composable
fun ProgressLine(fraction: Float, color: Color = LocalPm.current.accent, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction },
        color = color,
        trackColor = LocalPm.current.listItem,
        drawStopIndicator = {},
        gapSize = 0.dp,
        modifier = modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
    )
}

@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Int = 12) {
    Box(modifier.size(size.dp).background(color, CircleShape))
}

/** "< March 2026 >" style navigator, white on the background. */
@Composable
fun PeriodNavigator(label: String, onPrev: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    val pm = LocalPm.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(PmGlyph.ChevronStart, stringResource(R.string.previous), tint = pm.onBackground) }
        Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 17.sp, color = pm.onBackground)
        IconButton(onClick = onNext) { Icon(PmGlyph.ChevronEnd, stringResource(R.string.next), tint = pm.onBackground) }
    }
}

@Composable
fun LabeledValue(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, fontSize = 12.sp, color = LocalPm.current.textSecondary)
        content()
    }
}

@StringRes
fun Throwable.messageRes(): Int = when ((this as? ValidationException)?.reason) {
    ValidationException.Reason.NAME_REQUIRED -> R.string.err_name_required
    ValidationException.Reason.AMOUNT_REQUIRED -> R.string.err_amount_required
    ValidationException.Reason.AMOUNT_NOT_POSITIVE -> R.string.err_amount_positive
    ValidationException.Reason.ACCOUNT_REQUIRED -> R.string.err_account_required
    ValidationException.Reason.SAME_ACCOUNT -> R.string.err_same_account
    ValidationException.Reason.INVALID_CURRENCY -> R.string.err_currency
    ValidationException.Reason.END_BEFORE_START -> R.string.err_end_before_start
    ValidationException.Reason.CATEGORY_KIND_MISMATCH -> R.string.err_category_kind
    ValidationException.Reason.INTERVAL_INVALID -> R.string.err_interval
    ValidationException.Reason.DUPLICATE_NAME -> R.string.err_duplicate
    null -> R.string.err_generic
}

/** Error line shown under a form. */
@Composable
fun PmFormError(error: Throwable?) {
    val pm = LocalPm.current
    error?.let {
        Text(
            stringResource(it.messageRes()), color = Color.White, fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(PmDimens.cardRadius)).background(pm.delete).padding(10.dp).testTag("form_error"),
        )
    }
}

/** Commonly used ISO currencies, followed by everything else the platform knows. */
val CurrencyChoices: List<String> by lazy {
    val common = listOf("EGP", "USD", "EUR", "SAR", "AED", "KWD", "QAR", "BHD", "OMR", "JOD", "GBP", "TRY", "JPY", "CNY", "INR")
    common + java.util.Currency.getAvailableCurrencies().map { it.currencyCode }.sorted().filterNot { it in common }
}

/** Currency picker row with search over codes and localized names. */
@Composable
fun CurrencySelector(label: String, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    var open by remember { mutableStateOf(false) }
    val name = remember(selected, locale) { runCatching { java.util.Currency.getInstance(selected).getDisplayName(locale) }.getOrDefault("") }
    PmRow(label, modifier.testTag("currency_selector"), onClick = { open = true }) {
        Text("$selected  ", maxLines = 1)
        Text(name, color = LocalPm.current.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (open) {
        PmPickerSheet(
            title = label, items = CurrencyChoices, labelOf = { it }, selected = selected, searchable = true,
            subtitleOf = { code -> runCatching { java.util.Currency.getInstance(code).getDisplayName(locale) }.getOrNull() },
            onPick = { picked -> picked?.let(onSelect); open = false }, onDismiss = { open = false },
        )
    }
}

val PaletteColors = listOf(
    0xFF1BA19C, 0xFF3E708C, 0xFF64118F, 0xFFB10060, 0xFFFFAE00, 0xFF479B7F, 0xFF395CAA, 0xFF8962A8, 0xFFC58920, 0xFF154C6C,
).map { it.toInt() }

@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        PaletteColors.forEach { c ->
            Box(
                Modifier.weight(1f).height(28.dp).clip(CircleShape).background(Color(c)).clickable { onSelect(c) },
                contentAlignment = Alignment.Center,
            ) { if (c == selected) Icon(PmGlyph.Check, null, Modifier.size(16.dp), tint = Color.White) }
        }
    }
}

fun colorOr(value: Int?, fallback: Color): Color = if (value == null || value == 0) fallback else Color(value)


/** Menu and toolbar glyphs drawn from Tabler Icons, matching Paymaster's thin line style. */
object PmGlyph {
    val Add: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.ADD)
    val Edit: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.EDIT)
    val Delete: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.DELETE)
    val Search: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.SEARCH)
    val Filter: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.FILTER)
    val Sort: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.SORT)
    val Check: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.CHECK)
    val Close: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.CLOSE)
    val Menu: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.MENU)
    val Back: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.BACK)
    val ChevronStart: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.CHEVRON_START)
    val ChevronEnd: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.CHEVRON_END)
    val Calendar: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.CALENDAR)
    val Attach: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.ATTACH)
    val Repeat: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.REPEAT)
    val Transfer: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.TRANSFER)
    val Copy: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.COPY)
    val More: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.MORE)
    val Backspace: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.BACKSPACE)
    val Export: ImageVector @Composable get() = ImageVector.vectorResource(PmIconCatalog.Ui.EXPORT)
}

/** Grid of icon keys in a bottom sheet; used for category and account icons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PmIconPickerSheet(title: String, pages: List<List<String>>, selected: String?, color: Color, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val pm = LocalPm.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = PmDimens.cardRadius, topEnd = PmDimens.cardRadius), containerColor = pm.card, dragHandle = null,
    ) {
        Text(title, color = pm.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(16.dp))
        PmDivider()
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            androidx.compose.foundation.lazy.grid.GridCells.Adaptive(56.dp),
            Modifier.fillMaxWidth().heightIn(max = 520.dp).testTag("icon_picker"),
            contentPadding = PaddingValues(8.dp),
        ) {
            item {
                IconCell(selected == null, "icon_none", { onPick(null) }) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(pm.listItem), contentAlignment = Alignment.Center) {
                        Text("–", color = pm.textSecondary, fontSize = 18.sp)
                    }
                }
            }
            pages.flatten().distinct().forEach { key ->
                item(key = key) { IconCell(key == selected, "icon_$key", { onPick(key) }) { PmIconBadge(color, size = 40, iconKey = key) } }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}

@Composable
private fun IconCell(selected: Boolean, tag: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val pm = LocalPm.current
    Box(
        Modifier.padding(4.dp).clip(RoundedCornerShape(4.dp))
            .background(if (selected) pm.listItem else Color.Transparent)
            .border(if (selected) 2.dp else 0.dp, if (selected) pm.accent else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick).padding(6.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Default icon for an account with no icon chosen. */
fun defaultAccountIcon(type: com.alifinance.paymaster.core.database.entity.AccountType): String = when (type) {
    com.alifinance.paymaster.core.database.entity.AccountType.CASH -> "IC_WALLET"
    com.alifinance.paymaster.core.database.entity.AccountType.BANK -> "IC_BANK_1"
    com.alifinance.paymaster.core.database.entity.AccountType.CREDIT -> "IC_BANK_CARD_1"
    com.alifinance.paymaster.core.database.entity.AccountType.SAVINGS -> "IC_COIN_KEEPER_1"
    com.alifinance.paymaster.core.database.entity.AccountType.CUSTOM -> "IC_SUITCASE_1"
}

/** The icon to show for an account: its own choice when it has a picture here, else the type default. */
fun accountIconKey(a: com.alifinance.paymaster.core.database.entity.AccountEntity): String =
    a.icon?.takeIf { it in PmIconCatalog.drawables } ?: defaultAccountIcon(a.type)
