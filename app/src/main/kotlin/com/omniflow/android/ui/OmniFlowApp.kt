@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui

import com.omniflow.android.ui.feature.home.CalendarMinWidth
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.omniflow.android.ReminderScheduler
import com.omniflow.android.ui.designsystem.components.OmniDatePickerDialog
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.omniColorScheme
import com.omniflow.android.ui.designsystem.tokens.omniTypography
import com.omniflow.android.ui.feature.account.AccountDetailScreen
import com.omniflow.android.ui.feature.account.AccountViewModel
import com.omniflow.android.ui.feature.account.AccountViewModelFactory
import com.omniflow.android.ui.feature.analytics.AnalyticsScreen
import com.omniflow.android.ui.feature.analytics.AnalyticsViewModel
import com.omniflow.android.ui.feature.analytics.AnalyticsViewModelFactory
import com.omniflow.android.ui.feature.batch.BatchActionBar
import com.omniflow.android.ui.feature.batch.BatchCallbacks
import com.omniflow.android.ui.feature.batch.BatchSelectionState
import com.omniflow.android.ui.feature.batch.rememberBatchSelectionState
import com.omniflow.android.ui.feature.editor.TransactionEditorContent
import com.omniflow.android.ui.feature.home.CalendarMonth
import com.omniflow.android.ui.feature.home.TransactionDayGroupItem
import com.omniflow.android.ui.feature.ledger.LedgerDetailScreen
import com.omniflow.android.ui.feature.ledger.LedgerViewModel
import com.omniflow.android.ui.feature.ledger.LedgerViewModelFactory
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.AppearanceMode
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionDetailState
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.WeekStartDay
import com.omniflow.core.domain.model.groupByDay
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

internal val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

private enum class MainDestination(val route: OmniRoute, val label: String, val icon: ImageVector, val outline: ImageVector) {
    HOME(OmniRoute.Home, "首页", Icons.Default.Home, Icons.Outlined.Home),
    ANALYTICS(OmniRoute.Analytics, "统计", Icons.AutoMirrored.Filled.ShowChart, Icons.AutoMirrored.Outlined.ShowChart),
    SEARCH(OmniRoute.Search, "搜索", Icons.Default.Search, Icons.Outlined.Search),
    MORE(OmniRoute.More, "更多", Icons.Default.MoreHoriz, Icons.Outlined.MoreHoriz),
}

private fun androidx.navigation3.runtime.NavKey.toMainDestination(): MainDestination = when (this) {
    OmniRoute.Home -> MainDestination.HOME
    OmniRoute.Analytics -> MainDestination.ANALYTICS
    OmniRoute.Search -> MainDestination.SEARCH
    OmniRoute.More -> MainDestination.MORE
    else -> error("Unknown route: $this")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniFlowApp(
    viewModel: OmniFlowViewModel,
    initialTransactionId: Pair<String, Long>? = null,
    analyticsViewModel: AnalyticsViewModel = viewModel(
        factory = AnalyticsViewModelFactory(viewModel.sharedApp),
    ),
    accountViewModel: AccountViewModel = viewModel(
        factory = AccountViewModelFactory(viewModel.sharedApp),
    ),
    ledgerViewModel: LedgerViewModel = viewModel(
        factory = LedgerViewModelFactory(viewModel.sharedApp),
    ),
) {
    val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
    // NavDisplay 会保留入口，长按时要读取当前结果对应的选择状态。
    val homeSelection by rememberUpdatedState(
        rememberBatchSelectionState(homeState.home.takeUnless { homeState.isLoading }) { result ->
            buildSet { result.groups.forEach { group -> group.items.mapTo(this) { it.id } } }
        },
    )

    val analyticsState by analyticsViewModel.uiState.collectAsStateWithLifecycle()
    val searchState by viewModel.searchUiState.collectAsStateWithLifecycle()
    val transactionState by viewModel.transactionUiState.collectAsStateWithLifecycle()
    val moreState by viewModel.moreUiState.collectAsStateWithLifecycle()
    val categoryDetailState by viewModel.categoryDetailUiState.collectAsStateWithLifecycle()
    val navigationState = rememberOmniNavigationState()
    val pagerState = rememberPagerState(
        initialPage = navigationState.topLevelRoute.toMainDestination().ordinal,
        pageCount = { MainDestination.entries.size },
    )
    val destination = MainDestination.entries[pagerState.targetPage]
    var hideAssetAmounts by rememberSaveable { mutableStateOf(false) }
    var showTransactionEditor by rememberSaveable { mutableStateOf(false) }
    val editorSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    var lastBackPressedAt by remember { mutableLongStateOf(0L) }
    val darkTheme = when (homeState.appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val batchCallbacks = remember(viewModel, snackbar) {
        viewModel.batchCallbacks { message -> scope.launch { snackbar.showSnackbar(message) } }
    }
    val openRangeDetail: (TransactionDetailQuery) -> Unit = { query ->
        navigationState.navigate(OmniRoute.RangeDetail(query))
    }
    val view = LocalView.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && !notificationPermissionRequested &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionRequested = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(moreState.checkReminderPermission) {
        if (moreState.checkReminderPermission) {
            viewModel.consumeReminderPermissionCheck()
            requestNotificationPermission()
        }
    }
    LaunchedEffect(moreState.remindersLoaded, moreState.reminders) {
        if (moreState.remindersLoaded) {
            ReminderScheduler(context).sync(moreState.reminders)
        }
    }
    LaunchedEffect(initialTransactionId) {
        initialTransactionId?.let { (transactionId, _) ->
            val route = OmniRoute.TransactionDetail(transactionId)
            if (navigationState.currentRoute != route) navigationState.navigate(route)
        }
    }
    LaunchedEffect(transactionState.completed) {
        if (transactionState.completed) {
            showTransactionEditor = false
            viewModel.consumeTransactionCompletion()
        }
    }
    fun selectDestination(item: MainDestination) {
        if (item.route != navigationState.topLevelRoute && moreState.preferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
        navigationState.navigate(item.route)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val route = MainDestination.entries[page].route
            if (navigationState.topLevelRoute != route && moreState.preferences.hapticFeedbackEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            navigationState.topLevelRoute = route
        }
    }
    LaunchedEffect(navigationState.topLevelRoute) {
        val target = navigationState.topLevelRoute.toMainDestination().ordinal
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    fun handleBack() {
        if (showTransactionEditor) {
            showTransactionEditor = false
        } else if (!navigationState.goBack()) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPressedAt <= 2_000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressedAt = now
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar("再返回一次退出应用")
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalSnackbar provides snackbar,
        com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled provides moreState.preferences.hapticFeedbackEnabled,
    ) {
    MaterialExpressiveTheme(
        motionScheme = MotionScheme.expressive(),
        typography = omniTypography,
        colorScheme = omniColorScheme(
            moreState.preferences.themeColor,
            darkTheme,
        ),
        shapes = Shapes(
            extraSmall = OmniShapeTokens.extraSmall,
            small = OmniShapeTokens.small,
            medium = OmniShapeTokens.medium,
            large = OmniShapeTokens.large,
            extraLarge = OmniShapeTokens.extraLarge,
        ),
    ) {
        SideEffect {
            (context as? Activity)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
        BoxWithConstraints {
            val useNavigationRail = maxWidth >= 600.dp
            val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val detailSheetHeight = maxHeight * 2 / 3
        val atRoot = navigationState.currentBackStack.count {
            it !is OmniRoute.TransactionDetail && it !is OmniRoute.RangeDetail
        } == 1
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (atRoot && !useNavigationRail) {
                    PrimaryNavigation(
                        destination = destination,
                        onDestination = ::selectDestination,
                    )
                }
            },
            floatingActionButton = {
                // 记账按钮只在首页出现：统计、搜索、更多这三页没有「在这里新增一笔」的语境
                if (atRoot && !useNavigationRail && !homeSelection.isActive && !showTransactionEditor && destination == MainDestination.HOME) {
                    FloatingActionButton(
                        onClick = {
                            viewModel.startNewTransaction()
                            showTransactionEditor = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "新增交易")
                    }
                }
            },
            floatingActionButtonPosition = FabPosition.End,
        ) { padding ->
            // nav3 的 NavDisplay 只在自己的 backStack 深度 > 1 时才注册返回处理器，
            // 停在某个 tab 根部时返回键会直接落到 Activity 默认行为把应用关掉。
            // 这里补一个互斥的兜底：根部时交给 handleBack，非首页 tab 滑回首页，首页再按一次才退出。
            BackHandler(enabled = navigationState.currentBackStack.size == 1) { handleBack() }
            val entryProvider: (NavKey) -> NavEntry<NavKey> = { key -> NavEntry(key, metadata = sheetMetadata(key)) {
            when (key) {
                OmniRoute.Home -> HomeScreen(
                    state = homeState,
                    selectionState = homeSelection,
                    accounts = moreState.accounts,
                    accountRoles = moreState.accountRoles,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onLedgerSelected = viewModel::selectLedger,
                    onOpenDetail = openRangeDetail,
                    onMonthSelected = viewModel::selectHomeMonth,
                    onToggleDisplayMode = viewModel::toggleDisplayMode,
                    onEdit = { transactionId ->
                        navigationState.navigate(OmniRoute.TransactionDetail(transactionId))
                    },
                    onSwipeEdit = { id ->
                        viewModel.editTransaction(id)
                        showTransactionEditor = true
                    },
                    onManageLedgers = {
                        navigationState.navigate(OmniRoute.More)
                        navigationState.navigate(OmniRoute.MoreLedgers)
                    },
                    batchCallbacks = batchCallbacks,
                    weekStartDay = moreState.preferences.weekStartDay,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                OmniRoute.Analytics -> AnalyticsScreen(
                    state = analyticsState,
                    onScopeChange = analyticsViewModel::setScope,
                    onRangeModeChange = analyticsViewModel::setRangeMode,
                    onShiftRange = analyticsViewModel::shiftRange,
                    onResetRange = analyticsViewModel::resetRange,
                    onCustomRangeSelected = analyticsViewModel::setCustomRange,
                    onCategoryShareTypeChange = analyticsViewModel::setCategoryShareType,
                    onRankingTypeChange = analyticsViewModel::setRankingType,
                    onTransactionClick = { id -> navigationState.navigate(OmniRoute.TransactionDetail(id)) },
                    onSummaryClick = openRangeDetail,
                    onViewStatementTable = analyticsViewModel::loadStatementTable,
                    onDismissStatementTable = analyticsViewModel::dismissStatementTable,
                    onRetry = analyticsViewModel::retry,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                OmniRoute.Search -> SearchScreen(
                    state = searchState,
                    onKeyword = viewModel::setSearchKeyword,
                    onScope = viewModel::setSearchScope,
                    onType = viewModel::setSearchType,
                    onCategorySelected = viewModel::setSearchCategory,
                    onTagToggle = viewModel::toggleSearchTag,
                    onNoteText = viewModel::setSearchNoteText,
                    onAccount = viewModel::setSearchAccount,
                    onAmount = viewModel::setSearchAmount,
                    onDateRange = viewModel::setSearchDateRange,
                    onSearch = viewModel::runSearch,
                    onClear = viewModel::clearSearch,
                    onEditTransaction = { transactionId ->
                        navigationState.navigate(OmniRoute.TransactionDetail(transactionId))
                    },
                    batchCallbacks = batchCallbacks,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                OmniRoute.More,
                is OmniRoute.MoreSettings,
                is OmniRoute.MoreData,
                is OmniRoute.MoreAi,
                is OmniRoute.MoreImport,
                is OmniRoute.MoreExport,
                is OmniRoute.MoreRules,
                is OmniRoute.MoreReminders,
                is OmniRoute.MoreBudgets,
                is OmniRoute.MoreLedgers,
                is OmniRoute.MoreAccounts,
                is OmniRoute.MoreAssets,
                is OmniRoute.MoreReconciliation,
                is OmniRoute.MoreCategories,
                is OmniRoute.MoreTags, is OmniRoute.MoreAbout -> MoreScreen(
                    state = moreState,
                    viewModel = viewModel,
                    page = (key as OmniRoute).morePage() ?: MorePage.HOME,
                    onPage = { page -> navigationState.navigate(page.toRoute()) },
                    onBack = { navigationState.goBack() },
                    onRequestNotificationPermission = requestNotificationPermission,
                    onOpenLedger = { navigationState.navigate(OmniRoute.LedgerDetail(it)) },
                    onOpenAccount = { navigationState.navigate(OmniRoute.AccountDetail(it)) },
                    onOpenCategory = { navigationState.navigate(OmniRoute.CategoryDetail(it)) },
                    accountViewModel = accountViewModel,
                    hideAmount = hideAssetAmounts,
                    onToggleAmount = { hideAssetAmounts = !hideAssetAmounts },
                    ledgerViewModel = ledgerViewModel,
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                is OmniRoute.LedgerDetail -> LedgerDetailScreen(
                    ledgerId = key.id,
                    viewModel = ledgerViewModel,
                    onFilter = {
                        viewModel.openSearchFor(TransactionSearchQuery(scope = LedgerScope.Single(key.id)))
                        navigationState.navigate(OmniRoute.Search)
                    },
                    onBack = { navigationState.goBack() },
                    onOpenTransaction = { navigationState.navigate(OmniRoute.TransactionDetail(it)) },
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                is OmniRoute.AccountDetail -> AccountDetailScreen(
                    accountId = key.id,
                    viewModel = accountViewModel,
                    hideAmount = hideAssetAmounts,
                    onToggleAmount = { hideAssetAmounts = !hideAssetAmounts },
                    onBack = { navigationState.goBack() },
                    onOpenTransaction = { navigationState.navigate(OmniRoute.TransactionDetail(it)) },
                    onSeeAll = {
                        viewModel.openSearchFor(TransactionSearchQuery(accountId = key.id))
                        navigationState.navigate(OmniRoute.Search)
                    },
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                is OmniRoute.CategoryDetail -> CategoryDetailScreen(
                    categoryId = key.id,
                    state = categoryDetailState,
                    onBack = { navigationState.goBack() },
                    onLoad = { child -> viewModel.showCategoryDetail(key.id, child) },
                    onOpenTransaction = { navigationState.navigate(OmniRoute.TransactionDetail(it)) },
                    onSeeAll = {
                        viewModel.openSearchFor(it)
                        navigationState.navigate(OmniRoute.Search)
                    },
                    modifier = Modifier.padding(padding).consumeWindowInsets(padding),
                )
                is OmniRoute.TransactionDetail -> {
                    val detail = remember(key.id) { TransactionDetailState(key.id) }
                    val detailScope = rememberCoroutineScope()
                    LaunchedEffect(detail) { detail.load(viewModel::loadTransactionDetail) }
                    var linkedId by remember(key.id) { mutableStateOf<String?>(null) }
                    fun closeDetail() {
                        if (navigationState.currentRoute == key) navigationState.goBack()
                    }
                    TransactionRecordDetailSheet(
                        state = detail.state,
                        onOpenLinked = { linkedId = it },
                        onDismiss = ::closeDetail,
                        onEdit = { id ->
                            if (navigationState.currentRoute == key && id == key.id) {
                                closeDetail()
                                viewModel.editTransaction(id)
                                showTransactionEditor = true
                            }
                        },
                        onDelete = {
                            if (navigationState.currentRoute == key) detailScope.launch {
                                detail.delete(viewModel::deleteTransactionRecordDetail, ::closeDetail)
                            }
                        },
                    )
                    linkedId?.let { id -> LinkedTransactionSheet(id, viewModel) { linkedId = null } }
                }
                is OmniRoute.RangeDetail -> {
                    val detail by remember(viewModel, key) {
                        viewModel.sharedApp.home.observeTransactionDetails(key.query)
                    }.collectAsStateWithLifecycle(initialValue = null)
                    val categoryPrefix = key.primaryCategoryName?.let { primary ->
                        key.secondaryCategoryName?.let { "$primary - $it" } ?: primary
                    }
                    DateDetailSheet(
                        state = detail?.getOrNull(),
                        isLoading = detail == null,
                        error = detail?.exceptionOrNull()?.message,
                        sheetHeight = detailSheetHeight,
                        titlePrefix = categoryPrefix,
                        onDismiss = { navigationState.goBack() },
                        onEdit = { id ->
                            navigationState.goBack()
                            navigationState.navigate(OmniRoute.TransactionDetail(id))
                        },
                    )
                }
            }
            } }
            Row(Modifier.fillMaxSize()) {
                if (atRoot && useNavigationRail) {
                    PrimaryNavigationRail(
                        destination = destination,
                        onDestination = ::selectDestination,
                        onAdd = {
                            viewModel.startNewTransaction()
                            showTransactionEditor = true
                        },
                    )
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    userScrollEnabled = navigationState.currentBackStack.size == 1,
                    key = { MainDestination.entries[it].name },
                ) { page ->
                    NavDisplay(
                        backStack = navigationState.backStacks.getValue(MainDestination.entries[page].route),
                        entryDecorators = listOf(
                            rememberSaveableStateHolderNavEntryDecorator(rememberSaveableStateHolder()),
                        ),
                        onBack = ::handleBack,
                        transitionSpec = { pushTransition() },
                        popTransitionSpec = { popTransition() },
                        entryProvider = entryProvider,
                    )
                }
            }
        }
        if (showTransactionEditor) {
            ModalBottomSheet(
                onDismissRequest = ::handleBack,
                sheetState = editorSheetState,
                modifier = Modifier.padding(top = statusBarHeight),
                contentWindowInsets = { WindowInsets(0) },
                shape = OmniShapeTokens.bottomSheet,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                dragHandle = null,
            ) {
                TransactionEditorContent(
                    onDismiss = ::handleBack,
                    state = transactionState,
                    onType = viewModel::setTransactionType,
                    onLedger = viewModel::setTransactionLedger,
                    onAccount = { viewModel.setTransactionAccount(it.id) },
                    onCategory = viewModel::setTransactionCategory,
                    onReorderPrimary = viewModel::reorderTransactionPrimaryCategories,
                    onCreateSecondary = viewModel::createTransactionSecondaryCategory,
                    onTag = viewModel::toggleTransactionTag,
                    onNote = viewModel::setTransactionNote,
                    onDate = viewModel::setTransactionDate,
                    onAmountKey = viewModel::pressAmountKey,
                    onSaveAgain = { viewModel.saveTransaction(true) },
                    onDone = { viewModel.saveTransaction(false) },
                )
            }
        }
        }
    }
    }
}

private fun AnimatedContentTransitionScope<*>.pushTransition(): ContentTransform =
    slideIntoContainer(SlideDirection.Left, spring(stiffness = Spring.StiffnessMediumLow)) +
        fadeIn(spring()) togetherWith
        slideOutOfContainer(SlideDirection.Left, spring(stiffness = Spring.StiffnessMediumLow)) +
        fadeOut(spring())

private fun AnimatedContentTransitionScope<*>.popTransition(): ContentTransform =
    slideIntoContainer(SlideDirection.Right, spring(stiffness = Spring.StiffnessMediumLow)) +
        fadeIn(spring()) togetherWith
        slideOutOfContainer(SlideDirection.Right, spring(stiffness = Spring.StiffnessMediumLow)) +
        fadeOut(spring())

/**
 * 弹层类目的地自己有进出动画，容器不能再横向滑一次，否则遮罩会跟着一起平移。
 * 关闭时用最短的淡出，"完成"之后要立刻消失。
 */
private fun sheetMetadata(key: NavKey): Map<String, Any> = when (key) {
    is OmniRoute.TransactionDetail,
    is OmniRoute.RangeDetail,
    -> NavDisplay.transitionSpec { fadeIn(spring()) togetherWith fadeOut(spring()) } +
        NavDisplay.popTransitionSpec { fadeIn(spring()) togetherWith fadeOut(spring()) }
    else -> emptyMap()
}

@Composable
private fun PrimaryNavigation(
    destination: MainDestination,
    onDestination: (MainDestination) -> Unit,
) {
    NavigationBar {
        MainDestination.entries.forEach { item ->
            NavigationBarItem(
                selected = destination == item,
                onClick = { onDestination(item) },
                icon = { Icon(if (destination == item) item.icon else item.outline, contentDescription = item.label) },
                label = { Text(item.label) },
            )
        }
    }
}

@Composable
private fun PrimaryNavigationRail(
    destination: MainDestination,
    onDestination: (MainDestination) -> Unit,
    onAdd: () -> Unit,
) {
    NavigationRail(
        header = {
            FloatingActionButton(onClick = onAdd, modifier = Modifier.padding(vertical = 12.dp)) {
                Icon(Icons.Default.Add, contentDescription = "新增交易")
            }
        },
    ) {
        listOf(
            MainDestination.HOME,
            MainDestination.ANALYTICS,
            MainDestination.SEARCH,
            MainDestination.MORE,
        ).forEach { item ->
            NavigationRailItem(
                selected = destination == item,
                onClick = { onDestination(item) },
                icon = { Icon(if (destination == item) item.icon else item.outline, contentDescription = item.label) },
                label = { Text(item.label) },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    state: HomeUiState,
    selectionState: BatchSelectionState,
    accounts: List<Account>,
    accountRoles: List<com.omniflow.core.domain.model.AccountRole>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onLedgerSelected: (LedgerScope) -> Unit,
    onOpenDetail: (TransactionDetailQuery) -> Unit,
    onMonthSelected: (LocalDate) -> Unit,
    onToggleDisplayMode: () -> Unit,
    onEdit: (String) -> Unit,
    onSwipeEdit: (String) -> Unit,
    onManageLedgers: () -> Unit,
    batchCallbacks: BatchCallbacks,
    modifier: Modifier = Modifier,
    weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
) {
    val home = state.home
    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val margin = homePageMargin(maxWidth)
            when {
                state.isLoading && home == null -> LoadingState()
                state.error != null && home == null -> ErrorState(state.error)
                home != null -> LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = margin)
                        .widthIn(max = 1040.dp)
                        .wrapContentWidth(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { Spacer(Modifier.height(8.dp)) }
                    // 账本单独占一行，和统计页一致；月份切换两个箭头顶在两端
                    item { LedgerScopePill(home.scope, state.ledgers, onLedgerSelected) }
                    item {
                        var showPeriodPicker by remember { mutableStateOf(false) }
                        val now = Clock.System.now()
                        val isOutsideCurrent = now < home.month.startInclusive || now >= home.month.endExclusive
                        RangeStepper(
                            label = home.month.billingLabel(),
                            onPrevious = onPreviousMonth,
                            onNext = onNextMonth,
                            onLabel = { showPeriodPicker = true },
                            onReset = if (isOutsideCurrent) {
                                { onMonthSelected(now.toLocalDateTime(AppTimeZone).date) }
                            } else {
                                null
                            },
                        )
                        if (showPeriodPicker) {
                            OmniDatePickerDialog(
                                initialDate = home.month.startLocalDate(AppTimeZone),
                                onDateSelected = onMonthSelected,
                                onDismissRequest = { showPeriodPicker = false },
                            )
                        }
                    }
                    item {
                        SummaryCardRow(
                            expense = home.summary.expenseTotal,
                            income = home.summary.incomeTotal,
                            onExpense = { onOpenDetail(TransactionDetailQuery(home.scope, home.month, TransactionType.EXPENSE)) },
                            onIncome = { onOpenDetail(TransactionDetailQuery(home.scope, home.month, TransactionType.INCOME)) },
                            onNet = { onOpenDetail(TransactionDetailQuery(home.scope, home.month)) },
                        )
                    }
                    item {
                        Surface(shape = OmniShapeTokens.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                            CalendarMonth(
                                range = home.month,
                                summaries = home.calendar,
                                onDateSelected = { day -> onOpenDetail(TransactionDetailQuery(home.scope, DateRange.ofDay(day))) },
                                weekStartDay = weekStartDay,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("明细", style = OmniTypographyTokens.titleRow)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = onToggleDisplayMode) {
                                val icon = if (state.displayMode == TransactionDetailDisplayMode.LIST) {
                                    Icons.Default.ViewModule
                                } else {
                                    Icons.AutoMirrored.Filled.List
                                }
                                Icon(icon, contentDescription = "切换明细展示方式", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (state.ledgers.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "先创建一个账本",
                                actionLabel = "管理账本",
                                onAction = onManageLedgers,
                            )
                        }
                    } else if (home.groups.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "本月还没有账单",
                            )
                        }
                    } else {
                        items(home.groups, key = { it.date.toString() }) { group ->
                            TransactionDayGroupItem(group, state.displayMode, selectionState, onEdit, onSwipeEdit = onSwipeEdit)
                        }
                    }
                    // 给右下角的悬浮记账按钮让位，避免压住最后一条明细
                    if (!selectionState.isActive) item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }

        BatchActionBar(
            selection = selectionState,
            transactions = { home?.groups.orEmpty().flatMap { it.items } },
            accounts = accounts,
            ledgers = state.ledgers,
            callbacks = batchCallbacks,
            roles = accountRoles,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDetailSheet(
    state: TransactionDetailState?,
    isLoading: Boolean,
    error: String?,
    sheetHeight: Dp,
    titlePrefix: String? = null,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit,
) {
    var displayMode by remember(state?.date?.startInclusive, state?.type) {
        mutableStateOf(TransactionDetailDisplayMode.CARD)
    }
    val dateTitle = state?.date?.detailLabel() ?: "明细详情"
    val sheetTitle = if (titlePrefix != null) "$titlePrefix · $dateTitle" else dateTitle
    OmniSheetScaffold(
        title = sheetTitle,
        cancelText = "关闭",
        onDismiss = onDismiss,
        trailingAction = if (state != null) {
            {
                IconButton(onClick = {
                    displayMode = when (displayMode) {
                        TransactionDetailDisplayMode.CARD -> TransactionDetailDisplayMode.LIST
                        TransactionDetailDisplayMode.LIST -> TransactionDetailDisplayMode.CARD
                    }
                }) {
                    Icon(
                        if (displayMode == TransactionDetailDisplayMode.CARD) {
                            Icons.AutoMirrored.Filled.List
                        } else {
                            Icons.Default.ViewModule
                        },
                        contentDescription = "切换卡片和列表",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else null,
        scrollable = false,
    ) {
        Box(Modifier.fillMaxWidth().height(sheetHeight)) {
            when {
                isLoading -> LoadingState()
                error != null -> OmniEmptyState(message = error)
                state != null -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.type != TransactionType.INCOME) {
                                OmniMetric("支出", state.summary.expenseTotal.asRmb(), Modifier.weight(1f), expenseColor())
                            }
                            if (state.type != TransactionType.EXPENSE) {
                                OmniMetric("收入", state.summary.incomeTotal.asRmb(), Modifier.weight(1f), incomeColor())
                            }
                        }
                    }
                    if (state.items.isEmpty()) {
                        item {
                            OmniEmptyState(
                                message = "当前范围暂无交易",
                            )
                        }
                    } else {
                        items(state.items.groupByDay(), key = { it.date.toString() }) { group ->
                            TransactionDayGroupItem(group, displayMode, null, onEdit)
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        LoadingIndicator()
    }
}

@Composable
private fun ErrorState(message: String) {
    OmniEmptyState(message = message)
}

internal fun homePageMargin(width: Dp): Dp =
    ((width - CalendarMinWidth) / 2).coerceIn(0.dp, OmniSpacingTokens.pageHorizontal)
