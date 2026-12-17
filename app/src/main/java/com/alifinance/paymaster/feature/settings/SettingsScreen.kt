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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import com.alifinance.paymaster.core.common.DateFormatOption
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.core.ui.CurrencyChoices
import com.alifinance.paymaster.core.ui.LoadingState
import com.alifinance.paymaster.core.ui.Selector
import com.alifinance.paymaster.data.AppLanguage
import com.alifinance.paymaster.data.AppSettings
import com.alifinance.paymaster.data.SettingsRepository
import com.alifinance.paymaster.data.ThemeMode
import com.alifinance.paymaster.feature.schedules.SwitchRow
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
}

@Composable
fun SettingsScreen(nav: NavController, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    AppScaffold(title = stringResource(R.string.settings), onBack = { nav.popBackStack() }) { padding ->
        val st = s ?: run { LoadingState(Modifier.padding(padding)); return@AppScaffold }
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Header(R.string.general)
            Selector(stringResource(R.string.default_currency), CurrencyChoices, st.defaultCurrency, { it }, vm::currency)
            val sample = LocalDate.of(2026, 3, 25)
            Selector(stringResource(R.string.date_format), DateFormatOption.entries, st.dateFormat,
                { if (it == DateFormatOption.SYSTEM) stringResource(R.string.system_default) + " (" + sample.format(it.formatter()) + ")" else sample.format(it.formatter()) },
                vm::dateFormat)
            Selector(stringResource(R.string.theme), ThemeMode.entries, st.theme, {
                stringResource(when (it) { ThemeMode.SYSTEM -> R.string.system_default; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })
            }, vm::theme)
            Selector(stringResource(R.string.language), AppLanguage.entries, st.language, {
                when (it) { AppLanguage.SYSTEM -> stringResource(R.string.system_default); AppLanguage.ENGLISH -> "English"; AppLanguage.ARABIC -> "العربية" }
            }, vm::language)

            HorizontalDivider()
            Header(R.string.notifications)
            SwitchRow(stringResource(R.string.notify_scheduled), stringResource(R.string.notify_scheduled_desc), st.notifyScheduled) { v ->
                vm.notifyScheduled(v); if (v) askNotifications()
            }
            SwitchRow(stringResource(R.string.notify_budgets), stringResource(R.string.notify_budgets_desc), st.notifyBudgets) { v ->
                vm.notifyBudgets(v); if (v) askNotifications()
            }

            HorizontalDivider()
            Header(R.string.privacy)
            SwitchRow(stringResource(R.string.hide_balances), stringResource(R.string.hide_balances_desc), st.hideBalances, vm::hideBalances)
            SwitchRow(stringResource(R.string.secure_screen), stringResource(R.string.secure_screen_desc), st.secureScreen, vm::secureScreen)
            Text(stringResource(R.string.privacy_statement), style = MaterialTheme.typography.bodySmall)

            HorizontalDivider()
            Header(R.string.data)
            ListItem(
                headlineContent = { Text(stringResource(R.string.backup_restore)) },
                supportingContent = { Text(stringResource(R.string.backup_restore_desc)) },
                modifier = Modifier.clickable { nav.navigate(Routes.BACKUP) },
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.categories)) },
                modifier = Modifier.clickable { nav.navigate(Routes.CATEGORIES) },
            )
            Text(stringResource(R.string.version_label, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Header(res: Int) = Text(stringResource(res), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
