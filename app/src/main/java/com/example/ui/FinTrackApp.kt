package com.example.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.domain.BillReminderEngine
import com.example.domain.FormatUtils
import com.example.domain.SettingsStatus
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAvailability
import com.example.ui.components.MoreMenuSheetContent
import com.example.ui.components.MoreTileEntry
import com.example.ui.components.MorningSummaryBottomSheet
import com.example.ui.components.TransactionEditorDialog
import com.example.ui.screens.AskFinTrackScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.CashFlowCalendarScreen
import com.example.ui.screens.CreditCardsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MonthReportScreen
import com.example.ui.screens.NetWorthScreen
import com.example.ui.screens.QuickAddScreen
import com.example.ui.screens.ReceiptScannerScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ReviewQueueScreen
import com.example.ui.screens.RulesScreen
import com.example.ui.screens.SavingsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.FinTrackTheme
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.IsLightTheme
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Violet400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackViewModel
import com.example.widget.WidgetIntents
import com.example.widget.WidgetSelectionEngine
import kotlinx.serialization.Serializable

@Serializable data object OverviewRoute
@Serializable data object LedgerRoute
@Serializable data object AnalyticsRoute
@Serializable data object DebtsRoute
@Serializable data object QuickAddRoute
@Serializable data object SavingsRoute
@Serializable data object CreditCardsRoute
@Serializable data object SubscriptionsRoute
@Serializable data object RulesRoute
@Serializable data object TrashRoute
@Serializable data object AdvisorRoute
@Serializable data object ReceiptScannerRoute
@Serializable data object NetWorthRoute
@Serializable data object CalendarRoute
@Serializable data object MonthReportRoute
@Serializable data object ReviewRoute

internal fun NavDestination?.isTopLevelTab(): Boolean =
    this != null && (
        hasRoute(OverviewRoute::class) ||
            hasRoute(LedgerRoute::class) ||
            hasRoute(AnalyticsRoute::class) ||
            hasRoute(DebtsRoute::class)
        )

internal fun NavController.navigateTopLevelTab(route: Any) {
    // 1. Pop any secondary pages without saving state until a top-level tab is showing.
    while (currentBackStackEntry?.destination?.let { !it.isTopLevelTab() } == true) {
        if (!popBackStack()) break
    }
    // 2. If the requested tab is already showing, stop here.
    if (currentBackStackEntry?.destination?.hasRoute(route::class) == true) {
        return
    }
    // 3. For Overview, pop back to OverviewRoute (saving the departing tab's state) and never restoreState.
    if (route == OverviewRoute) {
        val popped = popBackStack(
            route = OverviewRoute,
            inclusive = false,
            saveState = true
        )
        if (!popped) {
            navigate(OverviewRoute) {
                popUpTo(graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = false
            }
        }
        return
    }
    // 4. For other top-level tabs, keep popUpTo/saveState/restoreState so filters and scroll position persist.
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

internal fun NavController.navigateSecondaryPage(route: Any) {
    navigate(route) {
        launchSingleTop = true
    }
}

internal fun NavController.isGraphReady(): Boolean =
    runCatching { graph }.isSuccess && currentBackStackEntry != null

internal fun NavController.navigateToWidgetDestinationIfReady(destination: String): Boolean {
    if (!isGraphReady()) return false
    when (WidgetIntents.normalizeDestination(destination)) {
        WidgetIntents.DEST_QUICK_ADD -> {
            navigateTopLevelTab(OverviewRoute)
            navigateSecondaryPage(QuickAddRoute)
        }
        WidgetIntents.DEST_SUBSCRIPTIONS -> {
            navigateTopLevelTab(OverviewRoute)
            navigateSecondaryPage(SubscriptionsRoute)
        }
        WidgetIntents.DEST_LEDGER -> navigateTopLevelTab(LedgerRoute)
        WidgetIntents.DEST_DEBTS -> navigateTopLevelTab(DebtsRoute)
        WidgetIntents.DEST_SAVINGS -> {
            navigateTopLevelTab(OverviewRoute)
            navigateSecondaryPage(SavingsRoute)
        }
        else -> navigateTopLevelTab(OverviewRoute)
    }
    return true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinTrackApp(
    viewModel: FinTrackViewModel = viewModel(),
    launchRecordPromptId: String? = null,
    onConsumedRecordPromptId: () -> Unit = {},
    launchSharedPaymentText: String? = null,
    onConsumedSharedPaymentText: () -> Unit = {},
    launchWidgetDestination: String? = null,
    onConsumedWidgetDestination: () -> Unit = {},
    launchOpenMorningSummary: Boolean = false,
    onConsumedOpenMorningSummary: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val advisorState by viewModel.advisorState.collectAsStateWithLifecycle()
    val biometricLockState by viewModel.biometricLockState.collectAsStateWithLifecycle()
    val paymentPromptState by viewModel.paymentPromptState.collectAsStateWithLifecycle()
    val widgetHideAmounts by viewModel.widgetHideAmounts.collectAsStateWithLifecycle()
    val widgetOverviewPreferences by viewModel.widgetOverviewPreferences.collectAsStateWithLifecycle()
    val morningSummaryEnabled by viewModel.morningSummaryEnabled.collectAsStateWithLifecycle()
    val morningSummarySheet by viewModel.morningSummarySheet.collectAsStateWithLifecycle()
    val isLoadingMorningSummary by viewModel.isLoadingMorningSummary.collectAsStateWithLifecycle()
    val notificationAccessEnabled by viewModel.notificationAccessEnabled.collectAsStateWithLifecycle()
    val pendingEditSeriesConfirm by viewModel.pendingEditSeriesConfirm.collectAsStateWithLifecycle()
    val pendingPayFromFundConfirm by viewModel.pendingPayFromFundConfirm.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Track background/resume lifecycle for automatic re-locking and enrollment re-checks
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openDeviceSecuritySettings() {
        val enrollIntent = BiometricAuthManager.buildEnrollIntent()
        runCatching { context.startActivity(enrollIntent) }
            .onFailure {
                runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            }
    }

    fun openNotificationAccessSettings() {
        runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            .onFailure {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }
            }
    }

    fun openAppInfoSettings() {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        }
    }

    fun launchUnlockPrompt() {
        val activity = fragmentActivity
        if (activity == null) {
            viewModel.onBiometricAuthError("Unable to open biometric prompt from this host window.")
            return
        }
        BiometricAuthManager.authenticate(
            activity = activity,
            title = "Unlock FinTrack",
            subtitle = "Use your fingerprint, face unlock, or device passcode",
            onSuccess = { viewModel.onBiometricUnlockSuccess() },
            onError = { message, _ -> viewModel.onBiometricAuthError(message) }
        )
    }

    FinTrackTheme(preset = uiState.snapshot.settings.appTheme) {
        // Startup & resume biometric lock gate — hides all financial data & credentials while locked
        if (biometricLockState.isLocked) {
            BiometricLockScreen(
                lockState = biometricLockState,
                onTriggerBiometricPrompt = { launchUnlockPrompt() },
                onRetryBiometricCheck = { viewModel.retryBiometricCheck() },
                onOpenDeviceSecuritySettings = { openDeviceSecuritySettings() },
                onContinueUnenrolled = { viewModel.continueWithoutEnrolledBiometrics() }
            )
            return@FinTrackTheme
        }

        if (connectionState.authMode == AuthMode.NEEDS_LOGIN) {
            LoginScreen(
                connectionState = connectionState,
                onSignIn = { pwd, url -> viewModel.signIn(pwd, url) },
                onTestConnection = { url -> viewModel.testServerConnection(url) },
                onResetServerUrl = { viewModel.resetServerUrl() },
                onContinueOffline = { viewModel.continueOffline() }
            )
            return@FinTrackTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentDest = backStackEntry?.destination
        val snackbarHostState = remember { SnackbarHostState() }

        var showMoreSheet by remember { mutableStateOf(false) }
        var openMoreToSettings by remember { mutableStateOf(false) }
        var showTxDialog by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<Transaction?>(null) }
    var recordingPrompt by remember { mutableStateOf<com.example.data.PendingPaymentPrompt?>(null) }
    var defaultTxRecurrence by remember { mutableStateOf(Recurrence.NONE) }
    var openAnalyticsBudgetsTab by remember { mutableStateOf(false) }
    var openAnalyticsSpendingTab by remember { mutableStateOf(false) }
    var pendingSignOutMode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(launchRecordPromptId) {
        val promptId = launchRecordPromptId?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        val prompt = viewModel.findPendingPaymentPromptById(promptId)
        onConsumedRecordPromptId()
        if (prompt != null) {
            editingTx = null
            recordingPrompt = prompt
            defaultTxRecurrence = Recurrence.NONE
            showTxDialog = true
        }
    }

    LaunchedEffect(launchSharedPaymentText) {
        val shared = launchSharedPaymentText?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        onConsumedSharedPaymentText()
        val prompt = viewModel.ingestSharedOrPastedPaymentAlert(shared)
        if (prompt != null) {
            editingTx = null
            recordingPrompt = prompt
            defaultTxRecurrence = Recurrence.NONE
            showTxDialog = true
        }
    }

    val isNavGraphReady = currentDest != null
    LaunchedEffect(launchWidgetDestination, isNavGraphReady) {
        val dest = launchWidgetDestination?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
        if (!isNavGraphReady) return@LaunchedEffect
        if (navController.navigateToWidgetDestinationIfReady(dest)) {
            showMoreSheet = false
            onConsumedWidgetDestination()
        }
    }

    LaunchedEffect(launchOpenMorningSummary) {
        if (!launchOpenMorningSummary) return@LaunchedEffect
        onConsumedOpenMorningSummary()
        showMoreSheet = false
        viewModel.openStoredMorningSummarySheet()
    }

    LaunchedEffect(showTxDialog) {
        if (showTxDialog) {
            viewModel.loadPayeesIfNeeded()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onNotificationPermissionResult(true)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.notices.collect { notice ->
            val undoIds = notice.effectiveUndoIds
            val result = snackbarHostState.showSnackbar(
                message = notice.message,
                actionLabel = if (undoIds.isNotEmpty()) "Undo" else null,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && undoIds.isNotEmpty()) {
                viewModel.restoreTransactions(undoIds)
            }
        }
    }

    LaunchedEffect(showMoreSheet, connectionState.authMode) {
        if (showMoreSheet) {
            viewModel.refreshNotificationAccessStatus()
            viewModel.refreshWidgetHideAmountsStatus()
            viewModel.refreshMorningSummaryStatus()
            if (connectionState.authMode == AuthMode.CONNECTED) {
                viewModel.refreshSettingsParity()
            }
        }
    }

    fun navigateTopLevel(route: Any) {
        showMoreSheet = false
        navController.navigateTopLevelTab(route)
    }

    fun navigateSecondary(route: Any) {
        showMoreSheet = false
        navController.navigateSecondaryPage(route)
    }

    val isOverview = currentDest?.hasRoute(OverviewRoute::class) == true
    val isLedger = currentDest?.hasRoute(LedgerRoute::class) == true
    val isAnalytics = currentDest?.hasRoute(AnalyticsRoute::class) == true
    val isDebts = currentDest?.hasRoute(DebtsRoute::class) == true
    val isTopLevel = currentDest.isTopLevelTab()

    val secondaryTitle = when {
        currentDest?.hasRoute(QuickAddRoute::class) == true -> "Quick Add"
        currentDest?.hasRoute(SavingsRoute::class) == true -> "Savings Goals"
        currentDest?.hasRoute(CreditCardsRoute::class) == true -> "Credit Cards"
        currentDest?.hasRoute(SubscriptionsRoute::class) == true -> "Subscriptions"
        currentDest?.hasRoute(RulesRoute::class) == true -> "Rules"
        currentDest?.hasRoute(TrashRoute::class) == true -> "Trash"
        currentDest?.hasRoute(AdvisorRoute::class) == true -> "Ask FinTrack"
        currentDest?.hasRoute(ReceiptScannerRoute::class) == true -> "Scan Receipt"
        currentDest?.hasRoute(NetWorthRoute::class) == true -> "Net Worth"
        currentDest?.hasRoute(CalendarRoute::class) == true -> "Cash-Flow Calendar"
        currentDest?.hasRoute(MonthReportRoute::class) == true -> "Month Report"
        currentDest?.hasRoute(ReviewRoute::class) == true -> "Review"
        else -> null
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Zinc950)) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Zinc950,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Zinc950,
                            titleContentColor = Zinc100
                        ),
                        navigationIcon = {
                            if (!isTopLevel) {
                                IconButton(
                                    onClick = { navController.popBackStack() },
                                    modifier = Modifier.testTag("top_bar_back_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Navigate back",
                                        tint = Zinc100
                                    )
                                }
                            }
                        },
                        title = {
                            if (secondaryTitle != null) {
                                Text(
                                    text = secondaryTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Zinc100
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Zinc100),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "F",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Zinc950
                                        )
                                    }
                                    Spacer(Modifier.width(9.dp))
                                    Text(
                                        text = "FinTrack",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Zinc100
                                    )
                                }
                            }
                        },
                        actions = {
                            if (currentDest?.hasRoute(QuickAddRoute::class) != true) {
                                IconButton(
                                    onClick = { navigateSecondary(QuickAddRoute) },
                                    modifier = Modifier.testTag("header_quick_add_button")
                                ) {
                                    Icon(
                                        Icons.Outlined.Bolt,
                                        contentDescription = "Quick Add",
                                        tint = Emerald400
                                    )
                                }
                            }
                        }
                    )
                    if (!isTopLevel) {
                        HorizontalDivider(color = GlassBorder)
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = GlassBorder)
                        NavigationBar(
                            containerColor = if (IsLightTheme) Zinc900 else Zinc950,
                            contentColor = Zinc100,
                            tonalElevation = 0.dp
                        ) {
                            val navColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Zinc100,
                                selectedTextColor = Zinc100,
                                indicatorColor = if (IsLightTheme) Zinc850 else Zinc800,
                                unselectedIconColor = Zinc500,
                                unselectedTextColor = Zinc500
                            )
                            NavigationBarItem(
                                selected = isOverview,
                                onClick = { navigateTopLevel(OverviewRoute) },
                                icon = {
                                    Icon(
                                        if (isOverview) Icons.Filled.Dashboard else Icons.Outlined.Dashboard,
                                        contentDescription = "Overview"
                                    )
                                },
                                label = { Text("Overview") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_tab_overview")
                            )
                            NavigationBarItem(
                                selected = isLedger,
                                onClick = { navigateTopLevel(LedgerRoute) },
                                icon = {
                                    Icon(
                                        if (isLedger) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong,
                                        contentDescription = "Ledger"
                                    )
                                },
                                label = { Text("Ledger") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_tab_ledger")
                            )
                            NavigationBarItem(
                                selected = isAnalytics,
                                onClick = { navigateTopLevel(AnalyticsRoute) },
                                icon = {
                                    Icon(
                                        if (isAnalytics) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                                        contentDescription = "Analytics"
                                    )
                                },
                                label = { Text("Analytics") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_tab_analytics")
                            )
                            NavigationBarItem(
                                selected = isDebts,
                                onClick = { navigateTopLevel(DebtsRoute) },
                                icon = {
                                    Icon(
                                        if (isDebts) Icons.Filled.AccountBalance else Icons.Outlined.AccountBalance,
                                        contentDescription = "Debts"
                                    )
                                },
                                label = { Text("Debts") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_tab_debts")
                            )
                            NavigationBarItem(
                                selected = !isTopLevel || showMoreSheet,
                                onClick = {
                                    openMoreToSettings = false
                                    showMoreSheet = true
                                },
                                icon = {
                                    Icon(
                                        if (!isTopLevel || showMoreSheet) Icons.Filled.MoreHoriz else Icons.Outlined.MoreHoriz,
                                        contentDescription = "More"
                                    )
                                },
                                label = { Text("More") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_tab_more")
                            )
                        }
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = Zinc850,
                        contentColor = Zinc100,
                        actionColor = Emerald400
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = Zinc100,
                        selectedTextColor = Zinc100,
                        indicatorColor = Zinc800,
                        unselectedIconColor = Zinc500,
                        unselectedTextColor = Zinc500
                    )
                    NavigationRail(
                        containerColor = Zinc950,
                        contentColor = Zinc100
                    ) {
                        NavigationRailItem(
                            selected = isOverview,
                            onClick = { navigateTopLevel(OverviewRoute) },
                            icon = { Icon(if (isOverview) Icons.Filled.Dashboard else Icons.Outlined.Dashboard, "Overview") },
                            label = { Text("Overview") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = isLedger,
                            onClick = { navigateTopLevel(LedgerRoute) },
                            icon = { Icon(if (isLedger) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong, "Ledger") },
                            label = { Text("Ledger") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = isAnalytics,
                            onClick = { navigateTopLevel(AnalyticsRoute) },
                            icon = { Icon(if (isAnalytics) Icons.Filled.BarChart else Icons.Outlined.BarChart, "Analytics") },
                            label = { Text("Analytics") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = isDebts,
                            onClick = { navigateTopLevel(DebtsRoute) },
                            icon = { Icon(if (isDebts) Icons.Filled.AccountBalance else Icons.Outlined.AccountBalance, "Debts") },
                            label = { Text("Debts") },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = !isTopLevel || showMoreSheet,
                            onClick = {
                                openMoreToSettings = false
                                showMoreSheet = true
                            },
                            icon = { Icon(Icons.Outlined.MoreHoriz, "More") },
                            label = { Text("More") },
                            colors = railColors
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = OverviewRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable<OverviewRoute> {
                            DashboardScreen(
                                uiState = uiState,
                                connectionState = connectionState,
                                advisorState = advisorState,
                                viewModel = viewModel,
                                onOpenAddTransaction = { tx ->
                                    editingTx = tx
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                },
                                onNavigateToReports = {
                                    openAnalyticsSpendingTab = false
                                    openAnalyticsBudgetsTab = true
                                    navigateTopLevel(AnalyticsRoute)
                                },
                                onNavigateToSpendingBreakdown = {
                                    openAnalyticsBudgetsTab = false
                                    openAnalyticsSpendingTab = true
                                    navigateTopLevel(AnalyticsRoute)
                                },
                                onNavigateToSavings = { navigateSecondary(SavingsRoute) },
                                onNavigateToCards = { navigateSecondary(CreditCardsRoute) },
                                onNavigateToDebts = { navigateTopLevel(DebtsRoute) },
                                onNavigateToAdvisor = { navigateSecondary(AdvisorRoute) },
                                onNavigateToSubscriptions = { navigateSecondary(SubscriptionsRoute) },
                                onNavigateToNetWorth = { navigateSecondary(NetWorthRoute) },
                                onNavigateToCalendar = { navigateSecondary(CalendarRoute) },
                                onOpenBackendLogin = { viewModel.openBackendLogin() },
                                onRequestNotificationPermission = { requestNotificationPermission() },
                                pendingPaymentPrompts = paymentPromptState.pendingItems,
                                onRecordPaymentPrompt = { prompt ->
                                    editingTx = null
                                    recordingPrompt = prompt
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                },
                                onIgnorePaymentPrompt = { promptId -> viewModel.ignorePaymentPrompt(promptId) },
                                onIgnoreAllPaymentPrompts = { viewModel.ignoreAllPaymentPrompts() }
                            )
                        }
                        composable<LedgerRoute> {
                            LedgerScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onOpenAddTransaction = { tx ->
                                    editingTx = tx
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                },
                                onOpenReceiptScanner = { navigateSecondary(ReceiptScannerRoute) },
                                onOpenTrash = { navigateSecondary(TrashRoute) },
                                onOpenReview = { navigateSecondary(ReviewRoute) },
                                onNavigateToBudgets = {
                                    openAnalyticsSpendingTab = false
                                    openAnalyticsBudgetsTab = true
                                    navigateTopLevel(AnalyticsRoute)
                                },
                                onRequestNotificationPermission = { requestNotificationPermission() }
                            )
                        }
                        composable<AnalyticsRoute> {
                            ReportsScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                openBudgetsTabRequested = openAnalyticsBudgetsTab,
                                onConsumedBudgetsTabRequest = { openAnalyticsBudgetsTab = false },
                                openSpendingTabRequested = openAnalyticsSpendingTab,
                                onConsumedSpendingTabRequest = { openAnalyticsSpendingTab = false },
                                onOpenAddTransaction = { tx ->
                                    editingTx = tx
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                },
                                onNavigateToNetWorth = { navigateSecondary(NetWorthRoute) },
                                onRequestNotificationPermission = { requestNotificationPermission() }
                            )
                        }
                        composable<DebtsRoute> {
                            DebtsScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<QuickAddRoute> {
                            QuickAddScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<SavingsRoute> {
                            SavingsScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<CreditCardsRoute> {
                            CreditCardsScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<SubscriptionsRoute> {
                            SubscriptionsScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onAddRecurringExpense = {
                                    editingTx = null
                                    defaultTxRecurrence = Recurrence.MONTHLY
                                    showTxDialog = true
                                },
                                onRequestNotificationPermission = { requestNotificationPermission() }
                            )
                        }
                        composable<RulesRoute> {
                            RulesScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<TrashRoute> {
                            TrashScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<AdvisorRoute> {
                            AskFinTrackScreen(
                                connectionState = connectionState,
                                advisorState = advisorState,
                                aiUsage = uiState.aiUsage,
                                onRefreshAiUsage = { viewModel.refreshAiUsage() },
                                onSendMessage = { viewModel.sendAdvisorMessage(it) },
                                onClearChat = { viewModel.clearAdvisorChat() },
                                onOpenLogin = { viewModel.openBackendLogin() }
                            )
                        }
                        composable<ReceiptScannerRoute> {
                            ReceiptScannerScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onSavedToLedger = { navController.popBackStack() }
                            )
                        }
                        composable<NetWorthRoute> {
                            NetWorthScreen(
                                uiState = uiState,
                                viewModel = viewModel
                            )
                        }
                        composable<CalendarRoute> {
                            CashFlowCalendarScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onOpenAddTransaction = { tx ->
                                    editingTx = tx
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                }
                            )
                        }
                        composable<MonthReportRoute> {
                            MonthReportScreen(
                                uiState = uiState,
                                connectionState = connectionState,
                                viewModel = viewModel,
                                onOpenLogin = { viewModel.openBackendLogin() }
                            )
                        }
                        composable<ReviewRoute> {
                            ReviewQueueScreen(
                                uiState = uiState,
                                viewModel = viewModel,
                                onOpenEditTransaction = { tx ->
                                    editingTx = tx
                                    defaultTxRecurrence = Recurrence.NONE
                                    showTxDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showMoreSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val isConnected = connectionState.authMode == AuthMode.CONNECTED
            val primaryTiles = listOf(
                MoreTileEntry(CalendarRoute, "Calendar", Icons.Outlined.CalendarMonth, Emerald400, uiState.upcomingBills.size, "cash-flow_calendar"),
                MoreTileEntry(NetWorthRoute, "Net Worth", Icons.AutoMirrored.Outlined.TrendingUp, Sky400, uiState.snapshot.settings.investmentAccounts.size, "net_worth_&_investments"),
                MoreTileEntry(SavingsRoute, "Savings", Icons.Outlined.Savings, Emerald400, 0, "savings_goals"),
                MoreTileEntry(CreditCardsRoute, "Cards", Icons.Outlined.CreditCard, Violet400, 0, "credit_cards"),
                MoreTileEntry(SubscriptionsRoute, "Subscriptions", Icons.Outlined.Repeat, Amber400, BillReminderEngine.repeatingBillsDueCount(uiState.paymentReminders), "subscriptions"),
                MoreTileEntry(AdvisorRoute, "Ask AI", Icons.Outlined.AutoAwesome, Emerald400, 0, "ask_fintrack_ai")
            )
            val utilityTiles = buildList {
                if (isConnected) {
                    add(
                        MoreTileEntry(
                            route = ReviewRoute,
                            label = "Review",
                            icon = Icons.Outlined.FactCheck,
                            accent = if (uiState.reviewCount > 0) Amber400 else Emerald400,
                            badgeCount = uiState.reviewCount,
                            testTagKey = "review",
                            explicitTestTag = "more_tile_review"
                        )
                    )
                }
                add(MoreTileEntry(MonthReportRoute, "Month report", Icons.Outlined.Assessment, Emerald400, 0, "month_report"))
                add(MoreTileEntry(RulesRoute, "Rules", Icons.Outlined.AutoFixHigh, Violet400, 0, "rules"))
                add(MoreTileEntry(TrashRoute, "Trash", Icons.Outlined.DeleteOutline, if (uiState.trashedTransactions.isNotEmpty()) Rose400 else Zinc400, uiState.trashedTransactions.size, "trash"))
            }
            ModalBottomSheet(
                onDismissRequest = {
                    showMoreSheet = false
                    openMoreToSettings = false
                },
                sheetState = sheetState,
                containerColor = Zinc950,
                contentColor = Zinc100
            ) {
                MoreMenuSheetContent(
                    primaryTiles = primaryTiles,
                    utilityTiles = utilityTiles,
                    selectedTheme = uiState.snapshot.settings.appTheme,
                    initialTabSettings = openMoreToSettings,
                    biometricLockState = biometricLockState,
                    connectionState = connectionState,
                    forecastBuffer = uiState.snapshot.settings.forecastBuffer,
                    forecastEstimateIncome = uiState.forecastEstimateIncome,
                    debtInterestEnabled = uiState.snapshot.settings.debtInterestEnabled,
                    aiUsage = uiState.aiUsage,
                    payTitle = uiState.payTitle,
                    payIncomeNames = uiState.payIncomeNames,
                    expectedPayAmount = uiState.snapshot.settings.expectedPayAmount,
                    expectedPayCadence = uiState.snapshot.settings.expectedPayCadence,
                    expectedPayNextDate = uiState.snapshot.settings.expectedPayNextDate,
                    usesRealPaycheques = SettingsStatus.usesRealPaycheques(uiState.forecast),
                    onUpdateForecastBuffer = { buffer -> viewModel.updateForecastBuffer(buffer) },
                    onUpdateExpectedPay = { amount, cadence, nextDate ->
                        viewModel.updateExpectedPay(amount, cadence, nextDate)
                    },
                    onToggleForecastEstimateIncome = { enabled -> viewModel.setForecastEstimateIncome(enabled) },
                    onToggleDebtInterest = { enabled -> viewModel.toggleDebtInterest(enabled) },
                    onSelectPayTitle = { title -> viewModel.setPayTitle(title) },
                    onSaveAiDailyCap = { cap -> viewModel.setAiDailyCap(cap) },
                    onSelectTheme = { preset -> viewModel.setAppTheme(preset) },
                    onNavigate = { navigateSecondary(it) },
                    onToggleBiometricLock = { wantEnabled ->
                        if (!wantEnabled && biometricLockState.availability == BiometricAvailability.READY) {
                            val activity = fragmentActivity ?: return@MoreMenuSheetContent
                            BiometricAuthManager.authenticate(
                                activity = activity,
                                title = "Disable Biometric Lock",
                                subtitle = "Confirm your identity to turn off startup lock",
                                onSuccess = { viewModel.setBiometricLockEnabled(false) },
                                onError = { _, _ -> Unit }
                            )
                        } else {
                            viewModel.setBiometricLockEnabled(wantEnabled)
                        }
                    },
                    onSelectRelockTimeout = { sec -> viewModel.setRelockTimeoutSeconds(sec) },
                    onLockNow = {
                        showMoreSheet = false
                        viewModel.lockAppNow()
                    },
                    onOpenDeviceSecuritySettings = {
                        showMoreSheet = false
                        openDeviceSecuritySettings()
                    },
                    onSyncNow = {
                        showMoreSheet = false
                        viewModel.syncFromBackend()
                    },
                    onSignOut = {
                        showMoreSheet = false
                        if (uiState.pendingSyncQueue.isNotEmpty()) {
                            pendingSignOutMode = "local"
                        } else {
                            viewModel.signOut()
                        }
                    },
                    onSignOutAllDevices = {
                        showMoreSheet = false
                        if (uiState.pendingSyncQueue.isNotEmpty()) {
                            pendingSignOutMode = "all"
                        } else {
                            viewModel.signOutAllDevices()
                        }
                    },
                    onOpenBackendLogin = {
                        showMoreSheet = false
                        viewModel.openBackendLogin()
                    },
                    paymentPromptsEnabled = paymentPromptState.enabled,
                    notificationAccessEnabled = notificationAccessEnabled,
                    hasNotificationPermission = uiState.hasNotificationPermission,
                    paymentPromptPackages = paymentPromptState.enabledPackages,
                    observedPaymentPromptApps = paymentPromptState.observedApps,
                    pendingPaymentPromptCount = paymentPromptState.pendingItems.size,
                    onTogglePaymentPrompts = { enabled ->
                        if (enabled && !uiState.hasNotificationPermission) {
                            requestNotificationPermission()
                        }
                        viewModel.setPaymentPromptsEnabled(enabled)
                    },
                    onOpenNotificationAccessSettings = { openNotificationAccessSettings() },
                    onOpenAppInfoSettings = { openAppInfoSettings() },
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onTogglePaymentPromptPackage = { pkg, enabled ->
                        viewModel.setPaymentPromptPackageEnabled(pkg, enabled)
                    },
                    onAddPaymentPromptPackage = { pkg -> viewModel.addPaymentPromptPackage(pkg) },
                    onClearDisabledObservedPaymentPromptApps = {
                        viewModel.clearDisabledObservedPaymentPromptApps()
                    },
                    onSendTestPaymentPrompt = {
                        if (!uiState.hasNotificationPermission) {
                            requestNotificationPermission()
                        }
                        viewModel.sendTestPaymentPrompt()
                    },
                    onPastePaymentAlert = { text ->
                        showMoreSheet = false
                        val prompt = viewModel.ingestSharedOrPastedPaymentAlert(text)
                        if (prompt != null) {
                            editingTx = null
                            recordingPrompt = prompt
                            defaultTxRecurrence = Recurrence.NONE
                            showTxDialog = true
                        }
                    },
                    widgetHideAmounts = widgetHideAmounts,
                    onToggleWidgetHideAmounts = { enabled ->
                        viewModel.setWidgetHideAmounts(enabled)
                    },
                    widgetOverviewPreferences = widgetOverviewPreferences,
                    widgetBillOptions = remember(uiState.snapshot, widgetOverviewPreferences) {
                        WidgetSelectionEngine.availableBillOptions(
                            snapshot = uiState.snapshot,
                            pickedBillKeys = widgetOverviewPreferences.pickedBillKeys
                        )
                    },
                    widgetDebtOptions = remember(uiState.snapshot.debts) {
                        WidgetSelectionEngine.availableDebtOptions(uiState.snapshot)
                    },
                    widgetGoalOptions = remember(uiState.snapshot.savingsGoals) {
                        WidgetSelectionEngine.availableGoalOptions(uiState.snapshot)
                    },
                    onUpdateWidgetOverviewPreferences = { prefs ->
                        viewModel.updateWidgetOverviewPreferences(prefs)
                    },
                    morningSummaryEnabled = morningSummaryEnabled,
                    isLoadingMorningSummary = isLoadingMorningSummary,
                    onToggleMorningSummary = { enabled ->
                        if (enabled && !uiState.hasNotificationPermission) {
                            requestNotificationPermission()
                        }
                        viewModel.setMorningSummaryEnabled(enabled)
                    },
                    onShowTodaysMorningSummary = {
                        viewModel.fetchAndShowTodaysMorningSummary(
                            onOpened = {
                                showMoreSheet = false
                                openMoreToSettings = false
                            }
                        )
                    }
                )
            }
        }

        if (showTxDialog) {
            val activePrompt = recordingPrompt
            val promptContext = remember(activePrompt, uiState.snapshot.rules, uiState.snapshot.creditCards, paymentPromptState.cardMappings) {
                activePrompt?.let { viewModel.buildPaymentPromptEditorContext(it) }
            }
            TransactionEditorDialog(
                existing = editingTx,
                creditCards = uiState.snapshot.creditCards,
                debts = uiState.snapshot.debts,
                savingsGoals = uiState.snapshot.savingsGoals,
                payeeSuggestions = uiState.payeeSuggestions,
                defaultRecurrence = defaultTxRecurrence,
                paymentPromptContext = promptContext,
                existingTransactions = uiState.activeTransactions,
                onDismiss = {
                    showTxDialog = false
                    recordingPrompt = null
                },
                onSave = { form ->
                    if (activePrompt != null) {
                        viewModel.recordPaymentPrompt(activePrompt, form)
                        recordingPrompt = null
                    } else {
                        viewModel.saveTransaction(
                            existingId = form.existingId,
                            name = form.name,
                            amount = form.amount,
                            type = form.type,
                            category = form.category,
                            date = form.date,
                            accountId = form.accountId,
                            accountName = form.accountName,
                            accountType = form.accountType,
                            isPaid = form.isPaid,
                            recurrence = form.recurrence,
                            notes = form.notes,
                            tags = form.tags,
                            toAccountId = form.toAccountId,
                            toAccountName = form.toAccountName,
                            updateDestination = true,
                            applyToBalance = form.applyToBalance,
                            alreadyInCardBalance = form.alreadyInCardBalance,
                            isTaxExclusive = form.isTaxExclusive,
                            taxRate = form.taxRate,
                            baseAmount = form.baseAmount,
                            updateTax = true
                        )
                    }
                }
            )
        }

        pendingEditSeriesConfirm?.let { confirm ->
            val billWord = if (confirm.removedUpcomingCount == 1) "bill" else "bills"
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingEditSeries() },
                containerColor = Zinc900,
                titleContentColor = Zinc100,
                title = { Text("End repeating series?", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        text = "This ends the \"${confirm.title}\" series and removes ${confirm.removedUpcomingCount} upcoming $billWord (${FormatUtils.formatCurrency(confirm.removedUpcomingTotal)}).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc300
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.confirmPendingEditSeries() },
                        modifier = Modifier.testTag("confirm_end_series_edit_button")
                    ) {
                        Text("Confirm", color = Rose400)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissPendingEditSeries() }) {
                        Text("Cancel", color = Zinc400)
                    }
                }
            )
        }

        pendingPayFromFundConfirm?.let { pending ->
            val billAmount = pending.transaction.amount
            val fromFund = minOf(billAmount, pending.goalSaved)
            val shortfall = (billAmount - fromFund).coerceAtLeast(0.0)
            val detailText = if (shortfall > 0.004) {
                "\"${pending.goalName}\" has ${FormatUtils.formatCurrency(pending.goalSaved)} saved for \"${pending.transaction.name}\" (${FormatUtils.formatCurrency(billAmount)}). Paying from the fund uses ${FormatUtils.formatCurrency(fromFund)} from the fund and ${FormatUtils.formatCurrency(shortfall)} from Checking."
            } else {
                "\"${pending.goalName}\" has ${FormatUtils.formatCurrency(pending.goalSaved)} saved for \"${pending.transaction.name}\" (${FormatUtils.formatCurrency(billAmount)}). Use this savings fund to pay it?"
            }
            AlertDialog(
                onDismissRequest = { viewModel.dismissPendingPayFromFund() },
                containerColor = Zinc900,
                titleContentColor = Zinc100,
                title = { Text("Pay from savings fund?", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc300
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.confirmPayFromFund(useFund = true) },
                        modifier = Modifier.testTag("confirm_pay_from_fund_button")
                    ) {
                        Text("Pay from fund", color = Emerald400)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.confirmPayFromFund(useFund = false) },
                        modifier = Modifier.testTag("pay_from_checking_instead_button")
                    ) {
                        Text("Pay from checking", color = Zinc400)
                    }
                }
            )
        }

        pendingSignOutMode?.let { mode ->
            val count = uiState.pendingSyncQueue.size
            val warningText = if (count == 1) {
                "1 save hasn't synced yet. Signing out will clear queued offline saves on this device."
            } else {
                "$count saves haven't synced yet. Signing out will clear queued offline saves on this device."
            }
            AlertDialog(
                onDismissRequest = { pendingSignOutMode = null },
                containerColor = Zinc900,
                titleContentColor = Zinc100,
                title = { Text("Unsynced saves", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        text = warningText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc300
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingSignOutMode = null
                            if (mode == "all") viewModel.signOutAllDevices() else viewModel.signOut()
                        },
                        modifier = Modifier.testTag("confirm_sign_out_anyway_button")
                    ) {
                        Text("Sign out anyway", color = Rose400)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingSignOutMode = null }) {
                        Text("Cancel", color = Zinc400)
                    }
                }
            )
        }

        morningSummarySheet?.let { summary ->
            MorningSummaryBottomSheet(
                summary = summary,
                onDismiss = { viewModel.dismissMorningSummarySheet() }
            )
        }
    }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
