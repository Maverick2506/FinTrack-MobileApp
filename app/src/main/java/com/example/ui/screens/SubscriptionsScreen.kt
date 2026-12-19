package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CreditCard
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.domain.SubscriptionActionHelper
import com.example.domain.SubscriptionAnalyticsEngine
import com.example.domain.SubscriptionEditPlan
import com.example.ui.components.BillReminderSettingsCard
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthlySubscriptionCostCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.RenewalTimelineCard
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.components.TrackedSubscriptionCard
import com.example.ui.components.UpcomingRemindersBanner
import com.example.ui.theme.Amber300
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

private enum class SubscriptionsTab(val title: String) {
    TRACKER("Subscriptions"),
    ALERTS("Renewal Alerts")
}

private enum class SubscriptionFilter(val label: String) {
    ALL("All"),
    RENEWING_SOON("Renewing Soon"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    OTHER_CYCLES("Weekly / Bi-wk")
}

private enum class SubscriptionSort(val label: String) {
    NEXT_RENEWAL("Next Renewal"),
    HIGHEST_COST("Highest /mo")
}

private data class SubscriptionTemplate(
    val name: String,
    val amount: Double,
    val category: String,
    val recurrence: Recurrence
)

private val QUICK_SUBSCRIPTION_TEMPLATES = listOf(
    SubscriptionTemplate("Netflix", 16.49, "Subscription", Recurrence.MONTHLY),
    SubscriptionTemplate("Spotify", 12.99, "Subscription", Recurrence.MONTHLY),
    SubscriptionTemplate("iCloud+", 3.99, "Subscription", Recurrence.MONTHLY),
    SubscriptionTemplate("Amazon Prime", 99.00, "Subscription", Recurrence.YEARLY),
    SubscriptionTemplate("Gym Membership", 49.99, "Subscription", Recurrence.MONTHLY),
    SubscriptionTemplate("Fiber Internet", 79.00, "Essentials", Recurrence.MONTHLY)
)

@Composable
fun SubscriptionsScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    onAddRecurringExpense: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {}
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            viewModel.refreshSubscriptions()
        }
    }

    val usingServerSubs = isSignedIn && uiState.serverSubscriptions != null
    val subscriptionsSource = if (usingServerSubs) {
        uiState.serverSubscriptions!!
    } else {
        uiState.recurringExpenses
    }

    val summary = remember(subscriptionsSource, uiState.billReminderLeadDays) {
        SubscriptionAnalyticsEngine.analyze(
            recurringExpenses = subscriptionsSource,
            leadDays = uiState.billReminderLeadDays
        )
    }

    var selectedTab by remember { mutableStateOf(SubscriptionsTab.TRACKER) }
    var activeFilter by remember { mutableStateOf(SubscriptionFilter.ALL) }
    var sortMode by remember { mutableStateOf(SubscriptionSort.NEXT_RENEWAL) }
    var showEditor by remember { mutableStateOf(false) }
    var editorPlan by remember { mutableStateOf<SubscriptionEditPlan?>(null) }
    var cancelingTx by remember { mutableStateOf<Transaction?>(null) }

    val displayedSubs = remember(summary.activeSubscriptions, activeFilter, sortMode) {
        val filtered = when (activeFilter) {
            SubscriptionFilter.ALL -> summary.activeSubscriptions
            SubscriptionFilter.RENEWING_SOON -> summary.activeSubscriptions.filter {
                (it.daysUntilRenewal ?: Int.MAX_VALUE) <= 7
            }
            SubscriptionFilter.MONTHLY -> summary.activeSubscriptions.filter {
                it.transaction.recurrence == Recurrence.MONTHLY
            }
            SubscriptionFilter.YEARLY -> summary.activeSubscriptions.filter {
                it.transaction.recurrence == Recurrence.YEARLY
            }
            SubscriptionFilter.OTHER_CYCLES -> summary.activeSubscriptions.filter {
                it.transaction.recurrence == Recurrence.WEEKLY ||
                    it.transaction.recurrence == Recurrence.BI_WEEKLY
            }
        }
        when (sortMode) {
            SubscriptionSort.NEXT_RENEWAL -> filtered.sortedWith(
                compareBy<com.example.domain.TrackedSubscription> { it.daysUntilRenewal ?: Int.MAX_VALUE }
                    .thenByDescending { it.monthlyEquivalent }
            )
            SubscriptionSort.HIGHEST_COST -> filtered.sortedByDescending { it.monthlyEquivalent }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header
        item(key = "subs_header") {
            StaggeredEntryContainer(index = 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subscriptions",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Zinc100,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryActionButton(
                        text = "Add Sub",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            editorPlan = null
                            showEditor = true
                        },
                        testTag = "subscriptions_add_button"
                    )
                }
            }
        }

        // Tab Switcher
        item(key = "subs_tabs") {
            StaggeredEntryContainer(index = 1) {
                SubscriptionsTabSwitcher(
                    selectedTab = selectedTab,
                    alertCount = summary.renewalAlerts.size,
                    onSelectTab = { selectedTab = it }
                )
            }
        }

        // Tab Body
        item(key = "subs_body") {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val enter = slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { if (forward) it / 4 else -it / 4 }
                    ) + fadeIn(tween(220))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (forward) -it / 4 else it / 4 }
                    ) + fadeOut(tween(170))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "subscriptions_tab_transition"
            ) { tab ->
                when (tab) {
                    SubscriptionsTab.TRACKER -> {
                        if (summary.activeSubscriptions.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Outlined.Repeat,
                                title = "No subscriptions tracked yet",
                                description = "Add recurring services, memberships, and bills to monitor monthly totals and get renewal alerts ahead of time.",
                                actionLabel = "Add First Subscription",
                                onAction = {
                                    editorPlan = null
                                    showEditor = true
                                },
                                testTag = "subscriptions_empty_add"
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                StaggeredEntryContainer(index = 0) {
                                    MonthlySubscriptionCostCard(summary = summary)
                                }

                                // Filter + Sort Row
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SubscriptionFilter.entries.forEach { filter ->
                                        FilterChip(
                                            selected = activeFilter == filter,
                                            onClick = { activeFilter = filter },
                                            label = { Text(filter.label) },
                                            modifier = Modifier.testTag("sub_filter_${filter.name.lowercase()}")
                                        )
                                    }
                                    FilterChip(
                                        selected = sortMode == SubscriptionSort.HIGHEST_COST,
                                        onClick = {
                                            sortMode = if (sortMode == SubscriptionSort.NEXT_RENEWAL) {
                                                SubscriptionSort.HIGHEST_COST
                                            } else {
                                                SubscriptionSort.NEXT_RENEWAL
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.SwapVert,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(sortMode.label) },
                                        modifier = Modifier.testTag("sub_sort_toggle")
                                    )
                                }

                                if (displayedSubs.isEmpty()) {
                                    EmptyStateCard(
                                        icon = Icons.Outlined.Repeat,
                                        title = "No matches for \"${activeFilter.label}\"",
                                        description = "Try switching back to All to view all ${summary.activeSubscriptions.size} active subscriptions.",
                                        actionLabel = "Show All",
                                        onAction = { activeFilter = SubscriptionFilter.ALL },
                                        testTag = "sub_filter_reset_button"
                                    )
                                } else {
                                    displayedSubs.forEachIndexed { idx, tracked ->
                                        val markPaidId = SubscriptionActionHelper.resolveMarkPaidTransactionId(
                                            subscription = tracked.transaction,
                                            ledgerTransactions = uiState.snapshot.transactions,
                                            isServerSubscription = usingServerSubs
                                        )
                                        val plan = SubscriptionActionHelper.resolveEditPlan(
                                            subscription = tracked.transaction,
                                            ledgerTransactions = uiState.snapshot.transactions,
                                            isServerSubscription = usingServerSubs
                                        )
                                        StaggeredEntryContainer(index = (idx + 1).coerceAtMost(5)) {
                                            TrackedSubscriptionCard(
                                                item = tracked,
                                                editLabel = if (plan is SubscriptionEditPlan.ScheduleNextCharge) {
                                                    "Schedule next charge"
                                                } else null,
                                                onEdit = {
                                                    editorPlan = plan
                                                    showEditor = true
                                                },
                                                onMarkPaid = markPaidId?.let { txId ->
                                                    { viewModel.markTransactionPaid(txId) }
                                                },
                                                onRequestCancel = { cancelingTx = tracked.transaction }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SubscriptionsTab.ALERTS -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (uiState.visiblePaymentReminders.isNotEmpty()) {
                                StaggeredEntryContainer(index = 0) {
                                    UpcomingRemindersBanner(
                                        reminders = uiState.visiblePaymentReminders,
                                        leadDays = uiState.billReminderLeadDays,
                                        remindersEnabled = uiState.billRemindersEnabled,
                                        hasNotificationPermission = uiState.hasNotificationPermission,
                                        onMarkPaid = { viewModel.markTransactionPaid(it) },
                                        onRequestNotificationPermission = onRequestNotificationPermission,
                                        onDismiss = { viewModel.dismissCurrentReminderBanner() }
                                    )
                                }
                            }

                            StaggeredEntryContainer(index = 1) {
                                RenewalTimelineCard(
                                    upcoming = summary.upcoming30Days,
                                    onMarkPaid = { viewModel.markTransactionPaid(it) },
                                    resolveMarkPaidId = { tx ->
                                        SubscriptionActionHelper.resolveMarkPaidTransactionId(
                                            subscription = tx,
                                            ledgerTransactions = uiState.snapshot.transactions,
                                            isServerSubscription = usingServerSubs
                                        )
                                    }
                                )
                            }

                            StaggeredEntryContainer(index = 2) {
                                BillReminderSettingsCard(
                                    remindersEnabled = uiState.billRemindersEnabled,
                                    leadDays = uiState.billReminderLeadDays,
                                    activeReminderCount = uiState.paymentReminders.size,
                                    hasNotificationPermission = uiState.hasNotificationPermission,
                                    onToggleReminders = { enabled ->
                                        if (enabled && !uiState.hasNotificationPermission) {
                                            onRequestNotificationPermission()
                                        } else {
                                            viewModel.updateBillRemindersEnabled(enabled)
                                        }
                                    },
                                    onSelectLeadDays = { viewModel.updateBillReminderLeadDays(it) },
                                    onRequestPermission = onRequestNotificationPermission
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "subs_bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditor) {
        val activePlan = editorPlan
        SubscriptionEditorDialog(
            plan = activePlan,
            creditCards = uiState.snapshot.creditCards,
            onDismiss = { showEditor = false },
            onSave = { name, amount, category, date, acctId, acctName, acctType, isPaid, recurrence, notes ->
                when (activePlan) {
                    is SubscriptionEditPlan.EditScheduled -> {
                        val existingTx = activePlan.transaction
                        if (existingTx.isPaid) return@SubscriptionEditorDialog
                        val updated = SubscriptionActionHelper.buildEditedTransaction(
                            existing = existingTx,
                            name = name,
                            typedAmount = amount,
                            category = category,
                            date = date,
                            accountId = acctId,
                            accountName = acctName,
                            accountType = acctType,
                            isPaid = isPaid,
                            recurrence = recurrence,
                            notes = notes
                        )
                        viewModel.saveTransaction(
                            existingId = updated.id,
                            name = updated.name,
                            amount = updated.amount,
                            type = TransactionType.EXPENSE,
                            category = updated.category,
                            date = updated.date,
                            accountId = updated.accountId,
                            accountName = updated.accountName,
                            accountType = updated.accountType,
                            isPaid = updated.isPaid,
                            recurrence = updated.recurrence,
                            notes = updated.notes,
                            tags = updated.tags,
                            isTaxExclusive = updated.isTaxExclusive,
                            taxRate = updated.taxRate,
                            baseAmount = updated.baseAmount,
                            updateTax = updated.isTaxExclusive == true
                        )
                    }
                    is SubscriptionEditPlan.ScheduleNextCharge -> {
                        val scheduled = SubscriptionActionHelper.buildScheduledChargeTransaction(
                            template = activePlan.template,
                            name = name,
                            typedAmount = amount,
                            category = category,
                            date = date,
                            accountId = acctId,
                            accountName = acctName,
                            accountType = acctType,
                            recurrence = recurrence,
                            notes = notes
                        )
                        viewModel.saveTransaction(
                            existingId = null,
                            name = scheduled.name,
                            amount = scheduled.amount,
                            type = TransactionType.EXPENSE,
                            category = scheduled.category,
                            date = scheduled.date,
                            accountId = scheduled.accountId,
                            accountName = scheduled.accountName,
                            accountType = scheduled.accountType,
                            isPaid = false,
                            recurrence = scheduled.recurrence,
                            notes = scheduled.notes,
                            tags = scheduled.tags,
                            isTaxExclusive = scheduled.isTaxExclusive,
                            taxRate = scheduled.taxRate,
                            baseAmount = scheduled.baseAmount,
                            updateTax = scheduled.isTaxExclusive == true,
                            recurringGroupId = scheduled.recurringGroupId
                        )
                    }
                    null -> {
                        viewModel.saveTransaction(
                            existingId = null,
                            name = name,
                            amount = amount,
                            type = TransactionType.EXPENSE,
                            category = category,
                            date = date,
                            accountId = acctId,
                            accountName = acctName,
                            accountType = acctType,
                            isPaid = isPaid,
                            recurrence = recurrence,
                            notes = notes,
                            tags = listOf("subscription")
                        )
                    }
                }
            }
        )
    }

    cancelingTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { cancelingTx = null },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Stop Subscription?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Stop tracking \"${tx.name}\" (${FormatUtils.formatCurrency(tx.amount)} / ${tx.recurrence.label.lowercase()}) as a recurring expense? Past ledger history stays intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.cancelSubscription(SubscriptionActionHelper.resolveSeriesCancelId(tx))
                        cancelingTx = null
                    },
                    modifier = Modifier.testTag("confirm_cancel_subscription_button")
                ) {
                    Text("Stop Tracking", color = Rose400)
                }
            },
            dismissButton = {
                TextButton(onClick = { cancelingTx = null }) {
                    Text("Keep", color = Zinc400)
                }
            }
        )
    }
}

@Composable
private fun SubscriptionsTabSwitcher(
    selectedTab: SubscriptionsTab,
    alertCount: Int,
    onSelectTab: (SubscriptionsTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(Zinc850)
            .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SubscriptionsTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            Surface(
                onClick = { onSelectTab(tab) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("subs_tab_${tab.name.lowercase()}"),
                shape = RoundedCornerShape(999.dp),
                color = if (selected) Zinc100 else Color.Transparent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Zinc950 else Zinc400,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tab == SubscriptionsTab.ALERTS && alertCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$alertCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = if (selected) Zinc950 else Amber300,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) Zinc950.copy(alpha = 0.12f) else AmberSurface)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionEditorDialog(
    plan: SubscriptionEditPlan?,
    creditCards: List<CreditCard>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        amount: Double,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: AccountType,
        isPaid: Boolean,
        recurrence: Recurrence,
        notes: String
    ) -> Unit
) {
    val existing: Transaction? = when (plan) {
        is SubscriptionEditPlan.EditScheduled -> plan.transaction
        is SubscriptionEditPlan.ScheduleNextCharge -> plan.template
        null -> null
    }
    val isSchedulingNext = plan is SubscriptionEditPlan.ScheduleNextCharge
    val isTaxExclusive = existing?.isTaxExclusive == true
    val initialAmount = plan?.let { SubscriptionActionHelper.editorInitialAmount(it) }

    var name by remember(plan) { mutableStateOf(existing?.name ?: "") }
    var amountText by remember(plan) { mutableStateOf(initialAmount?.let { "%.2f".format(it) } ?: "") }
    var category by remember(plan) { mutableStateOf(existing?.category ?: "Subscription") }
    var recurrence by remember(plan) {
        mutableStateOf(
            existing?.recurrence?.takeIf { it != Recurrence.NONE } ?: Recurrence.MONTHLY
        )
    }
    var dateText by remember(plan) {
        mutableStateOf(
            when {
                isSchedulingNext -> existing?.date.orEmpty()
                existing != null -> existing.date
                else -> FormatUtils.torontoTodayStr()
            }
        )
    }
    var accountId by remember(plan) { mutableStateOf(existing?.accountId ?: "checking") }
    var accountName by remember(plan) { mutableStateOf(existing?.accountName ?: "Primary Checking") }
    var accountType by remember(plan) { mutableStateOf(existing?.accountType ?: AccountType.CHECKING) }
    var isPaid by remember(plan) { mutableStateOf(if (isSchedulingNext) false else (existing?.isPaid ?: false)) }
    var notes by remember(plan) { mutableStateOf(existing?.notes ?: "") }

    val amountVal = amountText.toDoubleOrNull()
    val validDate = runCatching { java.time.LocalDate.parse(dateText.trim()) }.isSuccess
    val canSave = name.isNotBlank() && amountVal != null && amountVal > 0.0 && validDate

    val previewAmount = if (isTaxExclusive && (existing?.taxRate ?: 0.0) > 0.0) {
        (amountVal ?: 0.0) * (1.0 + (existing?.taxRate ?: 0.0) / 100.0)
    } else {
        amountVal ?: 0.0
    }
    val monthlyNorm = previewAmount * recurrence.monthlyMultiplier
    val annualNorm = monthlyNorm * 12.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = when (plan) {
                    is SubscriptionEditPlan.ScheduleNextCharge -> "Schedule Next Charge"
                    is SubscriptionEditPlan.EditScheduled -> "Edit Subscription"
                    null -> "Add Subscription"
                },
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
                if (plan == null) {
                    Text("Quick Templates", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QUICK_SUBSCRIPTION_TEMPLATES.forEach { tpl ->
                            FilterChip(
                                selected = name.equals(tpl.name, ignoreCase = true),
                                onClick = {
                                    name = tpl.name
                                    amountText = "%.2f".format(tpl.amount)
                                    category = tpl.category
                                    recurrence = tpl.recurrence
                                },
                                label = { Text(tpl.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Service / Bill Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_editor_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { next ->
                            if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                amountText = next
                            }
                        },
                        label = { Text("Price ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sub_editor_amount_input")
                    )
                    if (isTaxExclusive) {
                        Text(
                            text = "+ tax",
                            style = MaterialTheme.typography.labelLarge,
                            color = Amber300,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AmberSurface)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("sub_editor_plus_tax_label")
                        )
                    }
                }

                DatePickerField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = "Renewal Date",
                    inputTestTag = "sub_editor_date_input",
                    pickerButtonTestTag = "sub_editor_date_picker_button"
                )

                Text("Billing Cycle", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(Recurrence.WEEKLY, Recurrence.BI_WEEKLY, Recurrence.MONTHLY, Recurrence.YEARLY).forEach { cycle ->
                        FilterChip(
                            selected = recurrence == cycle,
                            onClick = { recurrence = cycle },
                            label = { Text(cycle.label) }
                        )
                    }
                }

                if ((amountVal ?: 0.0) > 0.0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EmeraldSurface)
                            .border(1.dp, EmeraldBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Monthly: ${FormatUtils.formatCurrency(monthlyNorm)}/mo",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Emerald400
                            )
                            Text(
                                text = "Annual: ${FormatUtils.formatCurrency(annualNorm, false)}/yr",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Zinc100
                            )
                        }
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Categories.EXPENSE_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Text("Payment Account", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = accountType == AccountType.CHECKING,
                        onClick = {
                            accountId = "checking"
                            accountName = "Primary Checking"
                            accountType = AccountType.CHECKING
                        },
                        label = { Text("Primary Checking") }
                    )
                    creditCards.forEach { card ->
                        FilterChip(
                            selected = accountType == AccountType.CREDIT_CARD && accountId == card.id,
                            onClick = {
                                accountId = card.id
                                accountName = card.name
                                accountType = AccountType.CREDIT_CARD
                            },
                            label = { Text(card.name) }
                        )
                    }
                }

                if (!isSchedulingNext) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Already paid this cycle", style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                            Text(
                                text = "Projects the next renewal automatically from this date.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = isPaid,
                            onCheckedChange = { isPaid = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Zinc950,
                                checkedTrackColor = Emerald400,
                                uncheckedThumbColor = Zinc400,
                                uncheckedTrackColor = Zinc800
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        name.trim(),
                        amountVal ?: 0.0,
                        category,
                        dateText.trim(),
                        accountId,
                        accountName,
                        accountType,
                        if (isSchedulingNext) false else isPaid,
                        recurrence,
                        notes.trim()
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("sub_editor_save_button")
            ) {
                Text(
                    text = if (isSchedulingNext) "Schedule" else "Save",
                    color = if (canSave) Emerald400 else Zinc400
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}
