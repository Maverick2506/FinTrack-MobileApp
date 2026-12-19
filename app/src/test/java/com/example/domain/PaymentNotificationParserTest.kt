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

    @Test
    fun parsesExactGoogleWalletAndSamsungWalletOppositeLayouts() {
        val google = PaymentNotificationParser.parse(
            title = "COFFEE SHOP INC",
            text = "$12.34 with American Express Cobalt® Card ••1234",
            packageName = PaymentNotificationParser.PKG_GOOGLE_WALLET
        ) as PaymentParseOutcome.Parsed
        assertEquals(12.34, google.amount!!, 0.001)
        assertEquals("COFFEE SHOP INC", google.merchant)
        assertEquals("American Express Cobalt •••• 1234", google.cardHint)
        assertEquals("1234", google.cardLast4)
        assertFalse(google.isIncomplete)

        val samsung = PaymentNotificationParser.parse(
            title = "American Express Cobalt® Card",
            text = "COFFEE SHOP INC $12.34",
            packageName = PaymentNotificationParser.PKG_SAMSUNG_PAY
        ) as PaymentParseOutcome.Parsed
        assertEquals(12.34, samsung.amount!!, 0.001)
        assertEquals("COFFEE SHOP INC", samsung.merchant)
        assertEquals("American Express Cobalt", samsung.cardHint)
        assertNull(samsung.cardLast4)
        assertFalse(samsung.isIncomplete)

        // Other app with clearly card-named title and merchant + amount in text
        val otherApp = PaymentNotificationParser.parse(
            title = "American Express Cobalt® Card",
            text = "COFFEE SHOP INC $12.34",
            packageName = "com.americanexpress.android.acctsvcs.ca"
        ) as PaymentParseOutcome.Parsed
        assertEquals(12.34, otherApp.amount!!, 0.001)
        assertEquals("COFFEE SHOP INC", otherApp.merchant)
        assertEquals("American Express Cobalt", otherApp.cardHint)

        // When no merchant can be found, leave merchant empty — never use the card name
        val noMerchant = PaymentNotificationParser.parse(
            title = "American Express Cobalt® Card",
            text = "$12.34",
            packageName = PaymentNotificationParser.PKG_SAMSUNG_PAY
        ) as PaymentParseOutcome.Parsed
        assertEquals(12.34, noMerchant.amount!!, 0.001)
        assertNull(noMerchant.merchant)
        assertEquals("American Express Cobalt", noMerchant.cardHint)
        assertTrue(noMerchant.isIncomplete)
    }

    @Test
    fun shopsNamedCardKingdomAndTdCoffeeStayMerchant() {
        val cardKingdomGoogle = PaymentNotificationParser.parse(
            title = "Card Kingdom",
            text = "$42.50 with Visa ••1234",
            packageName = PaymentNotificationParser.PKG_GOOGLE_WALLET
        ) as PaymentParseOutcome.Parsed
        assertEquals(42.50, cardKingdomGoogle.amount!!, 0.001)
        assertEquals("Card Kingdom", cardKingdomGoogle.merchant)
        assertEquals("Visa •••• 1234", cardKingdomGoogle.cardHint)
        assertEquals("1234", cardKingdomGoogle.cardLast4)

        val cardKingdomOther = PaymentNotificationParser.parse(
            title = "Card Kingdom",
            text = "$42.50",
            packageName = "com.example.bank"
        ) as PaymentParseOutcome.Parsed
        assertEquals("Card Kingdom", cardKingdomOther.merchant)
        assertNull(cardKingdomOther.cardHint)

        val tdCoffeeGoogle = PaymentNotificationParser.parse(
            title = "TD Coffee",
            text = "$5.75 with American Express Cobalt® Card ••1234",
            packageName = PaymentNotificationParser.PKG_GOOGLE_WALLET
        ) as PaymentParseOutcome.Parsed
        assertEquals(5.75, tdCoffeeGoogle.amount!!, 0.001)
        assertEquals("TD Coffee", tdCoffeeGoogle.merchant)
        assertEquals("American Express Cobalt •••• 1234", tdCoffeeGoogle.cardHint)
        assertEquals("1234", tdCoffeeGoogle.cardLast4)

        val tdCoffeeSentence = PaymentNotificationParser.parse(
            title = "Payment alert",
            text = "You paid $5.75 at TD Coffee with Visa •••• 1234",
            packageName = "com.example.bank"
        ) as PaymentParseOutcome.Parsed
        assertEquals("TD Coffee", tdCoffeeSentence.merchant)
        assertEquals("Visa •••• 1234", tdCoffeeSentence.cardHint)
        assertEquals("1234", tdCoffeeSentence.cardLast4)

        val tdCoffeeNoCard = PaymentNotificationParser.parse(
            title = "TD Coffee",
            text = "$5.75",
            packageName = "com.example.bank"
        ) as PaymentParseOutcome.Parsed
        assertEquals("TD Coffee", tdCoffeeNoCard.merchant)
        assertNull(tdCoffeeNoCard.cardHint)
    }

    @Test
    fun rememberedCardMatchesAcrossBothWalletsInEitherOrderAndPreservesLegacyChoices() {
        val cards = listOf(
            CreditCard(id = "card-cobalt", name = "My Daily Rewards", currentBalance = 0.0, creditLimit = 5000.0),
            CreditCard(id = "card-other", name = "Backup Card", currentBalance = 0.0, creditLimit = 3000.0)
        )

        // 1. Saved from Google Wallet (with last4) -> matches Samsung Wallet (without last4)
        val savedFromGoogle = PaymentNotificationParser.updateRememberedCardMappings(
            existingMappings = emptyMap(),
            cardHint = "American Express Cobalt •••• 1234",
            cardLast4 = "1234",
            accountId = "card-cobalt"
        )
        assertEquals(
            "card-cobalt",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt",
                cardLast4 = null,
                creditCards = cards,
                rememberedMappings = savedFromGoogle
            )
        )
        assertEquals(
            "card-cobalt",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "Card •••• 1234",
                cardLast4 = "1234",
                creditCards = cards,
                rememberedMappings = savedFromGoogle
            )
        )

        // 2. Saved from Samsung Wallet (without last4) -> matches Google Wallet (with last4)
        val savedFromSamsung = PaymentNotificationParser.updateRememberedCardMappings(
            existingMappings = emptyMap(),
            cardHint = "American Express Cobalt",
            cardLast4 = null,
            accountId = "card-cobalt"
        )
        assertEquals(
            "card-cobalt",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt •••• 1234",
                cardLast4 = "1234",
                creditCards = cards,
                rememberedMappings = savedFromSamsung
            )
        )

        // 3. Legacy saved choice (with ® and "Card") still matches both wallets
        val legacyMappings = mapOf(
            "hint:american express cobalt® card" to "card-cobalt"
        )
        assertEquals(
            "card-cobalt",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt",
                cardLast4 = null,
                creditCards = cards,
                rememberedMappings = legacyMappings
            )
        )
        assertEquals(
            "card-cobalt",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt •••• 1234",
                cardLast4 = "1234",
                creditCards = cards,
                rememberedMappings = legacyMappings
            )
        )
    }

    @Test
    fun twoDifferentAmexCardsNeverGuessWhenAmbiguousAndTreatAmexSameAsAmericanExpress() {
        val twoCobaltCards = listOf(
            CreditCard(id = "amex-1", name = "Amex Cobalt 1234", currentBalance = 0.0, creditLimit = 5000.0),
            CreditCard(id = "amex-2", name = "Amex Cobalt 5678", currentBalance = 0.0, creditLimit = 5000.0)
        )

        // Unremembered: two cards match name without last4 -> do NOT guess
        assertNull(
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt",
                cardLast4 = null,
                creditCards = twoCobaltCards,
                rememberedMappings = emptyMap()
            )
        )
        // With last4 -> matches the exact card
        assertEquals(
            "amex-2",
            PaymentNotificationParser.matchCardAccountId(
                cardHint = "American Express Cobalt •••• 5678",
                cardLast4 = "5678",
                creditCards = twoCobaltCards,
                rememberedMappings = emptyMap()
            )
        )

        // Remembered under two different cards for the same cleaned name -> last4 still works, name alone never guesses
        var mappings = PaymentNotificationParser.updateRememberedCardMappings(
            existingMappings = emptyMap(),
            cardHint = "American Express Cobalt •••• 1234",
            cardLast4 = "1234",
            accountId = "amex-1"
        )
        mappings = PaymentNotificationParser.updateRememberedCardMappings(
            existingMappings = mappings,
            cardHint = "American Express Cobalt •••• 5678",
            cardLast4 = "5678",
            accountId = "amex-2"
        )
        assertEquals(
            "amex-1",
            PaymentNotificationParser.matchCardAccountId("American Express Cobalt •••• 1234", "1234", twoCobaltCards, mappings)
        )
        assertEquals(
            "amex-2",
            PaymentNotificationParser.matchCardAccountId("American Express Cobalt •••• 5678", "5678", twoCobaltCards, mappings)
        )
        assertNull(
            PaymentNotificationParser.matchCardAccountId("American Express Cobalt", null, twoCobaltCards, mappings)
        )

        // Two different Amex products: "Amex" == "American Express", exact product matches uniquely, generic "American Express" does not guess
        val twoAmexProducts = listOf(
            CreditCard(id = "amex-cobalt", name = "Amex Cobalt", currentBalance = 0.0, creditLimit = 8000.0),
            CreditCard(id = "amex-gold", name = "Amex Gold", currentBalance = 0.0, creditLimit = 10000.0)
        )
        assertEquals(
            "amex-cobalt",
            PaymentNotificationParser.matchCardAccountId("American Express Cobalt® Card", null, twoAmexProducts, emptyMap())
        )
        assertNull(
            PaymentNotificationParser.matchCardAccountId("American Express", null, twoAmexProducts, emptyMap())
        )
    }
}
