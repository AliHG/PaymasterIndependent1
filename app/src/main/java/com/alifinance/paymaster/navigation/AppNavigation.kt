package com.alifinance.paymaster.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alifinance.paymaster.R
import com.alifinance.paymaster.feature.accounts.AccountDetailScreen
import com.alifinance.paymaster.feature.accounts.AccountEditScreen
import com.alifinance.paymaster.feature.accounts.AccountsScreen
import com.alifinance.paymaster.feature.backup.BackupScreen
import com.alifinance.paymaster.feature.budgets.BudgetDetailScreen
import com.alifinance.paymaster.feature.budgets.BudgetEditScreen
import com.alifinance.paymaster.feature.budgets.BudgetsScreen
import com.alifinance.paymaster.feature.categories.CategoriesScreen
import com.alifinance.paymaster.feature.dashboard.DashboardScreen
import com.alifinance.paymaster.feature.goals.GoalDetailScreen
import com.alifinance.paymaster.feature.goals.GoalEditScreen
import com.alifinance.paymaster.feature.goals.GoalsScreen
import com.alifinance.paymaster.feature.more.MoreScreen
import com.alifinance.paymaster.feature.projects.ProjectDetailScreen
import com.alifinance.paymaster.feature.projects.ProjectEditScreen
import com.alifinance.paymaster.feature.projects.ProjectsScreen
import com.alifinance.paymaster.feature.reports.ReportsScreen
import com.alifinance.paymaster.feature.schedules.ScheduleEditScreen
import com.alifinance.paymaster.feature.schedules.SchedulesScreen
import com.alifinance.paymaster.feature.settings.SettingsScreen
import com.alifinance.paymaster.feature.transactions.TransactionEditScreen
import com.alifinance.paymaster.feature.transactions.TransactionsScreen

object Routes {
    const val DASHBOARD = "dashboard"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val REPORTS = "reports"
    const val MORE = "more"
    const val SCHEDULES = "schedules"
    const val BUDGETS = "budgets"
    const val GOALS = "goals"
    const val PROJECTS = "projects"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"

    fun txEdit(id: Long = 0, type: String? = null, accountId: Long = 0, projectId: Long = 0) =
        "transaction/edit?id=$id&type=${type.orEmpty()}&accountId=$accountId&projectId=$projectId"
    fun accountEdit(id: Long = 0) = "account/edit?id=$id"
    fun account(id: Long) = "accounts/$id"
    fun scheduleEdit(id: Long = 0) = "schedule/edit?id=$id"
    fun budgetEdit(id: Long = 0) = "budget/edit?id=$id"
    fun budget(id: Long) = "budgets/$id"
    fun goalEdit(id: Long = 0) = "goal/edit?id=$id"
    fun goal(id: Long) = "goals/$id"
    fun projectEdit(id: Long = 0) = "project/edit?id=$id"
    fun project(id: Long) = "projects/$id"
}

private data class TopLevel(val route: String, val label: Int, val icon: ImageVector)

private val topLevel = listOf(
    TopLevel(Routes.DASHBOARD, R.string.nav_dashboard, Icons.Default.Dashboard),
    TopLevel(Routes.TRANSACTIONS, R.string.nav_transactions, Icons.AutoMirrored.Filled.ReceiptLong),
    TopLevel(Routes.ACCOUNTS, R.string.nav_accounts, Icons.Default.AccountBalanceWallet),
    TopLevel(Routes.REPORTS, R.string.nav_reports, Icons.Default.BarChart),
    TopLevel(Routes.MORE, R.string.nav_more, Icons.Default.MoreHoriz),
)

private val idArg = navArgument("id") { type = NavType.LongType; defaultValue = 0L }
private val pathId = navArgument("id") { type = NavType.LongType }

@Composable
fun AppNavigation(startRoute: String? = null, nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val showBar = topLevel.any { it.route == current }
    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar(
                    containerColor = Color(0xFF39215F),
                    contentColor = Color.White,
                ) {
                    topLevel.forEach { item ->
                        NavigationBarItem(
                            selected = current == item.route,
                            onClick = {
                                nav.navigate(item.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, null) },
                            label = { Text(stringResource(item.label), maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color(0xFF39215F),
                                selectedTextColor = Color.White,
                                indicatorColor = Color(0xFFD7EEE8),
                                unselectedIconColor = Color(0xFFD8CBE8),
                                unselectedTextColor = Color(0xFFD8CBE8),
                            ),
                            modifier = Modifier.testTag("nav_${item.route}"),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.DASHBOARD, modifier = Modifier.padding(bottom = padding.calculateBottomPadding())) {
            composable(Routes.DASHBOARD) { DashboardScreen(nav) }
            composable(Routes.TRANSACTIONS) { TransactionsScreen(nav) }
            composable(Routes.ACCOUNTS) { AccountsScreen(nav) }
            composable(Routes.REPORTS) { ReportsScreen(nav) }
            composable(Routes.MORE) { MoreScreen(nav) }
            composable(Routes.SCHEDULES) { SchedulesScreen(nav) }
            composable(Routes.BUDGETS) { BudgetsScreen(nav) }
            composable(Routes.GOALS) { GoalsScreen(nav) }
            composable(Routes.PROJECTS) { ProjectsScreen(nav) }
            composable(Routes.CATEGORIES) { CategoriesScreen(nav) }
            composable(Routes.BACKUP) { BackupScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }

            composable(
                "transaction/edit?id={id}&type={type}&accountId={accountId}&projectId={projectId}",
                listOf(
                    idArg,
                    navArgument("type") { type = NavType.StringType; defaultValue = "" },
                    navArgument("accountId") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("projectId") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) { TransactionEditScreen(nav) }
            composable("account/edit?id={id}", listOf(idArg)) { AccountEditScreen(nav) }
            composable("accounts/{id}", listOf(pathId)) { AccountDetailScreen(nav) }
            composable("schedule/edit?id={id}", listOf(idArg)) { ScheduleEditScreen(nav) }
            composable("budget/edit?id={id}", listOf(idArg)) { BudgetEditScreen(nav) }
            composable("budgets/{id}", listOf(pathId)) { BudgetDetailScreen(nav) }
            composable("goal/edit?id={id}", listOf(idArg)) { GoalEditScreen(nav) }
            composable("goals/{id}", listOf(pathId)) { GoalDetailScreen(nav) }
            composable("project/edit?id={id}", listOf(idArg)) { ProjectEditScreen(nav) }
            composable("projects/{id}", listOf(pathId)) { ProjectDetailScreen(nav) }
        }
    }
    LaunchedEffect(startRoute) {
        if (!startRoute.isNullOrBlank()) runCatching { nav.navigate(startRoute) }
    }
}
