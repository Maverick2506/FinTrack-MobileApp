package com.example.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FinTrackRepository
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
import com.example.data.remote.AdvisorMessage
import com.example.data.remote.FinTrackBackendSync
import com.example.data.remote.FinTrackRemoteClient
import com.example.data.remote.SecureAuthStore
import com.example.domain.BillReminderEngine
import com.example.domain.BudgetAlert
import com.example.domain.BudgetAlertEngine
import com.example.domain.BudgetAlertSeverity
import com.example.domain.CashForecast
import com.example.domain.DepositAllocationEngine
import com.example.domain.ForecastEngine
import com.example.domain.FormatUtils
import com.example.domain.PaymentReminder
import com.example.domain.QuickAddDraft
import com.example.notifications.BillReminderNotificationHelper
import com.example.notifications.BudgetNotificationHelper
import com.example.security.BiometricAuthManager
import com.example.security.BiometricAvailability
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.launch
import java.time.YearMonth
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
    val undoTransactionId: String? = null
)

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
    val snapshot: FinTrackSnapshot = FinTrackSnapshot(),
    val activeTransactions: List<Transaction> = emptyList(),
    val trashedTransactions: List<Transaction> = emptyList(),
    val monthTransactions: List<Transaction> = emptyList(),
    val upcomingBills: List<Transaction> = emptyList(),
    val recurringExpenses: List<Transaction> = emptyList(),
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

    private val _selectedMonth = MutableStateFlow(FormatUtils.torontoYearMonth())
    private val _dismissedAlertKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _dismissedReminderKeys = MutableStateFlow<Set<String>>(emptySet())
    private val _hasNotificationPermission = MutableStateFlow(notificationHelper.hasNotificationPermission())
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

    private var syncJob: Job? = null
    private var lastBackgroundedAtMs: Long? = null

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

    val uiState: StateFlow<FinTrackUiState> = combine(
        repository.snapshot,
        _selectedMonth,
        _dismissedAlertKeys,
        _dismissedReminderKeys,
        _hasNotificationPermission
    ) { snapshot, month, dismissedAlerts, dismissedReminders, hasPerm ->
        computeUiState(snapshot, month, dismissedAlerts, dismissedReminders, hasPerm)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = computeUiState(
            repository.snapshot.value,
            _selectedMonth.value,
            emptySet(),
            emptySet(),
            _hasNotificationPermission.value
        )
    )

    init {
        billReminderHelper.syncBackgroundSchedule(repository.snapshot.value.settings.billRemindersEnabled)
        viewModelScope.launch {
            repository.snapshot.collect { snap ->
                evaluateAndDispatchCurrentMonthNotifications(snap)
                evaluateAndDispatchBillReminders(snap)
            }
        }
        if (initialMode == AuthMode.CONNECTED) {
            syncFromBackend(silent = true)
            checkHealthQuietly()
        }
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
        billReminderHelper.notifyUpcomingReminders(
            reminders = reminders,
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
                    checkHealthQuietly()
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

    fun signOut() {
        backend.signOutLocal()
        _advisorState.value = AdvisorUiState()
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
                    _advisorState.value = AdvisorUiState()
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
                    notify(backend.formatError(err))
                }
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
            val currentSnapshot = repository.snapshot.value
            backend.fetchFullSnapshot(currentSnapshot)
                .onSuccess { remoteSnapshot ->
                    repository.mergeRemoteSnapshot(remoteSnapshot)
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

    private fun runMutation(
        successMessage: String,
        undoTxId: String? = null,
        localAction: () -> Unit,
        remoteAction: suspend () -> Result<Unit>
    ) {
        if (!isConnected()) {
            localAction()
            notify(successMessage, undoTxId = undoTxId)
            return
        }
        viewModelScope.launch {
            _connectionState.update { it.copy(isSyncing = true, syncError = null) }
            remoteAction()
                .onSuccess {
                    val currentSnapshot = repository.snapshot.value
                    backend.fetchFullSnapshot(currentSnapshot)
                        .onSuccess { fresh ->
                            repository.mergeRemoteSnapshot(fresh)
                            _connectionState.update {
                                it.copy(
                                    isSyncing = false,
                                    syncError = null,
                                    lastSyncedMillis = System.currentTimeMillis()
                                )
                            }
                        }
                        .onFailure {
                            _connectionState.update { s -> s.copy(isSyncing = false) }
                        }
                    notify(successMessage, undoTxId = undoTxId)
                }
                .onFailure { err ->
                    val msg = backend.formatError(err)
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
        dismissedKeys: Set<String>,
        dismissedReminderKeys: Set<String>,
        hasNotificationPermission: Boolean
    ): FinTrackUiState {
        val activeTx = snapshot.transactions.filter { it.deletedAt == null }
        val trashedTx = snapshot.transactions.filter { it.deletedAt != null }
            .sortedByDescending { it.deletedAt ?: 0L }

        val ymPrefix = month.toString()
        val monthTx = activeTx.filter { it.date.startsWith(ymPrefix) }

        val monthIncome = monthTx.filter { it.type == TransactionType.INCOME && !it.isAdjustment() }.sumOf { it.amount }
        val monthExpenses = monthTx.filter { it.type == TransactionType.EXPENSE && !it.isAdjustment() }.sumOf { it.amount }

        val upcomingBills = monthTx
            .filter { !it.isPaid && it.type == TransactionType.EXPENSE && !it.isAdjustment() }
            .sortedBy { it.date }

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
        val forecast = ForecastEngine.compute(snapshot.settings, activeTx)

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

        return FinTrackUiState(
            selectedMonth = month,
            snapshot = snapshot,
            activeTransactions = activeTx,
            trashedTransactions = trashedTx,
            monthTransactions = monthTx,
            upcomingBills = upcomingBills,
            recurringExpenses = recurringExpenses,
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

    private fun notify(message: String, undoTxId: String? = null) {
        viewModelScope.launch {
            _notices.emit(SnackbarNotice(message, undoTxId))
        }
    }

    fun prevMonth() { _selectedMonth.value = _selectedMonth.value.minusMonths(1) }
    fun nextMonth() { _selectedMonth.value = _selectedMonth.value.plusMonths(1) }
    fun resetToCurrentMonth() { _selectedMonth.value = FormatUtils.torontoYearMonth() }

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
        tags: List<String>
    ) {
        val isNew = existingId == null
        val tx = Transaction(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            amount = amount,
            type = type,
            category = if (type == TransactionType.INCOME) "Income" else category,
            date = date,
            accountId = accountId,
            accountName = accountName,
            accountType = accountType,
            isPaid = isPaid,
            recurrence = recurrence,
            notes = notes.trim(),
            tags = tags.map { it.trim().removePrefix("#") }.filter { it.isNotBlank() }.distinct()
        )
        val budgetWarning = buildBudgetImpactWarning(tx, isNew = isNew)
        val autoSplits = computeAutoIncomeSplits(tx, isNew = isNew)
        val totalAuto = autoSplits.sumOf { it.second }
        val message = when {
            budgetWarning != null -> budgetWarning
            autoSplits.isNotEmpty() -> "Income saved · Auto-allocated ${FormatUtils.formatCurrency(totalAuto)} to ${autoSplits.size} goal${if (autoSplits.size == 1) "" else "s"}"
            isNew -> "Transaction saved"
            else -> "Transaction updated"
        }
        runMutation(
            successMessage = message,
            localAction = {
                repository.upsertTransaction(tx, isNew = isNew)
                if (autoSplits.isNotEmpty()) {
                    repository.contributeMultipleGoals(autoSplits, notePrefix = "Auto-allocate")
                }
            },
            remoteAction = {
                var result = backend.upsertTransaction(tx, isNew = isNew)
                if (result.isSuccess && autoSplits.isNotEmpty()) {
                    for ((goalId, splitAmount) in autoSplits) {
                        val splitRes = backend.contributeToGoal(goalId, splitAmount)
                        if (splitRes.isFailure) {
                            result = splitRes
                            break
                        }
                    }
                }
                result
            }
        )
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
        runMutation(
            successMessage = message,
            localAction = {
                repository.upsertTransaction(tx, isNew = true)
                if (autoSplits.isNotEmpty()) {
                    repository.contributeMultipleGoals(autoSplits, notePrefix = "Auto-allocate")
                }
            },
            remoteAction = {
                var result = backend.upsertTransaction(tx, isNew = true)
                if (result.isSuccess && autoSplits.isNotEmpty()) {
                    for ((goalId, splitAmount) in autoSplits) {
                        val splitRes = backend.contributeToGoal(goalId, splitAmount)
                        if (splitRes.isFailure) {
                            result = splitRes
                            break
                        }
                    }
                }
                result
            }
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
        val tx = repository.snapshot.value.transactions.firstOrNull { it.id == id }
        runMutation(
            successMessage = "Marked as paid",
            localAction = { repository.markTransactionPaid(id) },
            remoteAction = {
                if (tx != null) backend.markTransactionPaid(tx)
                else Result.failure(IllegalArgumentException("Transaction not found"))
            }
        )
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
        val tx = repository.snapshot.value.transactions.firstOrNull { it.id == id }
        runMutation(
            successMessage = "Transaction restored",
            localAction = { repository.restoreTransaction(id) },
            remoteAction = {
                if (tx != null) backend.restoreTransaction(tx)
                else Result.failure(IllegalArgumentException("Transaction not found"))
            }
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
        val tx = uiState.value.recurringExpenses.firstOrNull { it.id == id }
        runMutation(
            successMessage = "Subscription recurrence stopped",
            localAction = { repository.cancelSubscription(id) },
            remoteAction = {
                if (tx != null) backend.cancelSubscription(tx)
                else Result.failure(IllegalArgumentException("Subscription not found"))
            }
        )
    }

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

    fun payCreditCard(cardId: String, amount: Double) {
        runMutation(
            successMessage = "Card payment recorded",
            localAction = { repository.payCreditCard(cardId, amount) },
            remoteAction = { backend.payCreditCard(cardId, amount) }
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
        autoPay: Boolean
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

    fun saveSavingsGoal(
        existingId: String?,
        name: String,
        currentAmount: Double,
        targetAmount: Double,
        targetDate: String?,
        registeredType: RegisteredAccountType?,
        contributionRoom: Double?
    ) {
        val isNew = existingId == null
        val prev = uiState.value.snapshot.savingsGoals.firstOrNull { it.id == existingId }
        val goal = SavingsGoal(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.trim(),
            currentAmount = currentAmount,
            targetAmount = targetAmount,
            targetDate = targetDate?.takeIf { it.isNotBlank() },
            registeredType = registeredType,
            contributionRoom = contributionRoom,
            contributedLast90Days = prev?.contributedLast90Days ?: 0.0
        )
        runMutation(
            successMessage = if (isNew) "Savings goal added" else "Savings goal updated",
            localAction = { repository.upsertSavingsGoal(goal) },
            remoteAction = { backend.upsertSavingsGoal(goal, isNew = isNew) }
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

    fun loadSampleWorkspace() {
        if (isConnected()) {
            notify("Sample workspace is only available in Offline Local mode")
            return
        }
        repository.loadSampleWorkspace()
        notify("Sample budget loaded")
    }
}
