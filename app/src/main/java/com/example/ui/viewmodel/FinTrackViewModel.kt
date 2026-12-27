package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FinTrackRepository
import com.example.data.PaymentPromptRecordCoordinator
import com.example.data.PaymentPromptStore
import com.example.data.PaymentPromptStoreSnapshot
import com.example.data.PendingPaymentPrompt
import com.example.data.PendingSyncCoordinator
import com.example.data.PendingSyncItem
import com.example.data.PendingSyncQueue
import com.example.data.PendingSyncWorker
import com.example.data.model.AccountType
import com.example.data.model.AllocationMode
import com.example.data.model.AppThemePreset
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.InvestmentAccount
import com.example.data.model.InvestmentCategory
import com.example.data.model.NetWorthSnapshotPoint
import com.example.data.model.Recurrence
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsAllocationRule
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import com.example.data.remote.AccountDeleteImpact
import com.example.data.remote.AdvisorMessage
import com.example.data.remote.AiUsageStatus
import com.example.data.remote.EndRecurringPreview
import com.example.data.remote.FinTrackBackendSync
import com.example.data.remote.FinTrackRemoteClient
import com.example.data.remote.LinkableBillOption
import com.example.data.remote.PayCardFundBillSelection
import com.example.data.remote.SecureAuthStore
import com.example.data.remote.SubscriptionSuggestion
import com.example.domain.BillReminderEngine
import com.example.domain.BudgetAlert
import com.example.domain.BudgetAlertEngine
import com.example.domain.BudgetAlertSeverity
import com.example.domain.CashForecast
import com.example.domain.DepositAllocationEngine
import com.example.domain.ForecastEngine
import com.example.domain.FormatUtils
import com.example.domain.MorningSummarySchedule
import com.example.domain.OverviewMonth
import com.example.domain.OverviewMonthMetrics
import com.example.domain.OverviewMonthServerSummary
import com.example.domain.PaymentNotificationParser
import com.example.domain.PaymentParseOutcome
import com.example.domain.PaymentReminder
import com.example.domain.QuickAddDraft
import com.example.domain.UpcomingWindow
import com.example.notifications.BillReminderNotificationHelper
import com.example.notifications.BudgetNotificationHelper
import com.example.notifications.MorningSummaryData
import com.example.notifications.MorningSummaryNotificationHelper
import com.example.notifications.MorningSummaryStore
import com.example.notifications.MorningSummaryWorker
import com.example.notifications.PaymentNotificationListenerService
import com.example.notifications.PaymentPromptNotificationHelper
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAvailability
import com.example.ui.components.PaymentPromptEditorContext
import com.example.ui.components.TransactionFormSubmission
import com.example.widget.WidgetOverviewPreferences
import com.example.widget.WidgetRefreshWorker
import com.example.widget.WidgetSnapshot
import com.example.widget.WidgetSnapshotMapper
import com.example.widget.WidgetSnapshotStore
import com.example.widget.WidgetStatus
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.time.YearMonth
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.math.max

data class CategorySpendingItem(
    val category: String,
    val amount: Double,
    val budgetLimit: Double?,
    val transactionCount: Int = 0,
    val transactions: List<Transaction> = emptyList()
)

data class MonthlyTrendPoint(
    val yearMonth: YearMonth,
    val label: String,
    val income: Double,
    val expense: Double
)

data class SnackbarNotice(
    val message: String,
    val undoTransactionId: String? = null,
    val undoTransactionIds: List<String> = emptyList()
) {
    val effectiveUndoIds: List<String>
        get() = if (undoTransactionIds.isNotEmpty()) undoTransactionIds else listOfNotNull(undoTransactionId)
}

data class BiometricLockState(
    val isEnabled: Boolean = true,
    val availability: BiometricAvailability = BiometricAvailability.READY,
    val isLocked: Boolean = false,
    val relockTimeoutSeconds: Int = 30,
    val lastError: String? = null,
    val promptRequestId: Int = 0
)

data class FinTrackUiState(
    val selectedMonth: YearMonth = FormatUtils.torontoYearMonth(),
    val currentTorontoMonth: YearMonth = FormatUtils.torontoYearMonth(),
    val otherMonthMetrics: OverviewMonthMetrics? = null,
    val snapshot: FinTrackSnapshot = FinTrackSnapshot(),
    val activeTransactions: List<Transaction> = emptyList(),
    val trashedTransactions: List<Transaction> = emptyList(),
    val monthTransactions: List<Transaction> = emptyList(),
    val upcomingBills: List<Transaction> = emptyList(),
    val recurringExpenses: List<Transaction> = emptyList(),
    val serverSubscriptions: List<Transaction>? = null,
    val subscriptionSuggestions: List<SubscriptionSuggestion> = emptyList(),
    val serverNetWorthHistory: List<NetWorthSnapshotPoint>? = null,
    val forecastEstimateIncome: Boolean = true,
    val aiUsage: AiUsageStatus? = null,
    val payTitle: String? = null,
    val payIncomeNames: List<Pair<String, String>> = emptyList(),
    val payeeSuggestions: List<String> = emptyList(),
    val reviewTransactions: List<Transaction> = emptyList(),
    val reviewCount: Int = 0,
    val isLoadingReview: Boolean = false,
    val linkableRecurringBills: List<LinkableBillOption> = emptyList(),
    val linkableOneOffBills: List<LinkableBillOption> = emptyList(),
    val isLoadingLinkableBills: Boolean = false,
    val pendingSyncQueue: List<PendingSyncItem> = emptyList(),
    val pendingLocalTxIds: Set<String> = emptySet(),
    val isDrainingQueue: Boolean = false,
    val monthIncome: Double = 0.0,
    val monthExpenses: Double = 0.0,
    val monthNet: Double = 0.0,
    val spendingByCategory: List<CategorySpendingItem> = emptyList(),
    val sixMonthTrends: List<MonthlyTrendPoint> = emptyList(),
    val checkingBalance: Double = 0.0,
    val totalSavings: Double = 0.0,
    val totalInvestments: Double = 0.0,
    val totalActiveDebt: Double = 0.0,
    val totalCardBalances: Double = 0.0,
    val netWorth: Double = 0.0,
    val dashboardNetBalance: Double? = null,
    val dashboardMonthIncome: Double? = null,
    val dashboardMonthSpending: Double? = null,
    val forecast: CashForecast = ForecastEngine.compute(FinTrackSettings(), emptyList()),
    val budgetAlerts: List<BudgetAlert> = emptyList(),
    val visibleBudgetAlerts: List<BudgetAlert> = emptyList(),
    val budgetWarningThresholdPercent: Int = 80,
    val budgetNotificationsEnabled: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val paymentReminders: List<PaymentReminder> = emptyList(),
    val visiblePaymentReminders: List<PaymentReminder> = emptyList(),
    val billRemindersEnabled: Boolean = true,
    val billReminderLeadDays: Int = 3
)

class FinTrackViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FinTrackRepository(application.applicationContext)
    private val notificationHelper = BudgetNotificationHelper(application.applicationContext)
    private val billReminderHelper = BillReminderNotificationHelper(application.applicationContext)
    private val authStore = SecureAuthStore(application.applicationContext)
    private val remoteClient = FinTrackRemoteClient(
        authStore = authStore,
        onSessionExpired = { handleSessionExpired() }
    )
    private val backend = FinTrackBackendSync(authStore, remoteClient)
    private val pendingSyncQueue = PendingSyncQueue.getInstance(application.applicationContext)
    private val paymentPromptStore = PaymentPromptStore.getInstance(application.applicationContext)
    private val paymentPromptNotifier = PaymentPromptNotificationHelper(application.applicationContext)
    private val paymentPromptCoordinator = PaymentPromptRecordCoordinator()
    private val widgetSnapshotStore = WidgetSnapshotStore.getInstance(application.applicationContext)
    private val morningSummaryStore = MorningSummaryStore.getInstance(application.applicationContext)
    private val morningSummaryHelper = MorningSummaryNotificationHelper(application.applicationContext)
    val widgetHideAmounts: StateFlow<Boolean> = widgetSnapshotStore.hideAmounts
    val widgetOverviewPreferences: StateFlow<WidgetOverviewPreferences> = widgetSnapshotStore.overviewPreferencesFlow
    val morningSummaryEnabled: StateFlow<Boolean> = morningSummaryStore.enabled
    private val _morningSummarySheet = MutableStateFlow<MorningSummaryData?>(null)
    val morningSummarySheet: StateFlow<MorningSummaryData?> = _morningSummarySheet.asStateFlow()
    private val _isLoadingMorningSummary = MutableStateFlow(false)
    val isLoadingMorningSummary: StateFlow<Boolean> = _isLoadingMorningSummary.asStateFlow()
    val paymentPromptState: StateFlow<PaymentPromptStoreSnapshot> = paymentPromptStore.state
    private val _notificationAccessEnabled = MutableStateFlow(
        PaymentNotificationListenerService.isNotificationAccessEnabled(application.applicationContext)
    )
    val notificationAccessEnabled: StateFlow<Boolean> = _notificationAccessEnabled.asStateFlow()

    private val _currentTorontoMonth = MutableStateFlow(FormatUtils.torontoYearMonth())
    private val _selectedMonth = MutableStateFlow(_currentTorontoMonth.value)
    private val _otherMonthServerSummaries = MutableStateFlow<Map<YearMonth, OverviewMonthServerSummary>>(emptyMap())
    private val _dismissedAlertKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _dismissedReminderKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _hasNotificationPermission = MutableStateFlow(notificationHelper.hasNotificationPermission())
    private val _isDrainingQueue = MutableStateFlow(false)
    private val _pendingEditSeriesConfirm = MutableStateFlow<PendingEditSeriesConfirm?>(null)
    val pendingEditSeriesConfirm: StateFlow<PendingEditSeriesConfirm?> = _pendingEditSeriesConfirm.asStateFlow()
    private val _pendingPayFromFundConfirm = MutableStateFlow<PendingPayFromFundConfirm?>(null)
    val pendingPayFromFundConfirm: StateFlow<PendingPayFromFundConfirm?> = _pendingPayFromFundConfirm.asStateFlow()
    private val _notices = MutableSharedFlow<SnackbarNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<SnackbarNotice> = _notices.asSharedFlow()

    private val initialMode = when {
        backend.isAuthenticated() -> AuthMode.CONNECTED
        backend.isOfflineModeSelected() -> AuthMode.OFFLINE_LOCAL
        else -> AuthMode.NEEDS_LOGIN
    }

    private val _connectionState = MutableStateFlow(
        BackendConnectionState(
            authMode = initialMode,
            baseUrl = backend.getBaseUrl()
        )
    )
    val connectionState: StateFlow<BackendConnectionState> = _connectionState.asStateFlow()

    private val _advisorState = MutableStateFlow(AdvisorUiState())
    val advisorState: StateFlow<AdvisorUiState> = _advisorState.asStateFlow()

    private val _serverParityState = MutableStateFlow(ServerParityState())
    val serverParityState: StateFlow<ServerParityState> = _serverParityState.asStateFlow()

    private val _monthReportState = MutableStateFlow(MonthReportUiState())
    val monthReportState: StateFlow<MonthReportUiState> = _monthReportState.asStateFlow()

    private var syncJob: Job? = null
    private var otherMonthFetchJob: Job? = null
    private var lastBackgroundedAtMs: Long? = null
    private var payeesLoadedForSession: Boolean = false
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _biometricLockState = MutableStateFlow(createInitialBiometricLockState(application.applicationContext))
    val biometricLockState: StateFlow<BiometricLockState> = _biometricLockState.asStateFlow()

    private fun createInitialBiometricLockState(context: android.content.Context): BiometricLockState {
        val enabled = authStore.isBiometricLockEnabled()
        val availability = BiometricAuthManager.checkAvailability(context)
        val timeout = authStore.getRelockTimeoutSeconds()
        val shouldLock = enabled && availability != BiometricAvailability.NO_HARDWARE
        return BiometricLockState(
            isEnabled = enabled,
            availability = availability,
            isLocked = shouldLock,
            relockTimeoutSeconds = timeout,
            lastError = null,
            promptRequestId = if (shouldLock && availability == BiometricAvailability.READY) 1 else 0
        )
    }

    fun requestBiometricPrompt() {
        _biometricLockState.update { state ->
            if (state.availability == BiometricAvailability.READY) {
                state.copy(lastError = null, promptRequestId = state.promptRequestId + 1)
            } else state
        }
    }

    fun retryBiometricCheck() {
        val freshAvailability = BiometricAuthManager.checkAvailability(getApplication())
        _biometricLockState.update { state ->
            when (freshAvailability) {
                BiometricAvailability.READY -> state.copy(
                    availability = freshAvailability,
                    lastError = null,
                    promptRequestId = state.promptRequestId + 1
                )
                BiometricAvailability.UNAVAILABLE -> state.copy(
                    availability = freshAvailability,
                    isLocked = state.isEnabled || state.isLocked,
                    lastError = "Biometric sensor is still unavailable. Please try again."
                )
                BiometricAvailability.NONE_ENROLLED,
                BiometricAvailability.NO_HARDWARE -> state.copy(
                    availability = freshAvailability,
                    lastError = null
                )
            }
        }
    }

    fun onBiometricUnlockSuccess() {
        lastBackgroundedAtMs = null
        _biometricLockState.update {
            it.copy(isLocked = false, lastError = null)
        }
    }

    fun onBiometricAuthError(message: String) {
        _biometricLockState.update {
            it.copy(isLocked = true, lastError = message)
        }
    }

    fun continueWithoutEnrolledBiometrics() {
        _biometricLockState.update { state ->
            if (state.availability == BiometricAvailability.NONE_ENROLLED ||
                state.availability == BiometricAvailability.NO_HARDWARE
            ) {
                state.copy(isLocked = false, lastError = null)
            } else {
                // Never allow bypassing when biometrics are READY or temporarily UNAVAILABLE
                state
            }
        }
    }

    fun onAppBackgrounded() {
        val state = _biometricLockState.value
        if (state.isEnabled && !state.isLocked) {
            lastBackgroundedAtMs = SystemClock.elapsedRealtime()
        }
    }

    fun onAppResumed() {
        val freshAvailability = BiometricAuthManager.checkAvailability(getApplication())
        val bgAt = lastBackgroundedAtMs
        lastBackgroundedAtMs = null

        _biometricLockState.update { state ->
            val becameReady =
                (state.availability == BiometricAvailability.NONE_ENROLLED ||
                    state.availability == BiometricAvailability.UNAVAILABLE) &&
                    freshAvailability == BiometricAvailability.READY &&
                    state.isEnabled

            val elapsedSec = if (bgAt != null) (SystemClock.elapsedRealtime() - bgAt) / 1000L else -1L
            val timedOut = state.isEnabled &&
                freshAvailability != BiometricAvailability.NO_HARDWARE &&
                !state.isLocked &&
                bgAt != null &&
                elapsedSec >= state.relockTimeoutSeconds

            when {
                (becameReady || timedOut) && freshAvailability == BiometricAvailability.READY -> state.copy(
                    availability = freshAvailability,
                    isLocked = true,
                    lastError = null,
                    promptRequestId = state.promptRequestId + 1
                )
                timedOut -> state.copy(
                    availability = freshAvailability,
                    isLocked = true,
                    lastError = null
                )
                else -> state.copy(availability = freshAvailability)
            }
        }
        paymentPromptStore.reloadFromDisk()
        widgetSnapshotStore.isHideAmountsEnabled()
        morningSummaryStore.reloadFromDisk()
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
        _notificationAccessEnabled.value =
            PaymentNotificationListenerService.isNotificationAccessEnabled(getApplication())
        checkTorontoMonthRollover()
        if (isConnected() && pendingSyncQueue.snapshot().isNotEmpty()) {
            viewModelScope.launch {
                drainPendingQueueInternal(refreshAfterIfSynced = true)
            }
        }
    }

    fun lockAppNow() {
        val freshAvailability = BiometricAuthManager.checkAvailability(getApplication())
        if (freshAvailability != BiometricAvailability.READY) {
            notify("Set up fingerprint, face unlock, or screen lock in Android Settings first")
            _biometricLockState.update { it.copy(availability = freshAvailability) }
            return
        }
        authStore.setBiometricLockEnabled(true)
        lastBackgroundedAtMs = null
        _biometricLockState.update {
            it.copy(
                isEnabled = true,
                availability = freshAvailability,
                isLocked = true,
                lastError = null,
                promptRequestId = it.promptRequestId + 1
            )
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        authStore.setBiometricLockEnabled(enabled)
        val freshAvailability = BiometricAuthManager.checkAvailability(getApplication())
        _biometricLockState.update {
            it.copy(
                isEnabled = enabled,
                availability = freshAvailability,
                isLocked = if (!enabled) false else it.isLocked,
                lastError = null
            )
        }
        val msg = when {
            !enabled -> "Biometric startup lock turned off"
            freshAvailability == BiometricAvailability.READY -> "Biometric startup lock enabled"
            else -> "Biometric lock saved — enroll fingerprint or face in Android Settings to activate"
        }
        notify(msg)
    }

    fun setRelockTimeoutSeconds(seconds: Int) {
        authStore.setRelockTimeoutSeconds(seconds)
        _biometricLockState.update { it.copy(relockTimeoutSeconds = seconds) }
        val label = when (seconds) {
            0 -> "immediately on background"
            30 -> "after 30 seconds"
            else -> "after ${seconds / 60} minutes"
        }
        notify("Auto-relock set to $label")
    }

    private data class LocalUiFlags(
        val dismissedAlerts: Set<String>,
        val dismissedReminders: Set<String>,
        val hasNotificationPermission: Boolean,
        val pendingQueue: List<PendingSyncItem>,
        val isDrainingQueue: Boolean
    )

    private val localUiFlagsFlow = combine(
        _dismissedAlertKeys,
        _dismissedReminderKeys,
        _hasNotificationPermission,
        pendingSyncQueue.items,
        _isDrainingQueue
    ) { dismissedAlerts, dismissedReminders, hasPerm, pendingQueue, isDraining ->
        LocalUiFlags(
            dismissedAlerts = dismissedAlerts,
            dismissedReminders = dismissedReminders,
            hasNotificationPermission = hasPerm,
            pendingQueue = pendingQueue,
            isDrainingQueue = isDraining
        )
    }

    private data class OverviewMonthState(
        val selectedMonth: YearMonth,
        val currentTorontoMonth: YearMonth,
        val otherMonthSummaries: Map<YearMonth, OverviewMonthServerSummary>
    )

    private val overviewMonthFlow = combine(
        _selectedMonth,
        _currentTorontoMonth,
        _otherMonthServerSummaries
    ) { selectedMonth, currentTorontoMonth, otherMonthSummaries ->
        OverviewMonthState(
            selectedMonth = selectedMonth,
            currentTorontoMonth = currentTorontoMonth,
            otherMonthSummaries = otherMonthSummaries
        )
    }

    val uiState: StateFlow<FinTrackUiState> = combine(
        repository.snapshot,
        overviewMonthFlow,
        localUiFlagsFlow,
        _serverParityState,
        _connectionState
    ) { snapshot, monthState, flags, parity, conn ->
        computeUiState(
            snapshot = snapshot,
            month = monthState.selectedMonth,
            currentTorontoMonth = monthState.currentTorontoMonth,
            otherMonthSummaries = monthState.otherMonthSummaries,
            dismissedKeys = flags.dismissedAlerts,
            dismissedReminderKeys = flags.dismissedReminders,
            hasNotificationPermission = flags.hasNotificationPermission,
            pendingQueue = flags.pendingQueue,
            isDrainingQueue = flags.isDrainingQueue,
            parity = parity,
            isSignedIn = conn.authMode == AuthMode.CONNECTED
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = computeUiState(
            snapshot = repository.snapshot.value,
            month = _selectedMonth.value,
            currentTorontoMonth = _currentTorontoMonth.value,
            otherMonthSummaries = _otherMonthServerSummaries.value,
            dismissedKeys = emptySet(),
            dismissedReminderKeys = emptySet(),
            hasNotificationPermission = _hasNotificationPermission.value,
            pendingQueue = pendingSyncQueue.snapshot(),
            isDrainingQueue = _isDrainingQueue.value,
            parity = _serverParityState.value,
            isSignedIn = initialMode == AuthMode.CONNECTED
        )
    )

    init {
        billReminderHelper.syncBackgroundSchedule(repository.snapshot.value.settings.billRemindersEnabled)
        registerNetworkCallback()
        startTorontoMidnightRolloverWatcher()
        viewModelScope.launch {
            repository.snapshot.collect { snap ->
                evaluateAndDispatchCurrentMonthNotifications(snap)
                evaluateAndDispatchBillReminders(snap)
            }
        }
        if (initialMode == AuthMode.CONNECTED) {
            WidgetRefreshWorker.schedulePeriodic(getApplication())
            if (morningSummaryStore.isEnabled()) {
                MorningSummaryWorker.schedulePeriodic(getApplication())
            }
            syncFromBackend(silent = true)
            checkHealthQuietly()
            loadPayeesIfNeeded()
        }
    }

    private fun startTorontoMidnightRolloverWatcher() {
        viewModelScope.launch {
            while (isActive) {
                val delayMs = OverviewMonth.millisUntilNextTorontoMidnight(
                    ZonedDateTime.now(OverviewMonth.TORONTO_ZONE)
                )
                delay(delayMs + 1_000L)
                checkTorontoMonthRollover()
            }
        }
    }

    internal fun checkTorontoMonthRollover(nowMonth: YearMonth = FormatUtils.torontoYearMonth()) {
        val previousCurrent = _currentTorontoMonth.value
        if (nowMonth == previousCurrent) return
        val updatedSelected = OverviewMonth.resolveMonthRollover(
            selectedMonth = _selectedMonth.value,
            previousCurrentMonth = previousCurrent,
            newCurrentMonth = nowMonth
        )
        _currentTorontoMonth.value = nowMonth
        _selectedMonth.value = updatedSelected
        invalidateOtherMonthCache(reloadSelected = isConnected() && updatedSelected != nowMonth)
    }

    private fun ensureSelectedOtherMonthLoaded() {
        otherMonthFetchJob?.cancel()
        val targetMonth = _selectedMonth.value
        if (targetMonth == _currentTorontoMonth.value) return
        if (!isConnected()) return
        if (targetMonth in _otherMonthServerSummaries.value) return

        otherMonthFetchJob = viewModelScope.launch {
            backend.fetchMonthlyDashboardSummary(targetMonth)
                .onSuccess { summary ->
                    if (!isConnected()) return@onSuccess
                    if (!OverviewMonth.shouldApplyServerResponse(targetMonth, _selectedMonth.value)) {
                        return@onSuccess
                    }
                    _otherMonthServerSummaries.update { current ->
                        current + (targetMonth to summary)
                    }
                }
        }
    }

    private fun invalidateOtherMonthCache(reloadSelected: Boolean) {
        otherMonthFetchJob?.cancel()
        _otherMonthServerSummaries.value = emptyMap()
        if (reloadSelected && isConnected() && _selectedMonth.value != _currentTorontoMonth.value) {
            ensureSelectedOtherMonthLoaded()
        }
    }

    fun setMorningSummaryEnabled(enabled: Boolean) {
        morningSummaryStore.setEnabled(enabled)
        if (enabled && isConnected()) {
            MorningSummaryWorker.schedulePeriodic(getApplication())
        } else if (!enabled) {
            MorningSummaryWorker.cancel(getApplication())
        }
    }

    fun refreshMorningSummaryStatus() {
        morningSummaryStore.reloadFromDisk()
    }

    fun openStoredMorningSummarySheet() {
        morningSummaryStore.reloadFromDisk()
        val stored = morningSummaryStore.getLatestSummary()
        if (stored != null) {
            _morningSummarySheet.value = stored
        }
    }

    fun dismissMorningSummarySheet() {
        _morningSummarySheet.value = null
    }

    fun fetchAndShowTodaysMorningSummary(onOpened: () -> Unit = {}) {
        if (_isLoadingMorningSummary.value) return
        if (!isConnected()) {
            notify("Sign in to view today's summary")
            return
        }
        viewModelScope.launch {
            _isLoadingMorningSummary.value = true
            try {
                val response = withContext(Dispatchers.IO) {
                    remoteClient.service().getMorningSummary()
                }
                when (response.code()) {
                    200 -> {
                        val body = response.body()
                        if (body != null && (body.title.isNotBlank() || body.message.isNotBlank())) {
                            _morningSummarySheet.value = MorningSummaryData(
                                date = body.date.trim().ifEmpty { FormatUtils.torontoToday().toString() },
                                title = body.title.trim().ifEmpty { "Your morning summary" },
                                message = body.message,
                                priority = body.priority.trim().ifEmpty { "default" }
                            )
                            onOpened()
                        } else {
                            notify("Nothing to report today")
                        }
                    }
                    204 -> notify("Nothing to report today")
                    401 -> Unit // FinTrackRemoteClient triggers handleSessionExpired
                    else -> notify(backend.formatError(HttpException(response)))
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                notify(backend.formatError(err))
            } finally {
                _isLoadingMorningSummary.value = false
            }
        }
    }

    private fun clearMorningSummarySessionState() {
        MorningSummaryWorker.cancel(getApplication())
        morningSummaryStore.clear()
        morningSummaryHelper.cancelNotification()
        _morningSummarySheet.value = null
    }

    fun setWidgetHideAmounts(enabled: Boolean) {
        widgetSnapshotStore.setHideAmountsEnabled(enabled)
        viewModelScope.launch {
            WidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun updateWidgetOverviewPreferences(preferences: WidgetOverviewPreferences) {
        val normalized = preferences.normalized()
        widgetSnapshotStore.saveOverviewPreferences(normalized)
        viewModelScope.launch {
            if (isConnected()) {
                val previousWidgetSnapshot = widgetSnapshotStore.readSnapshot()
                if (previousWidgetSnapshot.status == WidgetStatus.READY) {
                    val snap = repository.snapshot.value
                    val updatedSnapshot = WidgetSnapshotMapper.fromSnapshot(
                        snapshot = snap,
                        serverForecast = _serverParityState.value.serverForecast,
                        updatedAtEpochMillis = previousWidgetSnapshot.updatedAtEpochMillis
                            ?.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        checkingAvailable = snap.hasDashboardChecking,
                        previousSnapshot = previousWidgetSnapshot,
                        overviewPreferences = normalized
                    )
                    widgetSnapshotStore.saveSnapshot(updatedSnapshot)
                }
            }
            WidgetUpdater.updateAllWidgets(getApplication())
        }
    }

    fun refreshWidgetHideAmountsStatus() {
        widgetSnapshotStore.isHideAmountsEnabled()
    }

    private suspend fun saveWidgetSnapshotAndRefreshWidgets(
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        if (!isConnected()) return
        val snap = repository.snapshot.value
        val previousWidgetSnapshot = widgetSnapshotStore.readSnapshot()
        val overviewPrefs = widgetSnapshotStore.readOverviewPreferences()
        val widgetSnapshot = WidgetSnapshotMapper.fromSnapshot(
            snapshot = snap,
            serverForecast = _serverParityState.value.serverForecast,
            updatedAtEpochMillis = updatedAtMillis,
            checkingAvailable = snap.hasDashboardChecking,
            previousSnapshot = previousWidgetSnapshot,
            overviewPreferences = overviewPrefs
        )
        widgetSnapshotStore.saveSnapshot(widgetSnapshot)
        WidgetUpdater.updateAllWidgets(getApplication())
    }

    override fun onCleared() {
        unregisterNetworkCallback()
        super.onCleared()
    }

    private fun registerNetworkCallback() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (isConnected() && pendingSyncQueue.snapshot().isNotEmpty()) {
                        viewModelScope.launch {
                            drainPendingQueueInternal(refreshAfterIfSynced = true)
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            connectivityManager = cm
            networkCallback = cb
        }
    }

    private fun unregisterNetworkCallback() {
        runCatching {
            val cb = networkCallback
            if (cb != null) {
                connectivityManager?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        connectivityManager = null
    }

    private fun evaluateAndDispatchCurrentMonthNotifications(snapshot: FinTrackSnapshot) {
        val currentAlerts = BudgetAlertEngine.evaluate(
            transactions = snapshot.transactions,
            budgets = snapshot.budgets,
            yearMonth = FormatUtils.torontoYearMonth(),
            warningThresholdPercent = snapshot.settings.budgetWarningThresholdPercent
        )
        notificationHelper.notifyNewAlerts(
            alerts = currentAlerts,
            enabled = snapshot.settings.budgetNotificationsEnabled
        )
    }

    private fun evaluateAndDispatchBillReminders(snapshot: FinTrackSnapshot) {
        val reminders = BillReminderEngine.evaluate(
            transactions = snapshot.transactions,
            creditCards = snapshot.creditCards,
            leadDays = snapshot.settings.billReminderLeadDays
        )
        val remindersToNotify = MorningSummarySchedule.filterBillReminderNotifications(
            reminders = reminders,
            morningSummaryEnabled = morningSummaryStore.isEnabled(),
            isSignedIn = isConnected()
        )
        billReminderHelper.notifyUpcomingReminders(
            reminders = remindersToNotify,
            enabled = snapshot.settings.billRemindersEnabled
        )
    }

    fun dismissCurrentBudgetBanner() {
        val keys = uiState.value.budgetAlerts.map { it.alertKey }.toSet()
        _dismissedAlertKeys.update { it + keys }
    }

    fun dismissCurrentReminderBanner() {
        val keys = uiState.value.paymentReminders.map { it.reminderKey }.toSet()
        _dismissedReminderKeys.update { it + keys }
    }

    fun updateBudgetWarningThreshold(percent: Int) {
        repository.updateBudgetWarningThreshold(percent)
        _dismissedAlertKeys.value = emptySet()
        notificationHelper.resetAllSentHistory()
        notify("Budget warnings set to $percent%+")
    }

    fun updateBudgetNotificationsEnabled(enabled: Boolean) {
        repository.updateBudgetNotificationsEnabled(enabled)
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
        if (enabled) {
            evaluateAndDispatchCurrentMonthNotifications(repository.snapshot.value)
        }
        notify(if (enabled) "Budget push alerts enabled" else "Budget push alerts muted")
    }

    fun updateBillRemindersEnabled(enabled: Boolean) {
        repository.updateBillRemindersEnabled(enabled)
        billReminderHelper.syncBackgroundSchedule(enabled)
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
        if (enabled) {
            evaluateAndDispatchBillReminders(repository.snapshot.value)
        }
        notify(if (enabled) "Bill & subscription reminders enabled" else "Bill & subscription reminders muted")
    }

    fun updateBillReminderLeadDays(days: Int) {
        repository.updateBillReminderLeadDays(days)
        _dismissedReminderKeys.value = emptySet()
        billReminderHelper.resetSentHistory()
        notify("Reminding $days day${if (days == 1) "" else "s"} ahead of due dates")
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        _hasNotificationPermission.value = granted || notificationHelper.hasNotificationPermission()
        if (granted) {
            repository.updateBudgetNotificationsEnabled(true)
            repository.updateBillRemindersEnabled(true)
            billReminderHelper.syncBackgroundSchedule(true)
            if (morningSummaryStore.isEnabled() && isConnected()) {
                MorningSummaryWorker.schedulePeriodic(getApplication())
            }
            val snap = repository.snapshot.value
            evaluateAndDispatchCurrentMonthNotifications(snap)
            evaluateAndDispatchBillReminders(snap)
            notify("Budget & bill notifications enabled")
        } else {
            notify("Notifications denied — in-app warning banners remain active")
        }
    }

    private fun isConnected(): Boolean =
        _connectionState.value.authMode == AuthMode.CONNECTED && backend.isAuthenticated()

    private fun handleSessionExpired() {
        payeesLoadedForSession = false
        invalidateOtherMonthCache(reloadSelected = false)
        _serverParityState.value = ServerParityState()
        _monthReportState.value = MonthReportUiState()
        clearMorningSummarySessionState()
        widgetSnapshotStore.saveSnapshot(WidgetSnapshot(status = WidgetStatus.SESSION_EXPIRED))
        WidgetRefreshWorker.cancelAll(getApplication())
        viewModelScope.launch {
            WidgetUpdater.updateAllWidgets(getApplication())
        }
        _connectionState.update {
            it.copy(
                authMode = AuthMode.NEEDS_LOGIN,
                isSyncing = false,
                authError = "Session expired. Please sign in again."
            )
        }
        notify("Session expired — please sign in again")
    }

    private fun checkHealthQuietly() {
        viewModelScope.launch {
            backend.testHealth().onSuccess { health ->
                _connectionState.update {
                    it.copy(serverAiAvailable = health.ai)
                }
            }
        }
    }

    // --- Backend Auth & Connection ---

    fun updateServerUrl(rawUrl: String): Boolean {
        val normalized = backend.updateBaseUrl(rawUrl)
        return if (normalized != null) {
            _connectionState.update {
                it.copy(baseUrl = normalized, authError = null, healthStatusMessage = null)
            }
            true
        } else {
            _connectionState.update {
                it.copy(authError = "Enter a valid HTTPS server URL (e.g. https://fintrack-backend-rzrh.onrender.com/api).")
            }
            false
        }
    }

    fun resetServerUrl() {
        val defaultUrl = backend.resetBaseUrl()
        _connectionState.update {
            it.copy(baseUrl = defaultUrl, authError = null, healthStatusMessage = null)
        }
    }

    fun testServerConnection(overrideUrl: String? = null) {
        if (overrideUrl != null && !updateServerUrl(overrideUrl)) return
        viewModelScope.launch {
            _connectionState.update {
                it.copy(isTestingHealth = true, healthStatusMessage = null, authError = null)
            }
            backend.testHealth()
                .onSuccess { health ->
                    val aiLabel = if (health.ai) "Gemini AI enabled" else "AI not configured"
                    _connectionState.update {
                        it.copy(
                            isTestingHealth = false,
                            serverAiAvailable = health.ai,
                            healthStatusMessage = "Server online (${health.status}) · $aiLabel"
                        )
                    }
                }
                .onFailure { err ->
                    _connectionState.update {
                        it.copy(
                            isTestingHealth = false,
                            healthStatusMessage = null,
                            authError = backend.formatError(err)
                        )
                    }
                }
        }
    }

    fun signIn(password: String, serverUrl: String) {
        if (password.isBlank()) {
            _connectionState.update { it.copy(authError = "Enter your FinTrack password.") }
            return
        }
        if (!updateServerUrl(serverUrl)) return

        viewModelScope.launch {
            _connectionState.update {
                it.copy(isLoggingIn = true, authError = null, syncError = null)
            }
            backend.login(password)
                .onSuccess {
                    _connectionState.update {
                        it.copy(
                            authMode = AuthMode.CONNECTED,
                            isLoggingIn = false,
                            authError = null
                        )
                    }
                    WidgetRefreshWorker.schedulePeriodic(getApplication())
                    if (morningSummaryStore.isEnabled()) {
                        MorningSummaryWorker.schedulePeriodic(getApplication())
                    }
                    checkHealthQuietly()
                    loadPayeesIfNeeded()
                    syncFromBackend(silent = false)
                }
                .onFailure { err ->
                    _connectionState.update {
                        it.copy(
                            isLoggingIn = false,
                            authError = backend.formatError(err)
                        )
                    }
                }
        }
    }

    fun continueOffline() {
        backend.setOfflineMode(true)
        invalidateOtherMonthCache(reloadSelected = false)
        _serverParityState.value = ServerParityState()
        _monthReportState.value = MonthReportUiState()
        _connectionState.update {
            it.copy(authMode = AuthMode.OFFLINE_LOCAL, authError = null, syncError = null)
        }
    }

    fun openBackendLogin() {
        backend.setOfflineMode(false)
        _connectionState.update {
            it.copy(authMode = AuthMode.NEEDS_LOGIN, authError = null)
        }
    }

    private fun clearPendingQueueOnSignOut() {
        val cleared = pendingSyncQueue.clear()
        cleared.forEach { item ->
            item.localTransactionId?.let { txId ->
                repository.discardPendingTransaction(txId, reverseBalanceEffect = item.applyBalanceEffect)
            }
        }
        PendingSyncWorker.cancel(getApplication())
    }

    fun signOut() {
        clearPendingQueueOnSignOut()
        payeesLoadedForSession = false
        backend.signOutLocal()
        clearMorningSummarySessionState()
        widgetSnapshotStore.clearSnapshot()
        WidgetRefreshWorker.cancelAll(getApplication())
        viewModelScope.launch {
            WidgetUpdater.updateAllWidgets(getApplication())
        }
        _advisorState.value = AdvisorUiState()
        invalidateOtherMonthCache(reloadSelected = false)
        _serverParityState.value = ServerParityState()
        _monthReportState.value = MonthReportUiState()
        _connectionState.update {
            it.copy(
                authMode = AuthMode.NEEDS_LOGIN,
                isSyncing = false,
                syncError = null,
                lastSyncedMillis = null
            )
        }
        notify("Signed out")
    }

    fun signOutAllDevices() {
        viewModelScope.launch {
            backend.signOutAllDevices()
                .onSuccess {
                    clearPendingQueueOnSignOut()
                    payeesLoadedForSession = false
                    clearMorningSummarySessionState()
                    widgetSnapshotStore.clearSnapshot()
                    WidgetRefreshWorker.cancelAll(getApplication())
                    WidgetUpdater.updateAllWidgets(getApplication())
                    _advisorState.value = AdvisorUiState()
                    invalidateOtherMonthCache(reloadSelected = false)
                    _serverParityState.value = ServerParityState()
                    _monthReportState.value = MonthReportUiState()
                    _connectionState.update {
                        it.copy(
                            authMode = AuthMode.NEEDS_LOGIN,
                            isSyncing = false,
                            syncError = null,
                            lastSyncedMillis = null
                        )
                    }
                    notify("Signed out on all devices")
                }
                .onFailure { err ->
                    val msg = if (backend.isNoConnectionError(err)) {
                        "You're offline. This change needs a connection."
                    } else {
                        backend.formatError(err)
                    }
                    notify(msg)
                }
        }
    }

    private fun mergeRemotePreservingPending(remote: FinTrackSnapshot) {
        val removedAny = mergeRemotePreservingPending(
            remote = remote,
            pendingSyncQueue = pendingSyncQueue,
            repository = repository
        )
        if (removedAny && pendingSyncQueue.snapshot().isEmpty()) {
            PendingSyncWorker.cancel(getApplication())
        }
    }

    private suspend fun refreshServerParityData(
        includeSettingsAndUsage: Boolean,
        updateWidgetsOnFinish: Boolean = true
    ) {
        if (!isConnected()) return
        invalidateOtherMonthCache(reloadSelected = true)
        val snap = repository.snapshot.value
        coroutineScope {
            val forecastDef = async {
                backend.fetchServerForecast(
                    days = 60,
                    fallbackBuffer = snap.settings.forecastBuffer,
                    fallbackBalance = snap.settings.checkingBalance
                )
            }
            val subsDef = async { backend.fetchServerSubscriptions() }
            val suggestionsDef = async { backend.fetchSubscriptionSuggestions() }
            val netWorthDef = async { backend.fetchServerNetWorthHistory(months = 12) }
            val estIncomeDef = if (includeSettingsAndUsage) {
                async { backend.fetchForecastEstimateIncome() }
            } else null
            val aiUsageDef = if (includeSettingsAndUsage) {
                async { backend.fetchAiUsage() }
            } else null
            val paySettingsDef = if (includeSettingsAndUsage) {
                async { backend.fetchPaySettingsInfo() }
            } else null
            val reviewDef = if (_serverParityState.value.reviewTransactions != null) {
                async { backend.fetchReviewRows() }
            } else null

            val forecastRes = forecastDef.await()
            val subsRes = subsDef.await()
            val suggestionsRes = suggestionsDef.await()
            val netWorthRes = netWorthDef.await()
            val estIncomeRes = estIncomeDef?.await()
            val aiUsageRes = aiUsageDef?.await()
            val paySettingsRes = paySettingsDef?.await()
            val reviewRes = reviewDef?.await()

            _serverParityState.update { current ->
                val payInfo = paySettingsRes?.getOrNull()
                current.copy(
                    serverForecast = forecastRes.getOrNull(),
                    forecastFallbackActive = forecastRes.isFailure,
                    serverSubscriptions = subsRes.getOrElse { current.serverSubscriptions },
                    subscriptionSuggestions = suggestionsRes.getOrElse { current.subscriptionSuggestions },
                    serverNetWorthHistory = netWorthRes
                        .map { it.takeIf { list -> list.isNotEmpty() } }
                        .getOrElse { current.serverNetWorthHistory },
                    forecastEstimateIncome = estIncomeRes?.getOrElse { current.forecastEstimateIncome }
                        ?: current.forecastEstimateIncome,
                    aiUsage = aiUsageRes?.getOrElse { current.aiUsage } ?: current.aiUsage,
                    payTitle = if (payInfo != null) payInfo.payTitle else current.payTitle,
                    payIncomeNames = if (payInfo != null) payInfo.incomeNames else current.payIncomeNames,
                    reviewTransactions = reviewRes?.getOrElse { current.reviewTransactions }
                        ?: current.reviewTransactions
                )
            }
            if (updateWidgetsOnFinish) {
                saveWidgetSnapshotAndRefreshWidgets()
            }
        }
    }

    private suspend fun drainPendingQueueInternal(
        refreshAfterIfSynced: Boolean,
        notifyIfNoConnection: Boolean = false
    ) {
        if (!isConnected()) return
        if (pendingSyncQueue.snapshot().isEmpty()) return

        _isDrainingQueue.value = true
        val report = try {
            PendingSyncCoordinator.drain(pendingSyncQueue, backend)
        } finally {
            _isDrainingQueue.value = false
        }

        report.permanentFailures.forEach { (failedItem, errorMsg) ->
            failedItem.localTransactionId?.let { txId ->
                repository.discardPendingTransaction(txId, reverseBalanceEffect = failedItem.applyBalanceEffect)
            }
            notify(errorMsg)
        }

        if (pendingSyncQueue.snapshot().isEmpty()) {
            PendingSyncWorker.cancel(getApplication())
        }

        if (report.synced.isNotEmpty()) {
            if (refreshAfterIfSynced) {
                val currentSnapshot = repository.snapshot.value
                backend.fetchFullSnapshot(currentSnapshot)
                    .onSuccess { remoteSnapshot ->
                        mergeRemotePreservingPending(remoteSnapshot)
                        refreshServerParityData(includeSettingsAndUsage = false)
                        _connectionState.update {
                            it.copy(
                                syncError = null,
                                lastSyncedMillis = System.currentTimeMillis()
                            )
                        }
                    }
            }
            val msg = if (report.synced.size == 1) {
                val one = report.synced.first()
                "Synced: ${one.label} (${FormatUtils.formatCurrency(one.amount)})"
            } else {
                "Synced ${report.synced.size} saves"
            }
            notify(msg)
        } else if (notifyIfNoConnection && report.stoppedByTransientError) {
            notify("Still offline — saves will sync when connection returns")
        }
    }

    fun sendPendingQueueNow() {
        if (!isConnected()) return
        viewModelScope.launch {
            drainPendingQueueInternal(refreshAfterIfSynced = true, notifyIfNoConnection = true)
        }
    }

    fun discardPendingQueueItem(clientRef: String) {
        val removed = pendingSyncQueue.remove(clientRef)
        if (removed?.localTransactionId != null) {
            repository.discardPendingTransaction(
                id = removed.localTransactionId,
                reverseBalanceEffect = removed.applyBalanceEffect
            )
        }
        if (pendingSyncQueue.snapshot().isEmpty()) {
            PendingSyncWorker.cancel(getApplication())
        }
        if (removed != null) {
            notify("Discarded \"${removed.label}\"")
        }
    }

    fun syncFromBackend(silent: Boolean = false) {
        if (!isConnected()) return
        if (syncJob?.isActive == true) {
            if (silent) return
            syncJob?.cancel()
        }
        syncJob = viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            if (pendingSyncQueue.snapshot().isNotEmpty()) {
                drainPendingQueueInternal(refreshAfterIfSynced = false)
            }
            val currentSnapshot = repository.snapshot.value
            backend.fetchFullSnapshot(currentSnapshot)
                .onSuccess { remoteSnapshot ->
                    mergeRemotePreservingPending(remoteSnapshot)
                    val mergedSnapshot = repository.snapshot.value
                    val todayKey = FormatUtils.torontoTodayStr()
                    val hasAnyBalance = mergedSnapshot.settings.checkingBalance != 0.0 ||
                        mergedSnapshot.savingsGoals.isNotEmpty() ||
                        mergedSnapshot.settings.investmentAccounts.isNotEmpty() ||
                        mergedSnapshot.debts.isNotEmpty() ||
                        mergedSnapshot.creditCards.isNotEmpty()
                    if (hasAnyBalance && mergedSnapshot.settings.netWorthHistory.none { it.date == todayKey }) {
                        repository.recordTodayNetWorthSnapshot()
                    }
                    refreshServerParityData(includeSettingsAndUsage = true)
                    loadPayeesIfNeeded()
                    _connectionState.update {
                        it.copy(
                            isSyncing = false,
                            syncError = null,
                            lastSyncedMillis = System.currentTimeMillis()
                        )
                    }
                    if (!silent) notify("Synced with FinTrack backend")
                }
                .onFailure { err ->
                    val msg = backend.formatError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (!silent && msg.isNotBlank()) notify(msg)
                }
        }
    }

    private fun formatMutationError(err: Throwable): String {
        return if (backend.isNoConnectionError(err)) {
            "You're offline. This change needs a connection."
        } else {
            backend.formatError(err)
        }
    }

    private fun runMutation(
        successMessage: String,
        undoTxId: String? = null,
        undoTxIds: List<String> = emptyList(),
        localAction: () -> Unit,
        remoteAction: suspend () -> Result<Unit>
    ) {
        if (!isConnected()) {
            localAction()
            notify(successMessage, undoTxId = undoTxId, undoTxIds = undoTxIds)
            return
        }
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            remoteAction()
                .onSuccess {
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            mergeRemotePreservingPending(fresh)
                            refreshServerParityData(includeSettingsAndUsage = false)
                            _connectionState.update {
                                it.copy(
                                    isSyncing = false,
                                    syncError = null,
                                    lastSyncedMillis = System.currentTimeMillis()
                                )
                            }
                        }
                        .onFailure {
                            refreshServerParityData(
                                includeSettingsAndUsage = false,
                                updateWidgetsOnFinish = false
                            )
                            _connectionState.update { s -> s.copy(isSyncing = false) }
                        }
                    notify(successMessage, undoTxId = undoTxId, undoTxIds = undoTxIds)
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    // --- Backend Gemini AI Advisor & Insights ---

    fun sendAdvisorMessage(rawMessage: String) {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty() || _advisorState.value.isSending) return
        if (!isConnected()) {
            _advisorState.update { it.copy(error = "Sign in to Fintrack-backend to use Ask FinTrack AI.") }
            return
        }

        val historyBefore = _advisorState.value.messages
        val userMsg = AdvisorMessage(id = UUID.randomUUID().toString(), isUser = true, text = trimmed)
        _advisorState.update {
            it.copy(
                messages = it.messages + userMsg,
                isSending = true,
                error = null
            )
        }

        viewModelScope.launch {
            backend.askAdvisor(trimmed, historyBefore)
                .onSuccess { reply ->
                    val aiMsg = AdvisorMessage(id = UUID.randomUUID().toString(), isUser = false, text = reply)
                    _advisorState.update {
                        it.copy(messages = it.messages + aiMsg, isSending = false, error = null)
                    }
                    refreshAiUsage()
                }
                .onFailure { err ->
                    _advisorState.update {
                        it.copy(isSending = false, error = backend.formatError(err))
                    }
                }
        }
    }

    fun clearAdvisorChat() {
        _advisorState.update { it.copy(messages = emptyList(), error = null) }
    }

    fun loadFinancialAdvice(force: Boolean = false) {
        if (!isConnected()) {
            notify("Sign in to Fintrack-backend to fetch AI advice")
            return
        }
        viewModelScope.launch {
            _advisorState.update { it.copy(isLoadingAdvice = true, adviceError = null) }
            backend.fetchFinancialAdvice(force = force)
                .onSuccess { advice ->
                    _advisorState.update {
                        it.copy(financialAdvice = advice, isLoadingAdvice = false, adviceError = null)
                    }
                    refreshAiUsage()
                }
                .onFailure { err ->
                    _advisorState.update {
                        it.copy(isLoadingAdvice = false, adviceError = backend.formatError(err))
                    }
                }
        }
    }

    // --- State Computation ---

    private fun computeUiState(
        snapshot: FinTrackSnapshot,
        month: YearMonth,
        currentTorontoMonth: YearMonth,
        otherMonthSummaries: Map<YearMonth, OverviewMonthServerSummary>,
        dismissedKeys: Set<String>,
        dismissedReminderKeys: Set<String>,
        hasNotificationPermission: Boolean,
        pendingQueue: List<PendingSyncItem>,
        isDrainingQueue: Boolean,
        parity: ServerParityState,
        isSignedIn: Boolean
    ): FinTrackUiState {
        val activeTx = snapshot.transactions.filter { it.deletedAt == null }
        val trashedTx = snapshot.transactions.filter { it.deletedAt != null }
            .sortedByDescending { it.deletedAt ?: 0L }

        val ymPrefix = month.toString()
        val monthTx = activeTx.filter { it.date.startsWith(ymPrefix) }

        val monthIncome = monthTx.filter { it.type == TransactionType.INCOME && !it.isAdjustment() }.sumOf { it.amount }
        val monthExpenses = monthTx.filter { it.type == TransactionType.EXPENSE && !it.isAdjustment() }.sumOf { it.amount }

        val forecast = if (isSignedIn && parity.serverForecast != null) {
            parity.serverForecast
        } else {
            ForecastEngine.compute(snapshot.settings, activeTx).copy(
                isServerForecast = false,
                isLocalFallbackWhileSignedIn = isSignedIn && parity.forecastFallbackActive
            )
        }

        val today = FormatUtils.torontoToday()
        val upcomingBills = UpcomingWindow.selectOverviewUpcomingBills(
            activeTransactions = activeTx,
            selectedMonth = month,
            today = today,
            nextPaydayIso = forecast.nextPayday
        )

        val recurringExpenses = activeTx
            .filter { it.type == TransactionType.EXPENSE && !it.isAdjustment() && it.recurrence != Recurrence.NONE }
            .sortedBy { it.name.lowercase() }

        val budgetMap = snapshot.budgets.associate { it.category to it.monthlyLimit }
        val groupedExpenses = monthTx
            .filter { it.type == TransactionType.EXPENSE && !it.isAdjustment() && it.amount > 0.0 }
            .groupBy { it.category }

        val spendingByCategory = groupedExpenses.entries
            .map { (cat, txList) ->
                val totalAmt = txList.sumOf { it.amount }
                CategorySpendingItem(
                    category = cat,
                    amount = totalAmt,
                    budgetLimit = budgetMap[cat],
                    transactionCount = txList.size,
                    transactions = txList.sortedWith(
                        compareByDescending<Transaction> { it.amount }.thenByDescending { it.date }
                    )
                )
            }
            .sortedByDescending { it.amount }

        val sixMonthTrends = (5 downTo 0).map { offset ->
            val ym = month.minusMonths(offset.toLong())
            val prefix = ym.toString()
            val txInM = activeTx.filter { it.date.startsWith(prefix) && !it.isAdjustment() }
            MonthlyTrendPoint(
                yearMonth = ym,
                label = ym.month.name.take(3).lowercase().replaceFirstChar { it.uppercaseChar() },
                income = txInM.filter { it.type == TransactionType.INCOME }.sumOf { it.amount },
                expense = txInM.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
            )
        }

        val checking = snapshot.settings.checkingBalance
        val totalSavings = snapshot.savingsGoals.sumOf { it.currentAmount }
        val totalInvestments = snapshot.settings.investmentAccounts.sumOf { it.currentValue }
        val totalDebt = snapshot.debts.filter { it.isActive && it.totalRemaining > 0.0 }
            .sumOf { it.totalRemaining }
        val totalCards = snapshot.creditCards.sumOf { max(0.0, it.currentBalance) }
        val netWorth = checking + totalSavings + totalInvestments - totalDebt - totalCards

        val threshold = snapshot.settings.budgetWarningThresholdPercent
        val budgetAlerts = BudgetAlertEngine.evaluate(
            transactions = activeTx,
            budgets = snapshot.budgets,
            yearMonth = month,
            warningThresholdPercent = threshold
        )
        val visibleAlerts = budgetAlerts.filterNot { it.alertKey in dismissedKeys }

        val leadDays = snapshot.settings.billReminderLeadDays
        val paymentReminders = BillReminderEngine.evaluate(
            transactions = activeTx,
            creditCards = snapshot.creditCards,
            leadDays = leadDays
        )
        val visibleReminders = paymentReminders.filterNot { it.reminderKey in dismissedReminderKeys }

        val reviewList = if (isSignedIn) {
            (parity.reviewTransactions ?: activeTx.filter { it.needsReview })
                .filter { it.needsReview }
        } else {
            emptyList()
        }
        val visiblePendingQueue = if (isSignedIn) pendingQueue else emptyList()
        val pendingTxIds = visiblePendingQueue.mapNotNull { it.localTransactionId }.toSet()

        val currentTorontoMonthKey = currentTorontoMonth.toString()
        val summaryMatchesCurrentMonth =
            isSignedIn &&
                snapshot.dashboardMonthSummaryMonth != null &&
                snapshot.dashboardMonthSummaryMonth == currentTorontoMonthKey
        val otherMonthMetrics = if (month != currentTorontoMonth) {
            OverviewMonth.resolveOtherMonthMetrics(
                selectedMonth = month,
                cachedServerSummaries = if (isSignedIn) otherMonthSummaries else emptyMap(),
                transactions = activeTx
            )
        } else {
            null
        }

        return FinTrackUiState(
            selectedMonth = month,
            currentTorontoMonth = currentTorontoMonth,
            otherMonthMetrics = otherMonthMetrics,
            snapshot = snapshot,
            activeTransactions = activeTx,
            trashedTransactions = trashedTx,
            monthTransactions = monthTx,
            upcomingBills = upcomingBills,
            recurringExpenses = recurringExpenses,
            serverSubscriptions = if (isSignedIn) parity.serverSubscriptions else null,
            subscriptionSuggestions = if (isSignedIn) parity.subscriptionSuggestions else emptyList(),
            serverNetWorthHistory = if (isSignedIn) parity.serverNetWorthHistory?.takeIf { it.isNotEmpty() } else null,
            forecastEstimateIncome = parity.forecastEstimateIncome,
            aiUsage = if (isSignedIn) parity.aiUsage else null,
            payTitle = if (isSignedIn) parity.payTitle else null,
            payIncomeNames = if (isSignedIn) parity.payIncomeNames else emptyList(),
            payeeSuggestions = if (isSignedIn) parity.payeeSuggestions else emptyList(),
            reviewTransactions = reviewList,
            reviewCount = reviewList.size,
            isLoadingReview = isSignedIn && parity.isLoadingReview,
            linkableRecurringBills = if (isSignedIn) parity.linkableRecurringBills else emptyList(),
            linkableOneOffBills = if (isSignedIn) parity.linkableOneOffBills else emptyList(),
            isLoadingLinkableBills = isSignedIn && parity.isLoadingLinkableBills,
            pendingSyncQueue = visiblePendingQueue,
            pendingLocalTxIds = pendingTxIds,
            isDrainingQueue = isSignedIn && isDrainingQueue,
            monthIncome = monthIncome,
            monthExpenses = monthExpenses,
            monthNet = monthIncome - monthExpenses,
            spendingByCategory = spendingByCategory,
            sixMonthTrends = sixMonthTrends,
            checkingBalance = checking,
            totalSavings = totalSavings,
            totalInvestments = totalInvestments,
            totalActiveDebt = totalDebt,
            totalCardBalances = totalCards,
            netWorth = netWorth,
            dashboardNetBalance = if (isSignedIn) snapshot.dashboardNetBalance else null,
            dashboardMonthIncome = if (summaryMatchesCurrentMonth) snapshot.dashboardMonthIncome else null,
            dashboardMonthSpending = if (summaryMatchesCurrentMonth) snapshot.dashboardMonthSpending else null,
            forecast = forecast,
            budgetAlerts = budgetAlerts,
            visibleBudgetAlerts = visibleAlerts,
            budgetWarningThresholdPercent = threshold,
            budgetNotificationsEnabled = snapshot.settings.budgetNotificationsEnabled,
            hasNotificationPermission = hasNotificationPermission,
            paymentReminders = paymentReminders,
            visiblePaymentReminders = visibleReminders,
            billRemindersEnabled = snapshot.settings.billRemindersEnabled,
            billReminderLeadDays = leadDays
        )
    }

    private fun buildBudgetImpactWarning(tx: Transaction, isNew: Boolean): String? {
        if (tx.type != TransactionType.EXPENSE || tx.isAdjustment() || tx.date.length < 7) return null
        val ym = runCatching { YearMonth.parse(tx.date.substring(0, 7)) }.getOrNull() ?: return null
        val snap = repository.snapshot.value
        val budget = snap.budgets.firstOrNull { it.category == tx.category && it.monthlyLimit > 0.0 }
            ?: return null
        val existingTx = if (isNew) {
            snap.transactions + tx
        } else {
            snap.transactions.map { if (it.id == tx.id) tx else it }
        }
        val alert = BudgetAlertEngine.evaluate(
            transactions = existingTx,
            budgets = listOf(budget),
            yearMonth = ym,
            warningThresholdPercent = snap.settings.budgetWarningThresholdPercent
        ).firstOrNull() ?: return null

        return when (alert.severity) {
            BudgetAlertSeverity.EXCEEDED ->
                "Budget exceeded: ${alert.category} is ${FormatUtils.formatCurrency(alert.overAmount)} over its ${FormatUtils.formatCurrency(alert.limit, false)} limit"
            BudgetAlertSeverity.APPROACHING ->
                "Budget warning: ${alert.category} is at ${alert.percentUsed.toInt()}% (${FormatUtils.formatCurrency(alert.remaining, false)} left)"
        }
    }

    private fun notify(
        message: String,
        undoTxId: String? = null,
        undoTxIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            _notices.emit(SnackbarNotice(message, undoTxId, undoTxIds))
        }
    }

    fun notifyMessage(message: String) {
        if (message.isNotBlank()) notify(message)
    }

    fun prevMonth() {
        _selectedMonth.value = _selectedMonth.value.minusMonths(1)
        ensureSelectedOtherMonthLoaded()
    }

    fun nextMonth() {
        _selectedMonth.value = _selectedMonth.value.plusMonths(1)
        ensureSelectedOtherMonthLoaded()
    }

    fun resetToCurrentMonth() {
        val nowMonth = FormatUtils.torontoYearMonth()
        _currentTorontoMonth.value = nowMonth
        _selectedMonth.value = nowMonth
        otherMonthFetchJob?.cancel()
    }

    // --- Transactions ---

    fun saveTransaction(
        existingId: String?,
        name: String,
        amount: Double,
        type: TransactionType,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: AccountType,
        isPaid: Boolean,
        recurrence: Recurrence,
        notes: String,
        tags: List<String>,
        toAccountId: String? = null,
        toAccountName: String? = null,
        updateDestination: Boolean = false,
        applyToBalance: Boolean? = null,
        alreadyInCardBalance: Boolean = false,
        isTaxExclusive: Boolean? = null,
        taxRate: Double? = null,
        baseAmount: Double? = null,
        updateTax: Boolean = false,
        recurringGroupId: String? = null,
        clientRefOverride: String? = null,
        onCommitted: (() -> Unit)? = null,
        onFailed: (() -> Unit)? = null
    ) {
        val isNew = existingId == null
        val existing = existingId?.let { id ->
            repository.snapshot.value.transactions.firstOrNull { it.id == id }
        }
        val cleanTags = tags.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.distinct()
        val resolvedCategory = if (type == TransactionType.INCOME) "Income" else category
        val tx = if (existing != null) {
            existing.copy(
                name = name.trim(),
                amount = amount,
                type = type,
                category = resolvedCategory,
                date = date,
                accountId = accountId,
                accountName = accountName,
                accountType = accountType,
                toAccountId = if (updateDestination) toAccountId else existing.toAccountId,
                toAccountName = if (updateDestination) toAccountName else existing.toAccountName,
                isPaid = isPaid,
                recurrence = recurrence,
                notes = notes.trim(),
                tags = cleanTags,
                isTaxExclusive = if (updateTax) isTaxExclusive else existing.isTaxExclusive,
                taxRate = if (updateTax) taxRate else existing.taxRate,
                baseAmount = if (updateTax) baseAmount else existing.baseAmount
            )
        } else {
            Transaction(
                id = existingId ?: UUID.randomUUID().toString(),
                name = name.trim(),
                amount = amount,
                type = type,
                category = resolvedCategory,
                date = date,
                accountId = accountId,
                accountName = accountName,
                accountType = accountType,
                toAccountId = toAccountId,
                toAccountName = toAccountName,
                isPaid = isPaid,
                recurrence = recurrence,
                recurringGroupId = recurringGroupId?.takeIf { it.isNotBlank() },
                notes = notes.trim(),
                tags = cleanTags,
                isTaxExclusive = isTaxExclusive,
                taxRate = taxRate,
                baseAmount = baseAmount
            )
        }
        val clearTargetAccount = existing != null && !existing.toAccountId.isNullOrBlank() && tx.toAccountId.isNullOrBlank()
        val clearCreditCard = existing != null &&
            existing.accountType == AccountType.CREDIT_CARD &&
            tx.accountType != AccountType.CREDIT_CARD
        val budgetWarning = buildBudgetImpactWarning(tx, isNew = isNew)
        val autoSplits = computeAutoIncomeSplits(tx, isNew = isNew)
        val totalAuto = autoSplits.sumOf { it.second }
        val message = when {
            budgetWarning != null -> budgetWarning
            autoSplits.isNotEmpty() -> "Income saved · Auto-allocated ${FormatUtils.formatCurrency(totalAuto)} to ${autoSplits.size} goal${if (autoSplits.size == 1) "" else "s"}"
            isNew -> "Transaction saved"
            else -> "Transaction updated"
        }
        if (isNew) {
            saveNewTransactionWithQueueSupport(
                tx = tx,
                applyToBalance = applyToBalance,
                applyBalanceEffect = !alreadyInCardBalance,
                autoSplits = autoSplits,
                successMessage = message,
                clientRefOverride = clientRefOverride,
                onCommitted = onCommitted,
                onFailed = onFailed
            )
            return
        }

        val isEndingRecurringSeries = isConnected() &&
            existing != null &&
            existing.recurrence != Recurrence.NONE &&
            recurrence == Recurrence.NONE

        if (isEndingRecurringSeries) {
            viewModelScope.launch {
                _connectionState.update { it.copy(isSyncing = true, syncError = null) }
                backend.dryRunUpdateTransaction(
                    tx = tx,
                    clearTargetAccount = clearTargetAccount,
                    clearCreditCard = clearCreditCard
                ).onSuccess { dryRun ->
                    if (dryRun.seriesEnded) {
                        _connectionState.update { it.copy(isSyncing = false) }
                        _pendingEditSeriesConfirm.value = PendingEditSeriesConfirm(
                            title = tx.name.ifBlank { existing.name },
                            removedUpcomingCount = dryRun.removedUpcomingCount,
                            removedUpcomingTotal = dryRun.removedUpcomingTotal,
                            transaction = tx,
                            clearTargetAccount = clearTargetAccount,
                            clearCreditCard = clearCreditCard,
                            successMessage = message
                        )
                    } else {
                        executeExistingTransactionUpdate(
                            tx = tx,
                            clearTargetAccount = clearTargetAccount,
                            clearCreditCard = clearCreditCard,
                            successMessage = message
                        )
                    }
                }.onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
            }
            return
        }

        executeExistingTransactionUpdate(
            tx = tx,
            clearTargetAccount = clearTargetAccount,
            clearCreditCard = clearCreditCard,
            successMessage = message
        )
    }

    fun confirmPendingEditSeries() {
        val pending = _pendingEditSeriesConfirm.value ?: return
        _pendingEditSeriesConfirm.value = null
        executeExistingTransactionUpdate(
            tx = pending.transaction,
            clearTargetAccount = pending.clearTargetAccount,
            clearCreditCard = pending.clearCreditCard,
            successMessage = pending.successMessage
        )
    }

    fun dismissPendingEditSeries() {
        _pendingEditSeriesConfirm.value = null
    }

    private fun executeExistingTransactionUpdate(
        tx: Transaction,
        clearTargetAccount: Boolean,
        clearCreditCard: Boolean,
        successMessage: String
    ) {
        runMutation(
            successMessage = successMessage,
            localAction = {
                repository.upsertTransaction(
                    tx = tx,
                    isNew = false,
                    applyBalanceEffect = true
                )
            },
            remoteAction = {
                backend.upsertTransaction(
                    tx = tx,
                    isNew = false,
                    applyToBalance = null,
                    clearTargetAccount = clearTargetAccount,
                    clearCreditCard = clearCreditCard
                )
            }
        )
    }

    private fun saveNewTransactionWithQueueSupport(
        tx: Transaction,
        applyToBalance: Boolean?,
        applyBalanceEffect: Boolean,
        autoSplits: List<Pair<String, Double>>,
        successMessage: String,
        clientRefOverride: String? = null,
        onCommitted: (() -> Unit)? = null,
        onFailed: (() -> Unit)? = null
    ) {
        val clientRef = clientRefOverride?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        if (!isConnected()) {
            repository.upsertTransaction(
                tx = tx.copy(clientRef = clientRef),
                isNew = true,
                applyBalanceEffect = applyBalanceEffect
            )
            if (autoSplits.isNotEmpty()) {
                repository.contributeMultipleGoals(autoSplits, notePrefix = "Auto-allocate")
            }
            onCommitted?.invoke()
            notify(successMessage)
            return
        }

        val isIncome = tx.type == TransactionType.INCOME
        val incomeReq = if (isIncome) backend.buildCreatePaychequeRequest(tx, clientRef) else null
        val expenseReq = if (!isIncome) backend.buildCreateExpenseRequest(tx, clientRef, applyToBalance) else null

        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            val result = if (isIncome) {
                backend.sendQueuedIncome(incomeReq!!)
            } else {
                backend.sendQueuedExpense(expenseReq!!)
            }

            result.onSuccess {
                onCommitted?.invoke()
                var splitFailure: Throwable? = null
                if (autoSplits.isNotEmpty()) {
                    for ((goalId, splitAmount) in autoSplits) {
                        val splitRes = backend.contributeToGoal(goalId, splitAmount)
                        if (splitRes.isFailure) {
                            splitFailure = splitRes.exceptionOrNull()
                            break
                        }
                    }
                }
                val currentSnapshot = repository.snapshot.value
                backend.fetchFullSnapshot(currentSnapshot)
                    .onSuccess { fresh ->
                        mergeRemotePreservingPending(fresh)
                        refreshServerParityData(includeSettingsAndUsage = false)
                        _connectionState.update {
                            it.copy(
                                isSyncing = false,
                                syncError = null,
                                lastSyncedMillis = System.currentTimeMillis()
                            )
                        }
                    }
                    .onFailure {
                        refreshServerParityData(
                            includeSettingsAndUsage = false,
                            updateWidgetsOnFinish = false
                        )
                        _connectionState.update { s -> s.copy(isSyncing = false) }
                    }
                if (splitFailure != null) {
                    notify(formatMutationError(splitFailure))
                } else {
                    notify(successMessage)
                }
            }.onFailure { err ->
                if (backend.isNoConnectionError(err)) {
                    pendingSyncQueue.enqueue(
                        PendingSyncItem(
                            clientRef = clientRef,
                            kind = if (isIncome) "income" else "expense",
                            label = tx.name,
                            amount = tx.amount,
                            queuedAt = System.currentTimeMillis(),
                            localTransactionId = tx.id,
                            applyBalanceEffect = applyBalanceEffect,
                            expenseRequest = expenseReq,
                            incomeRequest = incomeReq
                        )
                    )
                    PendingSyncWorker.schedule(getApplication())
                    repository.upsertTransaction(
                        tx = tx.copy(clientRef = clientRef),
                        isNew = true,
                        applyBalanceEffect = applyBalanceEffect
                    )
                    onCommitted?.invoke()
                    _connectionState.update { it.copy(isSyncing = false, syncError = null) }
                    notify("Saved offline · Waiting to sync")
                } else {
                    onFailed?.invoke()
                    val msg = backend.formatError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
            }
        }
    }

    fun saveQuickAdd(draft: QuickAddDraft, rawInput: String) {
        val amount = draft.amount ?: return
        val tx = Transaction(
            id = UUID.randomUUID().toString(),
            name = draft.name,
            amount = amount,
            type = draft.type,
            category = draft.category,
            date = draft.date,
            accountId = draft.accountId,
            accountName = draft.accountName,
            accountType = draft.accountType,
            isPaid = draft.isPaid
        )
        repository.addQuickAddHistory(rawInput)
        val budgetWarning = buildBudgetImpactWarning(tx, isNew = true)
        val autoSplits = computeAutoIncomeSplits(tx, isNew = true)
        val totalAuto = autoSplits.sumOf { it.second }
        val message = when {
            budgetWarning != null -> budgetWarning
            autoSplits.isNotEmpty() -> "Added ${draft.name} · Auto-allocated ${FormatUtils.formatCurrency(totalAuto)} to savings"
            else -> "Added ${draft.name} (${FormatUtils.formatCurrency(amount)})"
        }
        saveNewTransactionWithQueueSupport(
            tx = tx,
            applyToBalance = draft.applyToBalance,
            applyBalanceEffect = true,
            autoSplits = autoSplits,
            successMessage = message
        )
    }

    private fun computeAutoIncomeSplits(tx: Transaction, isNew: Boolean): List<Pair<String, Double>> {
        if (!isNew || tx.type != TransactionType.INCOME || !tx.isPaid || tx.amount <= 0.0) {
            return emptyList()
        }
        val snap = repository.snapshot.value
        if (!snap.settings.autoAllocateIncomeEnabled || snap.settings.allocationRules.isEmpty()) {
            return emptyList()
        }
        val plan = DepositAllocationEngine.computePlan(
            depositAmount = tx.amount,
            goals = snap.savingsGoals,
            rules = snap.settings.allocationRules
        )
        return plan.splits
            .filter { it.allocatedAmount > 0.0 }
            .map { it.goalId to it.allocatedAmount }
    }

    fun markTransactionPaid(id: String) {
        val snap = repository.snapshot.value
        val ledgerTx = snap.transactions.firstOrNull { it.id == id }
        if (ledgerTx != null && ledgerTx.isPaid) return
        val serverSubFallback = if (ledgerTx == null && isConnected()) {
            _serverParityState.value.serverSubscriptions
                ?.firstOrNull { it.hasScheduledCharge && it.nextTransactionId == id }
                ?.copy(id = id, isPaid = false)
        } else null
        val tx = ledgerTx ?: serverSubFallback
        if (isConnected() &&
            tx != null &&
            !tx.isPaid &&
            tx.type == TransactionType.EXPENSE &&
            tx.accountType == AccountType.CHECKING &&
            !tx.recurringGroupId.isNullOrBlank()
        ) {
            val matchingGoal = snap.savingsGoals.firstOrNull { g ->
                val sf = g.sinkingFund
                !g.linkedRecurringGroupId.isNullOrBlank() &&
                    g.linkedRecurringGroupId == tx.recurringGroupId &&
                    sf != null &&
                    !sf.done &&
                    sf.saved > 0.0
            }
            if (matchingGoal != null) {
                _pendingPayFromFundConfirm.value = PendingPayFromFundConfirm(
                    transaction = tx,
                    goalId = matchingGoal.id,
                    goalName = matchingGoal.name,
                    goalSaved = matchingGoal.sinkingFund!!.saved
                )
                return
            }
        }
        executeMarkTransactionPaid(id = id, payFromGoalId = null)
    }

    fun confirmPayFromFund(useFund: Boolean) {
        val pending = _pendingPayFromFundConfirm.value ?: return
        _pendingPayFromFundConfirm.value = null
        executeMarkTransactionPaid(
            id = pending.transaction.id,
            payFromGoalId = if (useFund) pending.goalId else null
        )
    }

    fun dismissPendingPayFromFund() {
        _pendingPayFromFundConfirm.value = null
    }

    private fun executeMarkTransactionPaid(id: String, payFromGoalId: String?) {
        val ledgerTx = repository.snapshot.value.transactions.firstOrNull { it.id == id }
        if (ledgerTx != null && ledgerTx.isPaid) return
        if (!isConnected()) {
            repository.markTransactionPaid(id)
            notify("Marked as paid")
            return
        }
        val tx = ledgerTx ?: _serverParityState.value.serverSubscriptions
            ?.firstOrNull { it.hasScheduledCharge && it.nextTransactionId == id }
            ?.copy(id = id, isPaid = false)
        if (tx == null) {
            notify("Transaction not found")
            return
        }
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.markTransactionPaid(tx, payFromGoalId = payFromGoalId)
                .onSuccess { fundResult ->
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            mergeRemotePreservingPending(fresh)
                            refreshServerParityData(includeSettingsAndUsage = false)
                            _connectionState.update {
                                it.copy(
                                    isSyncing = false,
                                    syncError = null,
                                    lastSyncedMillis = System.currentTimeMillis()
                                )
                            }
                        }
                        .onFailure {
                            refreshServerParityData(
                                includeSettingsAndUsage = false,
                                updateWidgetsOnFinish = false
                            )
                            _connectionState.update { s -> s.copy(isSyncing = false) }
                        }
                    notify(fundResult.formatSnackbarMessage("Marked as paid"))
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun deleteTransaction(id: String) {
        val tx = uiState.value.activeTransactions.firstOrNull { it.id == id }
        runMutation(
            successMessage = "Moved to Trash",
            undoTxId = id,
            localAction = { repository.softDeleteTransaction(id) },
            remoteAction = {
                if (tx != null) backend.softDeleteTransaction(tx)
                else Result.failure(IllegalArgumentException("Transaction not found"))
            }
        )
    }

    fun restoreTransaction(id: String) {
        restoreTransactions(listOf(id))
    }

    fun restoreTransactions(ids: List<String>) {
        if (ids.isEmpty()) return
        val label = if (ids.size == 1) "Transaction restored" else "Restored ${ids.size} transactions"
        runMutation(
            successMessage = label,
            localAction = { repository.restoreTransactions(ids) },
            remoteAction = { backend.restoreTransactions(ids) }
        )
    }

    fun bulkDeleteTransactions(ids: List<String>) {
        if (ids.isEmpty()) return
        val label = if (ids.size == 1) "Moved 1 transaction to Trash" else "Moved ${ids.size} transactions to Trash"
        runMutation(
            successMessage = label,
            undoTxIds = ids,
            localAction = { repository.softDeleteTransactions(ids) },
            remoteAction = { backend.bulkDeleteTransactions(ids) }
        )
    }

    suspend fun previewEndRecurringSeries(
        recurringGroupId: String,
        title: String
    ): Result<EndRecurringPreview> {
        if (!isConnected()) {
            val futureCount = repository.snapshot.value.transactions.count {
                it.deletedAt == null &&
                    it.recurringGroupId == recurringGroupId &&
                    !it.isPaid
            }
            return Result.success(
                EndRecurringPreview(
                    recurringGroupId = recurringGroupId,
                    title = title,
                    affectedCount = futureCount,
                    message = "Stop future recurrence for \"$title\" on this device?"
                )
            )
        }
        return backend.previewEndRecurringSeries(recurringGroupId, title)
    }

    fun confirmEndRecurringSeries(recurringGroupId: String, title: String) {
        runMutation(
            successMessage = "Ended repeating series: $title",
            localAction = {
                val matches = repository.snapshot.value.transactions.filter {
                    it.deletedAt == null && it.recurringGroupId == recurringGroupId
                }
                matches.forEach { repository.cancelSubscription(it.id) }
            },
            remoteAction = { backend.endRecurringSeries(recurringGroupId) }
        )
    }

    fun permanentlyDeleteTransaction(id: String) {
        if (isConnected()) {
            notify("Server Trash automatically purges items after 30 days")
            return
        }
        repository.permanentlyDeleteTransaction(id)
        notify("Permanently deleted")
    }

    fun emptyTrash() {
        if (isConnected()) {
            notify("Server Trash automatically purges items after 30 days")
            return
        }
        repository.emptyTrash()
        notify("Trash emptied")
    }

    fun cancelSubscription(id: String) {
        val serverSub = _serverParityState.value.serverSubscriptions?.firstOrNull {
            it.id == id || it.recurringGroupId == id
        }
        val localTx = uiState.value.recurringExpenses.firstOrNull { it.id == id || it.recurringGroupId == id }
        val cancelKey = serverSub?.recurringGroupId?.takeIf { it.isNotBlank() }
            ?: serverSub?.id
            ?: localTx?.recurringGroupId
            ?: id
        runMutation(
            successMessage = "Subscription recurrence stopped",
            localAction = { repository.cancelSubscription(localTx?.id ?: id) },
            remoteAction = { backend.cancelSubscriptionById(cancelKey) }
        )
    }

    fun refreshSubscriptions() {
        if (!isConnected()) return
        viewModelScope.launch {
            backend.fetchServerSubscriptions().onSuccess { subs ->
                _serverParityState.update { it.copy(serverSubscriptions = subs) }
            }
        }
    }

    fun acceptSubscriptionSuggestion(suggestion: SubscriptionSuggestion) {
        if (!isConnected()) return
        runMutation(
            successMessage = "Added ${suggestion.name} as a subscription",
            localAction = {},
            remoteAction = { backend.acceptSubscriptionSuggestion(suggestion.id) }
        )
    }

    fun dismissSubscriptionSuggestion(suggestion: SubscriptionSuggestion) {
        if (!isConnected()) return
        runMutation(
            successMessage = "Dismissed suggestion for ${suggestion.name}",
            localAction = {},
            remoteAction = { backend.dismissSubscriptionSuggestion(suggestion.id) }
        )
    }

    // --- Part 3: Account Close Impact & Payoff / Adjust to $0 ---

    suspend fun fetchAccountDeleteImpact(
        accountId: String,
        accountName: String,
        balance: Double?
    ): Result<AccountDeleteImpact> {
        if (!isConnected()) {
            return Result.success(
                AccountDeleteImpact(
                    accountId = accountId,
                    accountName = accountName,
                    accountType = null,
                    balance = balance,
                    hasBalance = (balance ?: 0.0) != 0.0,
                    linkedTransactionCount = null,
                    recurringCount = null,
                    message = "Remove $accountName from your offline workspace?",
                    warning = null
                )
            )
        }
        return backend.fetchAccountDeleteImpact(accountId, accountName, balance)
    }

    fun executeAccountFinalPayment(accountId: String, accountName: String) {
        if (!isConnected()) return
        runMutation(
            successMessage = "Final payment completed for $accountName",
            localAction = {},
            remoteAction = { backend.accountFinalPayment(accountId) }
        )
    }

    fun executeAccountAdjustToZero(accountId: String, accountName: String, reason: String) {
        if (!isConnected()) return
        runMutation(
            successMessage = "$accountName adjusted to $0",
            localAction = {},
            remoteAction = { backend.accountAdjustToZero(accountId, reason) }
        )
    }

    // --- Part 5: Net Worth History ---

    fun refreshNetWorthHistory() {
        if (!isConnected()) return
        viewModelScope.launch {
            backend.fetchServerNetWorthHistory(months = 12).onSuccess { pts ->
                _serverParityState.update { it.copy(serverNetWorthHistory = pts.takeIf { list -> list.isNotEmpty() }) }
            }
        }
    }

    // --- Part 6: Month-End Report & CSV Export ---

    fun loadMonthCloseReport(month: YearMonth = _monthReportState.value.selectedMonth) {
        _monthReportState.update {
            it.copy(
                selectedMonth = month,
                isLoading = isConnected(),
                error = null,
                commentary = if (it.selectedMonth == month) it.commentary else null,
                commentaryError = null
            )
        }
        if (!isConnected()) {
            _monthReportState.update {
                it.copy(
                    isLoading = false,
                    report = null,
                    error = "Sign in to Fintrack-backend to load server month-end reports."
                )
            }
            return
        }
        viewModelScope.launch {
            backend.fetchMonthCloseReport(month.toString())
                .onSuccess { reportData ->
                    _monthReportState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoading = false,
                            report = reportData,
                            error = null,
                            commentary = state.commentary ?: reportData.existingCommentary
                        )
                    }
                }
                .onFailure { err ->
                    val msg = backend.formatError(err).ifBlank { "Could not load month report." }
                    _monthReportState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(isLoading = false, error = msg)
                    }
                    notify(msg)
                }
        }
    }

    fun prevReportMonth() {
        loadMonthCloseReport(_monthReportState.value.selectedMonth.minusMonths(1))
    }

    fun nextReportMonth() {
        loadMonthCloseReport(_monthReportState.value.selectedMonth.plusMonths(1))
    }

    fun loadMonthCloseCommentary() {
        val month = _monthReportState.value.selectedMonth
        if (!isConnected()) {
            notify("Sign in to Fintrack-backend for AI commentary")
            return
        }
        if (_monthReportState.value.isLoadingCommentary) return
        _monthReportState.update { it.copy(isLoadingCommentary = true, commentaryError = null) }
        viewModelScope.launch {
            backend.fetchMonthCloseCommentary(month.toString())
                .onSuccess { text ->
                    _monthReportState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingCommentary = false,
                            commentary = text,
                            commentaryError = null
                        )
                    }
                    refreshAiUsage()
                }
                .onFailure { err ->
                    val msg = backend.formatError(err).ifBlank { "Could not generate AI commentary." }
                    _monthReportState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(isLoadingCommentary = false, commentaryError = msg)
                    }
                    notify(msg)
                }
        }
    }

    suspend fun exportLedgerCsv(
        filters: Map<String, String>,
        offlineTransactions: List<Transaction>
    ): Result<ByteArray> {
        if (!isConnected()) {
            val csv = buildLocalCsv(offlineTransactions)
            return Result.success(csv.toByteArray(Charsets.UTF_8))
        }
        return backend.exportExpensesCsv(filters).onFailure { err ->
            val msg = backend.formatError(err)
            if (msg.isNotBlank()) notify(msg)
        }
    }

    private fun buildLocalCsv(transactions: List<Transaction>): String {
        fun escape(raw: String): String {
            val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
            return if (needsQuotes) "\"${raw.replace("\"", "\"\"")}\"" else raw
        }
        val header = "Date,Name,Type,Category,Amount,Account,Status,Recurrence,Tags,Notes"
        val lines = transactions.map { tx ->
            listOf(
                tx.date,
                tx.name,
                tx.type.name.lowercase(),
                tx.category,
                String.format(java.util.Locale.US, "%.2f", tx.amount),
                tx.accountName,
                if (tx.isPaid) "paid" else "unpaid",
                tx.recurrence.label,
                tx.tags.joinToString("; "),
                tx.notes
            ).joinToString(",") { escape(it) }
        }
        return (listOf(header) + lines).joinToString("\n")
    }

    // --- Part 7: Settings Parity & AI Usage ---

    fun refreshSettingsParity() {
        if (!isConnected()) return
        viewModelScope.launch {
            coroutineScope {
                val estDef = async { backend.fetchForecastEstimateIncome() }
                val usageDef = async { backend.fetchAiUsage() }
                val payDef = async { backend.fetchPaySettingsInfo() }
                val estRes = estDef.await()
                val usageRes = usageDef.await()
                val payRes = payDef.await()
                _serverParityState.update { current ->
                    val payInfo = payRes.getOrNull()
                    current.copy(
                        forecastEstimateIncome = estRes.getOrElse { current.forecastEstimateIncome },
                        aiUsage = usageRes.getOrElse { current.aiUsage },
                        payTitle = if (payInfo != null) payInfo.payTitle else current.payTitle,
                        payIncomeNames = if (payInfo != null) payInfo.incomeNames else current.payIncomeNames
                    )
                }
            }
        }
    }

    fun refreshAiUsage() {
        if (!isConnected()) return
        viewModelScope.launch {
            backend.fetchAiUsage().onSuccess { usage ->
                _serverParityState.update { it.copy(aiUsage = usage) }
            }
        }
    }

    fun setPayTitle(title: String?) {
        if (!isConnected()) return
        val normalized = title?.trim()?.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.setPayTitle(normalized)
                .onSuccess {
                    _serverParityState.update { it.copy(payTitle = normalized) }
                    refreshServerParityData(includeSettingsAndUsage = true)
                    _connectionState.update { it.copy(isSyncing = false) }
                    notify(
                        if (normalized == null) "Pay detection set to automatic"
                        else "Pay title set to $normalized"
                    )
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun setAiDailyCap(cap: Int) {
        if (!isConnected() || cap < 0) return
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.setAiDailyCap(cap)
                .onSuccess {
                    refreshAiUsage()
                    _connectionState.update { it.copy(isSyncing = false) }
                    notify("Daily AI limit updated to $cap")
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun loadPayeesIfNeeded() {
        if (!isConnected() || payeesLoadedForSession) return
        payeesLoadedForSession = true
        viewModelScope.launch {
            backend.fetchPayees()
                .onSuccess { list ->
                    _serverParityState.update { it.copy(payeeSuggestions = list) }
                }
                .onFailure {
                    payeesLoadedForSession = false
                }
        }
    }

    // --- Review Queue (Part 6) ---

    fun loadReviewQueue() {
        if (!isConnected()) return
        _serverParityState.update { it.copy(isLoadingReview = true) }
        viewModelScope.launch {
            backend.fetchReviewRows()
                .onSuccess { rows ->
                    _serverParityState.update {
                        it.copy(reviewTransactions = rows, isLoadingReview = false)
                    }
                }
                .onFailure { err ->
                    _serverParityState.update { it.copy(isLoadingReview = false) }
                    val msg = formatMutationError(err)
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun confirmReviewRow(id: String) {
        confirmReviewRows(listOf(id))
    }

    fun confirmAllReviewRows() {
        val ids = uiState.value.reviewTransactions.map { it.id }
        if (ids.isEmpty()) return
        confirmReviewRows(ids)
    }

    private fun confirmReviewRows(ids: List<String>) {
        if (!isConnected() || ids.isEmpty()) return
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.confirmReviewRows(ids)
                .onSuccess {
                    val reviewRes = backend.fetchReviewRows()
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            mergeRemotePreservingPending(fresh)
                            refreshServerParityData(includeSettingsAndUsage = false)
                        }
                    reviewRes.onSuccess { rows ->
                        _serverParityState.update { it.copy(reviewTransactions = rows) }
                    }
                    _connectionState.update {
                        it.copy(
                            isSyncing = false,
                            syncError = null,
                            lastSyncedMillis = System.currentTimeMillis()
                        )
                    }
                    notify(if (ids.size == 1) "Row confirmed" else "Confirmed ${ids.size} rows")
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun saveRuleFromReview(matchText: String, category: String, accountName: String?) {
        val cleanMatch = matchText.trim()
        if (cleanMatch.isEmpty() || !isConnected()) return
        val rule = CategoryRule(
            id = UUID.randomUUID().toString(),
            matchText = cleanMatch,
            category = category,
            accountName = accountName?.takeIf { it.isNotBlank() }
        )
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.upsertRule(rule, uiState.value.snapshot.creditCards, isNew = true)
                .onSuccess {
                    val waitingExpenses = uiState.value.reviewTransactions.filter { row ->
                        row.type == TransactionType.EXPENSE &&
                            row.name.contains(cleanMatch, ignoreCase = true) &&
                            !row.category.equals(category, ignoreCase = true)
                    }
                    var updatedCount = 0
                    for (row in waitingExpenses) {
                        val updRes = backend.updateTransactionCategory(row.id, category)
                        if (updRes.isSuccess) {
                            updatedCount += 1
                        }
                    }
                    val reviewRes = backend.fetchReviewRows()
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            mergeRemotePreservingPending(fresh)
                            refreshServerParityData(includeSettingsAndUsage = false)
                        }
                    reviewRes.onSuccess { rows ->
                        _serverParityState.update { it.copy(reviewTransactions = rows) }
                    }
                    _connectionState.update {
                        it.copy(
                            isSyncing = false,
                            syncError = null,
                            lastSyncedMillis = System.currentTimeMillis()
                        )
                    }
                    notify("$updatedCount rows here set to $category")
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun setForecastEstimateIncome(enabled: Boolean) {
        if (!isConnected()) {
            _serverParityState.update { it.copy(forecastEstimateIncome = enabled) }
            return
        }
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.setForecastEstimateIncome(enabled)
                .onSuccess { savedEnabled ->
                    _serverParityState.update { it.copy(forecastEstimateIncome = savedEnabled) }
                    refreshServerParityData(includeSettingsAndUsage = false)
                    _connectionState.update { it.copy(isSyncing = false) }
                    notify(
                        if (savedEnabled) "Income estimation in forecast turned on"
                        else "Income estimation in forecast turned off"
                    )
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun formatBackendError(throwable: Throwable): String = backend.formatError(throwable)

    fun syncCheckingBalance(targetBalance: Double) {
        runMutation(
            successMessage = "Checking synced with statement",
            localAction = { repository.syncCheckingBalance(targetBalance) },
            remoteAction = { backend.syncCheckingBalance(targetBalance) }
        )
    }

    // --- Credit Cards ---

    fun saveCreditCard(
        existingId: String?,
        name: String,
        balance: Double,
        limit: Double,
        dueDate: String?,
        apr: Double
    ) {
        val isNew = existingId == null
        val card = CreditCard(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            currentBalance = balance,
            creditLimit = limit,
            dueDate = dueDate?.takeIf { it.isNotBlank() },
            apr = apr
        )
        runMutation(
            successMessage = if (isNew) "Credit card added" else "Credit card updated",
            localAction = { repository.upsertCreditCard(card) },
            remoteAction = { backend.upsertCreditCard(card, isNew = isNew) }
        )
    }

    fun payCreditCard(
        cardId: String,
        amount: Double,
        fundBills: List<PayCardFundBillSelection>? = null
    ) {
        if (!isConnected()) {
            repository.payCreditCard(cardId, amount)
            notify("Card payment recorded")
            return
        }
        val cardName = repository.snapshot.value.creditCards.firstOrNull { it.id == cardId }?.name ?: "card"
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            backend.payCreditCard(cardId, amount, fundBills)
                .onSuccess { fundResult ->
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            mergeRemotePreservingPending(fresh)
                            refreshServerParityData(includeSettingsAndUsage = false)
                            _connectionState.update {
                                it.copy(
                                    isSyncing = false,
                                    syncError = null,
                                    lastSyncedMillis = System.currentTimeMillis()
                                )
                            }
                        }
                        .onFailure {
                            refreshServerParityData(
                                includeSettingsAndUsage = false,
                                updateWidgetsOnFinish = false
                            )
                            _connectionState.update { s -> s.copy(isSyncing = false) }
                        }
                    val message = if (fundResult.hasFundMoves) {
                        "Paid $cardName and moved ${FormatUtils.formatCurrency(fundResult.totalMoved)} from your funds."
                    } else {
                        "Card payment recorded"
                    }
                    notify(message)
                }
                .onFailure { err ->
                    val msg = formatMutationError(err)
                    _connectionState.update { it.copy(isSyncing = false, syncError = msg) }
                    if (msg.isNotBlank()) notify(msg)
                }
        }
    }

    fun adjustScheduledCardPayment(
        cardId: String,
        transactionId: String,
        payMode: String
    ) {
        if (!isConnected()) return
        val label = if (payMode == "statement") {
            "Scheduled payment set to statement balance"
        } else {
            "Scheduled payment set to full balance"
        }
        runMutation(
            successMessage = label,
            localAction = {},
            remoteAction = { backend.adjustScheduledCardPayment(cardId, transactionId, payMode) }
        )
    }

    fun syncCreditCard(cardId: String, targetBalance: Double) {
        runMutation(
            successMessage = "Card synced with statement",
            localAction = { repository.syncCreditCardBalance(cardId, targetBalance) },
            remoteAction = { backend.reconcileAccount(cardId, targetBalance) }
        )
    }

    fun deleteCreditCard(cardId: String) {
        runMutation(
            successMessage = "Credit card archived",
            localAction = { repository.deleteCreditCard(cardId) },
            remoteAction = { backend.deleteCreditCard(cardId) }
        )
    }

    // --- Debts ---

    fun saveDebt(
        existingId: String?,
        name: String,
        totalAmount: Double,
        remaining: Double,
        monthlyPayment: Double,
        frequency: Recurrence,
        apr: Double?,
        autoPay: Boolean,
        nextDueDate: String? = null
    ) {
        val isNew = existingId == null
        val debt = Debt(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            totalAmount = totalAmount,
            totalRemaining = remaining,
            monthlyPayment = monthlyPayment,
            paymentFrequency = frequency,
            interestRate = apr,
            autoPay = autoPay,
            nextDueDate = if (autoPay) nextDueDate?.trim()?.takeIf { it.isNotEmpty() } else null,
            isActive = remaining > 0.0
        )
        runMutation(
            successMessage = if (isNew) "Debt added" else "Debt updated",
            localAction = { repository.upsertDebt(debt) },
            remoteAction = { backend.upsertDebt(debt, isNew = isNew) }
        )
    }

    fun payDebt(debtId: String, amount: Double) {
        runMutation(
            successMessage = "Debt payment recorded",
            localAction = { repository.payDebt(debtId, amount) },
            remoteAction = { backend.payDebt(debtId, amount) }
        )
    }

    fun syncDebt(debtId: String, targetBalance: Double) {
        runMutation(
            successMessage = "Debt synced with statement",
            localAction = { repository.syncDebtBalance(debtId, targetBalance) },
            remoteAction = { backend.reconcileAccount(debtId, targetBalance) }
        )
    }

    fun deleteDebt(debtId: String) {
        runMutation(
            successMessage = "Debt archived",
            localAction = { repository.deleteDebt(debtId) },
            remoteAction = { backend.deleteDebt(debtId) }
        )
    }

    fun toggleDebtInterest(enabled: Boolean) {
        runMutation(
            successMessage = if (enabled) "Debt interest tracking is on" else "Debt interest tracking is off",
            localAction = { repository.toggleDebtInterest(enabled) },
            remoteAction = { backend.toggleDebtInterest(enabled) }
        )
    }

    // --- Savings Goals ---

    fun loadLinkableBills() {
        if (!isConnected()) return
        viewModelScope.launch {
            _serverParityState.update { it.copy(isLoadingLinkableBills = true) }
            backend.fetchLinkableBills()
                .onSuccess { (recurring, oneOff) ->
                    _serverParityState.update {
                        it.copy(
                            linkableRecurringBills = recurring,
                            linkableOneOffBills = oneOff,
                            isLoadingLinkableBills = false
                        )
                    }
                }
                .onFailure {
                    _serverParityState.update { it.copy(isLoadingLinkableBills = false) }
                }
        }
    }

    fun setupGoalMonthlyTransfer(goalId: String) {
        if (!isConnected()) return
        runMutation(
            successMessage = "Monthly transfer scheduled",
            localAction = {},
            remoteAction = { backend.setupGoalMonthlyTransfer(goalId) }
        )
    }

    fun saveSavingsGoal(
        existingId: String?,
        name: String,
        currentAmount: Double,
        targetAmount: Double?,
        targetDate: String?,
        registeredType: RegisteredAccountType?,
        contributionRoom: Double?,
        roomYear: Int? = null,
        linkedRecurringGroupId: String? = null,
        linkedBillId: String? = null,
        clearLinkedRecurringGroupId: Boolean = false,
        clearTargetAmount: Boolean = false
    ) {
        val isNew = existingId == null
        val prev = uiState.value.snapshot.savingsGoals.firstOrNull { it.id == existingId }
        val resolvedTarget = targetAmount ?: 0.0
        val goal = SavingsGoal(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            currentAmount = currentAmount,
            targetAmount = resolvedTarget,
            targetDate = targetDate?.takeIf { it.isNotBlank() },
            registeredType = registeredType,
            contributionRoom = contributionRoom,
            roomYear = if (registeredType != null) roomYear else null,
            contributedLast90Days = prev?.contributedLast90Days ?: 0.0,
            linkedRecurringGroupId = if (clearLinkedRecurringGroupId) null else linkedRecurringGroupId,
            sinkingFund = prev?.sinkingFund
        )
        runMutation(
            successMessage = if (isNew) "Savings goal added" else "Savings goal updated",
            localAction = { repository.upsertSavingsGoal(goal) },
            remoteAction = {
                backend.upsertSavingsGoal(
                    goal = goal,
                    isNew = isNew,
                    targetAmountOverride = targetAmount,
                    linkedRecurringGroupId = linkedRecurringGroupId,
                    linkedBillId = linkedBillId,
                    clearTargetAmount = clearTargetAmount,
                    clearLinkedRecurringGroupId = clearLinkedRecurringGroupId
                )
            }
        )
    }

    fun contributeToGoal(goalId: String, amount: Double) {
        runMutation(
            successMessage = "Contribution recorded",
            localAction = { repository.contributeToGoal(goalId, amount) },
            remoteAction = { backend.contributeToGoal(goalId, amount) }
        )
    }

    fun deleteSavingsGoal(goalId: String) {
        // Also prune any local allocation rules referencing this goal even in connected mode
        val matchingRules = repository.snapshot.value.settings.allocationRules.filter { it.goalId == goalId }
        matchingRules.forEach { repository.deleteAllocationRule(it.id) }
        runMutation(
            successMessage = "Savings goal archived",
            localAction = { repository.deleteSavingsGoal(goalId) },
            remoteAction = { backend.deleteSavingsGoal(goalId) }
        )
    }

    // --- Automated Savings Deposit Allocation Rules ---

    fun saveAllocationRule(
        existingId: String?,
        goalId: String,
        mode: AllocationMode,
        value: Double,
        enabled: Boolean,
        stopAtTarget: Boolean
    ) {
        if (value <= 0.0) return
        val isNew = existingId == null
        val rule = SavingsAllocationRule(
            id = existingId ?: UUID.randomUUID().toString(),
            goalId = goalId,
            mode = mode,
            value = value,
            enabled = enabled,
            stopAtTarget = stopAtTarget
        )
        repository.upsertAllocationRule(rule)
        notify(if (isNew) "Allocation rule added" else "Allocation rule updated")
    }

    fun toggleAllocationRule(ruleId: String, enabled: Boolean) {
        repository.toggleAllocationRule(ruleId, enabled)
    }

    fun deleteAllocationRule(ruleId: String) {
        repository.deleteAllocationRule(ruleId)
        notify("Allocation rule removed")
    }

    fun updateAutoAllocateIncomeEnabled(enabled: Boolean) {
        repository.updateAutoAllocateIncomeEnabled(enabled)
        notify(
            if (enabled) "Auto-allocate on income deposits enabled"
            else "Auto-allocate on income deposits paused"
        )
    }

    fun executeDepositAllocation(depositAmount: Double) {
        val snap = repository.snapshot.value
        val plan = DepositAllocationEngine.computePlan(
            depositAmount = depositAmount,
            goals = snap.savingsGoals,
            rules = snap.settings.allocationRules
        )
        val positiveSplits = plan.splits
            .filter { it.allocatedAmount > 0.0 }
            .map { it.goalId to it.allocatedAmount }

        if (positiveSplits.isEmpty()) {
            notify("No active allocation rules have remaining room for this deposit")
            return
        }

        val summaryMsg = "Allocated ${FormatUtils.formatCurrency(plan.totalAllocated)} across ${positiveSplits.size} goal${if (positiveSplits.size == 1) "" else "s"}"
        runMutation(
            successMessage = summaryMsg,
            localAction = {
                repository.contributeMultipleGoals(positiveSplits, notePrefix = "Deposit split")
            },
            remoteAction = {
                var result: Result<Unit> = Result.success(Unit)
                for ((goalId, amt) in positiveSplits) {
                    val res = backend.contributeToGoal(goalId, amt)
                    if (res.isFailure) {
                        result = res
                        break
                    }
                }
                result
            }
        )
    }

    // --- Budgets, Rules, Forecast Settings ---

    fun saveBudget(category: String, limit: Double) {
        notificationHelper.clearSentHistoryForCategory(category)
        _dismissedAlertKeys.update { keys -> keys.filterNot { it.contains("_${category}_") }.toSet() }
        runMutation(
            successMessage = "Budget limit saved",
            localAction = { repository.saveBudget(category, limit) },
            remoteAction = { backend.saveBudget(category, limit) }
        )
    }

    fun deleteBudget(category: String) {
        runMutation(
            successMessage = "Budget limit removed",
            localAction = { repository.deleteBudget(category) },
            remoteAction = { backend.deleteBudget(category) }
        )
    }

    fun saveRule(existingId: String?, matchText: String, category: String, accountName: String?) {
        val isNew = existingId == null
        val rule = CategoryRule(
            id = existingId ?: UUID.randomUUID().toString(),
            matchText = matchText.trim(),
            category = category,
            accountName = accountName?.takeIf { it.isNotBlank() }
        )
        runMutation(
            successMessage = if (isNew) "Rule added" else "Rule updated",
            localAction = { repository.upsertRule(rule) },
            remoteAction = { backend.upsertRule(rule, uiState.value.snapshot.creditCards, isNew = isNew) }
        )
    }

    fun deleteRule(ruleId: String) {
        runMutation(
            successMessage = "Rule removed",
            localAction = { repository.deleteRule(ruleId) },
            remoteAction = { backend.deleteRule(ruleId) }
        )
    }

    fun updateForecastBuffer(buffer: Double) {
        runMutation(
            successMessage = "Forecast buffer updated",
            localAction = { repository.updateForecastBuffer(buffer) },
            remoteAction = { backend.updateForecastBuffer(buffer) }
        )
    }

    fun updateExpectedPay(amount: Double?, cadence: Recurrence, nextDate: String?) {
        runMutation(
            successMessage = if (amount == null) "Expected pay cleared" else "Expected pay saved",
            localAction = { repository.updateExpectedPay(amount, cadence, nextDate) },
            remoteAction = { backend.updateExpectedPay(amount, cadence, nextDate) }
        )
    }

    // --- Investments & Net Worth History ---

    fun saveInvestmentAccount(
        existingId: String?,
        name: String,
        institution: String,
        category: InvestmentCategory,
        currentValue: Double,
        costBasis: Double,
        tickerOrNotes: String
    ) {
        val isNew = existingId == null
        val account = InvestmentAccount(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            institution = institution.trim(),
            category = category,
            currentValue = currentValue.coerceAtLeast(0.0),
            costBasis = costBasis.coerceAtLeast(0.0),
            tickerOrNotes = tickerOrNotes.trim(),
            lastUpdatedDate = FormatUtils.torontoTodayStr()
        )
        repository.upsertInvestmentAccount(account)
        notify(if (isNew) "Investment account added" else "Investment account updated")
    }

    fun updateInvestmentValue(accountId: String, newValue: Double) {
        repository.updateInvestmentValue(accountId, newValue)
        notify("Investment value updated")
    }

    fun deleteInvestmentAccount(accountId: String) {
        repository.deleteInvestmentAccount(accountId)
        notify("Investment account removed")
    }

    fun captureNetWorthSnapshot() {
        repository.recordTodayNetWorthSnapshot()
        notify("Net worth snapshot logged for today")
    }

    fun saveNetWorthSnapshot(
        date: String,
        cashAndSavings: Double,
        investmentsValue: Double,
        totalLiabilities: Double
    ) {
        val cleanCash = cashAndSavings.coerceAtLeast(0.0)
        val cleanInv = investmentsValue.coerceAtLeast(0.0)
        val cleanLiab = totalLiabilities.coerceAtLeast(0.0)
        val totalAssets = cleanCash + cleanInv
        val netWorth = totalAssets - cleanLiab
        val point = NetWorthSnapshotPoint(
            date = date.trim(),
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = cleanLiab,
            investmentsValue = cleanInv,
            cashAndSavings = cleanCash
        )
        repository.upsertNetWorthSnapshot(point)
        notify("Snapshot saved for ${FormatUtils.formatShortDate(point.date)}")
    }

    fun deleteNetWorthSnapshot(date: String) {
        repository.deleteNetWorthSnapshot(date)
        notify("Snapshot removed")
    }

    fun updatePaychequeRolloverEnabled(enabled: Boolean) {
        repository.updatePaychequeRolloverEnabled(enabled)
        notify(
            if (enabled) "Paycheque budget rollover enabled"
            else "Paycheque budget rollover paused"
        )
    }

    fun updatePaychequeSplitPercentages(needsPct: Int, wantsPct: Int, savingsPct: Int) {
        repository.updatePaychequeSplitPercentages(needsPct, wantsPct, savingsPct)
        notify("Paycheque split set to $needsPct / $wantsPct / $savingsPct")
    }

    fun setAppTheme(preset: AppThemePreset) {
        repository.updateAppTheme(preset)
        notify("${preset.displayName} theme applied")
    }

    // --- Payment Prompts ---

    fun refreshNotificationAccessStatus() {
        paymentPromptStore.reloadFromDisk()
        _hasNotificationPermission.value = notificationHelper.hasNotificationPermission()
        _notificationAccessEnabled.value =
            PaymentNotificationListenerService.isNotificationAccessEnabled(getApplication())
    }

    fun setPaymentPromptsEnabled(enabled: Boolean) {
        paymentPromptStore.setEnabled(enabled)
        notify(if (enabled) "Payment prompts enabled" else "Payment prompts disabled")
    }

    fun setPaymentPromptPackageEnabled(packageName: String, enabled: Boolean) {
        paymentPromptStore.setPackageEnabled(packageName, enabled)
    }

    fun addPaymentPromptPackage(packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty()) return
        paymentPromptStore.addEnabledPackage(clean)
        notify("Added $clean")
    }

    fun removePaymentPromptPackage(packageName: String) {
        paymentPromptStore.removeEnabledPackage(packageName)
    }

    fun clearDisabledObservedPaymentPromptApps() {
        paymentPromptStore.clearDisabledObservedPackages()
        notify("Cleared turned-off seen apps")
    }

    fun findPendingPaymentPromptById(promptId: String): PendingPaymentPrompt? {
        paymentPromptStore.reloadFromDisk()
        return paymentPromptStore.findPendingById(promptId)
    }

    fun buildPaymentPromptEditorContext(prompt: PendingPaymentPrompt): PaymentPromptEditorContext {
        val snap = repository.snapshot.value
        val promptStoreSnap = paymentPromptStore.snapshot()
        val matchedCategory = PaymentNotificationParser.matchCategoryFromRules(
            merchant = prompt.merchant,
            rawText = prompt.rawText,
            rules = snap.rules
        )
        val matchedAccountId = PaymentNotificationParser.matchCardAccountId(
            cardHint = prompt.cardHint,
            cardLast4 = prompt.cardLast4,
            creditCards = snap.creditCards,
            rememberedMappings = promptStoreSnap.cardMappings
        )
        val torontoDate = PaymentNotificationParser.epochMillisToTorontoDate(prompt.arrivedAtMillis)
        return PaymentPromptEditorContext(
            promptId = prompt.id,
            prefillName = prompt.merchant.orEmpty(),
            prefillAmount = prompt.amount,
            prefillCategory = matchedCategory,
            prefillDate = torontoDate,
            prefillAccountId = matchedAccountId ?: "checking",
            matchedCard = matchedAccountId != null,
            cardHint = prompt.cardHint,
            cardLast4 = prompt.cardLast4,
            originalForeignAmount = prompt.originalForeignAmount,
            rawText = prompt.rawText,
            isIncomplete = prompt.isIncomplete
        )
    }

    fun recordPaymentPrompt(prompt: PendingPaymentPrompt, form: TransactionFormSubmission) {
        val clientRef = paymentPromptCoordinator.tryBeginRecord(prompt) ?: return
        saveTransaction(
            existingId = null,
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
            updateTax = true,
            clientRefOverride = clientRef,
            onCommitted = {
                paymentPromptCoordinator.onRecordCommitted(prompt.id) { id ->
                    paymentPromptStore.markRecorded(id)
                    paymentPromptNotifier.cancelPromptNotification(id)
                    if (!prompt.cardHint.isNullOrBlank() || !prompt.cardLast4.isNullOrBlank()) {
                        paymentPromptStore.rememberCardMapping(prompt.cardHint, prompt.cardLast4, form.accountId)
                    }
                }
            },
            onFailed = {
                paymentPromptCoordinator.onRecordFailed(prompt.id)
            }
        )
    }

    fun ignorePaymentPrompt(promptId: String) {
        paymentPromptStore.markDismissed(promptId)
        paymentPromptNotifier.cancelPromptNotification(promptId)
    }

    fun ignoreAllPaymentPrompts() {
        val pendingIds = paymentPromptStore.snapshot().pendingItems.map { it.id }
        paymentPromptStore.dismissAllPending()
        paymentPromptNotifier.cancelPromptNotifications(pendingIds)
    }

    fun sendTestPaymentPrompt(): PendingPaymentPrompt? {
        val parsed = PaymentNotificationParser.parse(
            title = "Tim Hortons",
            text = "CA$12.50 with Visa •••• 1234",
            bigText = null,
            subText = "Google Wallet",
            packageName = PaymentPromptStore.SOURCE_TEST_PROMPT
        ) as? PaymentParseOutcome.Parsed ?: return null

        val result = paymentPromptStore.ingestParsed(
            sourcePackage = PaymentPromptStore.SOURCE_TEST_PROMPT,
            parsed = parsed,
            notificationKey = null,
            arrivedAtMillis = System.currentTimeMillis()
        )
        val prompt = result.resultingPrompt
        if (prompt != null) {
            val posted = paymentPromptNotifier.postPromptNotification(prompt)
            notify(
                if (posted) "Test payment prompt sent (no transaction saved)"
                else "Test prompt added to Overview (allow notifications to see shade prompt)"
            )
        }
        return prompt
    }

    fun ingestSharedOrPastedPaymentAlert(
        rawText: String,
        sourcePackage: String = PaymentPromptStore.SOURCE_SHARED_OR_PASTED
    ): PendingPaymentPrompt? {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val title = if (lines.size >= 2) lines.first() else null
        val body = if (lines.size >= 2) lines.drop(1).joinToString("\n") else lines.first()
        val outcome = PaymentNotificationParser.parse(
            title = title,
            text = body,
            bigText = rawText,
            packageName = sourcePackage
        )
        return when (outcome) {
            is PaymentParseOutcome.Ignored -> {
                notify("Alert ignored (${outcome.reason.replace('_', ' ')})")
                null
            }
            is PaymentParseOutcome.Parsed -> {
                val ingest = paymentPromptStore.ingestParsed(
                    sourcePackage = sourcePackage,
                    parsed = outcome,
                    notificationKey = null,
                    arrivedAtMillis = System.currentTimeMillis()
                )
                val prompt = ingest.resultingPrompt
                if (prompt != null && paymentPromptStore.snapshot().enabled) {
                    if (ingest.shouldNotify) {
                        paymentPromptNotifier.postPromptNotification(prompt, silentUpdate = false)
                    } else if (ingest.shouldSilentlyUpdateNotification) {
                        paymentPromptNotifier.postPromptNotification(prompt, silentUpdate = true)
                    }
                }
                if (prompt != null) {
                    notify("Payment prompt ready to review")
                }
                prompt
            }
        }
    }

    fun loadSampleWorkspace() {
        if (isConnected()) {
            notify("Sample workspace is only available in Offline Local mode")
            return
        }
        repository.loadSampleWorkspace()
        notify("Sample budget loaded")
    }

    companion object {
        internal fun mergeRemotePreservingPending(
            remote: FinTrackSnapshot,
            pendingSyncQueue: PendingSyncQueue,
            repository: FinTrackRepository
        ): Boolean {
            val remoteClientRefs = remote.transactions
                .mapNotNull { it.clientRef?.takeIf { ref -> ref.isNotBlank() } }
                .toSet()
            val pending = pendingSyncQueue.snapshot()
            val (alreadyOnServer, stillPending) = pending.partition { it.clientRef in remoteClientRefs }
            alreadyOnServer.forEach { pendingSyncQueue.remove(it.clientRef) }
            val preserveIds = stillPending.mapNotNull { it.localTransactionId }.toSet()
            val balanceIds = stillPending
                .filter { it.applyBalanceEffect }
                .mapNotNull { it.localTransactionId }
                .toSet()
            repository.mergeRemoteSnapshot(
                remote = remote,
                preservePendingIds = preserveIds,
                pendingApplyBalanceIds = balanceIds
            )
            return alreadyOnServer.isNotEmpty()
        }
    }
}
