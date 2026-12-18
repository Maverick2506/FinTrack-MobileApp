package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToLong

enum class ReceiptConfidence(val label: String) {
    HIGH("High Match"),
    MEDIUM("Verify Details"),
    LOW("Manual Check")
}

data class ParsedReceipt(
    val merchantName: String,
    val totalAmount: Double?,
    val subtotalAmount: Double?,
    val taxAmount: Double?,
    val date: String,
    val category: String,
    val accountId: String,
    val accountName: String,
    val accountType: AccountType,
    val notes: String,
    val rawText: String,
    val confidence: ReceiptConfidence
)

/**
 * Pure domain parser that transforms raw on-device OCR receipt lines into a structured
 * FinTrack transaction draft with merchant detection, total/subtotal/tax extraction,
 * date parsing, custom category rule matching, and payment card detection.
 */
object ReceiptParser {

    private val MONEY_REGEX = Regex("(?<!\\d)\\$?\\s*(\\d{1,5}(?:,\\d{3})*(?:\\.\\d{2}))(?!\\d)")
    private val ISO_DATE_REGEX = Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b")
    private val SLASH_DATE_REGEX = Regex("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](20\\d{2}|\\d{2})\\b")
    private val NAMED_MONTH_FIRST_REGEX = Regex(
        "\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2}),?\\s+(20\\d{2}|\\d{2})\\b",
        RegexOption.IGNORE_CASE
    )
    private val NAMED_DAY_FIRST_REGEX = Regex(
        "\\b(\\d{1,2})\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*\\.?\\s+(20\\d{2}|\\d{2})\\b",
        RegexOption.IGNORE_CASE
    )

    private val MERCHANT_NOISE_REGEX = Regex(
        "^(welcome|thank\\s*you|thanks|receipt|customer\\s*copy|merchant\\s*copy|store\\s*#?\\d*|tel|phone|fax|www\\.|http|order\\s*#|invoice|gst|hst|pst|cashier|server|table|date|time|terminal|approved|visa|mastercard|amex|interac|debit|credit|\\d+[\\s\\-.,/:]*\\d*)$",
        RegexOption.IGNORE_CASE
    )
    private val ADDRESS_NOISE_REGEX = Regex(
        "\\b(st\\.?|ave\\.?|blvd\\.?|rd\\.?|dr\\.?|street|avenue|road|suite|unit|postal|ontario|toronto|canada|usa|[A-Z]\\d[A-Z]\\s?\\d[A-Z]\\d)\\b",
        RegexOption.IGNORE_CASE
    )
    private val PHONE_REGEX = Regex("\\(?\\d{3}\\)?[\\s.-]?\\d{3}[\\s.-]?\\d{4}")

    private val TOTAL_PRIORITY_REGEX = Regex(
        "\\b(grand\\s*total|total\\s*due|amount\\s*due|balance\\s*due|net\\s*total|total\\s*paid|purchase\\s*total|total)\\b",
        RegexOption.IGNORE_CASE
    )
    private val TOTAL_EXCLUDE_REGEX = Regex(
        "\\b(sub[\\s-]*total|before\\s*tax|tax|hst|gst|pst|vat|tip|gratuity|change|cash\\s*back|savings|saved|discount|items|qty|points)\\b",
        RegexOption.IGNORE_CASE
    )
    private val PAYMENT_TOTAL_REGEX = Regex(
        "\\b(visa|mastercard|amex|interac|debit|credit|amount|charged|paid|sale)\\b",
        RegexOption.IGNORE_CASE
    )
    private val SUBTOTAL_REGEX = Regex("\\bsub[\\s-]*total\\b", RegexOption.IGNORE_CASE)
    private val TAX_REGEX = Regex("\\b(hst|gst|pst|vat|sales\\s*tax|tax)\\b", RegexOption.IGNORE_CASE)

    private val CATEGORY_KEYWORDS: Map<String, List<String>> = mapOf(
        "Food & Drink" to listOf(
            "grocery", "groceries", "supermarket", "market", "no frills", "loblaws", "metro",
            "sobeys", "freshco", "whole foods", "trader joe", "farm boy", "food basics",
            "coffee", "cafe", "starbucks", "tim hortons", "bakery", "pizza", "burger",
            "restaurant", "bistro", "grill", "sushi", "kitchen", "bar", "pub", "diner",
            "mcdonald", "subway", "chipotle", "wendy", "popeyes", "uber eats", "doordash"
        ),
        "Transportation" to listOf(
            "shell", "esso", "petro", "chevron", "mobil", "sunoco", "gas", "fuel", "petrol",
            "uber", "lyft", "taxi", "presto", "transit", "parking", "park", "impark", "green p",
            "airline", "air canada", "porter", "auto", "car wash", "tire"
        ),
        "Essentials" to listOf(
            "shoppers", "rexall", "pharmacy", "drug", "cvs", "walgreens", "medical", "dental",
            "clinic", "hydro", "bell", "rogers", "telus", "fido", "internet", "hardware",
            "home depot", "canadian tire", "lowes", "rona", "insurance", "cleaners", "laundry"
        ),
        "Shopping" to listOf(
            "walmart", "costco", "target", "amazon", "best buy", "ikea", "winners", "marshalls",
            "indigo", "sephora", "uniqlo", "zara", "h&m", "nike", "adidas", "apple store",
            "dollarama", "staples", "clothing", "apparel", "outlet", "boutique"
        ),
        "Entertainment" to listOf(
            "cineplex", "cinema", "movie", "theatre", "theater", "ticketmaster", "concert",
            "museum", "bowling", "arcade", "game", "steam", "playstation", "nintendo"
        ),
        "Subscription" to listOf(
            "goodlife", "fit4less", "planet fitness", "ymca", "gym", "netflix", "spotify",
            "membership", "monthly plan"
        )
    )

    fun parse(
        rawText: String,
        creditCards: List<CreditCard> = emptyList(),
        rules: List<CategoryRule> = emptyList(),
        today: LocalDate = FormatUtils.torontoToday()
    ): ParsedReceipt {
        val lines = rawText
            .lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        val merchant = extractMerchant(lines)
        val subtotal = extractLabeledAmount(lines, SUBTOTAL_REGEX)
        val tax = extractLabeledAmount(lines, TAX_REGEX)
        val total = extractTotalAmount(lines, subtotal, tax)
        val parsedDate = extractDate(lines, today)
        val (category, matchedRuleAccount) = inferCategory(merchant, rawText, rules)
        val (accountId, accountName, accountType) = inferAccount(rawText, matchedRuleAccount, creditCards)

        val notesParts = buildList {
            add("Scanned receipt")
            if (subtotal != null) add("Subtotal ${FormatUtils.formatCurrency(subtotal)}")
            if (tax != null) add("Tax ${FormatUtils.formatCurrency(tax)}")
        }

        val hasMerchant = merchant.isNotBlank() && merchant != "Scanned Receipt"
        val confidence = when {
            hasMerchant && total != null && total > 0.0 && parsedDate != null -> ReceiptConfidence.HIGH
            total != null && total > 0.0 -> ReceiptConfidence.MEDIUM
            else -> ReceiptConfidence.LOW
        }

        return ParsedReceipt(
            merchantName = merchant,
            totalAmount = total,
            subtotalAmount = subtotal,
            taxAmount = tax,
            date = (parsedDate ?: today).toString(),
            category = category,
            accountId = accountId,
            accountName = accountName,
            accountType = accountType,
            notes = notesParts.joinToString(" · "),
            rawText = rawText.trim(),
            confidence = confidence
        )
    }

    private fun extractMerchant(lines: List<String>): String {
        val topCandidates = lines.take(7)
        for (line in topCandidates) {
            val letters = line.count { it.isLetter() }
            if (letters < 3 || line.length > 42) continue
            if (MERCHANT_NOISE_REGEX.matches(line)) continue
            if (PHONE_REGEX.containsMatchIn(line)) continue
            if (ADDRESS_NOISE_REGEX.containsMatchIn(line)) continue
            if (MONEY_REGEX.containsMatchIn(line)) continue
            if (ISO_DATE_REGEX.containsMatchIn(line) || SLASH_DATE_REGEX.containsMatchIn(line)) continue

            val cleaned = line
                .replace(Regex("[^A-Za-z0-9&'\\-\\s.]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.count { it.isLetter() } >= 3) {
                return toDisplayCase(cleaned)
            }
        }
        return "Scanned Receipt"
    }

    private fun toDisplayCase(text: String): String {
        val isAllUpper = text.none { it.isLowerCase() }
        if (!isAllUpper) return text
        return text.split(" ").joinToString(" ") { word ->
            if (word.length <= 2 && word.all { it.isLetter() }) word.uppercase(Locale.US)
            else word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    private fun extractAmountsOnLine(line: String): List<Double> {
        return MONEY_REGEX.findAll(line)
            .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
            .filter { it in 0.01..99999.99 }
            .map { roundCents(it) }
            .toList()
    }

    private fun extractLabeledAmount(lines: List<String>, labelRegex: Regex): Double? {
        for (i in lines.indices.reversed()) {
            val line = lines[i]
            if (!labelRegex.containsMatchIn(line)) continue
            val onLine = extractAmountsOnLine(line)
            if (onLine.isNotEmpty()) return onLine.last()
            if (i + 1 < lines.size) {
                val nextLineAmounts = extractAmountsOnLine(lines[i + 1])
                if (nextLineAmounts.size == 1) return nextLineAmounts.first()
            }
        }
        return null
    }

    private fun extractTotalAmount(
        lines: List<String>,
        subtotal: Double?,
        tax: Double?
    ): Double? {
        // Pass 1: Explicit TOTAL lines (searching from bottom up since totals sit near receipt bottom)
        val totalCandidates = mutableListOf<Double>()
        for (i in lines.indices.reversed()) {
            val line = lines[i]
            if (!TOTAL_PRIORITY_REGEX.containsMatchIn(line)) continue
            if (TOTAL_EXCLUDE_REGEX.containsMatchIn(line)) continue

            val onLine = extractAmountsOnLine(line)
            if (onLine.isNotEmpty()) {
                totalCandidates.add(onLine.last())
                continue
            }
            if (i + 1 < lines.size) {
                val nextAmounts = extractAmountsOnLine(lines[i + 1])
                if (nextAmounts.size == 1) {
                    totalCandidates.add(nextAmounts.first())
                }
            }
        }
        if (totalCandidates.isNotEmpty()) {
            return totalCandidates.maxOrNull()
        }

        // Pass 2: Card/payment authorization amount lines (e.g., "VISA $42.50")
        for (i in lines.indices.reversed()) {
            val line = lines[i]
            if (!PAYMENT_TOTAL_REGEX.containsMatchIn(line)) continue
            if (TOTAL_EXCLUDE_REGEX.containsMatchIn(line)) continue
            val onLine = extractAmountsOnLine(line)
            if (onLine.isNotEmpty()) return onLine.last()
        }

        // Pass 3: Subtotal + Tax reconstruction
        if (subtotal != null && tax != null) {
            return roundCents(subtotal + tax)
        }

        // Pass 4: Fallback to largest realistic money value on the receipt
        val allAmounts = lines.flatMap { extractAmountsOnLine(it) }
        return allAmounts.maxOrNull()
    }

    private fun extractDate(lines: List<String>, today: LocalDate): LocalDate? {
        val minYear = today.year - 3
        val maxYear = today.year + 1

        fun validate(year: Int, month: Int, day: Int): LocalDate? {
            if (year !in minYear..maxYear) return null
            return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }

        fun normalizeYear(raw: Int): Int = if (raw < 100) 2000 + raw else raw

        for (line in lines) {
            ISO_DATE_REGEX.find(line)?.let { m ->
                val y = m.groupValues[1].toIntOrNull() ?: return@let
                val mo = m.groupValues[2].toIntOrNull() ?: return@let
                val d = m.groupValues[3].toIntOrNull() ?: return@let
                validate(y, mo, d)?.let { return it }
            }

            NAMED_MONTH_FIRST_REGEX.find(line)?.let { m ->
                val mo = parseMonthName(m.groupValues[1]) ?: return@let
                val d = m.groupValues[2].toIntOrNull() ?: return@let
                val y = m.groupValues[3].toIntOrNull()?.let(::normalizeYear) ?: return@let
                validate(y, mo, d)?.let { return it }
            }

            NAMED_DAY_FIRST_REGEX.find(line)?.let { m ->
                val d = m.groupValues[1].toIntOrNull() ?: return@let
                val mo = parseMonthName(m.groupValues[2]) ?: return@let
                val y = m.groupValues[3].toIntOrNull()?.let(::normalizeYear) ?: return@let
                validate(y, mo, d)?.let { return it }
            }

            SLASH_DATE_REGEX.find(line)?.let { m ->
                val p1 = m.groupValues[1].toIntOrNull() ?: return@let
                val p2 = m.groupValues[2].toIntOrNull() ?: return@let
                val y = m.groupValues[3].toIntOrNull()?.let(::normalizeYear) ?: return@let
                // Prefer MM/DD/YYYY (North American receipts), fall back to DD/MM/YYYY if first > 12
                val candidate = if (p1 in 1..12 && p2 in 1..31) {
                    validate(y, p1, p2)
                } else if (p2 in 1..12 && p1 in 1..31) {
                    validate(y, p2, p1)
                } else null
                if (candidate != null) return candidate
            }
        }
        return null
    }

    private fun parseMonthName(token: String): Int? = when (token.lowercase(Locale.US).take(3)) {
        "jan" -> 1
        "feb" -> 2
        "mar" -> 3
        "apr" -> 4
        "may" -> 5
        "jun" -> 6
        "jul" -> 7
        "aug" -> 8
        "sep" -> 9
        "oct" -> 10
        "nov" -> 11
        "dec" -> 12
        else -> null
    }

    private fun inferCategory(
        merchant: String,
        rawText: String,
        rules: List<CategoryRule>
    ): Pair<String, String?> {
        val searchHaystack = "$merchant\n$rawText".lowercase(Locale.US)

        // 1. Honor user's custom category rules first
        val matchedRule = rules.firstOrNull { rule ->
            rule.matchText.isNotBlank() && searchHaystack.contains(rule.matchText.lowercase(Locale.US))
        }
        if (matchedRule != null) {
            return matchedRule.category to matchedRule.accountName
        }

        // 2. Match merchant/item keywords
        for ((category, keywords) in CATEGORY_KEYWORDS) {
            if (keywords.any { kw -> searchHaystack.contains(kw) }) {
                return category to null
            }
        }
        return "Other" to null
    }

    private fun inferAccount(
        rawText: String,
        ruleAccountName: String?,
        creditCards: List<CreditCard>
    ): Triple<String, String, AccountType> {
        if (!ruleAccountName.isNullOrBlank()) {
            val matched = creditCards.firstOrNull { it.name.equals(ruleAccountName, ignoreCase = true) }
            if (matched != null) {
                return Triple(matched.id, matched.name, AccountType.CREDIT_CARD)
            }
        }

        val lower = rawText.lowercase(Locale.US)
        val cardHints = listOf(
            "amex" to listOf("amex", "american express", "cobalt"),
            "visa" to listOf("visa"),
            "mastercard" to listOf("mastercard", "master card")
        )
        for ((_, receiptTerms) in cardHints) {
            if (receiptTerms.any { it in lower }) {
                val card = creditCards.firstOrNull { c ->
                    val cname = c.name.lowercase(Locale.US)
                    receiptTerms.any { it in cname }
                }
                if (card != null) {
                    return Triple(card.id, card.name, AccountType.CREDIT_CARD)
                }
            }
        }
        return Triple("checking", "Primary Checking", AccountType.CHECKING)
    }

    private fun roundCents(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
