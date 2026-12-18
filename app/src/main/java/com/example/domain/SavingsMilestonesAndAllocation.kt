package com.example.domain

import com.example.data.model.AllocationMode
import com.example.data.model.SavingsAllocationRule
import com.example.data.model.SavingsGoal
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class SavingsMilestoneTier(
    val title: String,
    val shortLabel: String,
    val thresholdFraction: Double
) {
    FIRST_DEPOSIT("First Deposit", "Started", 0.0001),
    QUARTER("Quarterway", "25%", 0.25),
    HALFWAY("Halfway", "50%", 0.50),
    THREE_QUARTERS("Almost There", "75%", 0.75),
    FUNDED("Goal Funded", "100%", 1.00),
    ON_TRACK("On Pace", "On Pace", -1.0)
}

data class GoalMilestoneBadge(
    val tier: SavingsMilestoneTier,
    val unlocked: Boolean,
    val detail: String
)

data class GoalMilestoneSummary(
    val goalId: String,
    val progressFraction: Double,
    val badges: List<GoalMilestoneBadge>,
    val unlockedCount: Int,
    val totalCount: Int,
    val nextMilestoneTier: SavingsMilestoneTier?,
    val amountToNextMilestone: Double
)

data class PortfolioMilestoneSummary(
    val totalUnlockedBadges: Int,
    val totalPossibleBadges: Int,
    val fundedGoalsCount: Int,
    val onTrackGoalsCount: Int,
    val totalGoalsCount: Int
)

object SavingsMilestoneEngine {

    fun evaluateGoal(goal: SavingsGoal, pacing: SavingsPacingResult): GoalMilestoneSummary {
        val effectiveTarget = goal.effectiveTargetAmount
        val progress = if (effectiveTarget > 0.0) {
            (goal.currentAmount / effectiveTarget).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val badges = buildList {
            add(
                GoalMilestoneBadge(
                    tier = SavingsMilestoneTier.FIRST_DEPOSIT,
                    unlocked = goal.currentAmount > 0.0,
                    detail = if (goal.currentAmount > 0.0) "Funded" else "Make 1st deposit"
                )
            )
            add(
                GoalMilestoneBadge(
                    tier = SavingsMilestoneTier.QUARTER,
                    unlocked = progress >= 0.25,
                    detail = "25% milestone"
                )
            )
            add(
                GoalMilestoneBadge(
                    tier = SavingsMilestoneTier.HALFWAY,
                    unlocked = progress >= 0.50,
                    detail = "50% milestone"
                )
            )
            add(
                GoalMilestoneBadge(
                    tier = SavingsMilestoneTier.THREE_QUARTERS,
                    unlocked = progress >= 0.75,
                    detail = "75% milestone"
                )
            )
            add(
                GoalMilestoneBadge(
                    tier = SavingsMilestoneTier.FUNDED,
                    unlocked = progress >= 1.0,
                    detail = "100% funded"
                )
            )
            if (goal.targetDate != null) {
                val onPace = pacing.status == PacingStatus.ON_TRACK || pacing.status == PacingStatus.REACHED
                add(
                    GoalMilestoneBadge(
                        tier = SavingsMilestoneTier.ON_TRACK,
                        unlocked = onPace,
                        detail = if (onPace) "Hitting target pace" else "Boost monthly pace"
                    )
                )
            }
        }

        val progressTiers = listOf(
            SavingsMilestoneTier.QUARTER,
            SavingsMilestoneTier.HALFWAY,
            SavingsMilestoneTier.THREE_QUARTERS,
            SavingsMilestoneTier.FUNDED
        )
        val nextTier = if (goal.currentAmount <= 0.0 && effectiveTarget > 0.0) {
            SavingsMilestoneTier.FIRST_DEPOSIT
        } else {
            progressTiers.firstOrNull { progress < it.thresholdFraction }
        }
        val amountToNext = when {
            nextTier == null || effectiveTarget <= 0.0 -> 0.0
            nextTier == SavingsMilestoneTier.FIRST_DEPOSIT -> min(25.0, effectiveTarget)
            else -> roundCents(max(0.0, effectiveTarget * nextTier.thresholdFraction - goal.currentAmount))
        }

        return GoalMilestoneSummary(
            goalId = goal.id,
            progressFraction = progress,
            badges = badges,
            unlockedCount = badges.count { it.unlocked },
            totalCount = badges.size,
            nextMilestoneTier = nextTier,
            amountToNextMilestone = amountToNext
        )
    }

    fun evaluatePortfolio(goals: List<SavingsGoal>): PortfolioMilestoneSummary {
        if (goals.isEmpty()) {
            return PortfolioMilestoneSummary(0, 0, 0, 0, 0)
        }
        var unlocked = 0
        var total = 0
        var funded = 0
        var onTrack = 0
        for (goal in goals) {
            val pacing = SavingsPacing.calculate(goal)
            val summary = evaluateGoal(goal, pacing)
            unlocked += summary.unlockedCount
            total += summary.totalCount
            if (summary.progressFraction >= 1.0) funded++
            if (pacing.status == PacingStatus.ON_TRACK || pacing.status == PacingStatus.REACHED) onTrack++
        }
        return PortfolioMilestoneSummary(
            totalUnlockedBadges = unlocked,
            totalPossibleBadges = total,
            fundedGoalsCount = funded,
            onTrackGoalsCount = onTrack,
            totalGoalsCount = goals.size
        )
    }

    private fun roundCents(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}

// --- Automated Deposit Allocation Engine ---

data class AllocationSplitItem(
    val ruleId: String,
    val goalId: String,
    val goalName: String,
    val mode: AllocationMode,
    val ruleValue: Double,
    val requestedAmount: Double,
    val allocatedAmount: Double,
    val cappedByTarget: Boolean,
    val cappedByDeposit: Boolean
)

data class AllocationPlan(
    val depositAmount: Double,
    val splits: List<AllocationSplitItem>,
    val totalAllocated: Double,
    val remainingForChecking: Double,
    val allocatedPercentOfDeposit: Double,
    val hasCappedRules: Boolean
)

object DepositAllocationEngine {

    fun computePlan(
        depositAmount: Double,
        goals: List<SavingsGoal>,
        rules: List<SavingsAllocationRule>
    ): AllocationPlan {
        val cleanDeposit = roundCents(max(0.0, depositAmount))
        if (cleanDeposit <= 0.0 || rules.isEmpty() || goals.isEmpty()) {
            return AllocationPlan(
                depositAmount = cleanDeposit,
                splits = emptyList(),
                totalAllocated = 0.0,
                remainingForChecking = cleanDeposit,
                allocatedPercentOfDeposit = 0.0,
                hasCappedRules = false
            )
        }

        val goalsById = goals.associateBy { it.id }
        val activeRules = rules.filter { it.enabled && it.value > 0.0 && it.goalId in goalsById }
        if (activeRules.isEmpty()) {
            return AllocationPlan(
                depositAmount = cleanDeposit,
                splits = emptyList(),
                totalAllocated = 0.0,
                remainingForChecking = cleanDeposit,
                allocatedPercentOfDeposit = 0.0,
                hasCappedRules = false
            )
        }

        var remainingDeposit = cleanDeposit
        val goalAddedSoFar = mutableMapOf<String, Double>()
        val splits = mutableListOf<AllocationSplitItem>()

        // Process percentage rules first, then fixed dollar rules for deterministic budgeting
        val orderedRules = activeRules.sortedBy { if (it.mode == AllocationMode.PERCENTAGE) 0 else 1 }

        for (rule in orderedRules) {
            val goal = goalsById[rule.goalId] ?: continue
            val rawRequested = when (rule.mode) {
                AllocationMode.PERCENTAGE -> roundCents(cleanDeposit * (rule.value.coerceIn(0.0, 100.0) / 100.0))
                AllocationMode.FIXED -> roundCents(rule.value)
            }
            if (rawRequested <= 0.0) continue

            var amount = rawRequested
            var cappedByTarget = false
            if (rule.stopAtTarget && goal.targetAmount > 0.0) {
                val alreadyAdded = goalAddedSoFar[goal.id] ?: 0.0
                val roomLeftToTarget = roundCents(max(0.0, goal.targetAmount - (goal.currentAmount + alreadyAdded)))
                if (amount > roomLeftToTarget) {
                    amount = roomLeftToTarget
                    cappedByTarget = true
                }
            }

            var cappedByDeposit = false
            if (amount > remainingDeposit) {
                amount = remainingDeposit
                cappedByDeposit = true
            }

            amount = roundCents(max(0.0, amount))
            if (amount > 0.0 || cappedByTarget) {
                remainingDeposit = roundCents(max(0.0, remainingDeposit - amount))
                goalAddedSoFar[goal.id] = roundCents((goalAddedSoFar[goal.id] ?: 0.0) + amount)
                splits.add(
                    AllocationSplitItem(
                        ruleId = rule.id,
                        goalId = goal.id,
                        goalName = goal.name,
                        mode = rule.mode,
                        ruleValue = rule.value,
                        requestedAmount = rawRequested,
                        allocatedAmount = amount,
                        cappedByTarget = cappedByTarget,
                        cappedByDeposit = cappedByDeposit
                    )
                )
            }
        }

        val totalAllocated = roundCents(splits.sumOf { it.allocatedAmount })
        val remainingChecking = roundCents(max(0.0, cleanDeposit - totalAllocated))
        val pct = if (cleanDeposit > 0.0) (totalAllocated / cleanDeposit) * 100.0 else 0.0

        return AllocationPlan(
            depositAmount = cleanDeposit,
            splits = splits,
            totalAllocated = totalAllocated,
            remainingForChecking = remainingChecking,
            allocatedPercentOfDeposit = pct,
            hasCappedRules = splits.any { it.cappedByDeposit || it.cappedByTarget }
        )
    }

    private fun roundCents(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
