package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentPromptQueueTest {

    private val t0 = 1_766_000_000_000L

    @Test
    fun quickUpdateToSameKeyWithinTwoMinutesFillsMissingFieldsWithoutSecondPrompt() {
        val initial = PendingPaymentPrompt(
            id = "uuid-1",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "0|wallet|42",
            arrivedAtMillis = t0,
            amount = 12.50,
            merchant = null,
            cardHint = null,
            rawText = "$12.50",
            isIncomplete = true
        )
        val first = PaymentPromptQueueEngine.ingest(emptyList(), initial, nowMillis = t0)
        assertEquals(1, first.updatedItems.size)
        assertTrue(first.shouldNotify)

        val quickUpdate = initial.copy(
            id = "uuid-2",
            arrivedAtMillis = t0 + 30_000L, // 30 seconds later (within 2 minutes)
            amount = 12.50,
            merchant = "Tim Hortons",
            cardHint = "Visa •••• 1234",
            cardLast4 = "1234",
            rawText = "$12.50 at Tim Hortons with Visa •••• 1234",
            isIncomplete = false
        )
        val second = PaymentPromptQueueEngine.ingest(first.updatedItems, quickUpdate, nowMillis = t0 + 30_000L)
        assertEquals(1, second.updatedItems.size)
        assertEquals("uuid-1", second.updatedItems.first().id)
        assertEquals("Tim Hortons", second.updatedItems.first().merchant)
        assertEquals("Visa •••• 1234", second.updatedItems.first().cardHint)
        assertFalse(second.updatedItems.first().isIncomplete)
        assertTrue(second.ignoredAsUpdate)
        assertFalse(second.shouldNotify)
    }

    @Test
    fun reusedKeyWithDifferentPaymentCreatesSecondPrompt() {
        val firstPayment = PendingPaymentPrompt(
            id = "uuid-1",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "0|wallet|reused-slot",
            arrivedAtMillis = t0,
            amount = 12.50,
            merchant = "Tim Hortons",
            rawText = "$12.50 at Tim Hortons"
        )
        val step1 = PaymentPromptQueueEngine.ingest(emptyList(), firstPayment, nowMillis = t0)

        // Wallet reuses the EXACT same notification key 45 seconds later for a different payment
        val differentPayment = PendingPaymentPrompt(
            id = "uuid-2",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "0|wallet|reused-slot",
            arrivedAtMillis = t0 + 45_000L,
            amount = 8.75,
            merchant = "Starbucks",
            rawText = "$8.75 at Starbucks"
        )
        val step2 = PaymentPromptQueueEngine.ingest(step1.updatedItems, differentPayment, nowMillis = t0 + 45_000L)

        assertEquals(2, step2.updatedItems.size)
        assertTrue(step2.shouldNotify)
        assertFalse(step2.ignoredAsUpdate)
        assertEquals(setOf("uuid-1", "uuid-2"), step2.updatedItems.map { it.id }.toSet())
    }

    @Test
    fun reusedKeyForSamePaymentAfterTwoMinutesCreatesSecondPrompt() {
        val firstCoffee = PendingPaymentPrompt(
            id = "uuid-1",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "0|wallet|reused-slot",
            arrivedAtMillis = t0,
            amount = 4.25,
            merchant = "Tim Hortons",
            rawText = "$4.25 at Tim Hortons"
        )
        val step1 = PaymentPromptQueueEngine.ingest(emptyList(), firstCoffee, nowMillis = t0)

        // Same key and same amount/merchant, but 3 minutes later (> 2-minute update window)
        val secondCoffee = firstCoffee.copy(
            id = "uuid-2",
            arrivedAtMillis = t0 + 180_000L
        )
        val step2 = PaymentPromptQueueEngine.ingest(step1.updatedItems, secondCoffee, nowMillis = t0 + 180_000L)

        assertEquals(2, step2.updatedItems.size)
        assertTrue(step2.shouldNotify)
    }

    @Test
    fun mergesSameAmountFromDifferentAppsWithinThreeMinutes() {
        val walletPrompt = PendingPaymentPrompt(
            id = "uuid-wallet",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "wallet-key-1",
            arrivedAtMillis = t0,
            amount = 24.80,
            merchant = "Metro",
            cardHint = null,
            rawText = "$24.80 at Metro"
        )
        val step1 = PaymentPromptQueueEngine.ingest(emptyList(), walletPrompt, nowMillis = t0)

        val bankPrompt = PendingPaymentPrompt(
            id = "uuid-bank",
            sourcePackage = "com.td.banking",
            notificationKey = "bank-key-1",
            arrivedAtMillis = t0 + 90_000L, // 1.5 minutes later
            amount = 24.80,
            merchant = "Metro",
            cardHint = "TD Visa •••• 1234",
            cardLast4 = "1234",
            rawText = "You spent $24.80 at Metro on TD Visa •••• 1234"
        )
        val step2 = PaymentPromptQueueEngine.ingest(step1.updatedItems, bankPrompt, nowMillis = t0 + 90_000L)

        assertEquals(1, step2.updatedItems.size)
        assertTrue(step2.mergedIntoExisting)
        assertFalse(step2.shouldNotify)
        assertEquals("uuid-wallet", step2.updatedItems.first().id)
        assertEquals("TD Visa •••• 1234", step2.updatedItems.first().cardHint)
        assertEquals("1234", step2.updatedItems.first().cardLast4)
    }

    @Test
    fun samePaymentFromSecondAppAfterIgnoreOrRecordDoesNotAskAgain() {
        val ignoredWallet = PendingPaymentPrompt(
            id = "uuid-wallet-ignored",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "wallet-key-ignored",
            arrivedAtMillis = t0,
            amount = 19.50,
            merchant = "Loblaws",
            rawText = "$19.50 at Loblaws",
            status = PaymentPromptStatus.DISMISSED
        )
        val bankArrival = PendingPaymentPrompt(
            id = "uuid-bank-late",
            sourcePackage = "com.td.banking",
            notificationKey = "bank-key-late",
            arrivedAtMillis = t0 + 45_000L,
            amount = 19.50,
            merchant = "Loblaws",
            rawText = "Charged $19.50 at Loblaws"
        )
        val afterIgnore = PaymentPromptQueueEngine.ingest(
            existingItems = listOf(ignoredWallet),
            candidate = bankArrival,
            nowMillis = t0 + 45_000L
        )
        assertEquals(1, afterIgnore.updatedItems.size)
        assertTrue(afterIgnore.mergedIntoExisting)
        assertFalse(afterIgnore.shouldNotify)
        assertEquals(PaymentPromptStatus.DISMISSED, afterIgnore.updatedItems.first().status)

        val recordedWallet = ignoredWallet.copy(id = "uuid-wallet-recorded", status = PaymentPromptStatus.RECORDED)
        val afterRecord = PaymentPromptQueueEngine.ingest(
            existingItems = listOf(recordedWallet),
            candidate = bankArrival,
            nowMillis = t0 + 45_000L
        )
        assertEquals(1, afterRecord.updatedItems.size)
        assertTrue(afterRecord.mergedIntoExisting)
        assertFalse(afterRecord.shouldNotify)
        assertEquals(PaymentPromptStatus.RECORDED, afterRecord.updatedItems.first().status)
    }

    @Test
    fun keepsTwoRealPaymentsOfSameAmountFromSameApp() {
        val firstCoffee = PendingPaymentPrompt(
            id = "uuid-coffee-1",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "wallet-key-101",
            arrivedAtMillis = t0,
            amount = 4.25,
            merchant = "Tim Hortons",
            rawText = "$4.25 at Tim Hortons"
        )
        val step1 = PaymentPromptQueueEngine.ingest(emptyList(), firstCoffee, nowMillis = t0)

        val secondCoffee = PendingPaymentPrompt(
            id = "uuid-coffee-2",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            notificationKey = "wallet-key-102",
            arrivedAtMillis = t0 + 60_000L,
            amount = 4.25,
            merchant = "Tim Hortons",
            rawText = "$4.25 at Tim Hortons"
        )
        val step2 = PaymentPromptQueueEngine.ingest(step1.updatedItems, secondCoffee, nowMillis = t0 + 60_000L)

        assertEquals(2, step2.updatedItems.size)
        assertTrue(step2.shouldNotify)
        assertFalse(step2.mergedIntoExisting)
        assertEquals(setOf("uuid-coffee-1", "uuid-coffee-2"), step2.updatedItems.map { it.id }.toSet())
    }

    @Test
    fun removesPendingItemsAfter30Days() {
        val oldItem = PendingPaymentPrompt(
            id = "uuid-old",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            arrivedAtMillis = t0 - (31L * 24L * 60L * 60L * 1000L),
            amount = 10.0,
            merchant = "Old Shop",
            rawText = "$10.00 at Old Shop"
        )
        val freshItem = PendingPaymentPrompt(
            id = "uuid-fresh",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            arrivedAtMillis = t0 - (2L * 24L * 60L * 60L * 1000L),
            amount = 15.0,
            merchant = "Fresh Shop",
            rawText = "$15.00 at Fresh Shop"
        )
        val pruned = PaymentPromptQueueEngine.pruneExpired(listOf(oldItem, freshItem), nowMillis = t0)
        assertEquals(1, pruned.size)
        assertEquals("uuid-fresh", pruned.first().id)
    }

    @Test
    fun doubleTapOnRecordPreventsDuplicateSaveAndUsesPendingUuidAsClientRef() {
        val coordinator = PaymentPromptRecordCoordinator()
        var prompt = PendingPaymentPrompt(
            id = "pending-uuid-999",
            sourcePackage = "com.google.android.apps.walletnfcrel",
            arrivedAtMillis = t0,
            amount = 12.50,
            merchant = "Tim Hortons",
            rawText = "$12.50 at Tim Hortons"
        )

        val savedRefs = mutableListOf<String>()

        val firstRef = coordinator.tryBeginRecord(prompt)
        assertEquals("pending-uuid-999", firstRef)
        savedRefs.add(firstRef!!)

        val secondTapRef = coordinator.tryBeginRecord(prompt)
        assertNull(secondTapRef)
        assertEquals(1, savedRefs.size)

        coordinator.onRecordFailed(prompt.id)
        assertEquals(PaymentPromptStatus.PENDING, prompt.status)

        val retryRef = coordinator.tryBeginRecord(prompt)
        assertEquals("pending-uuid-999", retryRef)

        coordinator.onRecordCommitted(prompt.id) {
            prompt = prompt.copy(status = PaymentPromptStatus.RECORDED)
        }
        assertEquals(PaymentPromptStatus.RECORDED, prompt.status)
        assertNull(coordinator.tryBeginRecord(prompt))
    }
}
