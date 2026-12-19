package com.example.domain

import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Transaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class NotificationTextFields(
    val title: String? = null,
    val text: String? = null,
    val bigText: String? = null,
    val subText: String? = null
)

sealed class PaymentParseOutcome {
    data class Ignored(val reason: String) : PaymentParseOutcome()

    data class Parsed(
        val amount: Double?,
        val originalForeignAmount: String?,
        val merchant: String?,
        val cardHint: String?,
        val cardLast4: String?,
        val rawText: String,
        val isIncomplete: Boolean
    ) : PaymentParseOutcome()
}

object PaymentNotificationParser {

    const val PKG_GOOGLE_WALLET = "com.google.android.apps.walletnfcrel"
    const val PKG_SAMSUNG_PAY = "com.samsung.android.spay"
    const val PKG_GOOGLE_PLAY_SERVICES = "com.google.android.gms"

    val DEFAULT_ENABLED_PACKAGES: Set<String> = setOf(
        PKG_GOOGLE_WALLET,
        PKG_SAMSUNG_PAY
    )

    private val TORONTO_ZONE: ZoneId = ZoneId.of("America/Toronto")
    private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    private val IGNORED_DECLINED_REGEX = Regex(
        """\b(declined|failed|unsuccessful|insufficient funds|not approved|rejected|could not be completed|couldn't be completed|unable to process|payment error|transaction cancelled|transaction canceled|payment cancelled|payment canceled|reversed)\b""",
        RegexOption.IGNORE_CASE
    )

    // Real refunds only — never match generic "credit" (e.g. "credit card") or "cashback" reward notes on real purchases.
    private val IGNORED_REFUND_REGEX = Regex(
        """\b(refund|refunded|refunds|credit issued|credited back|credited to your|purchase credited|amount credited|statement credit|merchant credit|money back|return processed|chargeback|reimbursed)\b""",
        RegexOption.IGNORE_CASE
    )

    // Promo / marketing / reward-only notifications (only applied when the notification is NOT a strong payment)
    private val IGNORED_PROMO_REGEX = Regex(
        """\b(promo|promotion|special offer|limited time offer|exclusive offer|offer|deal|deals|discount|discounts|\d+%\s*off|save up to|earn|earned|earning|cashback|cash back|bonus points|reward available|rewards? waiting|refer a friend|win a|enter to win|activate offer|redeem)\b""",
        RegexOption.IGNORE_CASE
    )

    private val IGNORED_OTP_REGEX = Regex(
        """\b(verification code|one[- ]time (passcode|code|password|pin)|otp|security code|2fa|two[- ]factor|login code|sign[- ]in code|confirm your identity|authentication code|do not share this code)\b""",
        RegexOption.IGNORE_CASE
    )

    private val IGNORED_CARD_LIFECYCLE_REGEX = Regex(
        """\b(card added|added to (google |samsung )?(wallet|pay)|ready (for|to) (tap|pay|use)|card activated|card removed|removed from (google |samsung )?(wallet|pay)|card updated|card expired|card expiring|default card|set as default|digital card ready)\b""",
        RegexOption.IGNORE_CASE
    )

    // Foreign currency amounts must be checked BEFORE generic $ so US$12.50 isn't parsed as CAD $12.50.
    private val FOREIGN_AMOUNT_PATTERNS: List<Regex> = listOf(
        Regex("""(?i)\b(?:US\$|USD|EUR|GBP|AUD|NZD|MXN|JPY|CHF|INR|HKD|SGD|CNY|RMB|SEK|NOK|DKK|PLN|BRL|KRW)\s*\d[\d,\s]*(?:[.,]\d{1,2})?"""),
        Regex("""(?i)\d[\d,\s]*(?:[.,]\d{1,2})?\s*(?:US\$|USD|EUR|GBP|AUD|NZD|MXN|JPY|CHF|INR|HKD|SGD|CNY|RMB|SEK|NOK|DKK|PLN|BRL|KRW)\b"""),
        Regex("""[€£¥₹₩]\s*\d[\d,\s]*(?:[.,]\d{1,2})?"""),
        Regex("""\d[\d,\s]*(?:[.,]\d{1,2})?\s*[€£¥₹₩]""")
    )

    // CAD / local dollar formats: "CA$12.50", "C$12.50", "CAD 12.50", "$12.50", "$1,234.56", "12,50 $", "1 234,56 $"
    private val CAD_PREFIX_AMOUNT_REGEX = Regex(
        """(?i)(?<![A-Za-z])(?:CA\$|C\$|CAD\s*\$?|[$])\s*(\d{1,3}(?:[,\s]\d{3})+|\d+)(?:([.,])(\d{2}))?(?![\dA-Za-z])"""
    )

    private val CAD_SUFFIX_AMOUNT_REGEX = Regex(
        """(?i)(?<![\dA-Za-z])(\d{1,3}(?:[\s\u00A0]\d{3})+|\d+)(?:,(\d{2})|\.(\d{2}))?\s*\$(?:\s*(?:CA|CAD))?(?![A-Za-z])"""
    )

    private val GENERIC_TITLES = setOf(
        "google wallet",
        "google pay",
        "google play services",
        "samsung pay",
        "samsung wallet",
        "wallet",
        "payment",
        "payment alert",
        "payment confirmation",
        "payment notification",
        "purchase",
        "purchase alert",
        "purchase notification",
        "transaction",
        "transaction alert",
        "card alert",
        "card transaction",
        "tap to pay",
        "debit alert",
        "credit card alert",
        "spending alert",
        "new transaction",
        "new purchase"
    )

    // Strong payment verbs/terms that override promo/cashback keywords when paired with an amount
    private val STRONG_PAYMENT_WORD_REGEX = Regex(
        """\b(paid|payment|purchase|purchased|charged|spent|transaction|tapped|tap to pay|contactless|authorized|authorised|pos|approved|bill pay|checkout)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PAYMENT_SIGNAL_REGEX = Regex(
        """\b(paid|payment|purchase|purchased|charged|spent|transaction|tapped|tap to pay|contactless|authorized|authorised|debit|pos|approved|bill pay|checkout|merchant|card ending)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CARD_BRAND_WITH_LAST4_REGEX = Regex(
        """(?i)\b((?:TD|RBC|BMO|CIBC|Scotiabank|Scotia|Tangerine|Simplii|Rogers|PC Financial|Amex|American Express|Visa|Mastercard|MasterCard|Discover|Interac|Debit|Credit)(?:\s+[A-Za-z0-9&+.-]+){0,3}?)\s*(?:ending in|ending|••••|•••|••|\*{2,4}|x{1,4}|#|-|\s+)\s*(\d{4})\b"""
    )

    private val CARD_MASKED_LAST4_REGEX = Regex(
        """(?i)(?:ending in|ending|card\s*(?:ending in|#|number)?|••••|•••|••|\*{2,4}|x{2,4})\s*(\d{4})\b"""
    )

    private val CARD_BRAND_ONLY_REGEX = Regex(
        """(?i)\b((?:TD|RBC|BMO|CIBC|Scotiabank|Rogers|Tangerine|Simplii)\s+[A-Za-z0-9&+.-]*(?:\s+(?:Visa|Mastercard|Amex|Debit|Credit|Cash Back|Infinite|World Elite))?|American Express|Amex|Visa(?:\s+(?:Infinite|Debit|Platinum|Classic))?|Mastercard(?:\s+(?:World Elite|World|Debit))?|Interac Debit)\b"""
    )

    private val MERCHANT_AT_REGEX = Regex(
        """(?i)\b(?:at|@)\s+([^•\n\r|]+?)(?=\s+(?:with|using|on\s+(?:your\s+)?(?:card|visa|mastercard|amex|debit|credit|ending|••••|\*{2,})|via|from|ending\s+in|••••|\*{2,})|[.!?\n\r•|]|$)"""
    )

    private val MERCHANT_TO_REGEX = Regex(
        """(?i)\bpaid\s+(?:[A-Z]{0,3}\$?[\d,.\s]+(?:\$)?\s+)?to\s+([^•\n\r|]+?)(?=\s+(?:with|using|on|via|from|ending\s+in|••••|\*{2,})|[.!?\n\r•|]|$)"""
    )

    fun shouldProcessPackage(packageName: String?, enabledPackages: Set<String>): Boolean {
        val normalized = packageName?.trim().orEmpty()
        if (normalized.isEmpty()) return false
        return enabledPackages.any { it.equals(normalized, ignoreCase = true) }
    }

    /**
     * Checks the package name FIRST and immediately returns null without invoking [textProvider]
     * if the package is not enabled. This guarantees disabled apps' text is never read, stored, or logged.
     */
    fun parseIfAllowed(
        packageName: String?,
        enabledPackages: Set<String>,
        textProvider: () -> NotificationTextFields
    ): PaymentParseOutcome? {
        if (!shouldProcessPackage(packageName, enabledPackages)) return null
        val fields = textProvider()
        return parse(
            title = fields.title,
            text = fields.text,
            bigText = fields.bigText,
            subText = fields.subText
        )
    }

    fun parse(
        title: String? = null,
        text: String? = null,
        bigText: String? = null,
        subText: String? = null
    ): PaymentParseOutcome {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanText = text?.trim()?.takeIf { it.isNotEmpty() }
        val cleanBigText = bigText?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSubText = subText?.trim()?.takeIf { it.isNotEmpty() }

        val parts = linkedSetOf<String>().apply {
            cleanTitle?.let { add(it) }
            if (cleanBigText != null && cleanText != null && cleanBigText.contains(cleanText, ignoreCase = true)) {
                add(cleanBigText)
            } else {
                cleanText?.let { add(it) }
                cleanBigText?.let { add(it) }
            }
            cleanSubText?.let { add(it) }
        }
        val combined = parts.joinToString("\n").trim()
        if (combined.isEmpty()) {
            return PaymentParseOutcome.Ignored("empty")
        }

        // Always ignore verification codes, declined payments, real refunds, and card-added/lifecycle notices.
        if (IGNORED_OTP_REGEX.containsMatchIn(combined)) {
            return PaymentParseOutcome.Ignored("verification_code")
        }
        if (IGNORED_DECLINED_REGEX.containsMatchIn(combined)) {
            return PaymentParseOutcome.Ignored("declined")
        }
        if (IGNORED_REFUND_REGEX.containsMatchIn(combined)) {
            return PaymentParseOutcome.Ignored("refund")
        }
        if (IGNORED_CARD_LIFECYCLE_REGEX.containsMatchIn(combined)) {
            return PaymentParseOutcome.Ignored("card_added_or_lifecycle")
        }

        val foreignAmount = extractForeignAmount(combined)
        val cadAmount = if (foreignAmount == null) extractCadAmount(combined) else null
        val hasAmount = cadAmount != null || foreignAmount != null

        val (cardHint, cardLast4) = extractCardInfo(combined, cleanSubText)
        val hasCard = !cardHint.isNullOrBlank() || !cardLast4.isNullOrBlank()
        val merchant = extractMerchant(
            title = cleanTitle,
            body = cleanBigText ?: cleanText ?: "",
            combined = combined
        )

        val hasStrongPaymentWord = STRONG_PAYMENT_WORD_REGEX.containsMatchIn(combined)
        val hasMerchantTitleWithAmountAndCard = !merchant.isNullOrBlank() && hasAmount && hasCard
        val isStrongPayment = hasAmount && (hasCard || hasStrongPaymentWord || hasMerchantTitleWithAmountAndCard)

        // Promo/discount/deal/earn/cashback words must NOT drop a notification that has an amount plus
        // a card or payment word (paid/purchase/charged/etc.), or merchant-as-title with amount & card.
        if (!isStrongPayment && IGNORED_PROMO_REGEX.containsMatchIn(combined)) {
            return PaymentParseOutcome.Ignored("promotion")
        }

        val looksLikePayment = isStrongPayment ||
            hasAmount ||
            PAYMENT_SIGNAL_REGEX.containsMatchIn(combined)

        if (!looksLikePayment) {
            return PaymentParseOutcome.Ignored("not_a_payment")
        }

        val isIncomplete = cadAmount == null || merchant.isNullOrBlank() || foreignAmount != null

        return PaymentParseOutcome.Parsed(
            amount = cadAmount,
            originalForeignAmount = foreignAmount,
            merchant = merchant,
            cardHint = cardHint,
            cardLast4 = cardLast4,
            rawText = combined,
            isIncomplete = isIncomplete
        )
    }

    private fun extractForeignAmount(text: String): String? {
        for (regex in FOREIGN_AMOUNT_PATTERNS) {
            val match = regex.find(text) ?: continue
            val value = match.value.trim()
            if (value.isNotEmpty()) return value
        }
        return null
    }

    private fun extractCadAmount(text: String): Double? {
        val prefixMatch = CAD_PREFIX_AMOUNT_REGEX.find(text)
        if (prefixMatch != null) {
            val intPart = prefixMatch.groupValues[1].replace(",", "").replace(" ", "").replace("\u00A0", "")
            val decPart = prefixMatch.groupValues[3]
            val numberStr = if (decPart.isNotEmpty()) "$intPart.$decPart" else intPart
            val parsed = numberStr.toDoubleOrNull()
            if (parsed != null && parsed > 0.0) return parsed
        }

        val suffixMatch = CAD_SUFFIX_AMOUNT_REGEX.find(text)
        if (suffixMatch != null) {
            val intPart = suffixMatch.groupValues[1].replace(" ", "").replace("\u00A0", "").replace(",", "")
            val decPart = suffixMatch.groupValues[2].ifEmpty { suffixMatch.groupValues[3] }
            val numberStr = if (decPart.isNotEmpty()) "$intPart.$decPart" else intPart
            val parsed = numberStr.toDoubleOrNull()
            if (parsed != null && parsed > 0.0) return parsed
        }

        return null
    }

    private fun extractCardInfo(combined: String, subText: String?): Pair<String?, String?> {
        val brandLast4 = CARD_BRAND_WITH_LAST4_REGEX.find(combined)
        if (brandLast4 != null) {
            val brand = cleanCardBrand(brandLast4.groupValues[1])
            val last4 = brandLast4.groupValues[2]
            val hint = if (brand.isNotEmpty()) "$brand •••• $last4" else "Card •••• $last4"
            return hint to last4
        }

        val maskedLast4 = CARD_MASKED_LAST4_REGEX.find(combined)
        if (maskedLast4 != null) {
            val last4 = maskedLast4.groupValues[1]
            val brand = CARD_BRAND_ONLY_REGEX.find(combined)?.groupValues?.get(1)?.let(::cleanCardBrand)
            val hint = if (!brand.isNullOrEmpty()) "$brand •••• $last4" else "Card •••• $last4"
            return hint to last4
        }

        val subBrand = subText?.let { CARD_BRAND_ONLY_REGEX.find(it)?.groupValues?.get(1) }
        val anyBrand = subBrand ?: CARD_BRAND_ONLY_REGEX.find(combined)?.groupValues?.get(1)
        if (!anyBrand.isNullOrBlank()) {
            val clean = cleanCardBrand(anyBrand)
            if (clean.isNotEmpty()) return clean to null
        }

        return null to null
    }

    private fun cleanCardBrand(raw: String): String {
        return raw.trim()
            .replace(Regex("""^(?:with|using|on|your|from)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun extractMerchant(title: String?, body: String, combined: String): String? {
        // 1. Check explicit "at <Merchant>" in body or combined text
        val atMatch = MERCHANT_AT_REGEX.find(body) ?: MERCHANT_AT_REGEX.find(combined)
        if (atMatch != null) {
            val cleaned = cleanMerchantName(atMatch.groupValues[1])
            if (cleaned != null) return cleaned
        }

        // 2. Check explicit "paid ... to <Merchant>"
        val toMatch = MERCHANT_TO_REGEX.find(body) ?: MERCHANT_TO_REGEX.find(combined)
        if (toMatch != null) {
            val cleaned = cleanMerchantName(toMatch.groupValues[1])
            if (cleaned != null) return cleaned
        }

        // 3. Google Wallet / Samsung Pay often puts merchant name directly in the notification title
        if (!title.isNullOrBlank()) {
            val strippedTitle = title
                .replace(CAD_PREFIX_AMOUNT_REGEX, "")
                .replace(CAD_SUFFIX_AMOUNT_REGEX, "")
                .trim()
                .trim('•', '·', '-', '—', ':', '|')
                .trim()
            val normalized = strippedTitle.lowercase(Locale.US)
            val looksGeneric = normalized in GENERIC_TITLES ||
                normalized.startsWith("paid ") ||
                normalized.startsWith("you paid") ||
                normalized.startsWith("you spent") ||
                normalized.startsWith("spent ") ||
                normalized.startsWith("charged ") ||
                normalized.startsWith("purchase ") ||
                normalized.startsWith("payment ") ||
                normalized.startsWith("transaction ") ||
                normalized.startsWith("card ")
            if (strippedTitle.isNotEmpty() && !looksGeneric) {
                val cleaned = cleanMerchantName(strippedTitle)
                if (cleaned != null) return cleaned
            }
        }

        // 4. Bullet separator like "$12.50 · Tim Hortons" or "Tim Hortons • $12.50"
        val bulletParts = body.split("•", "·", "|", "—").map { it.trim() }.filter { it.isNotEmpty() }
        if (bulletParts.size >= 2) {
            for (part in bulletParts) {
                val hasAmount = CAD_PREFIX_AMOUNT_REGEX.containsMatchIn(part) ||
                    CAD_SUFFIX_AMOUNT_REGEX.containsMatchIn(part) ||
                    FOREIGN_AMOUNT_PATTERNS.any { it.containsMatchIn(part) }
                val hasCard = CARD_MASKED_LAST4_REGEX.containsMatchIn(part) ||
                    CARD_BRAND_WITH_LAST4_REGEX.containsMatchIn(part)
                if (!hasAmount && !hasCard) {
                    val cleaned = cleanMerchantName(part)
                    if (cleaned != null) return cleaned
                }
            }
        }

        return null
    }

    private fun cleanMerchantName(raw: String): String? {
        var cleaned = raw.trim()
            .replace(Regex("""\s+(?:with|using|via|on)\s+(?:your\s+)?(?:card|visa|mastercard|amex|debit|credit).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(?:••••|•••|••|\*{2,4})\s*\d{4}.*$"""), "")
            .trim()
            .trim('.', ',', ';', ':', '-', '—', '•', '·', '|', '"', '\'')
            .trim()
        if (cleaned.length < 2) return null
        if (cleaned.lowercase(Locale.US) in GENERIC_TITLES) return null
        if (cleaned.all { it.isDigit() || it == '$' || it == '.' || it == ',' || it == ' ' }) return null
        if (cleaned.length > 80) cleaned = cleaned.take(80).trim()
        return cleaned
    }

    fun epochMillisToTorontoDate(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(TORONTO_ZONE)
            .toLocalDate()
            .format(ISO_DATE)
    }

    fun matchCategoryFromRules(
        merchant: String?,
        rawText: String,
        rules: List<CategoryRule>
    ): String {
        val targets = listOfNotNull(
            merchant?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.US),
            rawText.trim().takeIf { it.isNotEmpty() }?.lowercase(Locale.US)
        )
        for (target in targets) {
            val matched = rules.firstOrNull { rule ->
                val needle = rule.matchText.trim().lowercase(Locale.US)
                needle.isNotEmpty() && target.contains(needle)
            }
            if (matched != null && matched.category.isNotBlank()) {
                return matched.category
            }
        }
        return "Other"
    }

    fun normalizeCardKey(cardHint: String?, cardLast4: String?): String? {
        val last4 = cardLast4?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val hint = cardHint?.trim()?.lowercase(Locale.US)?.replace(Regex("""\s+"""), " ")
        return when {
            last4 != null && !hint.isNullOrBlank() -> "hint:$hint|last4:$last4"
            last4 != null -> "last4:$last4"
            !hint.isNullOrBlank() -> "hint:$hint"
            else -> null
        }
    }

    fun matchCardAccountId(
        cardHint: String?,
        cardLast4: String?,
        creditCards: List<CreditCard>,
        rememberedMappings: Map<String, String>
    ): String? {
        if (cardHint.isNullOrBlank() && cardLast4.isNullOrBlank()) return null

        // 1. Check remembered on-device mapping (exact key, then last4 fallback, then hint fallback)
        val exactKey = normalizeCardKey(cardHint, cardLast4)
        val last4Key = cardLast4?.trim()?.takeIf { it.length == 4 }?.let { "last4:$it" }
        val hintKey = cardHint?.trim()?.lowercase(Locale.US)?.replace(Regex("""\s+"""), " ")?.let { "hint:$it" }
        val rememberedId = listOfNotNull(exactKey, last4Key, hintKey)
            .firstNotNullOfOrNull { rememberedMappings[it] }
        if (rememberedId != null) {
            if (rememberedId == "checking" || creditCards.any { it.id == rememberedId }) {
                return rememberedId
            }
        }

        // 2. Match credit card by last 4 digits appearing in card name
        val cleanLast4 = cardLast4?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        if (cleanLast4 != null) {
            val last4Regex = Regex("""(?<!\d)$cleanLast4(?!\d)""")
            val byLast4 = creditCards.firstOrNull { last4Regex.containsMatchIn(it.name) }
            if (byLast4 != null) return byLast4.id
        }

        // 3. Match credit card by name overlap
        val cleanHint = cardHint?.trim()?.lowercase(Locale.US)
            ?.replace(Regex("""(?:••••|•••|••|\*{2,4})\s*\d{4}"""), "")
            ?.replace(Regex("""\bcard\b"""), "")
            ?.trim()
            .orEmpty()
        if (cleanHint.length >= 3) {
            val exactName = creditCards.firstOrNull { it.name.equals(cleanHint, ignoreCase = true) }
            if (exactName != null) return exactName.id

            val containsMatch = creditCards.firstOrNull { card ->
                val cardLower = card.name.lowercase(Locale.US)
                cardLower.contains(cleanHint) || cleanHint.contains(cardLower)
            }
            if (containsMatch != null) return containsMatch.id
        }

        return null
    }

    fun findPossibleDuplicateTransaction(
        amount: Double?,
        dateStr: String?,
        transactions: List<Transaction>
    ): Transaction? {
        if (amount == null || amount <= 0.0) return null
        val targetDate = FormatUtils.parseDateOrNull(dateStr) ?: return null
        return transactions
            .asSequence()
            .filter { it.deletedAt == null }
            .filter { abs(it.amount - amount) < 0.005 }
            .firstOrNull { tx ->
                val txDate = FormatUtils.parseDateOrNull(tx.date) ?: return@firstOrNull false
                abs(ChronoUnit.DAYS.between(txDate, targetDate)) <= 1L
            }
    }
}
