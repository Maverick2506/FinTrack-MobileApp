package com.example.ui.viewmodel

import com.example.data.model.NetWorthSnapshotPoint
import com.example.data.model.Transaction
import com.example.data.remote.AdvisorMessage
import com.example.data.remote.AiUsageStatus
import com.example.data.remote.FinancialAdviceCardData
import com.example.data.remote.LinkableBillOption
import com.example.data.remote.MonthCloseReportData
import com.example.data.remote.SubscriptionSuggestion
import com.example.domain.CashForecast
import com.example.domain.FormatUtils
import java.time.YearMonth

enum class AuthMode {
    NEEDS_LOGIN,
    CONNECTED,
    OFFLINE_LOCAL
}

data class BackendConnectionState(
    val authMode: AuthMode = AuthMode.NEEDS_LOGIN,
    val baseUrl: String = "",
    val isLoggingIn: Boolean = false,
    val isTestingHealth: Boolean = false,
    val isSyncing: Boolean = false,
    val healthStatusMessage: String? = null,
    val serverAiAvailable: Boolean = false,
    val authError: String? = null,
    val syncError: String? = null,
    val lastSyncedMillis: Long? = null
)

data class AdvisorUiState(
    val messages: List<AdvisorMessage> = emptyList(),
    val isSending: Boolean = false,
    val error: String? = null,
    val financialAdvice: FinancialAdviceCardData? = null,
    val isLoadingAdvice: Boolean = false,
    val adviceError: String? = null
)

data class MonthReportUiState(
    val selectedMonth: YearMonth = FormatUtils.torontoYearMonth(),
    val isLoading: Boolean = false,
    val report: MonthCloseReportData? = null,
    val error: String? = null,
    val isLoadingCommentary: Boolean = false,
    val commentary: String? = null,
    val commentaryError: String? = null
)

data class ServerParityState(
    val serverForecast: CashForecast? = null,
    val forecastFallbackActive: Boolean = false,
    val serverSubscriptions: List<Transaction>? = null,
    val subscriptionSuggestions: List<SubscriptionSuggestion> = emptyList(),
    val serverNetWorthHistory: List<NetWorthSnapshotPoint>? = null,
    val forecastEstimateIncome: Boolean = true,
    val aiUsage: AiUsageStatus? = null,
    val payTitle: String? = null,
    val payIncomeNames: List<Pair<String, String>> = emptyList(),
    val payeeSuggestions: List<String> = emptyList(),
    val reviewTransactions: List<Transaction>? = null,
    val isLoadingReview: Boolean = false,
    val linkableRecurringBills: List<LinkableBillOption> = emptyList(),
    val linkableOneOffBills: List<LinkableBillOption> = emptyList(),
    val isLoadingLinkableBills: Boolean = false
)

data class PendingEditSeriesConfirm(
    val title: String,
    val removedUpcomingCount: Int,
    val removedUpcomingTotal: Double,
    val transaction: Transaction,
    val clearTargetAccount: Boolean,
    val clearCreditCard: Boolean,
    val successMessage: String
)

data class PendingPayFromFundConfirm(
    val transaction: Transaction,
    val goalId: String,
    val goalName: String,
    val goalSaved: Double
)

