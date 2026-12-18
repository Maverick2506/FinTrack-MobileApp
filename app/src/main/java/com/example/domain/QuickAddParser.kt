package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.TransactionType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class QuickAddDraft(
    val type: TransactionType,
    val name: String,
    val amount: Double?,
    val category: String,
    val accountId: String,
    val accountName: String,
    val accountType: AccountType,
    val date: String,
    val isPaid: Boolean,
    val isValid: Boolean,
    val applyToBalance: Boolean? = null
)

object QuickAddParser {

    private val CATEGORY_KEYWORDS: Map<String, List<String>> = mapOf(
        "Food & Drink" to listOf(
            "lunch", "dinner", "breakfast", "coffee", "groceries", "grocery", "cafe",
            "burger", "pizza", "food", "drinks", "beer", "starbucks", "tim",
            "restaurant", "snack", "bakery"
        ),
        "Essentials" to listOf(
            "hydro", "internet", "rent", "utilities", "utility", "electric",
            "electricity", "water", "wifi", "bill", "heat", "insurance", "phone", "mobile"
        ),
        "Subscription" to listOf(
            "netflix", "spotify", "apple", "youtube", "disney", "prime", "gym",
            "fitness", "subscription", "sub", "patreon", "icloud"
        ),
        "Transportation" to listOf(
            "uber", "lyft", "gas", "gasoline", "transit", "bus", "train",
            "presto", "parking", "flight", "taxi"
        ),
        "Entertainment" to listOf(
            "movie", "cinema", "concert", "game", "steam", "theatre", "event", "tickets"
        ),
        "Shopping" to listOf(
            "amazon", "clothes", "shoes", "electronics", "mall", "store", "clothing"
        ),
        "Income" to listOf(
            "salary", "paycheque", "paycheck", "bonus", "freelance", "dividend", "refund", "deposit"
        )
    )

    private val CHECKING_REGEX = Regex("^(checking|chequing|debit|bank)$", RegexOption.IGNORE_CASE)
    private val INCOME_PREFIX_REGEX = Regex("^(paycheque|paycheck|salary|bonus)\\b", RegexOption.IGNORE_CASE)
    private val AMOUNT_REGEX = Regex("(?:^|\\s)\\$?(\\d+(?:\\.\\d{1,2})?)(?=\\s|$)")
    private val DUE_FULL_REGEX = Regex("\\b(?:due|on)\\s+(\\d{4}-\\d{2}-\\d{2})\\b", RegexOption.IGNORE_CASE)
    private val DUE_SHORT_REGEX = Regex("\\b(?:due|on)\\s+(\\d{1,2})[/-](\\d{1,2})\\b", RegexOption.IGNORE_CASE)
    private val DUE_TOMORROW_REGEX = Regex("\\b(?:due|on)\\s+tomorrow\\b", RegexOption.IGNORE_CASE)
    private val DUE_TODAY_REGEX = Regex("\\b(?:due|on)\\s+today\\b", RegexOption.IGNORE_CASE)
    private val DUE_WEEKDAY_REGEX = Regex(
        "\\b(?:due|on)\\s+(sun|mon|tue|wed|thu|fri|sat)(?:day|s|sday|nesday|rsday|urday|r|rs)?\\b",
        RegexOption.IGNORE_CASE
    )
    private val DUE_ALONE_REGEX = Regex("\\bdue\\b", RegexOption.IGNORE_CASE)

    val EXAMPLE_CHIPS = listOf(
        "23.40 lunch visa",
        "120 hydro due fri",
        "+2100 paycheque",
        "$45 dinner checking",
        "16.99 netflix"
    )

    private fun cardKeywords(card: CreditCard): List<String> {
        val lower = card.name.lowercase()
        val keywords = mutableListOf<String>()
        if ("visa" in lower) keywords.add("visa")
        if ("mastercard" in lower || "mc" in lower) {
            keywords.add("mastercard")
            keywords.add("mc")
        }
        if ("amex" in lower || "american express" in lower) {
            keywords.add("amex")
            keywords.add("cobalt")
        }
        lower.split(Regex("\\s+")).forEach { token ->
            if (token.length > 2 && token !in keywords) keywords.add(token)
        }
        return keywords
    }

    fun parse(
        input: String,
        creditCards: List<CreditCard> = emptyList(),
        rules: List<CategoryRule> = emptyList(),
        today: LocalDate = FormatUtils.torontoToday()
    ): QuickAddDraft {
        var text = input.trim()
        if (text.isEmpty()) {
            return QuickAddDraft(
                type = TransactionType.EXPENSE,
                name = "",
                amount = null,
                category = "Other",
                accountId = "checking",
                accountName = "Primary Checking",
                accountType = AccountType.CHECKING,
                date = today.toString(),
                isPaid = true,
                isValid = false
            )
        }

        // 1. Income vs Expense
        var type = TransactionType.EXPENSE
        if (text.startsWith("+")) {
            type = TransactionType.INCOME
            text = text.drop(1).trim()
        } else if (INCOME_PREFIX_REGEX.containsMatchIn(text)) {
            type = TransactionType.INCOME
        }

        // 2. Amount
        var amount: Double? = null
        val amountMatch = AMOUNT_REGEX.find(text)
        if (amountMatch != null) {
            amount = amountMatch.groupValues[1].toDoubleOrNull()
            text = text.replaceRange(amountMatch.range, " ").trim()
        }

        // 3. Date & Paid status
        var date = today
        var isPaid = true
        var dateMatched = false

        val fullMatch = DUE_FULL_REGEX.find(text)
        val shortMatch = DUE_SHORT_REGEX.find(text)
        val tomorrowMatch = DUE_TOMORROW_REGEX.find(text)
        val todayMatch = DUE_TODAY_REGEX.find(text)
        val weekdayMatch = DUE_WEEKDAY_REGEX.find(text)

        when {
            fullMatch != null -> {
                val parsed = FormatUtils.parseDateOrNull(fullMatch.groupValues[1])
                if (parsed != null) {
                    date = parsed
                    isPaid = !date.isAfter(today)
                    dateMatched = true
                }
                text = text.replaceRange(fullMatch.range, " ").trim()
            }
            shortMatch != null -> {
                val m = shortMatch.groupValues[1].toIntOrNull()?.coerceIn(1, 12) ?: today.monthValue
                val d = shortMatch.groupValues[2].toIntOrNull()?.coerceIn(1, 28) ?: today.dayOfMonth
                var candidate = runCatching { LocalDate.of(today.year, m, d) }.getOrDefault(today)
                if (ChronoUnit.DAYS.between(candidate, today) > 60) {
                    candidate = candidate.plusYears(1)
                }
                date = candidate
                isPaid = !date.isAfter(today)
                dateMatched = true
                text = text.replaceRange(shortMatch.range, " ").trim()
            }
            tomorrowMatch != null -> {
                date = today.plusDays(1)
                isPaid = false
                dateMatched = true
                text = text.replaceRange(tomorrowMatch.range, " ").trim()
            }
            weekdayMatch != null -> {
                val targetDow = when (weekdayMatch.groupValues[1].lowercase()) {
                    "sun" -> DayOfWeek.SUNDAY
                    "mon" -> DayOfWeek.MONDAY
                    "tue" -> DayOfWeek.TUESDAY
                    "wed" -> DayOfWeek.WEDNESDAY
                    "thu" -> DayOfWeek.THURSDAY
                    "fri" -> DayOfWeek.FRIDAY
                    else -> DayOfWeek.SATURDAY
                }
                var ahead = (targetDow.value - today.dayOfWeek.value + 7) % 7
                if (ahead == 0) ahead = 7
                date = today.plusDays(ahead.toLong())
                isPaid = false
                dateMatched = true
                text = text.replaceRange(weekdayMatch.range, " ").trim()
            }
            todayMatch != null -> {
                date = today
                isPaid = true
                dateMatched = true
                text = text.replaceRange(todayMatch.range, " ").trim()
            }
        }

        if (!dateMatched && DUE_ALONE_REGEX.containsMatchIn(text)) {
            isPaid = false
            text = DUE_ALONE_REGEX.replace(text, " ").trim()
        }

        // 4. Match Paying Account
        var accountId = "checking"
        var accountName = "Primary Checking"
        var accountType = AccountType.CHECKING
        var accountMentioned = false

        val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }.toMutableList()
        for (i in tokens.indices.reversed()) {
            val token = tokens[i].lowercase()
            if (CHECKING_REGEX.matches(token)) {
                accountMentioned = true
                tokens.removeAt(i)
                break
            }
            if (type != TransactionType.INCOME) {
                val card = creditCards.firstOrNull { token in cardKeywords(it) }
                if (card != null) {
                    accountId = card.id
                    accountName = card.name
                    accountType = AccountType.CREDIT_CARD
                    accountMentioned = true
                    tokens.removeAt(i)
                    break
                }
            }
        }
        if (accountMentioned) {
            text = tokens.joinToString(" ")
        }

        // 5. Category from custom rules first, then keyword map
        val lower = text.lowercase()
        var category = if (type == TransactionType.INCOME) "Income" else "Other"
        val matchedRule = rules.firstOrNull { rule ->
            rule.matchText.isNotBlank() && lower.contains(rule.matchText.lowercase())
        }
        if (matchedRule != null) {
            category = matchedRule.category
            if (!accountMentioned && !matchedRule.accountName.isNullOrBlank()) {
                val ruleCard = creditCards.firstOrNull {
                    it.name.equals(matchedRule.accountName, ignoreCase = true)
                }
                if (ruleCard != null) {
                    accountId = ruleCard.id
                    accountName = ruleCard.name
                    accountType = AccountType.CREDIT_CARD
                }
            }
        } else {
            for ((cat, words) in CATEGORY_KEYWORDS) {
                if (words.any { w -> Regex("\\b$w\\b", RegexOption.IGNORE_CASE).containsMatchIn(lower) }) {
                    category = cat
                    break
                }
            }
        }

        // 6. Clean display title
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        val finalName = if (cleaned.isNotEmpty()) {
            cleaned.replaceFirstChar { it.uppercaseChar() }
        } else {
            when {
                category != "Other" -> category
                type == TransactionType.INCOME -> "Income"
                else -> "Expense"
            }
        }

        val isValid = amount != null && amount > 0.0 && finalName.isNotBlank()
        val applyToBalance = computeApplyToBalance(
            type = type,
            accountType = accountType,
            date = date,
            today = today
        )

        return QuickAddDraft(
            type = type,
            name = finalName,
            amount = amount,
            category = category,
            accountId = accountId,
            accountName = accountName,
            accountType = accountType,
            date = date.toString(),
            isPaid = isPaid,
            isValid = isValid,
            applyToBalance = applyToBalance
        )
    }

    fun computeApplyToBalance(
        type: TransactionType,
        accountType: AccountType,
        date: LocalDate,
        today: LocalDate
    ): Boolean? {
        if (type != TransactionType.EXPENSE || accountType != AccountType.CREDIT_CARD) {
            return null
        }
        val daysAgo = ChronoUnit.DAYS.between(date, today)
        return if (daysAgo in 0L..2L) true else null
    }
}
