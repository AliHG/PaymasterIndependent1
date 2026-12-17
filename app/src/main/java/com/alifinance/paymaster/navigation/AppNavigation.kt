package com.alifinance.paymaster.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alifinance.paymaster.R
import com.alifinance.paymaster.core.ui.LocalAppSettings
import com.alifinance.paymaster.core.ui.PmIconCatalog
import com.alifinance.paymaster.core.ui.LocalDrawerOpener
import com.alifinance.paymaster.core.ui.LocalPmBackground
import com.alifinance.paymaster.core.ui.drawBackground
import com.alifinance.paymaster.core.ui.LocalTopLevel
import com.alifinance.paymaster.feature.accounts.AccountDetailScreen
import com.alifinance.paymaster.feature.accounts.AccountEditScreen
import com.alifinance.paymaster.feature.accounts.AccountsScreen
import com.alifinance.paymaster.feature.backup.BackupScreen
import com.alifinance.paymaster.feature.budgets.BudgetDetailScreen
import com.alifinance.paymaster.feature.budgets.BudgetEditScreen
import com.alifinance.paymaster.feature.budgets.BudgetsScreen
import com.alifinance.paymaster.feature.categories.CategoriesScreen
import com.alifinance.paymaster.feature.categories.CategoryDetailScreen
import com.alifinance.paymaster.feature.dashboard.DashboardScreen
import com.alifinance.paymaster.feature.goals.GoalDetailScreen
import com.alifinance.paymaster.feature.goals.GoalEditScreen
import com.alifinance.paymaster.feature.goals.GoalsScreen
import com.alifinance.paymaster.feature.onboarding.OnboardingScreen
import com.alifinance.paymaster.feature.projects.ProjectDetailScreen
import com.alifinance.paymaster.feature.projects.ProjectEditScreen
import com.alifinance.paymaster.feature.projects.ProjectsScreen
import com.alifinance.paymaster.feature.reports.ReportsScreen
import com.alifinance.paymaster.feature.schedules.ScheduleEditScreen
import com.alifinance.paymaster.feature.schedules.SchedulesScreen
import com.alifinance.paymaster.feature.settings.SettingsScreen
import com.alifinance.paymaster.feature.transactions.TransactionDetailScreen
import com.alifinance.paymaster.feature.transactions.TransactionEditScreen
import com.alifinance.paymaster.feature.transactions.TransactionsScreen
import kotlinx.coroutines.launch

object Routes {
    const val ONBOARDING = "onboarding"
    const val DASHBOARD = "dashboard"
    const val TRANSACTIONS = "transactions"
    const val ACCOUNTS = "accounts"
    const val REPORTS = "reports"
    const val SCHEDULES = "schedules"
    const val BUDGETS = "budgets"
    const val GOALS = "goals"
    const val PROJECTS = "projects"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
    const val SETTINGS = "settings"

    fun txEdit(id: Long = 0, type: String? = null, accountId: Long = 0, projectId: Long = 0) =
        "transaction/edit?id=$id&type=${type.orEmpty()}&accountId=$accountId&projectId=$projectId"
    fun transaction(id: Long) = "transaction/$id"
    fun accountEdit(id: Long = 0) = "account/edit?id=$id"
    fun account(id: Long) = "accounts/$id"
    fun category(id: Long) = "categories/$id"
    fun scheduleEdit(id: Long = 0) = "schedule/edit?id=$id"
    fun budgetEdit(id: Long = 0) = "budget/edit?id=$id"
    fun budget(id: Long) = "budgets/$id"
    fun goalEdit(id: Long = 0) = "goal/edit?id=$id"
    fun goal(id: Long) = "goals/$id"
    fun projectEdit(id: Long = 0) = "project/edit?id=$id"
    fun project(id: Long) = "projects/$id"
}

private data class DrawerItem(val route: String, val label: Int, val icon: Int)

/** Same order as Paymaster's side menu, limited to the sections this app has. */
private val drawerItems = listOf(
    DrawerItem(Routes.DASHBOARD, R.string.nav_dashboard, PmIconCatalog.Ui.NAV_HOME),
    DrawerItem(Routes.ACCOUNTS, R.string.nav_accounts, PmIconCatalog.Ui.NAV_ACCOUNTS),
    DrawerItem(Routes.TRANSACTIONS, R.string.nav_transactions, PmIconCatalog.Ui.NAV_TRANSACTIONS),
    DrawerItem(Routes.SCHEDULES, R.string.nav_scheduled, PmIconCatalog.Ui.NAV_SCHEDULED),
    DrawerItem(Routes.BUDGETS, R.string.budgets, PmIconCatalog.Ui.NAV_BUDGETS),
    DrawerItem(Routes.REPORTS, R.string.nav_charts, PmIconCatalog.Ui.NAV_CHARTS),
    DrawerItem(Routes.CATEGORIES, R.string.categories, PmIconCatalog.Ui.NAV_CATEGORIES),
    DrawerItem(Routes.PROJECTS, R.string.projects, PmIconCatalog.Ui.NAV_PROJECTS),
    DrawerItem(Routes.GOALS, R.string.goals, PmIconCatalog.Ui.NAV_GOALS),
    DrawerItem(Routes.BACKUP, R.string.nav_data, PmIconCatalog.Ui.NAV_DATA),
    DrawerItem(Routes.SETTINGS, R.string.settings, PmIconCatalog.Ui.NAV_SETTINGS),
)

private val topLevelRoutes = drawerItems.map { it.route }.toSet()

private val idArg = navArgument("id") { type = NavType.LongType; defaultValue = 0L }
private val pathId = navArgument("id") { type = NavType.LongType }

@Composable
fun AppNavigation(startRoute: String? = null, nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val onboarded = LocalAppSettings.current.onboarded
    val isTopLevel = current in topLevelRoutes
    // Decided once: the graph must not be rebuilt when onboarding finishes.
    val start = androidx.compose.runtime.remember { if (onboarded) Routes.DASHBOARD else Routes.ONBOARDING }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = isTopLevel || drawer.isOpen,
        drawerContent = {
            DrawerContent(current) { route ->
                scope.launch { drawer.close() }
                if (route != current) {
                    nav.navigate(route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        },
    ) {
        CompositionLocalProvider(
            LocalDrawerOpener provides { scope.launch { drawer.open() } },
            LocalTopLevel provides isTopLevel,
        ) {
            NavHost(nav, startDestination = start) {
                composable(Routes.ONBOARDING) { OnboardingScreen() }
                composable(Routes.DASHBOARD) { DashboardScreen(nav) }
                composable(Routes.TRANSACTIONS) { TransactionsScreen(nav) }
                composable(Routes.ACCOUNTS) { AccountsScreen(nav) }
                composable(Routes.REPORTS) { ReportsScreen(nav) }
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
                composable("transaction/{id}", listOf(pathId)) { TransactionDetailScreen(nav) }
                composable("account/edit?id={id}", listOf(idArg)) { AccountEditScreen(nav) }
                composable("accounts/{id}", listOf(pathId)) { AccountDetailScreen(nav) }
                composable("categories/{id}", listOf(pathId)) { CategoryDetailScreen(nav) }
                composable("schedule/edit?id={id}", listOf(idArg)) { ScheduleEditScreen(nav) }
                composable("budget/edit?id={id}", listOf(idArg)) { BudgetEditScreen(nav) }
                composable("budgets/{id}", listOf(pathId)) { BudgetDetailScreen(nav) }
                composable("goal/edit?id={id}", listOf(idArg)) { GoalEditScreen(nav) }
                composable("goals/{id}", listOf(pathId)) { GoalDetailScreen(nav) }
                composable("project/edit?id={id}", listOf(idArg)) { ProjectEditScreen(nav) }
                composable("projects/{id}", listOf(pathId)) { ProjectDetailScreen(nav) }
            }
        }
    }
    // Leaves onboarding as soon as the setting is stored (by Skip/Get started, or a restore).
    LaunchedEffect(onboarded, current) {
        if (onboarded && current == Routes.ONBOARDING) {
            nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
        }
    }
    LaunchedEffect(startRoute, onboarded) {
        if (onboarded && !startRoute.isNullOrBlank()) runCatching { nav.navigate(startRoute) }
    }
}

@Composable
private fun DrawerContent(current: String?, onSelect: (String) -> Unit) {
    val bg = LocalPmBackground.current
    val image = com.alifinance.paymaster.core.ui.LocalPmBackgroundImage.current
    ModalDrawerSheet(
        drawerShape = RectangleShape,
        drawerContainerColor = Color.Transparent,
        modifier = Modifier.width(290.dp),
    ) {
        Column(
            Modifier.fillMaxHeight().drawBehind { drawBackground(bg, image) }
                .background(Color(0x33000000)).statusBarsPadding().verticalScroll(rememberScrollState()),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp)) {
                Text(stringResource(R.string.app_name), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x33FFFFFF)))
            Spacer(Modifier.height(8.dp))
            drawerItems.forEach { item ->
                val selected = item.route == current
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(48.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (selected) Color(0x33FFFFFF) else Color.Transparent)
                        .clickable { onSelect(item.route) }.padding(horizontal = 12.dp)
                        .testTag("nav_${item.route}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(androidx.compose.ui.res.painterResource(item.icon), null, Modifier.size(24.dp), tint = Color.White)
                    Spacer(Modifier.width(24.dp))
                    Text(stringResource(item.label), color = Color.White, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
