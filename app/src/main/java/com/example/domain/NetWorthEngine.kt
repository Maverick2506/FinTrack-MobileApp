package com.example.domain

import com.example.data.model.FinTrackSnapshot
import com.example.data.model.InvestmentCategory
import com.example.data.model.NetWorthSnapshotPoint
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class NetWorthTimeframe(val label: String, val lookbackDays: Long?) {
    M1("1M", 30L),
    M3("3M", 90L),
    M6("6M", 180L),
    Y1("1Y", 365L),
    ALL("All", null)
}

data class AssetMixSlice(
    val id: String,
    val label: String,
    val amount: Double,
    val share: Float
)

data class NetWorthSummary(
    val netWorth: Double,
    val totalAssets: Double,
    val totalLiabilities: Double,
    val checkingBalance: Double,
    val savingsBalance: Double,
    val totalInvestments: Double,
    val totalInvestmentCostBasis: Double,
    val unrealizedGain: Double,
    val unrealizedGainPercent: Double,
    val totalActiveDebt: Double,
    val totalCardBalances: Double,
    val debtToAssetPercent: Double,
    val historyPoints: List<NetWorthSnapshotPoint>,
    val periodChangeAmount: Double,
    val periodChangePercent: Double?,
    val periodAssetsChange: Double,
    val periodLiabilitiesChange: Double,
    val assetMix: List<AssetMixSlice>
)

/**
 * Pure domain analytics engine for Net Worth calculation, historical timeline filtering,
 * period growth metrics, investment gain/loss, and asset allocation breakdown.
 */
object NetWorthEngine {

    fun buildPointForSnapshot(
        snapshot: FinTrackSnapshot,
        date: LocalDate = FormatUtils.torontoToday()
    ): NetWorthSnapshotPoint {
        val checking = roundCents(snapshot.settings.checkingBalance)
        val savings = roundCents(snapshot.savingsGoals.sumOf { max(0.0, it.currentAmount) })
        val investments = roundCents(snapshot.settings.investmentAccounts.sumOf { max(0.0, it.currentValue) })
        val activeDebt = roundCents(
            snapshot.debts.filter { it.isActive && it.totalRemaining > 0.0 }.sumOf { it.totalRemaining }
        )
        val cardBalances = roundCents(snapshot.creditCards.sumOf { max(0.0, it.currentBalance) })

        val cashAndSavings = roundCents(max(0.0, checking) + savings)
        val totalAssets = roundCents(cashAndSavings + investments)
        val totalLiabilities = roundCents(activeDebt + cardBalances + max(0.0, -checking))
        val netWorth = roundCents(checking + savings + investments - activeDebt - cardBalances)

        return NetWorthSnapshotPoint(
            date = date.toString(),
            netWorth = netWorth,
            totalAssets = totalAssets,
            totalLiabilities = totalLiabilities,
            investmentsValue = investments,
            cashAndSavings = cashAndSavings
        )
    }

    fun analyze(
        snapshot: FinTrackSnapshot,
        timeframe: NetWorthTimeframe = NetWorthTimeframe.M6,
        today: LocalDate = FormatUtils.torontoToday(),
        overrideHistoryPoints: List<NetWorthSnapshotPoint>? = null
    ): NetWorthSummary {
        val liveToday = buildPointForSnapshot(snapshot, today)
        val checking = roundCents(snapshot.settings.checkingBalance)
        val savings = roundCents(snapshot.savingsGoals.sumOf { max(0.0, it.currentAmount) })
        val investments = snapshot.settings.investmentAccounts
        val totalInvestments = roundCents(investments.sumOf { max(0.0, it.currentValue) })
        val totalCostBasis = roundCents(investments.sumOf { max(0.0, it.costBasis) })
        val unrealizedGain = roundCents(totalInvestments - totalCostBasis)
        val unrealizedGainPct = if (totalCostBasis > 0.0) (unrealizedGain / totalCostBasis) * 100.0 else 0.0

        val activeDebt = roundCents(
            snapshot.debts.filter { it.isActive && it.totalRemaining > 0.0 }.sumOf { it.totalRemaining }
        )
        val cardBalances = roundCents(snapshot.creditCards.sumOf { max(0.0, it.currentBalance) })
        val debtToAssetPct = if (liveToday.totalAssets > 0.0) {
            (liveToday.totalLiabilities / liveToday.totalAssets) * 100.0
        } else 0.0

        // When server history is supplied, use it directly; otherwise merge phone history with live today
        val todayKey = today.toString()
        val mergedHistory = if (overrideHistoryPoints != null) {
            val sortedServer = overrideHistoryPoints.sortedBy { it.date }
            if (sortedServer.isNotEmpty()) sortedServer else listOf(liveToday)
        } else {
            (snapshot.settings.netWorthHistory
                .filterNot { it.date == todayKey } + liveToday)
                .sortedBy { it.date }
        }

        val filteredHistory = if (timeframe.lookbackDays == null) {
            mergedHistory
        } else {
            val cutoff = today.minusDays(timeframe.lookbackDays).toString()
            val withinWindow = mergedHistory.filter { it.date >= cutoff }
            if (withinWindow.size >= 2) withinWindow else mergedHistory.takeLast(2)
        }

        val firstPoint = filteredHistory.firstOrNull()
        val lastPoint = filteredHistory.lastOrNull()
        val hasRange = firstPoint != null && lastPoint != null && filteredHistory.size >= 2
        val periodDelta = if (hasRange) {
            roundCents(lastPoint!!.netWorth - firstPoint!!.netWorth)
        } else 0.0
        val periodDeltaPct = if (hasRange && abs(firstPoint!!.netWorth) > 1.0) {
            (periodDelta / abs(firstPoint.netWorth)) * 100.0
        } else null
        val periodAssetsDelta = if (hasRange) {
            roundCents(lastPoint!!.totalAssets - firstPoint!!.totalAssets)
        } else 0.0
        val periodLiabilitiesDelta = if (hasRange) {
            roundCents(lastPoint!!.totalLiabilities - firstPoint!!.totalLiabilities)
        } else 0.0

        // Build Asset Allocation Mix
        val rawSlices = mutableListOf<Triple<String, String, Double>>()
        if (checking > 0.0) rawSlices.add(Triple("checking", "Checking", checking))
        if (savings > 0.0) rawSlices.add(Triple("savings", "Savings Goals", savings))
        InvestmentCategory.entries.forEach { cat ->
            val catTotal = roundCents(
                investments.filter { it.category == cat }.sumOf { max(0.0, it.currentValue) }
            )
            if (catTotal > 0.0) {
                rawSlices.add(Triple(cat.name.lowercase(), cat.label, catTotal))
            }
        }
        val totalSliceSum = rawSlices.sumOf { it.third }.coerceAtLeast(1.0)
        val assetMix = rawSlices
            .sortedByDescending { it.third }
            .map { (id, label, amt) ->
                AssetMixSlice(
                    id = id,
                    label = label,
                    amount = amt,
                    share = (amt / totalSliceSum).toFloat().coerceIn(0f, 1f)
                )
            }

        return NetWorthSummary(
            netWorth = liveToday.netWorth,
            totalAssets = liveToday.totalAssets,
            totalLiabilities = liveToday.totalLiabilities,
            checkingBalance = checking,
            savingsBalance = savings,
            totalInvestments = totalInvestments,
            totalInvestmentCostBasis = totalCostBasis,
            unrealizedGain = unrealizedGain,
            unrealizedGainPercent = unrealizedGainPct,
            totalActiveDebt = activeDebt,
            totalCardBalances = cardBalances,
            debtToAssetPercent = debtToAssetPct,
            historyPoints = filteredHistory,
            periodChangeAmount = periodDelta,
            periodChangePercent = periodDeltaPct,
            periodAssetsChange = periodAssetsDelta,
            periodLiabilitiesChange = periodLiabilitiesDelta,
            assetMix = assetMix
        )
    }

    private fun roundCents(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
