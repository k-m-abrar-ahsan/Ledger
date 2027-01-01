package com.smsledger.app.ui.nav

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.smsledger.app.R
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.ui.banks.BankDetailScreen
import com.smsledger.app.ui.banks.BankDetailViewModel
import com.smsledger.app.ui.banks.BanksScreen
import com.smsledger.app.ui.home.OverviewScreen
import com.smsledger.app.ui.onboarding.OnboardingScreen
import com.smsledger.app.ui.recent.RecentScreen
import com.smsledger.app.ui.review.ReviewScreen
import com.smsledger.app.ui.settings.CategoriesScreen
import com.smsledger.app.ui.settings.PrivacyScreen
import com.smsledger.app.ui.settings.SettingsScreen
import com.smsledger.app.ui.settings.TrackedBanksScreen
import com.smsledger.app.ui.transactions.ManualEntrySheet
import com.smsledger.app.ui.transactions.TransactionEditorSheet
import com.smsledger.app.ui.transactions.TransactionsScreen
import com.smsledger.app.ui.transactions.TransactionsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    private val settings: SettingsRepository,
    banks: BankRepository,
) : ViewModel() {
    /** Null until DataStore has been read, so neither onboarding nor main UI flashes. */
    val onboardingDone: StateFlow<Boolean?> =
        settings.settings.map { it.onboardingDone }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Bank names for the bank detail top bar. */
    val bankNames: StateFlow<Map<Long, String>> =
        banks.observeAll().map { list -> list.associate { it.id to it.displayName } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun completeOnboarding() {
        viewModelScope.launch { settings.setOnboardingDone(true) }
    }
}

private object Routes {
    const val OVERVIEW = "overview"
    const val BANKS = "banks"
    const val RECENT = "recent"
    const val SETTINGS = "settings"
    const val TRACKED_BANKS = "settings/banks"
    const val PRIVACY = "settings/privacy"
    const val REVIEW = "review"
    const val CATEGORIES = "settings/categories"
    const val BANK_DETAIL = "bank/{${BankDetailViewModel.ARG_BANK_ID}}"
    const val TRANSACTIONS = "transactions?${TransactionsViewModel.ARG_CATEGORY}={${TransactionsViewModel.ARG_CATEGORY}}"

    fun bank(id: Long) = "bank/$id"
    fun transactions(categoryId: Long?) =
        "transactions?${TransactionsViewModel.ARG_CATEGORY}=${categoryId ?: TransactionsViewModel.NO_CATEGORY}"
}

/** Screens that show the Add transaction button. */
private val addRoutes = setOf(Routes.OVERVIEW, Routes.BANKS, Routes.BANK_DETAIL, Routes.TRANSACTIONS)

private data class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(Routes.OVERVIEW, R.string.nav_overview, Icons.Outlined.Home, Icons.Filled.Home),
    Tab(Routes.BANKS, R.string.nav_banks, Icons.Outlined.AccountBalance, Icons.Filled.AccountBalance),
    Tab(Routes.RECENT, R.string.nav_recent, Icons.Outlined.Shield, Icons.Filled.Shield),
    Tab(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

private val titles = mapOf(
    Routes.TRACKED_BANKS to R.string.settings_tracked_banks,
    Routes.PRIVACY to R.string.settings_privacy,
    Routes.REVIEW to R.string.review_title,
    Routes.CATEGORIES to R.string.settings_categories,
    Routes.TRANSACTIONS to R.string.tx_title,
)

@Composable
fun AppRoot(vm: RootViewModel = hiltViewModel()) {
    val done by vm.onboardingDone.collectAsStateWithLifecycle()
    when (done) {
        null -> Box(Modifier.fillMaxSize())
        false -> OnboardingScreen(onFinished = vm::completeOnboarding)
        true -> MainScaffold(vm)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffold(vm: RootViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val bankNames by vm.bankNames.collectAsStateWithLifecycle()
    val route = entry?.destination?.route ?: Routes.OVERVIEW
    val isTab = tabs.any { it.route == route }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Manual entry sheet: open flag, the entry being edited (null = new) and a preselected bank.
    var manualOpen by rememberSaveable { mutableStateOf(false) }
    var manualEditId by rememberSaveable { mutableStateOf<Long?>(null) }
    var manualBankId by rememberSaveable { mutableStateOf<Long?>(null) }
    val showAdd = route in addRoutes && bankNames.isNotEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (showAdd) {
                SmallFloatingActionButton(
                    onClick = {
                        manualEditId = null
                        manualBankId = if (route == Routes.BANK_DETAIL) entry?.arguments?.getLong(BankDetailViewModel.ARG_BANK_ID) else null
                        manualOpen = true
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.primary,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 1.dp, pressedElevation = 3.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.manual_add), modifier = Modifier.size(22.dp))
                }
            }
        },
        topBar = {
            // Tabs draw their own large header; inner screens get a back arrow.
            if (!isTab) {
                val title = if (route == Routes.BANK_DETAIL) {
                    bankNames[entry?.arguments?.getLong(BankDetailViewModel.ARG_BANK_ID)].orEmpty()
                } else {
                    titles[route]?.let { stringResource(it) }.orEmpty()
                }
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        },
        bottomBar = {
            if (isTab) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                        )
                    }
                }
            }
        },
    ) { scaffoldPadding ->
        val padding = scaffoldPadding
        val openEditor: (TransactionListRow) -> Unit = { editingId = it.id }
        NavHost(nav, startDestination = Routes.OVERVIEW) {
            composable(Routes.OVERVIEW) {
                OverviewScreen(
                    contentPadding = padding,
                    onBank = { nav.navigate(Routes.bank(it)) },
                    onAllBanks = { nav.switchTab(Routes.BANKS) },
                    onReview = { nav.navigate(Routes.REVIEW) },
                    onTransactions = { category -> nav.navigate(Routes.transactions(category)) },
                    onTransaction = openEditor,
                    onEditCategories = { nav.navigate(Routes.CATEGORIES) },
                )
            }
            composable(Routes.BANKS) {
                BanksScreen(
                    contentPadding = padding,
                    onBank = { nav.navigate(Routes.bank(it)) },
                    onManage = { nav.navigate(Routes.TRACKED_BANKS) },
                )
            }
            composable(Routes.RECENT) { RecentScreen(padding, onTransaction = openEditor) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    contentPadding = padding,
                    onTrackedBanks = { nav.navigate(Routes.TRACKED_BANKS) },
                    onPrivacy = { nav.navigate(Routes.PRIVACY) },
                    onReview = { nav.navigate(Routes.REVIEW) },
                    onCategories = { nav.navigate(Routes.CATEGORIES) },
                )
            }
            composable(
                Routes.BANK_DETAIL,
                arguments = listOf(navArgument(BankDetailViewModel.ARG_BANK_ID) { type = NavType.LongType }),
            ) { BankDetailScreen(padding, onTransaction = openEditor) }
            composable(
                Routes.TRANSACTIONS,
                arguments = listOf(
                    navArgument(TransactionsViewModel.ARG_CATEGORY) {
                        type = NavType.LongType
                        defaultValue = TransactionsViewModel.NO_CATEGORY
                    }
                ),
            ) { TransactionsScreen(padding, onTransaction = openEditor) }
            composable(Routes.TRACKED_BANKS) { TrackedBanksScreen(padding, onDone = { nav.popBackStack() }) }
            composable(Routes.PRIVACY) { PrivacyScreen(padding) }
            composable(Routes.REVIEW) { ReviewScreen(padding, onTransaction = openEditor) }
            composable(Routes.CATEGORIES) { CategoriesScreen(padding) }
        }
    }

    editingId?.let { id -> TransactionEditorSheet(
            transactionId = id,
            onDismiss = { editingId = null },
            onEditDetails = { txId ->
                editingId = null
                manualEditId = txId
                manualBankId = null
                manualOpen = true
            },
        )
    }
    if (manualOpen) {
        ManualEntrySheet(editId = manualEditId, presetBankId = manualBankId, onDismiss = { manualOpen = false })
    }
}

private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
