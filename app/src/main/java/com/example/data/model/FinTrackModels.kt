package com.example.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

@Serializable
enum class Recurrence(val label: String, val monthlyMultiplier: Double) {
    NONE("One-time", 0.0),
    WEEKLY("Weekly", 52.0 / 12.0),
    BI_WEEKLY("Bi-weekly", 26.0 / 12.0),
    MONTHLY("Monthly", 1.0),
    YEARLY("Yearly", 1.0 / 12.0);

    companion object {
        fun fromKey(raw: String): Recurrence = when (raw.lowercase()) {
            "weekly" -> WEEKLY
            "bi-weekly", "biweekly" -> BI_WEEKLY
            "monthly" -> MONTHLY
            "yearly", "annually" -> YEARLY
            else -> NONE
        }
    }
}

@Serializable
enum class AccountType {
    CHECKING,
    CREDIT_CARD,
    DEBT,
    SAVINGS_GOAL
}

@Serializable
data class Transaction(
    val id: String,
    val name: String,
    val amount: Double,
    val type: TransactionType = TransactionType.EXPENSE,
    val category: String = "Other",
    val date: String, // YYYY-MM-DD (Toronto day)
    val accountId: String = "checking",
    val accountName: String = "Primary Checking",
    val accountType: AccountType = AccountType.CHECKING,
    val toAccountId: String? = null,
    val toAccountName: String? = null,
    val isPaid: Boolean = true,
    val recurrence: Recurrence = Recurrence.NONE,
    val recurringGroupId: String? = null,
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val isTaxExclusive: Boolean? = null,
    val taxRate: Double? = null,
    val baseAmount: Double? = null,
    val needsReview: Boolean = false,
    val deletedAt: Long? = null,
    val clientRef: String? = null,
    val nextTransactionId: String? = null,
    val lastPaidDate: String? = null,
    val hasScheduledCharge: Boolean = true
)

fun Transaction.isAdjustment(): Boolean = category.equals("Adjustment", ignoreCase = true)

@Serializable
data class CreditCardFundBill(
    val billId: String,
    val title: String,
    val date: String? = null,
    val amount: Double = 0.0,
    val recurringGroupId: String? = null,
    val goalId: String,
    val goalName: String,
    val saved: Double = 0.0,
    val use: Double = 0.0
)

@Serializable
data class CardScheduledPayment(
    val id: String,
    val amount: Double,
    val date: String? = null,
    val name: String? = null,
    val projectedBalance: Double? = null
)

@Serializable
data class CreditCardStatementInfo(
    val statementBalance: Double = 0.0,
    val dueDate: String? = null,
    val scheduledPayment: CardScheduledPayment? = null
)

@Serializable
data class CreditCard(
    val id: String,
    val name: String,
    val currentBalance: Double,
    val creditLimit: Double,
    val dueDate: String? = null, // YYYY-MM-DD
    val statementDay: Int? = null,
    val apr: Double = 19.99,
    val fundBills: List<CreditCardFundBill> = emptyList(),
    val statement: CreditCardStatementInfo? = null
)

@Serializable
data class Debt(
    val id: String,
    val name: String,
    val totalAmount: Double,
    val totalRemaining: Double,
    val monthlyPayment: Double,
    val paymentFrequency: Recurrence = Recurrence.MONTHLY,
    val interestRate: Double? = null,
    val autoPay: Boolean = false,
    val nextDueDate: String? = null,
    val isActive: Boolean = true
)

@Serializable
enum class RegisteredAccountType(val label: String, val fullName: String) {
    TFSA("TFSA", "Tax-Free Savings Account"),
    RRSP("RRSP", "Registered Retirement Savings Plan"),
    FHSA("FHSA", "First Home Savings Account")
}

@Serializable
data class SinkingFundLinkedBill(
    val recurringGroupId: String? = null,
    val title: String = "",
    val ended: Boolean = false,
    val oneOff: Boolean = false,
    val recurrence: String? = null,
    val amount: Double = 0.0,
    val nextDate: String? = null,
    val fromChecking: Boolean = true,
    val cardId: String? = null
)

@Serializable
data class SinkingFundMonthlyTransfer(
    val recurringGroupId: String? = null,
    val amount: Double = 0.0,
    val dates: List<String> = emptyList(),
    val until: String? = null,
    val count: Int = 0
)

@Serializable
data class SinkingFundInfo(
    val linkedBill: SinkingFundLinkedBill? = null,
    val targetAmount: Double = 0.0,
    val dueDate: String? = null,
    val remaining: Double = 0.0,
    val monthly: Double = 0.0,
    val saved: Double = 0.0,
    val ready: Boolean = false,
    val overdue: Boolean = false,
    val done: Boolean = false,
    val paidOn: String? = null,
    val billInForecast: Boolean = false,
    val monthlyTransfer: SinkingFundMonthlyTransfer? = null
)

@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    val currentAmount: Double,
    val targetAmount: Double,
    val targetDate: String? = null, // YYYY-MM-DD
    val registeredType: RegisteredAccountType? = null,
    val contributionRoom: Double? = null,
    val roomYear: Int? = null,
    val contributedLast90Days: Double = 0.0,
    val linkedRecurringGroupId: String? = null,
    val sinkingFund: SinkingFundInfo? = null
) {
    val effectiveTargetAmount: Double
        get() = when {
            targetAmount > 0.0 -> targetAmount
            (sinkingFund?.targetAmount ?: 0.0) > 0.0 -> sinkingFund!!.targetAmount
            else -> 0.0
        }
}

@Serializable
data class CategoryBudget(
    val category: String,
    val monthlyLimit: Double
)

@Serializable
data class CategoryRule(
    val id: String,
    val matchText: String,
    val category: String,
    val accountName: String? = null
)

@Serializable
enum class AllocationMode(val label: String) {
    PERCENTAGE("Percent"),
    FIXED("Fixed $")
}

@Serializable
data class SavingsAllocationRule(
    val id: String,
    val goalId: String,
    val mode: AllocationMode = AllocationMode.PERCENTAGE,
    val value: Double,
    val enabled: Boolean = true,
    val stopAtTarget: Boolean = true
)

@Serializable
enum class InvestmentCategory(val label: String) {
    STOCKS_ETFS("Stocks & ETFs"),
    REGISTERED("TFSA / RRSP / FHSA"),
    RETIREMENT("401k / Pension"),
    CRYPTO("Crypto"),
    REAL_ESTATE("Real Estate"),
    OTHER("Other Asset")
}

@Serializable
data class InvestmentAccount(
    val id: String,
    val name: String,
    val institution: String = "",
    val category: InvestmentCategory = InvestmentCategory.STOCKS_ETFS,
    val currentValue: Double,
    val costBasis: Double = 0.0,
    val tickerOrNotes: String = "",
    val lastUpdatedDate: String = ""
)

@Serializable
enum class AppThemePreset(
    val displayName: String,
    val tagline: String,
    val isLight: Boolean
) {
    WEALTHSIMPLE_LIGHT("Wealthsimple", "Warm ivory, crisp ink & sage", true),
    WEALTHSIMPLE_DARK("Wealthsimple Noir", "Matte charcoal & soft mint", false),
    OBSIDIAN("Obsidian", "Deep zinc glass & emerald", false),
    NORDIC_LIGHT("Nordic Mint", "Cool alabaster & pine teal", true),
    MIDNIGHT_INDIGO("Midnight Navy", "Private-banking navy & cyan", false)
}

@Serializable
data class NetWorthSnapshotPoint(
    val date: String, // YYYY-MM-DD
    val netWorth: Double,
    val totalAssets: Double,
    val totalLiabilities: Double,
    val investmentsValue: Double = 0.0,
    val cashAndSavings: Double = 0.0
)

@Serializable
data class FinTrackSettings(
    val checkingBalance: Double = 0.0,
    val forecastBuffer: Double = 200.0,
    val expectedPayAmount: Double? = null,
    val expectedPayCadence: Recurrence = Recurrence.BI_WEEKLY,
    val expectedPayNextDate: String? = null, // YYYY-MM-DD
    val debtInterestEnabled: Boolean = true,
    val budgetWarningThresholdPercent: Int = 80,
    val budgetNotificationsEnabled: Boolean = true,
    val billRemindersEnabled: Boolean = true,
    val billReminderLeadDays: Int = 3,
    val recentQuickAdds: List<String> = emptyList(),
    val allocationRules: List<SavingsAllocationRule> = emptyList(),
    val autoAllocateIncomeEnabled: Boolean = false,
    val investmentAccounts: List<InvestmentAccount> = emptyList(),
    val netWorthHistory: List<NetWorthSnapshotPoint> = emptyList(),
    val paychequeRolloverEnabled: Boolean = true,
    val paychequeNeedsPercent: Int = 50,
    val paychequeWantsPercent: Int = 30,
    val paychequeSavingsPercent: Int = 20,
    val appTheme: AppThemePreset = AppThemePreset.WEALTHSIMPLE_LIGHT
)

@Serializable
data class FinTrackSnapshot(
    val transactions: List<Transaction> = emptyList(),
    val creditCards: List<CreditCard> = emptyList(),
    val debts: List<Debt> = emptyList(),
    val savingsGoals: List<SavingsGoal> = emptyList(),
    val budgets: List<CategoryBudget> = emptyList(),
    val rules: List<CategoryRule> = emptyList(),
    val settings: FinTrackSettings = FinTrackSettings(),
    val dashboardNetBalance: Double? = null,
    val dashboardMonthIncome: Double? = null,
    val dashboardMonthSpending: Double? = null,
    val dashboardMonthSummaryMonth: String? = null,
    val hasDashboardChecking: Boolean = true
)
