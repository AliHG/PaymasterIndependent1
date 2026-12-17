package com.alifinance.paymaster.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.alifinance.paymaster.BuildConfig
import com.alifinance.paymaster.R
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.alifinance.paymaster.core.ui.PmGlyph
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import com.alifinance.paymaster.core.ui.CurrencySelector
import com.alifinance.paymaster.core.ui.LocalPm
import com.alifinance.paymaster.core.ui.PmBackground
import com.alifinance.paymaster.core.ui.PmCaption
import com.alifinance.paymaster.core.ui.PmCard
import com.alifinance.paymaster.core.ui.PmDimens
import com.alifinance.paymaster.core.ui.PmRow
import com.alifinance.paymaster.core.ui.PmSectionHeader
import com.alifinance.paymaster.core.ui.PmSwitchRow
import com.alifinance.paymaster.core.common.DateFormatOption
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.data.AppLanguage
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.ThemeMode
import com.alifinance.paymaster.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(private val repo: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    fun currency(v: String) = viewModelScope.launch { repo.setDefaultCurrency(v) }
    fun dateFormat(v: DateFormatOption) = viewModelScope.launch { repo.setDateFormat(v) }
    fun theme(v: ThemeMode) = viewModelScope.launch { repo.setTheme(v) }
    fun language(v: AppLanguage) = viewModelScope.launch { repo.setLanguage(v) }
    fun notifyScheduled(v: Boolean) = viewModelScope.launch { repo.setNotifyScheduled(v) }
    fun notifyBudgets(v: Boolean) = viewModelScope.launch { repo.setNotifyBudgets(v) }
    fun hideBalances(v: Boolean) = viewModelScope.launch { repo.setHideBalances(v) }
    fun secureScreen(v: Boolean) = viewModelScope.launch { repo.setSecureScreen(v) }
    fun background(v: PmBackground) = viewModelScope.launch { repo.setBackground(v.name) }
}

@Composable
fun SettingsScreen(nav: NavController, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val pm = LocalPm.current
    AppScaffold(title = stringResource(R.string.settings), onBack = { nav.popBackStack() }) { padding ->
        val st = s ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        val inset = Modifier.padding(horizontal = PmDimens.cardInset)
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            PmSectionHeader(stringResource(R.string.general), Icons.Default.Tune, inset)
            PmCard(inset) {
                CurrencySelector(stringResource(R.string.default_currency), st.defaultCurrency, vm::currency)
                val sample = LocalDate.of(2026, 3, 25)
                Selector(stringResource(R.string.date_format), DateFormatOption.entries, st.dateFormat,
                    { if (it == DateFormatOption.SYSTEM) stringResource(R.string.system_default) + " (" + sample.format(it.formatter()) + ")" else sample.format(it.formatter()) },
                    vm::dateFormat)
                Selector(stringResource(R.string.language), AppLanguage.entries, st.language, {
                    when (it) { AppLanguage.SYSTEM -> stringResource(R.string.system_default); AppLanguage.ENGLISH -> "English"; AppLanguage.ARABIC -> "العربية" }
                }, vm::language)
            }

            PmSectionHeader(stringResource(R.string.appearance), Icons.Default.Palette, inset)
            PmCard(inset) {
                Selector(stringResource(R.string.theme), ThemeMode.entries, st.theme, {
                    stringResource(when (it) { ThemeMode.SYSTEM -> R.string.system_default; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })
                }, vm::theme)
                PmCaption(stringResource(R.string.background))
                val current = PmBackground.of(st.background)
                LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(PmBackground.entries) { b ->
                        Box(
                            Modifier.size(width = 48.dp, height = 72.dp).clip(RoundedCornerShape(4.dp))
                                .paint(androidx.compose.ui.res.painterResource(b.thumb), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                .then(if (b == current) Modifier.border(3.dp, pm.accent, RoundedCornerShape(4.dp)) else Modifier)
                                .clickable { vm.background(b) }.testTag("background_${b.name}"),
                            contentAlignment = Alignment.Center,
                        ) { if (b == current) Icon(PmGlyph.Check, null, tint = Color.White) }
                    }
                }
            }

            PmSectionHeader(stringResource(R.string.notifications), Icons.Default.Notifications, inset)
            PmCard(inset) {
                PmSwitchRow(stringResource(R.string.notify_scheduled), stringResource(R.string.notify_scheduled_desc), st.notifyScheduled) { v ->
                    vm.notifyScheduled(v); if (v) askNotifications()
                }
                PmSwitchRow(stringResource(R.string.notify_budgets), stringResource(R.string.notify_budgets_desc), st.notifyBudgets) { v ->
                    vm.notifyBudgets(v); if (v) askNotifications()
                }
            }

            PmSectionHeader(stringResource(R.string.privacy), Icons.Default.Lock, inset)
            PmCard(inset) {
                PmSwitchRow(stringResource(R.string.hide_balances), stringResource(R.string.hide_balances_desc), st.hideBalances, vm::hideBalances)
                PmSwitchRow(stringResource(R.string.secure_screen), stringResource(R.string.secure_screen_desc), st.secureScreen, vm::secureScreen)
                Text(stringResource(R.string.privacy_statement), color = pm.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }

            PmSectionHeader(stringResource(R.string.data), Icons.Default.Storage, inset)
            PmCard(inset) {
                PmRow(stringResource(R.string.backup_restore), onClick = { nav.navigate(Routes.BACKUP) })
                PmRow(stringResource(R.string.categories), onClick = { nav.navigate(Routes.CATEGORIES) })
            }

            // This app's own feature model: everything is available, with nothing to buy or unlock.
            PmSectionHeader(stringResource(R.string.features_title), Icons.Default.Verified, inset)
            PmCard(inset.testTag("features_card")) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.features_all_included), color = pm.text, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.features_list), color = pm.textSecondary, fontSize = 13.sp)
                }
            }
            var showLicence by remember { mutableStateOf(false) }
            PmSectionHeader(stringResource(R.string.open_source_licences), null, inset)
            PmCard(inset.testTag("licences_card")) {
                PmRow(stringResource(R.string.licence_icons), onClick = { showLicence = true })
                Text(stringResource(R.string.licence_backgrounds), color = pm.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
            }
            if (showLicence) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val text = remember { context.resources.openRawResource(R.raw.tabler_license).bufferedReader().use { it.readText() } }
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showLicence = false },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = { showLicence = false }) { Text(stringResource(R.string.ok).uppercase(), color = pm.accent) } },
                    text = { Text(text, color = pm.text, fontSize = 12.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
                )
            }
            Text(
                stringResource(R.string.version_label, BuildConfig.VERSION_NAME), color = pm.onBackgroundMuted, fontSize = 12.sp,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
