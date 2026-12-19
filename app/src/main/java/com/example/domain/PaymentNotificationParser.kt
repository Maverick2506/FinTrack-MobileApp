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
    const val AMBIGUOUS_CARD_MAPPING = "__AMBIGUOUS__"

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

    // Card networks, banks, and card product words for distinguishing card names from shops like "Card Kingdom" or "TD Coffee"
    private const val CARD_NETWORK_GROUP =
        """American Express|Amex|Visa|Mastercard|MasterCard|Discover|Interac"""
    private const val BANK_PREFIX_GROUP =
        """TD|RBC|BMO|CIBC|Scotiabank|Scotia|Tangerine|Simplii|Rogers|PC Financial|MBNA|Capital One|Brim|EQ Bank|Wealthsimple|Desjardins|National Bank|HSBC|Neo|Koho|Triangle"""
    private const val CARD_PRODUCT_GROUP =
        """Cobalt|Platinum|Gold|Green|Aeroplan|Cash\s*Back|Infinite|Privilege|World\s+Elite|World|Rewards|Preferred|Momentum|Avion|Ion\+?|Dividend|Aventura|Eclipse|First\s+Class|SimplyCash|Business|Debit|Credit|Classic|Select|Titanium|Signature|Everyday|Passport|Scene\+?|Optimum|FlexRate|Low\s+Rate|Smart\s+Cash|Cash|Chequing|Checking|Savings|Card"""

    // Token allowing trademark symbols like ® ™ ℠ and a single trailing * (e.g. "Cobalt®", "Visa*") without swallowing "**1234"
    // Negative lookahead prevents bank-named shops (e.g. "TD Coffee with Visa ••1234") from swallowing "with Visa".
    private const val CARD_WORD_TOKEN =
        """(?!(?:with|using|on|at|to|from|via|for|in|of|charged|paid|spent|purchase|payment)\b)[A-Za-z0-9&+.'®™℠-]+(?:\*(?!\*))?"""

    private val CARD_NETWORK_REGEX = Regex("""(?i)\b(?:$CARD_NETWORK_GROUP)\b""")
    private val BANK_NAME_REGEX = Regex("""(?i)\b(?:$BANK_PREFIX_GROUP)\b""")
    private val CARD_PRODUCT_REGEX = Regex("""(?i)\b(?:$CARD_PRODUCT_GROUP)\b""")

    private val CARD_TITLE_ENDS_WITH_CARD_REGEX = Regex(
        """(?i)^.+\s+card(?:\s*(?:••••|•••|••|\*{2,4}|x{1,4}|ending\s+in|#|-)?\s*\d{4})?$"""
    )

    private val CARD_TITLE_MASKED_CARD_REGEX = Regex(
        """(?i)^card\s*(?:ending\s+in|ending|••••|•••|••|\*{2,4}|x{2,4}|#)\s*\d{4}$"""
    )

    private val CARD_BRAND_WITH_LAST4_REGEX = Regex(
        """(?i)\b((?:$BANK_PREFIX_GROUP|$CARD_NETWORK_GROUP|Debit|Credit)(?:[®™℠*]?(?:\s+$CARD_WORD_TOKEN){0,5}?))\s*(?:ending\s+in|ending|••••|•••|••|\*{2,4}|x{1,4}|#|-|\s+)\s*(\d{4})\b"""
    )

    private val CARD_MASKED_LAST4_REGEX = Regex(
        """(?i)(?:ending\s+in|ending|card\s*(?:ending\s+in|#|number)?|••••|•••|••|\*{2,4}|x{2,4})\s*(\d{4})\b"""
    )

    // Matches explicit card brand + optional product words (never matches bank + random shop word like "TD Coffee")
    private val CARD_BRAND_ONLY_REGEX = Regex(
        """(?i)\b((?:(?:$BANK_PREFIX_GROUP)[®™℠*]?\s+)?(?:$CARD_NETWORK_GROUP)[®™℠*]?(?:\s+(?:$CARD_PRODUCT_GROUP)[®™℠*]?){0,4}|(?:$BANK_PREFIX_GROUP)[®™℠*]?(?:\s+(?:$CARD_PRODUCT_GROUP)[®™℠*]?){1,4})\b"""
    )

    private val CARD_MASKED_SUFFIX_REGEX = Regex(
        """(?i)\s*(?:ending\s+in|ending|••••|•••|••|\*{2,4}|x{1,4}|#)\s*\d{4}.*$"""
    )

    private val MERCHANT_AT_REGEX = Regex(
        """(?i)\b(?:at|@)\s+([^•\n\r|]+?)(?=\s+(?:with|using|on\s+(?:your\s+)?(?:card|visa|mastercard|amex|american\s+express|debit|credit|ending|••••|\*{2,})|via|from|ending\s+in|••••|\*{2,})|[.!?\n\r•|]|$)"""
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
            subText = fields.subText,
            packageName = packageName
        )
    }

    fun parse(
        title: String? = null,
        text: String? = null,
        bigText: String? = null,
        subText: String? = null,
        packageName: String? = null
    ): PaymentParseOutcome {
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cleanText = text?.trim()?.takeIf { it.isNotEmpty() }
        val cleanBigText = bigText?.trim()?.takeIf { it.isNotEmpty() }
        val cleanSubText = subText?.trim()?.takeIf { it.isNotEmpty() }
        val isSamsungWallet = packageName?.trim()?.equals(PKG_SAMSUNG_PAY, ignoreCase = true) == true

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

        val primaryBody = cleanBigText ?: cleanText ?: ""
        val titleIsCard = cleanTitle != null && isCardTitle(cleanTitle, isSamsungWallet)
        val bodyHasAmount = extractForeignAmount(primaryBody) != null || extractCadAmount(primaryBody) != null
        val merchantFromAmountText = if (titleIsCard && bodyHasAmount) {
            extractMerchantFromAmountText(primaryBody, isSamsungWallet)
        } else {
            null
        }

        val (cardHint, cardLast4) = extractCardInfo(
            title = cleanTitle,
            titleIsCard = titleIsCard,
            body = primaryBody,
            combined = combined,
            subText = cleanSubText
        )
        val hasCard = !cardHint.isNullOrBlank() || !cardLast4.isNullOrBlank()
        val merchant = merchantFromAmountText ?: extractMerchant(
            title = cleanTitle,
            titleIsCard = titleIsCard,
            body = primaryBody,
            combined = combined,
            isSamsungWallet = isSamsungWallet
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

    /**
     * Determines whether a notification title is a card name rather than a merchant name.
     * - Never matches shops whose names merely contain card or bank words, e.g., "Card Kingdom" or "TD Coffee".
     * - For Samsung Wallet, also accepts standalone network names (e.g., "Visa", "Mastercard", "Amex").
     * - For other apps, requires a card network or bank plus a product name/last4, or a title ending in "Card".
     */
    internal fun isCardTitle(title: String, isSamsungWallet: Boolean): Boolean {
        val normalized = stripTrademarkSymbols(title).trim()
        if (normalized.isEmpty()) return false
        if (normalized.lowercase(Locale.US) in GENERIC_TITLES) return false

        val hasAmount = extractCadAmount(normalized) != null || extractForeignAmount(normalized) != null
        if (hasAmount) return false

        val words = normalized.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > 7) return false

        val endsWithCard = CARD_TITLE_ENDS_WITH_CARD_REGEX.matches(normalized)
        val hasNetwork = CARD_NETWORK_REGEX.containsMatchIn(normalized)
        val hasBank = BANK_NAME_REGEX.containsMatchIn(normalized)
        val hasProduct = CARD_PRODUCT_REGEX.containsMatchIn(normalized)
        val hasMaskedLast4 = CARD_MASKED_LAST4_REGEX.containsMatchIn(normalized)

        // Explicitly avoid generic shop names like "Card Kingdom" (starts with "Card", doesn't end in "Card", no network/bank)
        if (!hasNetwork && !hasBank && !endsWithCard && !hasMaskedLast4) {
            return false
        }

        if (endsWithCard || CARD_TITLE_MASKED_CARD_REGEX.matches(normalized)) return true
        if ((hasNetwork || hasBank) && hasMaskedLast4) return true

        // Check if title has a network + product (e.g., "American Express Cobalt", "Amex Gold", "Visa Infinite")
        // or bank + network (e.g., "TD Visa") or bank + product (e.g., "TD Cash Back", "RBC Avion")
        if (hasNetwork && (hasProduct || hasBank)) return true
        if (hasBank && hasProduct) return true

        // Samsung Wallet may show just the network name (e.g., "Visa", "Mastercard", "American Express")
        if (isSamsungWallet && hasNetwork) {
            val withoutNetwork = CARD_NETWORK_REGEX.replace(normalized, "").trim()
            if (withoutNetwork.isEmpty()) return true
        }

        return false
    }

    /**
     * Strips trademark symbols (®, ™, ℠, trailing single *), masked/last-4 digits, and trailing "Card"
     * to produce a clean human-readable card name such as "American Express Cobalt".
     */
    fun extractDisplayCardName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var cleaned = stripTrademarkSymbols(raw)
            .replace(CARD_MASKED_SUFFIX_REGEX, "")
            .replace(Regex("""^(?:with|using|on|your|from|via)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""(?i)\bcard\b\s*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '—', '•', '·', ':', '|', '(', ')')
            .trim()
        if (cleaned.equals("card", ignoreCase = true)) return null
        if (cleaned.length < 2) return null
        if (cleaned.all { it.isDigit() || it == '•' || it == '*' || it == ' ' }) return null
        return cleaned
    }

    /**
     * Produces the canonical key for card-name matching and remembered-card lookup:
     * - No ®, ™, ℠, no "card", no digits, lowercase single-spaced.
     * - Treats "Amex" and "American Express" as identical ("amex").
     */
    fun cleanCardNameForKey(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = stripTrademarkSymbols(raw)
            .replace(CARD_MASKED_SUFFIX_REGEX, " ")
            .lowercase(Locale.US)
            .replace(Regex("""\bamerican\s+express\b"""), "amex")
            .replace(Regex("""\bcard\b"""), " ")
            .replace(Regex("""\d+"""), " ")
            .replace(Regex("""[^a-z+\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    fun formatCombinedCardHint(cardName: String?, cardLast4: String?): String? {
        val cleanName = extractDisplayCardName(cardName)
        val cleanLast4 = cardLast4?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        return when {
            cleanName != null && cleanLast4 != null -> "$cleanName •••• $cleanLast4"
            cleanName != null -> cleanName
            cleanLast4 != null -> "Card •••• $cleanLast4"
            else -> null
        }
    }

    private fun stripTrademarkSymbols(raw: String): String {
        return raw
            .replace("®", "")
            .replace("™", "")
            .replace("℠", "")
            .replace(Regex("""(?<=[A-Za-z0-9])\*(?!\*)"""), "")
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

    private fun extractCardInfo(
        title: String?,
        titleIsCard: Boolean,
        body: String,
        combined: String,
        subText: String?
    ): Pair<String?, String?> {
        // 1. When the title itself is a card name (e.g. Samsung Wallet "American Express Cobalt® Card"),
        //    capture the full card name from the title and also grab last4 if present in title or body.
        if (titleIsCard && !title.isNullOrBlank()) {
            val last4FromTitle = CARD_BRAND_WITH_LAST4_REGEX.find(title)?.groupValues?.get(2)
                ?: CARD_MASKED_LAST4_REGEX.find(title)?.groupValues?.get(1)
            val last4FromBody = CARD_BRAND_WITH_LAST4_REGEX.find(body)?.groupValues?.get(2)
                ?: CARD_MASKED_LAST4_REGEX.find(body)?.groupValues?.get(1)
            val last4 = last4FromTitle ?: last4FromBody
            val cardName = extractDisplayCardName(title)
            val hint = formatCombinedCardHint(cardName, last4)
            return hint to last4
        }

        // 2. Look for full card brand + product + last4 in body/combined (e.g. "American Express Cobalt® Card ••1234")
        val brandLast4 = CARD_BRAND_WITH_LAST4_REGEX.find(body) ?: CARD_BRAND_WITH_LAST4_REGEX.find(combined)
        if (brandLast4 != null) {
            val rawBrand = brandLast4.groupValues[1]
            val last4 = brandLast4.groupValues[2]
            val cardName = extractDisplayCardName(rawBrand)
            val hint = formatCombinedCardHint(cardName, last4)
            return hint to last4
        }

        // 3. Look for masked last4 plus optional card brand nearby
        val maskedLast4 = CARD_MASKED_LAST4_REGEX.find(body) ?: CARD_MASKED_LAST4_REGEX.find(combined)
        if (maskedLast4 != null) {
            val last4 = maskedLast4.groupValues[1]
            val brand = (CARD_BRAND_ONLY_REGEX.find(body) ?: CARD_BRAND_ONLY_REGEX.find(combined))
                ?.groupValues?.get(1)
                ?.let(::extractDisplayCardName)
            val hint = formatCombinedCardHint(brand, last4)
            return hint to last4
        }

        // 4. Card brand without last4 (only genuine card brand/bank+product, never shops like "TD Coffee")
        val subBrand = subText?.let { CARD_BRAND_ONLY_REGEX.find(it)?.groupValues?.get(1) }
        val bodyBrand = CARD_BRAND_ONLY_REGEX.find(body)?.groupValues?.get(1)
        val anyBrand = subBrand ?: bodyBrand ?: CARD_BRAND_ONLY_REGEX.find(combined)?.groupValues?.get(1)
        if (!anyBrand.isNullOrBlank()) {
            val clean = extractDisplayCardName(anyBrand)
            if (clean != null) return clean to null
        }

        return null to null
    }

    /**
     * Extracts the merchant from a Samsung Wallet / card-titled notification's text line
     * such as "COFFEE SHOP INC $12.34" by removing the amount (and any trailing card suffix).
     */
    private fun extractMerchantFromAmountText(body: String, isSamsungWallet: Boolean): String? {
        if (body.isBlank()) return null

        // First check explicit "at <Merchant>" or "paid ... to <Merchant>"
        val atMatch = MERCHANT_AT_REGEX.find(body)
        if (atMatch != null) {
            val cleaned = cleanMerchantName(atMatch.groupValues[1], isSamsungWallet)
            if (cleaned != null) return cleaned
        }
        val toMatch = MERCHANT_TO_REGEX.find(body)
        if (toMatch != null) {
            val cleaned = cleanMerchantName(toMatch.groupValues[1], isSamsungWallet)
            if (cleaned != null) return cleaned
        }

        // Otherwise strip the amount(s) and card suffixes from the text
        var remainder = body
        for (regex in FOREIGN_AMOUNT_PATTERNS) {
            remainder = regex.replace(remainder, " ")
        }
        remainder = CAD_PREFIX_AMOUNT_REGEX.replace(remainder, " ")
        remainder = CAD_SUFFIX_AMOUNT_REGEX.replace(remainder, " ")
        remainder = remainder
            .replace(Regex("""(?i)\b(?:you\s+)?(?:paid|spent|purchased|charged|approved|authorized|authorised|payment|purchase|transaction)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return cleanMerchantName(remainder, isSamsungWallet)
    }

    private fun extractMerchant(
        title: String?,
        titleIsCard: Boolean,
        body: String,
        combined: String,
        isSamsungWallet: Boolean
    ): String? {
        // 1. Check explicit "at <Merchant>" in body or combined text
        val atMatch = MERCHANT_AT_REGEX.find(body) ?: MERCHANT_AT_REGEX.find(combined)
        if (atMatch != null) {
            val cleaned = cleanMerchantName(atMatch.groupValues[1], isSamsungWallet)
            if (cleaned != null) return cleaned
        }

        // 2. Check explicit "paid ... to <Merchant>"
        val toMatch = MERCHANT_TO_REGEX.find(body) ?: MERCHANT_TO_REGEX.find(combined)
        if (toMatch != null) {
            val cleaned = cleanMerchantName(toMatch.groupValues[1], isSamsungWallet)
            if (cleaned != null) return cleaned
        }

        // 3. Google Wallet / bank apps often put merchant name directly in the notification title.
        //    NEVER use the title as the merchant if the title is a card name!
        if (!title.isNullOrBlank() && !titleIsCard) {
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
                normalized.startsWith("card ending") ||
                normalized.startsWith("card #") ||
                normalized.startsWith("card number") ||
                normalized.startsWith("card used") ||
                normalized.startsWith("card payment") ||
                normalized.startsWith("card purchase") ||
                normalized.startsWith("card charge") ||
                normalized.startsWith("card notification")
            if (strippedTitle.isNotEmpty() && !looksGeneric) {
                val cleaned = cleanMerchantName(strippedTitle, isSamsungWallet)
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
                    CARD_BRAND_WITH_LAST4_REGEX.containsMatchIn(part) ||
                    isCardTitle(part, isSamsungWallet)
                if (!hasAmount && !hasCard) {
                    val cleaned = cleanMerchantName(part, isSamsungWallet)
                    if (cleaned != null) return cleaned
                }
            }
        }

        return null
    }

    private fun cleanMerchantName(raw: String, isSamsungWallet: Boolean = false): String? {
        var cleaned = raw.trim()
            .replace(Regex("""\s+(?:with|using|via|on)\s+(?:your\s+)?(?:card|visa|mastercard|amex|american\s+express|debit|credit).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*(?:••••|•••|••|\*{2,4})\s*\d{4}.*$"""), "")
            .trim()
            .trim('.', ',', ';', ':', '-', '—', '•', '·', '|', '"', '\'')
            .trim()
        if (cleaned.length < 2) return null
        if (cleaned.lowercase(Locale.US) in GENERIC_TITLES) return null
        if (cleaned.all { it.isDigit() || it == '$' || it == '.' || it == ',' || it == ' ' }) return null
        if (isCardTitle(cleaned, isSamsungWallet)) return null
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
        val cleanName = cleanCardNameForKey(cardHint)
        return when {
            last4 != null && cleanName != null -> "name:$cleanName|last4:$last4"
            last4 != null -> "last4:$last4"
            cleanName != null -> "name:$cleanName"
            else -> null
        }
    }

    /**
     * Saves the user's chosen account under both the last 4 digits and the cleaned card name
     * (no ®, no "card", no digits, Amex/American Express normalized).
     * If the same cleaned card name is saved for two different cards, marks the name key ambiguous
     * so the name alone is never used to guess between them.
     */
    fun updateRememberedCardMappings(
        existingMappings: Map<String, String>,
        cardHint: String?,
        cardLast4: String?,
        accountId: String
    ): Map<String, String> {
        val cleanAccountId = accountId.trim()
        if (cleanAccountId.isEmpty()) return existingMappings
        val next = existingMappings.toMutableMap()

        val cleanLast4 = cardLast4?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        if (cleanLast4 != null) {
            next["last4:$cleanLast4"] = cleanAccountId
        }

        val cleanName = cleanCardNameForKey(cardHint)
        if (cleanName != null) {
            val nameKey = "name:$cleanName"
            val existingByName = next[nameKey]
            val existingLegacyForSameName = existingMappings.entries
                .filter { (k, v) ->
                    v != AMBIGUOUS_CARD_MAPPING &&
                        k.startsWith("hint:") &&
                        cleanCardNameForKey(k.removePrefix("hint:").substringBefore("|last4:")) == cleanName
                }
                .map { it.value }
                .distinct()

            val conflictingAccount = when {
                existingByName == AMBIGUOUS_CARD_MAPPING -> true
                existingByName != null && existingByName != cleanAccountId -> true
                existingLegacyForSameName.any { it != cleanAccountId } -> true
                else -> false
            }

            next[nameKey] = if (conflictingAccount) AMBIGUOUS_CARD_MAPPING else cleanAccountId
        }

        return next
    }

    fun matchCardAccountId(
        cardHint: String?,
        cardLast4: String?,
        creditCards: List<CreditCard>,
        rememberedMappings: Map<String, String>
    ): String? {
        if (cardHint.isNullOrBlank() && cardLast4.isNullOrBlank()) return null

        fun isValidAccount(id: String?): Boolean {
            if (id.isNullOrBlank() || id == AMBIGUOUS_CARD_MAPPING) return false
            return id == "checking" || creditCards.any { it.id == id }
        }

        val cleanLast4 = cardLast4?.trim()?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val cleanName = cleanCardNameForKey(cardHint)

        // 1. Look up remembered mappings by last 4 digits FIRST (including legacy "|last4:" keys).
        if (cleanLast4 != null) {
            val byLast4 = rememberedMappings["last4:$cleanLast4"]
            if (isValidAccount(byLast4)) return byLast4

            val legacyLast4Matches = rememberedMappings.entries
                .filter { (k, v) -> k.endsWith("|last4:$cleanLast4") && isValidAccount(v) }
                .map { it.value }
                .distinct()
            if (legacyLast4Matches.size == 1) return legacyLast4Matches.single()
        }

        // 2. Look up remembered mappings by cleaned card name (never use name alone if ambiguous).
        var nameMarkedAmbiguous = false
        if (cleanName != null) {
            val byName = rememberedMappings["name:$cleanName"]
            if (byName == AMBIGUOUS_CARD_MAPPING) {
                nameMarkedAmbiguous = true
            } else if (isValidAccount(byName)) {
                return byName
            }

            if (!nameMarkedAmbiguous) {
                // Keep existing legacy saved choices working (e.g. "hint:american express cobalt® card")
                val legacyNameMatches = rememberedMappings.entries
                    .filter { (k, v) ->
                        k.startsWith("hint:") &&
                            isValidAccount(v) &&
                            cleanCardNameForKey(k.removePrefix("hint:").substringBefore("|last4:")) == cleanName
                    }
                    .map { it.value }
                    .distinct()
                if (legacyNameMatches.size == 1) return legacyNameMatches.single()
                if (legacyNameMatches.size > 1) nameMarkedAmbiguous = true
            }
        }

        // 3. Match credit cards by last 4 digits appearing in card name (never guess if >1 match).
        if (cleanLast4 != null) {
            val last4Regex = Regex("""(?<!\d)$cleanLast4(?!\d)""")
            val byLast4Cards = creditCards.filter { last4Regex.containsMatchIn(it.name) }
            if (byLast4Cards.size == 1) return byLast4Cards.single().id
            if (byLast4Cards.size > 1) return null
        }

        // 4. Match credit cards by canonical name (treating "Amex" and "American Express" as identical).
        //    Never use name alone if ambiguous or if more than one card matches.
        if (cleanName != null && !nameMarkedAmbiguous) {
            val exactMatches = creditCards.filter { cleanCardNameForKey(it.name) == cleanName }
            if (exactMatches.size == 1) return exactMatches.single().id
            if (exactMatches.size > 1) return null

            if (cleanName.length >= 3) {
                val containsMatches = creditCards.filter { card ->
                    val cardClean = cleanCardNameForKey(card.name) ?: return@filter false
                    cardClean.length >= 3 && (cardClean.contains(cleanName) || cleanName.contains(cardClean))
                }
                if (containsMatches.size == 1) return containsMatches.single().id
                if (containsMatches.size > 1) return null
            }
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
