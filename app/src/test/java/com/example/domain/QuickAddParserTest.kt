package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickAddParserTest {

    // Wednesday, 2026-05-06
    private val wednesday = LocalDate.of(2026, 5, 6)
    private val cards = listOf(
        CreditCard(id = "card-visa", name = "TD Cash Back Visa", currentBalance = 120.0, creditLimit = 3000.0),
        CreditCard(id = "card-amex", name = "Amex Cobalt", currentBalance = 400.0, creditLimit = 5000.0)
    )

    @Test
    fun parse_lunchVisaExample_extractsAmountCategoryAndCard() {
        val draft = QuickAddParser.parse("23.40 lunch visa", creditCards = cards, today = wednesday)

        assertTrue(draft.isValid)
        assertEquals(TransactionType.EXPENSE, draft.type)
        assertEquals(23.40, draft.amount!!, 0.001)
        assertEquals("Food & Drink", draft.category)
        assertEquals("card-visa", draft.accountId)
        assertEquals(AccountType.CREDIT_CARD, draft.accountType)
        assertEquals("2026-05-06", draft.date)
        assertTrue(draft.isPaid)
    }

    @Test
    fun parse_hydroDueFriExample_setsUpcomingFridayAndUnpaid() {
        val draft = QuickAddParser.parse("120 hydro due fri", creditCards = cards, today = wednesday)

        assertTrue(draft.isValid)
        assertEquals(TransactionType.EXPENSE, draft.type)
        assertEquals(120.0, draft.amount!!, 0.001)
        assertEquals("Essentials", draft.category)
        assertEquals("checking", draft.accountId)
        assertEquals(AccountType.CHECKING, draft.accountType)
        assertEquals("2026-05-08", draft.date)
        assertFalse(draft.isPaid)
    }

    @Test
    fun parse_plusPaychequeExample_setsIncomeAndChecking() {
        val draft = QuickAddParser.parse("+2100 paycheque", creditCards = cards, today = wednesday)

        assertTrue(draft.isValid)
        assertEquals(TransactionType.INCOME, draft.type)
        assertEquals(2100.0, draft.amount!!, 0.001)
        assertEquals("Income", draft.category)
        assertEquals("checking", draft.accountId)
        assertEquals(AccountType.CHECKING, draft.accountType)
        assertTrue(draft.isPaid)
    }

    @Test
    fun parse_customRuleAndExplicitFutureDate_appliesRuleAccountAndCategory() {
        val rules = listOf(
            CategoryRule(id = "r1", matchText = "No Frills", category = "Food & Drink", accountName = "Amex Cobalt")
        )
        val draft = QuickAddParser.parse(
            input = "89.50 No Frills due 2026-05-20",
            creditCards = cards,
            rules = rules,
            today = wednesday
        )

        assertTrue(draft.isValid)
        assertEquals(89.50, draft.amount!!, 0.001)
        assertEquals("Food & Drink", draft.category)
        assertEquals("card-amex", draft.accountId)
        assertEquals("2026-05-20", draft.date)
        assertFalse(draft.isPaid)
    }

    @Test
    fun parse_blankInput_returnsInvalidDraft() {
        val draft = QuickAddParser.parse("   ", creditCards = cards, today = wednesday)
        assertFalse(draft.isValid)
    }

    @Test
    fun parse_cardChargeApplyToBalance_onlyForTodayYesterdayOrTwoDaysAgo() {
        val todayCard = QuickAddParser.parse("18.50 coffee visa", creditCards = cards, today = wednesday)
        assertEquals(true, todayCard.applyToBalance)

        val yesterdayCard = QuickAddParser.parse("18.50 coffee visa on 2026-05-05", creditCards = cards, today = wednesday)
        assertEquals(true, yesterdayCard.applyToBalance)

        val twoDaysAgoCard = QuickAddParser.parse("18.50 coffee visa on 2026-05-04", creditCards = cards, today = wednesday)
        assertEquals(true, twoDaysAgoCard.applyToBalance)

        val threeDaysAgoCard = QuickAddParser.parse("18.50 coffee visa on 2026-05-03", creditCards = cards, today = wednesday)
        assertEquals(null, threeDaysAgoCard.applyToBalance)

        val futureCard = QuickAddParser.parse("18.50 coffee visa due tomorrow", creditCards = cards, today = wednesday)
        assertEquals(null, futureCard.applyToBalance)

        val todayChecking = QuickAddParser.parse("18.50 coffee checking", creditCards = cards, today = wednesday)
        assertEquals(null, todayChecking.applyToBalance)
    }
}
