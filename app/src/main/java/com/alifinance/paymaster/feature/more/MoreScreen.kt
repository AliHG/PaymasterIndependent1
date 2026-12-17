package com.alifinance.paymaster.feature.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.AppScaffold
import com.alifinance.paymaster.navigation.Routes

private data class Entry(val route: String, val title: Int, val subtitle: Int, val icon: ImageVector)

private val entries = listOf(
    Entry(Routes.BUDGETS, R.string.budgets, R.string.budgets_desc, Icons.Default.PieChart),
    Entry(Routes.GOALS, R.string.goals, R.string.goals_desc, Icons.Default.Flag),
    Entry(Routes.PROJECTS, R.string.projects, R.string.projects_desc, Icons.Default.Work),
    Entry(Routes.SCHEDULES, R.string.scheduled, R.string.scheduled_desc, Icons.Default.EventRepeat),
    Entry(Routes.CATEGORIES, R.string.categories, R.string.categories_desc, Icons.Default.Category),
    Entry(Routes.BACKUP, R.string.backup_restore, R.string.backup_restore_desc, Icons.Default.Backup),
    Entry(Routes.SETTINGS, R.string.settings, R.string.settings_desc, Icons.Default.Settings),
)

@Composable
fun MoreScreen(nav: NavController) {
    AppScaffold(title = stringResource(R.string.nav_more)) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            entries.forEach { e ->
                ListItem(
                    modifier = Modifier.clickable { nav.navigate(e.route) }.testTag("more_${e.route}"),
                    leadingContent = { Icon(e.icon, null) },
                    headlineContent = { Text(stringResource(e.title)) },
                    supportingContent = { Text(stringResource(e.subtitle)) },
                )
            }
        }
    }
}
