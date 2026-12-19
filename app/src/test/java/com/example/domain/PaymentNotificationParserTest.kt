package com.example.domain

import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PaymentNotificationParserTest {

    @Test
    fun parsesDollarAmountMerchantAndCardLast4() {
        val result = PaymentNotificationParser.parse(
            title = "Tim Hortons",
            text = "$12.50 with Visa •••• 1234",
            subText = "Google Wallet"
        )
        assertTrue(result is PaymentParseOutcome.Parsed)
        val parsed = result as PaymentParseOutcome.Parsed
        assertEquals(12.50, parsed.amount!!, 0.001)
        assertEquals("Tim Hortons", parsed.merchant)
        assertEquals("1234", parsed.cardLast4)
        assertEquals("Visa •••• 1234", parsed.cardHint)
        assertNull(parsed.originalForeignAmount)
        assertFalse(parsed.isIncomplete)
    }

    @Test
    fun parsesCaDollarFormatAndBigText() {
        val result = PaymentNotificationParser.parse(
            title = "Google Wallet",
            text = "Payment completed",
            bigText = "You paid CA$12.50 at Metro using Mastercard ending in 5678"
        )
        assertTrue(result is PaymentParseOutcome.Parsed)
        val parsed = result as PaymentParseOutcome.Parsed
        assertEquals(12.50, parsed.amount!!, 0.001)
        assertEquals("Metro", parsed.merchant)
        assertEquals("5678", parsed.cardLast4)
        assertTrue(parsed.cardHint?.contains("Mastercard") == true)
        assertFalse(parsed.isIncomplete)
    }

    @Test
    fun parsesFrenchCanadianTrailingDollarAndCommaDecimal() {
        val result = PaymentNotificationParser.parse(
            title = "Samsung Pay",
            text = "12,50 $ at Boulangerie Premiere with Visa •••• 9988"
        )
        assertTrue(result is PaymentParseOutcome.Parsed)
        val parsed = result as PaymentParseOutcome.Parsed
        assertEquals(12.50, parsed.amount!!, 0.001)
        assertEquals("Boulangerie Premiere", parsed.merchant)
        assertEquals("9988", parsed.cardLast4)
    }

    @Test
    fun parsesThousandsSeparatorAmount() {
        val result = PaymentNotificationParser.parse(
            title = "Apple Store",
            text = "Purchase of $1,234.56 on Amex **** 1001"
        )
        assertTrue(result is PaymentParseOutcome.Parsed)
        val parsed = result as PaymentParseOutcome.Parsed
        assertEquals(1234.56, parsed.amount!!, 0.001)
        assertEquals("Apple Store", parsed.merchant)
        assertEquals("1001", parsed.cardLast4)
    }

    @Test
    fun foreignCurrencyLeavesAmountBlankAndKeepsOriginalAmount() {
        val usd = PaymentNotificationParser.parse(
            title = "Shake Shack",
            text = "Paid US$18.75 with Visa •••• 1234"
        ) as PaymentParseOutcome.Parsed
        assertNull(usd.amount)
        assertEquals("US$18.75", usd.originalForeignAmount)
        assertEquals("Shake Shack", usd.merchant)
        assertTrue(usd.isIncomplete)

        val eur = PaymentNotificationParser.parse(
            title = "Cafe de Flore",
            text = "Charged €14.50 on Mastercard •••• 5678"
        ) as PaymentParseOutcome.Parsed
        assertNull(eur.amount)
        assertEquals("€14.50", eur.originalForeignAmount)
        assertTrue(eur.isIncomplete)
    }

    @Test
    fun ignoresDeclinedRefundPromotionVerificationCodeAndCardAdded() {
        val declined = PaymentNotificationParser.parse(
            title = "Tim Hortons",
            text = "$12.50 payment declined on Visa •••• 1234"
        )
        assertTrue(declined is PaymentParseOutcome.Ignored)

        val refund = PaymentNotificationParser.parse(
            title = "Amazon",
            text = "Refund of $42.00 issued to Visa •••• 1234"
        )
        assertTrue(refund is PaymentParseOutcome.Ignored)

        val promo = PaymentNotificationParser.parse(
            title = "Google Wallet",
            text = "Special offer: earn 5x bonus points and save up to 20% off!"
        )
        assertTrue(promo is PaymentParseOutcome.Ignored)

        val otp = PaymentNotificationParser.parse(
            title = "TD Bank",
            text = "Your verification code is 482910. Do not share this code."
        )
        assertTrue(otp is PaymentParseOutcome.Ignored)

        val cardAdded = PaymentNotificationParser.parse(
            title = "Google Wallet",
            text = "Your Visa •••• 1234 card added to Google Wallet and ready for tap"
        )
        assertTrue(cardAdded is PaymentParseOutcome.Ignored)
    }

    @Test
    fun dealDepotAndPaymentsMentioningCashbackOrCreditStillPrompt() {
        val dealDepot = PaymentNotificationParser.parse(
            title = "Deal Depot",
            text = "$19.99 · Visa •••• 1234"
        )
        assertTrue(dealDepot is PaymentParseOutcome.Parsed)
        val dealParsed = dealDepot as PaymentParseOutcome.Parsed
        assertEquals(19.99, dealParsed.amount!!, 0.001)
        assertEquals("Deal Depot", dealParsed.merchant)
        assertEquals("1234", dealParsed.cardLast4)

        val cashbackPayment = PaymentNotificationParser.parse(
            title = "Metro",
            text = "Paid $45.20 with TD Cash Back Visa •••• 5678. Earn 2% cashback!"
        )
        assertTrue(cashbackPayment is PaymentParseOutcome.Parsed)
        val cashbackParsed = cashbackPayment as PaymentParseOutcome.Parsed
        assertEquals(45.20, cashbackParsed.amount!!, 0.001)
        assertEquals("Metro", cashbackParsed.merchant)
        assertEquals("5678", cashbackParsed.cardLast4)

        val creditPurchase = PaymentNotificationParser.parse(
            title = "Discount Mart",
            text = "Credit card purchase of $32.10 charged to Mastercard •••• 4321"
        )
        assertTrue(creditPurchase is PaymentParseOutcome.Parsed)
        assertEquals(32.10, (creditPurchase as PaymentParseOutcome.Parsed).amount!!, 0.001)
    }

    @Test
    fun googlePlayServicesIsOffByDefault() {
        assertFalse(
            PaymentNotificationParser.shouldProcessPackage(
                PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES,
                PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES
            )
        )
    }

    @Test
    fun unreadablePaymentStillPromptsWithOriginalTextAndBlankUnknownFields() {
        val result = PaymentNotificationParser.parse(
            title = "Transaction alert",
            text = "A tap to pay transaction was approved on your account"
        )
        assertTrue(result is PaymentParseOutcome.Parsed)
        val parsed = result as PaymentParseOutcome.Parsed
        assertNull(parsed.amount)
        assertNull(parsed.merchant)
        assertTrue(parsed.isIncomplete)
        assertTrue(parsed.rawText.contains("tap to pay transaction was approved"))
    }

    @Test
    fun otherAppsNotificationsAreDroppedBeforeReadingText() {
        var textRead = false
        val outcome = PaymentNotificationParser.parseIfAllowed(
            packageName = "com.whatsapp",
            enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES
        ) {
            textRead = true
            NotificationTextFields(title = "Friend", text = "I paid $12.50 at Tim Hortons")
        }
        assertNull(outcome)
        assertFalse("Must never read text from non-enabled app", textRead)
    }

    @Test
    fun enabledDefaultAppsAreProcessed() {
        var textRead = false
        val outcome = PaymentNotificationParser.parseIfAllowed(
            packageName = "com.google.android.apps.walletnfcrel",
            enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES
        ) {
            textRead = true
            NotificationTextFields(title = "Starbucks", text = "$6.45")
        }
        assertTrue(textRead)
        assertTrue(outcome is PaymentParseOutcome.Parsed)
        assertEquals(6.45, (outcome as PaymentParseOutcome.Parsed).amount!!, 0.001)
    }

    @Test
    fun torontoDateConvertsUtcMidnightToTorontoPreviousDay() {
        // 2026-12-19T02:30:00Z is 2026-12-18 21:30 EST in America/Toronto
        val utcMillis = Instant.parse("2026-12-19T02:30:00Z").toEpochMilli()
        assertEquals("2026-12-18", PaymentNotificationParser.epochMillisToTorontoDate(utcMillis))
    }

    @Test
    fun matchesCategoryFromRulesAndCardByLast4OrRememberedMapping() {
        val rules = listOf(
            CategoryRule(id = "r1", matchText = "tim hortons", category = "Coffee"),
            CategoryRule(id = "r2", matchText = "metro", category = "Groceries")
        )
        assertEquals(
            "Coffee",
            PaymentNotificationParser.matchCategoryFromRules("Tim Hortons", "CA$5.25 at Tim Hortons", rules)
        )

        val cards = listOf(
            CreditCard(id = "card-td", name = "TD Cash Back Visa 1234", currentBalance = 100.0, creditLimit = 5000.0),
            CreditCard(id = "card-amex", name = "Amex Cobalt", currentBalance = 200.0, creditLimit = 8000.0)
        )
        assertEquals(
            "card-td",
            PaymentNotificationParser.matchCardAccountId("Visa •••• 1234", "1234", cards, emptyMap())
        )
        assertEquals(
            "card-amex",
            PaymentNotificationParser.matchCardAccountId("Card •••• 7777", "7777", cards, mapOf("last4:7777" to "card-amex"))
        )
        assertNull(
            PaymentNotificationParser.matchCardAccountId("Mastercard •••• 9999", "9999", cards, emptyMap())
        )
    }

    @Test
    fun duplicateTransactionCheckMatchesPaidOrUnpaidWithinOneDay() {
        val existing = listOf(
            Transaction(id = "t1", name = "Tim Hortons", amount = 12.50, date = "2026-12-17", isPaid = false),
            Transaction(id = "t2", name = "Old Coffee", amount = 12.50, date = "2026-12-10", isPaid = true),
            Transaction(id = "t3", name = "Deleted Coffee", amount = 9.99, date = "2026-12-18", isPaid = true, deletedAt = 1000L)
        )
        val match = PaymentNotificationParser.findPossibleDuplicateTransaction(12.50, "2026-12-18", existing)
        assertNotNull(match)
        assertEquals("t1", match!!.id)

        val tooFar = PaymentNotificationParser.findPossibleDuplicateTransaction(12.50, "2026-12-20", existing)
        assertNull(tooFar)

        val deletedIgnored = PaymentNotificationParser.findPossibleDuplicateTransaction(9.99, "2026-12-18", existing)
        assertNull(deletedIgnored)
    }
}
