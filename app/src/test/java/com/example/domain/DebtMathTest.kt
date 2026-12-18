package com.example.domain

import com.example.data.model.Debt
import com.example.data.model.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DebtMathTest {

    private val baseDate = LocalDate.of(2026, 5, 1)

    @Test
    fun simulate_singleZeroAprDebt_paysOffInExactMonths() {
        val debt = Debt(
            id = "d1",
            name = "Interest-Free Loan",
            totalAmount = 1000.0,
            totalRemaining = 1000.0,
            monthlyPayment = 250.0,
            paymentFrequency = Recurrence.MONTHLY,
            interestRate = 0.0
        )

        val result = DebtMath.simulate(listOf(debt), baseDate = baseDate)
        assertEquals(4, result.debtFreeMonth)
        assertEquals(0.0, result.totalInterest, 0.001)
        assertEquals(1000.0, result.totalPaid, 0.001)
        assertFalse(result.hasInsolventDebt)
    }

    @Test
    fun simulate_multipleDebtsWithRollover_avalancheSavesMoreInterestThanSnowball() {
        val smallLowApr = Debt(
            id = "small",
            name = "Store Card",
            totalAmount = 1000.0,
            totalRemaining = 1000.0,
            monthlyPayment = 100.0,
            interestRate = 5.0
        )
        val largeHighApr = Debt(
            id = "large",
            name = "High APR Loan",
            totalAmount = 5000.0,
            totalRemaining = 5000.0,
            monthlyPayment = 150.0,
            interestRate = 24.0
        )

        val avalanche = DebtMath.simulate(
            rawDebts = listOf(smallLowApr, largeHighApr),
            extraPerMonth = 150.0,
            strategy = PayoffStrategy.AVALANCHE,
            baseDate = baseDate
        )
        val snowball = DebtMath.simulate(
            rawDebts = listOf(smallLowApr, largeHighApr),
            extraPerMonth = 150.0,
            strategy = PayoffStrategy.SNOWBALL,
            baseDate = baseDate
        )

        assertNotNull(avalanche.debtFreeMonth)
        assertNotNull(snowball.debtFreeMonth)
        assertTrue(avalanche.totalInterest < snowball.totalInterest)
        assertEquals("Store Card", snowball.firstPayoffName)
        assertEquals(1, avalanche.perDebt.first { it.id == "large" }.priorityRank)
        assertEquals(1, snowball.perDebt.first { it.id == "small" }.priorityRank)
    }

    @Test
    fun simulate_insolventDebt_flagsInsolvencyAndDoesNotReachZeroWithoutExtra() {
        val insolvent = Debt(
            id = "bad",
            name = "Predatory Loan",
            totalAmount = 10000.0,
            totalRemaining = 10000.0,
            monthlyPayment = 100.0, // monthly interest at 24% APR is $200 > $100
            interestRate = 24.0
        )

        val result = DebtMath.simulate(listOf(insolvent), extraPerMonth = 0.0, baseDate = baseDate)
        assertTrue(result.hasInsolventDebt)
        assertFalse(result.perDebt.single().isSolvent)
        assertNull(result.debtFreeMonth)
    }

    @Test
    fun simulate_extraMonthlyPaymentAndLumpSum_reduceMonthsAndInterest() {
        val debt = Debt(
            id = "auto",
            name = "Auto Loan",
            totalAmount = 6000.0,
            totalRemaining = 6000.0,
            monthlyPayment = 250.0,
            interestRate = 12.0
        )

        val baseline = DebtMath.simulate(listOf(debt), baseDate = baseDate)
        val withExtra = DebtMath.simulate(listOf(debt), extraPerMonth = 150.0, baseDate = baseDate)
        val withLumpSum = DebtMath.simulate(listOf(debt), lumpSum = 1500.0, baseDate = baseDate)

        assertTrue(withExtra.debtFreeMonth!! < baseline.debtFreeMonth!!)
        assertTrue(withExtra.totalInterest < baseline.totalInterest)
        assertTrue(withLumpSum.debtFreeMonth!! < baseline.debtFreeMonth!!)
        assertTrue(withLumpSum.totalInterest < baseline.totalInterest)
    }
}
