package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.Repeat
import com.example.R
import com.example.data.model.Transaction
import com.example.data.remote.SubscriptionSuggestion
import com.example.domain.FormatUtils
import com.example.domain.OverviewMonth
import com.example.domain.OverviewMonthMetrics
import com.example.domain.OverviewMonthRelation
import com.example.domain.OverviewSummary
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.AnimatedMonthLabel
import com.example.ui.components.CashFlowForecastChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ExpenseCategoryBreakdownCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.Violet400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AdvisorUiState
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

@Composable
fun DashboardScreen(
    uiState: FinTrackUiState,
    connectionState: BackendConnectionState,
    advisorState: AdvisorUiState,
    viewModel: FinTrackViewModel,
    onOpenAddTransaction: (Transaction?) -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToSpendingBreakdown: () -> Unit,
    onNavigateToSavings: () -> Unit,
    onNavigateToCards: () -> Unit,
    onNavigateToDebts: () -> Unit,
    onNavigateToAdvisor: () -> Unit,
    onNavigateToSubscriptions: () -> Unit,
    onNavigateToNetWorth: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onOpenBackendLogin: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    pendingPaymentPrompts: List<com.example.data.PendingPaymentPrompt> = emptyList(),
    onRecordPaymentPrompt: (com.example.data.PendingPaymentPrompt) -> Unit = {},
    onIgnorePaymentPrompt: (String) -> Unit = {},
    onIgnoreAllPaymentPrompts: () -> Unit = {}
) {
    DashboardScreenContent(
        uiState = uiState,
        connectionState = connectionState,
        advisorState = advisorState,
        onPrevMonth = { viewModel.prevMonth() },
        onNextMonth = { viewModel.nextMonth() },
        onResetToCurrentMonth = { viewModel.resetToCurrentMonth() },
        onSyncFromBackend = { viewModel.syncFromBackend() },
        onLoadSampleWorkspace = { viewModel.loadSampleWorkspace() },
        onMarkTransactionPaid = { viewModel.markTransactionPaid(it) },
        onAcceptSubscriptionSuggestion = { viewModel.acceptSubscriptionSuggestion(it) },
        onDismissSubscriptionSuggestion = { viewModel.dismissSubscriptionSuggestion(it) },
        onLoadFinancialAdvice = { force -> viewModel.loadFinancialAdvice(force = force) },
        onSyncCheckingBalance = { viewModel.syncCheckingBalance(it) },
        onUpdateForecastBuffer = { viewModel.updateForecastBuffer(it) },
        onSendPendingQueueNow = { viewModel.sendPendingQueueNow() },
        onDiscardPendingQueueItem = { viewModel.discardPendingQueueItem(it) },
        onOpenAddTransaction = onOpenAddTransaction,
        onNavigateToReports = onNavigateToReports,
        onNavigateToSpendingBreakdown = onNavigateToSpendingBreakdown,
        onNavigateToSavings = onNavigateToSavings,
        onNavigateToCards = onNavigateToCards,
        onNavigateToDebts = onNavigateToDebts,
        onNavigateToAdvisor = onNavigateToAdvisor,
        onNavigateToSubscriptions = onNavigateToSubscriptions,
        onNavigateToNetWorth = onNavigateToNetWorth,
        onNavigateToCalendar = onNavigateToCalendar,
        onOpenBackendLogin = onOpenBackendLogin,
        pendingPaymentPrompts = pendingPaymentPrompts,
        onRecordPaymentPrompt = onRecordPaymentPrompt,
        onIgnorePaymentPrompt = onIgnorePaymentPrompt,
        onIgnoreAllPaymentPrompts = onIgnoreAllPaymentPrompts
    )
}

@Composable
internal fun DashboardScreenContent(
    uiState: FinTrackUiState,
    connectionState: BackendConnectionState,
    advisorState: AdvisorUiState = AdvisorUiState(),
    today: java.time.LocalDate = FormatUtils.torontoToday(),
    onPrevMonth: () -> Unit = {},
    onNextMonth: () -> Unit = {},
    onResetToCurrentMonth: () -> Unit = {},
    onSyncFromBackend: () -> Unit = {},
    onLoadSampleWorkspace: () -> Unit = {},
    onMarkTransactionPaid: (String) -> Unit = {},
    onAcceptSubscriptionSuggestion: (SubscriptionSuggestion) -> Unit = {},
    onDismissSubscriptionSuggestion: (SubscriptionSuggestion) -> Unit = {},
    onLoadFinancialAdvice: (Boolean) -> Unit = {},
    onSyncCheckingBalance: (Double) -> Unit = {},
    onUpdateForecastBuffer: (Double) -> Unit = {},
    onSendPendingQueueNow: () -> Unit = {},
    onDiscardPendingQueueItem: (String) -> Unit = {},
    onOpenAddTransaction: (Transaction?) -> Unit = {},
    onNavigateToReports: () -> Unit = {},
    onNavigateToSpendingBreakdown: () -> Unit = {},
    onNavigateToSavings: () -> Unit = {},
    onNavigateToCards: () -> Unit = {},
    onNavigateToDebts: () -> Unit = {},
    onNavigateToAdvisor: () -> Unit = {},
    onNavigateToSubscriptions: () -> Unit = {},
    onNavigateToNetWorth: () -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    onOpenBackendLogin: () -> Unit = {},
    pendingPaymentPrompts: List<com.example.data.PendingPaymentPrompt> = emptyList(),
    onRecordPaymentPrompt: (com.example.data.PendingPaymentPrompt) -> Unit = {},
    onIgnorePaymentPrompt: (String) -> Unit = {},
    onIgnoreAllPaymentPrompts: () -> Unit = {}
) {
    var showSyncChecking by remember { mutableStateOf(false) }
    var showEditBuffer by remember { mutableStateOf(false) }
    var showPendingQueueDialog by remember { mutableStateOf(false) }
    var discardConfirmItem by remember { mutableStateOf<com.example.data.PendingSyncItem?>(null) }

    val forecast = uiState.forecast
    val isCurrentMonth = OverviewMonth.isCurrentMonth(
        selectedMonth = uiState.selectedMonth,
        currentMonth = uiState.currentTorontoMonth
    )
    val otherMonthMetrics = if (!isCurrentMonth) {
        uiState.otherMonthMetrics ?: OverviewMonth.computeLocalMetrics(
            transactions = uiState.activeTransactions,
            selectedMonth = uiState.selectedMonth
        )
    } else {
        null
    }
    val hasAnyData = uiState.activeTransactions.isNotEmpty() ||
        uiState.snapshot.creditCards.isNotEmpty() ||
        uiState.snapshot.debts.isNotEmpty() ||
        uiState.snapshot.savingsGoals.isNotEmpty() ||
        uiState.snapshot.settings.investmentAccounts.isNotEmpty() ||
        uiState.checkingBalance != 0.0

    val isCurrentMonthNetBalanceLoading = connectionState.authMode == AuthMode.CONNECTED &&
        connectionState.isSyncing &&
        uiState.dashboardNetBalance == null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("overview_lazy_column"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Editorial Borderless Hero + Month Selector + Action Capsules
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Quiet Month Bar
                OverviewMonthBar(
                    selectedMonth = uiState.selectedMonth,
                    isCurrentMonth = isCurrentMonth,
                    onPrevMonth = onPrevMonth,
                    onNextMonth = onNextMonth,
                    onResetToCurrentMonth = onResetToCurrentMonth
                )

                // Sync & Alert Banners (only visible when active)
                AnimatedVisibility(
                    visible = connectionState.isSyncing,
                    enter = fadeIn(tween(180)) + expandVertically(),
                    exit = fadeOut(tween(160)) + shrinkVertically()
                ) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = Emerald400,
                        trackColor = GlassBorder
                    )
                }

                AnimatedVisibility(
                    visible = uiState.pendingSyncQueue.isNotEmpty(),
                    enter = fadeIn(tween(200)) + expandVertically(),
                    exit = fadeOut(tween(160)) + shrinkVertically()
                ) {
                    val count = uiState.pendingSyncQueue.size
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AmberSurface)
                            .border(1.dp, AmberBorder, RoundedCornerShape(14.dp))
                            .clickable { showPendingQueueDialog = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("dashboard_pending_sync_badge"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = Amber400,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "$count waiting to sync",
                                style = MaterialTheme.typography.titleSmall,
                                color = Amber400
                            )
                        }
                        Text(
                            text = if (uiState.isDrainingQueue) "Syncing…" else "View",
                            style = MaterialTheme.typography.labelLarge,
                            color = Amber400
                        )
                    }
                }

                AnimatedVisibility(
                    visible = connectionState.syncError != null,
                    enter = fadeIn(tween(200)) + expandVertically(),
                    exit = fadeOut(tween(160)) + shrinkVertically()
                ) {
                    connectionState.syncError?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(RoseSurface)
                                .border(1.dp, RoseBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onSyncFromBackend) {
                                Text("Retry", style = MaterialTheme.typography.labelMedium, color = Zinc100)
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = pendingPaymentPrompts.isNotEmpty(),
                    enter = fadeIn(tween(220)) + expandVertically(),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    if (pendingPaymentPrompts.isNotEmpty()) {
                        Box(modifier = Modifier.padding(top = 10.dp)) {
                            com.example.ui.components.PaymentPromptsOverviewCard(
                                prompts = pendingPaymentPrompts,
                                onRecord = onRecordPaymentPrompt,
                                onIgnore = onIgnorePaymentPrompt,
                                onIgnoreAll = onIgnoreAllPaymentPrompts
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Wealthsimple-style Borderless Hero (Safe to spend for current month; Net + Net balance for other months)
                OverviewHeroAndNetBalance(
                    selectedMonth = uiState.selectedMonth,
                    currentTorontoMonth = uiState.currentTorontoMonth,
                    forecast = forecast,
                    checkingBalance = uiState.checkingBalance,
                    today = today,
                    otherMonthMetrics = otherMonthMetrics
                )

                Spacer(Modifier.height(16.dp))

                // Clean Action Pill Row: Add / Calendar / Sync
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroPillAction(
                        label = "Add",
                        icon = Icons.Outlined.Add,
                        primary = true,
                        onClick = { onOpenAddTransaction(null) },
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("dashboard_add_transaction_button")
                    )
                    HeroPillAction(
                        label = stringResource(R.string.overview_action_calendar),
                        icon = Icons.Outlined.CalendarMonth,
                        primary = false,
                        onClick = onNavigateToCalendar,
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("dashboard_calendar_shortcut_card")
                    )
                    HeroPillAction(
                        label = "Sync",
                        icon = Icons.Outlined.Refresh,
                        primary = false,
                        onClick = { showSyncChecking = true },
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("sync_checking_button")
                    )
                }
            }
        }

        // First-launch onboarding card when workspace is completely empty
        if (!hasAnyData && !connectionState.isSyncing) {
            item {
                val isOffline = connectionState.authMode == AuthMode.OFFLINE_LOCAL
                EmptyStateCard(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    title = "Welcome to FinTrack",
                    description = if (isOffline) {
                        "You are in local offline mode. Add a transaction, load sample data, or sign in to sync with your FinTrack backend."
                    } else {
                        "Connected to your FinTrack backend. Add your first transaction or sync your checking balance to get started."
                    },
                    actionLabel = if (isOffline) "Sign In to Backend" else "Add Transaction",
                    onAction = { if (isOffline) onOpenBackendLogin() else onOpenAddTransaction(null) },
                    secondaryActionLabel = if (isOffline) "Load Sample" else null,
                    onSecondaryAction = if (isOffline) onLoadSampleWorkspace else null,
                    testTag = "empty_dashboard_add_button"
                )
            }
        }

        // Due by payday (right under the buttons)
        item {
            OverviewDueBillsCard(
                bills = uiState.upcomingBills,
                selectedMonth = uiState.selectedMonth,
                currentTorontoMonth = uiState.currentTorontoMonth,
                nextPaydayIso = forecast.nextPayday,
                today = today,
                onEditBill = { onOpenAddTransaction(it) },
                onMarkPaid = onMarkTransactionPaid
            )
        }

        // Current-month card (In / Out / Net + Net balance with previous month; current month only)
        if (isCurrentMonth) {
            item {
                StaggeredEntryContainer(index = 0) {
                    val cashFlowDisplay = resolveHomeMonthlyCashFlow(
                        isSignedIn = connectionState.authMode == AuthMode.CONNECTED,
                        selectedMonth = uiState.selectedMonth,
                        currentTorontoMonth = uiState.currentTorontoMonth,
                        snapshot = uiState.snapshot,
                        localMonthIncome = uiState.monthIncome,
                        localMonthExpenses = uiState.monthExpenses
                    )
                    OverviewCurrentMonthCard(
                        selectedMonth = uiState.selectedMonth,
                        cashFlow = cashFlowDisplay,
                        netBalance = uiState.dashboardNetBalance,
                        isNetBalanceLoading = isCurrentMonthNetBalanceLoading
                    )
                }
            }
        }

        // Unified "Accounts" List Card
        item {
            StaggeredEntryContainer(index = 1) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Accounts")
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        val netWorthSub = if (uiState.totalInvestments > 0.0) {
                            "Invested ${FormatUtils.formatCurrency(uiState.totalInvestments, showCents = false)}"
                        } else {
                            "Checking ${FormatUtils.formatCurrency(uiState.checkingBalance, showCents = false)}"
                        }
                        AccountSummaryRow(
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            iconTint = Sky400,
                            title = "Net Worth",
                            subtitle = netWorthSub,
                            amount = uiState.netWorth,
                            amountColor = if (uiState.netWorth >= 0) Zinc100 else Rose400,
                            onClick = onNavigateToNetWorth,
                            testTag = "net_worth_kpi_card"
                        )
                        InsetRowDivider()
                        AccountSummaryRow(
                            icon = Icons.Outlined.Savings,
                            iconTint = Emerald400,
                            title = "Savings",
                            subtitle = OverviewSummary.countLabel(
                                uiState.snapshot.savingsGoals.size,
                                singular = "active goal",
                                plural = "active goals"
                            ),
                            amount = uiState.totalSavings,
                            amountColor = Emerald400,
                            onClick = onNavigateToSavings,
                            testTag = "savings_kpi_card"
                        )
                        InsetRowDivider()
                        AccountSummaryRow(
                            icon = Icons.Outlined.CreditCard,
                            iconTint = Violet400,
                            title = "Credit Cards",
                            subtitle = OverviewSummary.countLabel(
                                uiState.snapshot.creditCards.size,
                                singular = "card",
                                plural = "cards"
                            ),
                            amount = uiState.totalCardBalances,
                            amountColor = Zinc100,
                            onClick = onNavigateToCards,
                            testTag = "cards_kpi_card"
                        )
                        InsetRowDivider()
                        val activeDebtCount = uiState.snapshot.debts.count { it.isActive && it.totalRemaining > 0.0 }
                        AccountSummaryRow(
                            icon = Icons.Outlined.AccountBalance,
                            iconTint = Zinc400,
                            title = "Active Debt",
                            subtitle = OverviewSummary.countLabel(
                                activeDebtCount,
                                singular = "account",
                                plural = "accounts"
                            ),
                            amount = uiState.totalActiveDebt,
                            amountColor = Zinc100,
                            onClick = onNavigateToDebts,
                            testTag = "debt_kpi_card"
                        )
                    }
                }
            }
        }

        // Subscription Suggestions (when signed in)
        if (connectionState.authMode == AuthMode.CONNECTED && uiState.subscriptionSuggestions.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Make this a subscription?")
                    uiState.subscriptionSuggestions.forEach { suggestion ->
                        SubscriptionSuggestionCard(
                            suggestion = suggestion,
                            onAccept = { onAcceptSubscriptionSuggestion(suggestion) },
                            onDismiss = { onDismissSubscriptionSuggestion(suggestion) }
                        )
                    }
                }
            }
        }

        // Spending and budgets (combined category chart + budget limits)
        item {
            StaggeredEntryContainer(index = 2) {
                ExpenseCategoryBreakdownCard(
                    items = uiState.spendingByCategory,
                    totalExpenses = uiState.monthExpenses,
                    monthLabel = FormatUtils.formatYearMonthShort(uiState.selectedMonth),
                    warningThresholdPercent = uiState.budgetWarningThresholdPercent,
                    compact = true,
                    title = stringResource(R.string.label_spending_and_budgets),
                    onEditTransaction = { onOpenAddTransaction(it) },
                    onAddExpense = { onOpenAddTransaction(null) },
                    onOpenFullBreakdown = onNavigateToSpendingBreakdown
                )
            }
        }

        // 60-Day Cash Flow Forecast Chart (tapping chart opens Calendar)
        item {
            StaggeredEntryContainer(index = 3) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "60-day forecast",
                        actionLabel = "Buffer ${FormatUtils.formatCurrency(forecast.buffer, showCents = false)}",
                        onAction = { showEditBuffer = true },
                        actionTestTag = "edit_buffer_button"
                    )
                    GlassPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onNavigateToCalendar)
                            .testTag("dashboard_forecast_chart_card")
                    ) {
                        CashFlowForecastChart(
                            days = forecast.days,
                            buffer = forecast.buffer,
                            isLow = forecast.isLow
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Today", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                            Text("+30d", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                            Text("+60d", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                        }
                        if (forecast.isLocalFallbackWhileSignedIn) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Estimated on this phone",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber400
                            )
                        }
                    }
                }
            }
        }

        // Compact AI Insights Card (when connected)
        if (connectionState.authMode == AuthMode.CONNECTED) {
            item {
                val advice = advisorState.financialAdvice
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "AI Strategy",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Zinc100
                                )
                                uiState.aiUsage?.let { usage ->
                                    Text(
                                        text = "AI usage: ${usage.formattedShort()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc500
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onLoadFinancialAdvice(advice != null) },
                                enabled = !advisorState.isLoadingAdvice,
                                modifier = Modifier.testTag("fetch_financial_advice_button")
                            ) {
                                if (advisorState.isLoadingAdvice) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = Emerald400
                                    )
                                } else {
                                    Text(
                                        text = if (advice == null) "Generate" else "Refresh",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Emerald400
                                    )
                                }
                            }
                            TextButton(
                                onClick = onNavigateToAdvisor,
                                modifier = Modifier.testTag("dashboard_open_advisor_button")
                            ) {
                                Text("Ask", style = MaterialTheme.typography.labelMedium, color = Zinc300)
                            }
                        }
                    }

                    when {
                        advisorState.adviceError != null -> {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = advisorState.adviceError,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400
                            )
                        }
                        advice != null -> {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = advice.headline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Zinc100
                            )
                            if (advice.bullets.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    advice.bullets.forEach { tip ->
                                        Text(
                                            text = "• $tip",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Zinc400
                                        )
                                    }
                                }
                            }
                        }
                        else -> {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap Generate for monthly insights or Ask to chat about your finances.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc500
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showSyncChecking) {
        AmountActionDialog(
            title = "Sync Checking Statement",
            subtitle = "Enter the balance your bank currently shows. FinTrack will record an adjustment for the difference.",
            confirmLabel = "Sync Balance",
            initialAmount = "%.2f".format(uiState.checkingBalance),
            allowZero = true,
            onDismiss = { showSyncChecking = false },
            onConfirm = onSyncCheckingBalance
        )
    }

    if (showEditBuffer) {
        AmountActionDialog(
            title = "Forecast Safety Buffer",
            subtitle = "Minimum Checking cushion kept out of your Safe to Spend amount.",
            confirmLabel = "Update Buffer",
            initialAmount = "%.0f".format(forecast.buffer),
            allowZero = true,
            onDismiss = { showEditBuffer = false },
            onConfirm = onUpdateForecastBuffer
        )
    }

    if (showPendingQueueDialog) {
        if (uiState.pendingSyncQueue.isEmpty()) {
            showPendingQueueDialog = false
        } else {
            AlertDialog(
                onDismissRequest = { showPendingQueueDialog = false },
                containerColor = Zinc900,
                titleContentColor = Zinc100,
                title = {
                    Text(
                        text = "${uiState.pendingSyncQueue.size} waiting to sync",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "These saves are queued on this device and will send automatically when you're back online.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc400
                        )
                        uiState.pendingSyncQueue.forEachIndexed { idx, item ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Zinc100,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (item.kind == "income") "Income" else "Expense",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Zinc500
                                        )
                                    }
                                    MoneyText(
                                        text = if (item.kind == "income") {
                                            "+${FormatUtils.formatCurrency(item.amount)}"
                                        } else {
                                            "-${FormatUtils.formatCurrency(item.amount)}"
                                        },
                                        color = if (item.kind == "income") Emerald400 else Zinc100,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        enabled = !uiState.isDrainingQueue,
                                        onClick = onSendPendingQueueNow
                                    ) {
                                        Text("Send now", color = Emerald400)
                                    }
                                    TextButton(
                                        enabled = !uiState.isDrainingQueue,
                                        onClick = { discardConfirmItem = item }
                                    ) {
                                        Text("Discard", color = Rose400)
                                    }
                                }
                            }
                            if (idx < uiState.pendingSyncQueue.lastIndex) {
                                HorizontalDivider(color = GlassBorder)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !uiState.isDrainingQueue,
                        onClick = onSendPendingQueueNow
                    ) {
                        Text(if (uiState.isDrainingQueue) "Syncing…" else "Send now", color = Emerald400)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPendingQueueDialog = false }) {
                        Text("Close", color = Zinc400)
                    }
                }
            )
        }
    }

    discardConfirmItem?.let { item ->
        AlertDialog(
            onDismissRequest = { discardConfirmItem = null },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Discard queued save?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Remove \"${item.label}\" (${FormatUtils.formatCurrency(item.amount)}) from this device without sending it to the server?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc300
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDiscardPendingQueueItem(item.clientRef)
                        discardConfirmItem = null
                    }
                ) {
                    Text("Discard", color = Rose400)
                }
            },
            dismissButton = {
                TextButton(onClick = { discardConfirmItem = null }) {
                    Text("Cancel", color = Zinc400)
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Zinc100
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Emerald400
                )
            }
        }
    }
}

@Composable
private fun HeroPillAction(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (primary) Zinc100 else Zinc900
    val fg = if (primary) Zinc950 else Zinc100
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(999.dp))
            .then(if (!primary) Modifier.border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp)) else Modifier)
            .clickable { onClick() },
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AccountSummaryRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    amount: Double,
    amountColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Zinc850),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Zinc100
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AnimatedCurrencyText(
            amount = amount,
            showCents = false,
            color = amountColor,
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = Zinc500,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun InsetRowDivider() {
    HorizontalDivider(
        color = GlassBorder,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
internal fun OverviewDueBillsCard(
    bills: List<Transaction>,
    selectedMonth: java.time.YearMonth,
    currentTorontoMonth: java.time.YearMonth,
    nextPaydayIso: String?,
    today: java.time.LocalDate = FormatUtils.torontoToday(),
    onEditBill: (Transaction) -> Unit,
    onMarkPaid: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isCurrentMonth = OverviewMonth.isCurrentMonth(selectedMonth, currentTorontoMonth)
    val model = remember(bills, selectedMonth, currentTorontoMonth, nextPaydayIso, today) {
        OverviewSummary.buildDueBillsSection(
            bills = bills,
            selectedMonth = selectedMonth,
            currentMonth = currentTorontoMonth,
            nextPaydayIso = nextPaydayIso,
            today = today
        )
    }
    val sectionTitle = when {
        !isCurrentMonth -> stringResource(
            R.string.overview_bills_in_month,
            OverviewMonth.monthDisplayName(selectedMonth)
        )
        OverviewSummary.hasKnownPayday(nextPaydayIso, today) -> stringResource(R.string.overview_due_by_payday)
        else -> stringResource(R.string.overview_due_next_14_days)
    }
    var expanded by remember(selectedMonth) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(title = sectionTitle)
        if (bills.isEmpty()) {
            GlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overview_due_bills_card"),
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Outlined.EventAvailable,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(20.dp)
                    )
                    val emptyBillsCopy = if (isCurrentMonth) {
                        stringResource(R.string.overview_all_bills_paid_this_month)
                    } else {
                        stringResource(
                            R.string.overview_no_unpaid_bills_in_month,
                            OverviewMonth.monthDisplayName(selectedMonth)
                        )
                    }
                    Text(
                        text = emptyBillsCopy,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc400,
                        modifier = Modifier.testTag("overview_upcoming_bills_empty")
                    )
                }
            }
        } else {
            GlassPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("overview_due_bills_card"),
                contentPadding = PaddingValues(0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AutoFitSingleLineMoneyText(
                            text = FormatUtils.formatCurrency(model.totalAmount),
                            color = Zinc100,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            minFontSizeSp = 15f,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("due_bills_total_amount")
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = model.countLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc400,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.testTag("due_bills_count_label")
                        )
                    }
                    if (model.accountSplitLine.isNotBlank()) {
                        Text(
                            text = model.accountSplitLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc400,
                            modifier = Modifier.testTag("due_bills_account_split")
                        )
                    }
                }

                HorizontalDivider(color = GlassBorder)

                val visibleGroups = if (expanded) model.allGroups else model.collapsedGroups
                visibleGroups.forEach { group ->
                    val groupHeaderText = if (group.isOverdue) {
                        stringResource(R.string.overview_overdue)
                    } else {
                        group.header
                    }
                    Text(
                        text = groupHeaderText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (group.isOverdue) Rose400 else Zinc400,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                            .testTag("due_bill_group_${group.key}")
                    )
                    group.rows.forEachIndexed { rowIdx, rowModel ->
                        val bill = rowModel.transaction
                        val subtitle = listOfNotNull(rowModel.overdueDateLabel, rowModel.accountSubtitle)
                            .joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onEditBill(bill) }
                                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                .testTag("due_bill_row_${bill.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bill.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Zinc100,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (rowModel.isOverdue) Rose400 else Zinc500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            MoneyText(
                                text = FormatUtils.formatCurrency(bill.amount),
                                color = Zinc100,
                                style = MaterialTheme.typography.titleSmall
                            )
                            IconButton(
                                onClick = { onMarkPaid(bill.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mark_bill_paid_${bill.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = "Mark ${bill.name} paid",
                                    tint = Emerald400,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (rowIdx < group.rows.lastIndex) {
                            InsetRowDivider()
                        }
                    }
                }

                if (model.hiddenCount > 0) {
                    HorizontalDivider(color = GlassBorder)
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("due_bills_toggle_more_button")
                    ) {
                        Text(
                            text = if (expanded) {
                                stringResource(R.string.overview_show_less_bills)
                            } else {
                                stringResource(R.string.overview_show_more_bills, model.hiddenCount)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Emerald400
                        )
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
internal fun OverviewCurrentMonthCard(
    selectedMonth: java.time.YearMonth,
    cashFlow: HomeMonthlyCashFlowDisplay,
    netBalance: Double?,
    isNetBalanceLoading: Boolean,
    modifier: Modifier = Modifier
) {
    val monthTitle = OverviewMonth.monthDisplayName(selectedMonth)
    val previousMonthName = OverviewMonth.monthDisplayName(selectedMonth.minusMonths(1))
    val displayIncome = cashFlow.income
    val displayExpenses = cashFlow.expenses
    val displayNet = cashFlow.net
    val netBalanceNegative = netBalance != null && netBalance < -0.004
    val netBalanceDisplay = when {
        isNetBalanceLoading || netBalance == null -> "—"
        else -> FormatUtils.formatCurrency(netBalance)
    }
    val netBalanceColor = when {
        isNetBalanceLoading || netBalance == null -> Zinc400
        netBalanceNegative -> Rose400
        else -> Zinc100
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader(title = monthTitle)
        GlassPanel(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("overview_current_month_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overview_label_in),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                    Spacer(Modifier.height(4.dp))
                    val incomeText = if (displayIncome != null) {
                        "+${FormatUtils.formatCurrency(kotlin.math.abs(displayIncome), showCents = false)}"
                    } else {
                        "—"
                    }
                    AutoFitSingleLineMoneyText(
                        text = incomeText,
                        color = if (displayIncome != null) Emerald400 else Zinc400,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("dashboard_cashflow_income_value")
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.overview_label_out),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                    Spacer(Modifier.height(4.dp))
                    val expensesText = if (displayExpenses != null) {
                        "-${FormatUtils.formatCurrency(kotlin.math.abs(displayExpenses), showCents = false)}"
                    } else {
                        "—"
                    }
                    AutoFitSingleLineMoneyText(
                        text = expensesText,
                        color = if (displayExpenses != null) Rose400 else Zinc400,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("dashboard_cashflow_expenses_value")
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = stringResource(R.string.overview_label_net),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                    Spacer(Modifier.height(4.dp))
                    val netText = if (displayNet != null) {
                        FormatUtils.formatSignedCurrency(displayNet, showCents = false)
                    } else {
                        "—"
                    }
                    AutoFitSingleLineMoneyText(
                        text = netText,
                        color = when {
                            displayNet == null -> Zinc400
                            displayNet < -0.004 -> Rose400
                            else -> Zinc100
                        },
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("dashboard_cashflow_net_value")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_net_balance_card"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.overview_net_balance_with_month, previousMonthName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_net_balance_caption")
                )
                AutoFitSingleLineMoneyText(
                    text = netBalanceDisplay,
                    color = netBalanceColor,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    minFontSizeSp = 13f,
                    modifier = Modifier.testTag("dashboard_net_balance_value")
                )
            }
        }
    }
}

@Composable
private fun AutoFitSingleLineMoneyText(
    text: String,
    color: Color,
    style: TextStyle,
    minFontSizeSp: Float = 11f,
    modifier: Modifier = Modifier
) {
    var fittedFontSize by remember(style.fontSize, text.length) { mutableStateOf(style.fontSize) }
    Text(
        text = text,
        color = color,
        style = style.copy(
            fontFamily = MonoFontFamily,
            fontSize = fittedFontSize
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fittedFontSize.value > minFontSizeSp) {
                fittedFontSize = (fittedFontSize.value * 0.9f).coerceAtLeast(minFontSizeSp).sp
            }
        },
        modifier = modifier
    )
}

@Composable
private fun SubscriptionSuggestionCard(
    suggestion: SubscriptionSuggestion,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EmeraldSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Repeat,
                    contentDescription = null,
                    tint = Emerald400,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = suggestion.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildString {
                    append(FormatUtils.formatCurrency(suggestion.amount))
                    append(" · ")
                    append(suggestion.recurrenceLabel)
                    suggestion.occurrences?.takeIf { it > 0 }?.let {
                        append(" · $it charges")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                suggestion.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_subscription_suggestion_${suggestion.id}")
            ) {
                Text("Dismiss", style = MaterialTheme.typography.labelMedium, color = Zinc400)
            }
            Spacer(Modifier.width(4.dp))
            TextButton(
                onClick = onAccept,
                modifier = Modifier.testTag("accept_subscription_suggestion_${suggestion.id}")
            ) {
                Text("Accept", style = MaterialTheme.typography.labelMedium, color = Emerald400)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverviewMonthBar(
    selectedMonth: java.time.YearMonth,
    isCurrentMonth: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetToCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrevMonth,
            modifier = Modifier.testTag("prev_month_button")
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = "Previous month",
                tint = Zinc400
            )
        }
        FlowRow(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(enabled = !isCurrentMonth) { onResetToCurrentMonth() }
                .testTag("overview_today_button")
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedMonthLabel(
                yearMonth = selectedMonth,
                labelProvider = { FormatUtils.formatYearMonthFull(it) },
                style = MaterialTheme.typography.titleMedium,
                color = Zinc100
            )
            if (!isCurrentMonth) {
                Text(
                    text = stringResource(R.string.overview_today_action),
                    style = MaterialTheme.typography.labelSmall,
                    color = Emerald400,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        IconButton(
            onClick = onNextMonth,
            modifier = Modifier.testTag("next_month_button")
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "Next month",
                tint = Zinc400
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverviewHeroAndNetBalance(
    selectedMonth: java.time.YearMonth,
    currentTorontoMonth: java.time.YearMonth,
    forecast: com.example.domain.CashForecast,
    checkingBalance: Double = 0.0,
    today: java.time.LocalDate = FormatUtils.torontoToday(),
    otherMonthMetrics: OverviewMonthMetrics?,
    modifier: Modifier = Modifier
) {
    val isCurrentMonth = OverviewMonth.isCurrentMonth(selectedMonth, currentTorontoMonth)
    Column(modifier = modifier.fillMaxWidth()) {
        if (isCurrentMonth) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Safe to spend",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400
                )
                if (forecast.isLow) {
                    Text(
                        text = "Below buffer",
                        style = MaterialTheme.typography.labelSmall,
                        color = Rose400,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(RoseSurface)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = forecast.nextPayday?.let { "until ${FormatUtils.formatShortDate(it)}" }
                            ?: "next 60 days",
                        style = MaterialTheme.typography.labelSmall,
                        color = Emerald400,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(EmeraldSurface)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            AutoFitAnimatedCurrencyText(
                amount = forecast.safeToSpend,
                color = if (forecast.isLow) Rose400 else Zinc100,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.testTag("safe_to_spend_value")
            )

            Spacer(Modifier.height(6.dp))

            val breakdownLine = remember(forecast, checkingBalance, today) {
                OverviewSummary.safeToSpendLine(
                    forecast = forecast,
                    checkingBalance = checkingBalance,
                    today = today
                )
            }
            Text(
                text = breakdownLine,
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("safe_to_spend_breakdown")
            )

            if (forecast.isLocalFallbackWhileSignedIn) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Estimated on this phone",
                    style = MaterialTheme.typography.labelSmall,
                    color = Amber400,
                    modifier = Modifier.testTag("forecast_local_fallback_note")
                )
            }
        } else {
            val metrics = otherMonthMetrics ?: OverviewMonthMetrics(
                income = 0.0,
                expenses = 0.0,
                net = 0.0,
                netBalance = 0.0,
                isFromServer = false
            )
            val relation = OverviewMonth.relation(selectedMonth, currentTorontoMonth)
            val pillText = when (relation) {
                OverviewMonthRelation.PAST -> stringResource(R.string.overview_pill_past_month)
                OverviewMonthRelation.FUTURE -> stringResource(R.string.overview_pill_planned)
                OverviewMonthRelation.CURRENT -> null
            }
            val pillBg = if (relation == OverviewMonthRelation.FUTURE) {
                Sky400.copy(alpha = 0.14f)
            } else {
                Zinc850
            }
            val pillColor = if (relation == OverviewMonthRelation.FUTURE) Sky400 else Zinc300

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = OverviewMonth.heroLabel(selectedMonth, currentTorontoMonth),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400,
                    modifier = Modifier.testTag("overview_month_hero_label")
                )
                if (pillText != null) {
                    Text(
                        text = pillText,
                        style = MaterialTheme.typography.labelSmall,
                        color = pillColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("overview_month_hero_pill")
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            AutoFitAnimatedCurrencyText(
                amount = metrics.net,
                color = if (OverviewMonth.isNegativeAmount(metrics.net)) Rose400 else Zinc100,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.testTag("overview_month_net_value")
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = OverviewMonth.heroCaption(metrics.income, metrics.expenses),
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("overview_month_hero_caption")
            )

            Spacer(Modifier.height(14.dp))

            DashboardNetBalanceSummary(
                netBalance = metrics.netBalance,
                isLoading = false,
                caption = OverviewMonth.netBalanceCaption(selectedMonth, currentTorontoMonth)
            )
        }
    }
}

@Composable
private fun AutoFitAnimatedCurrencyText(
    amount: Double,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val animated by animateFloatAsState(
        targetValue = amount.toFloat(),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "overview_month_net_roll"
    )
    val formatted = FormatUtils.formatCurrency(animated.toDouble(), showCents = true)
    var fittedFontSize by remember(style.fontSize, formatted.length) { mutableStateOf(style.fontSize) }
    Text(
        text = formatted,
        modifier = modifier,
        color = color,
        style = style.copy(
            fontFamily = MonoFontFamily,
            fontSize = fittedFontSize
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fittedFontSize.value > 18f) {
                fittedFontSize = (fittedFontSize.value * 0.9f).sp
            }
        }
    )
}

@Composable
internal fun DashboardNetBalanceSummary(
    netBalance: Double?,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
    caption: String = stringResource(R.string.caption_net_balance_formula)
) {
    val isNegative = netBalance != null && netBalance < -0.004
    val displayValue = when {
        isLoading || netBalance == null -> "—"
        else -> FormatUtils.formatCurrency(netBalance)
    }
    val valueColor = when {
        isLoading || netBalance == null -> Zinc400
        isNegative -> Rose400
        else -> Zinc100
    }
    val baseStyle = MaterialTheme.typography.titleLarge.copy(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.SemiBold
    )
    var fittedFontSize by remember(baseStyle.fontSize, displayValue.length) { mutableStateOf(baseStyle.fontSize) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Zinc900)
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("dashboard_net_balance_card"),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.label_net_balance),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = Zinc400
        )
        Text(
            text = displayValue,
            style = baseStyle.copy(fontSize = fittedFontSize),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { result ->
                if (result.didOverflowWidth && fittedFontSize.value > 14f) {
                    fittedFontSize = (fittedFontSize.value * 0.9f).sp
                }
            },
            modifier = Modifier.testTag("dashboard_net_balance_value")
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = Zinc500,
            modifier = Modifier.testTag("dashboard_net_balance_caption")
        )
    }
}

internal data class HomeMonthlyCashFlowDisplay(
    val income: Double?,
    val expenses: Double?,
    val net: Double?
)

internal fun resolveHomeMonthlyCashFlow(
    isSignedIn: Boolean,
    selectedMonth: java.time.YearMonth,
    currentTorontoMonth: java.time.YearMonth,
    snapshot: com.example.data.model.FinTrackSnapshot,
    localMonthIncome: Double,
    localMonthExpenses: Double
): HomeMonthlyCashFlowDisplay {
    val useServerTotals = isSignedIn && selectedMonth == currentTorontoMonth
    if (!useServerTotals) {
        return HomeMonthlyCashFlowDisplay(
            income = localMonthIncome,
            expenses = localMonthExpenses,
            net = localMonthIncome - localMonthExpenses
        )
    }
    val matchesCurrentMonth =
        snapshot.dashboardMonthSummaryMonth != null &&
            snapshot.dashboardMonthSummaryMonth == currentTorontoMonth.toString()
    val income = if (matchesCurrentMonth) {
        snapshot.dashboardMonthIncome?.takeIf { it.isFinite() }
    } else {
        null
    }
    val expenses = if (matchesCurrentMonth) {
        snapshot.dashboardMonthSpending?.takeIf { it.isFinite() }
    } else {
        null
    }
    val net = if (income != null && expenses != null) income - expenses else null
    return HomeMonthlyCashFlowDisplay(
        income = income,
        expenses = expenses,
        net = net
    )
}


