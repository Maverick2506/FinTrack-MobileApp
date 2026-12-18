package com.example.domain

import com.example.data.model.FinTrackSettings
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ForecastEngineTest {

    @Test
    fun nextPayday_isStrictlyAfterToday_forUnpaidIncome() {
        val today = LocalDate.of(2026, 12, 18)
        val settings = FinTrackSettings(
            checkingBalance = 2000.0,
            forecastBuffer = 200.0
        )
        val txs = listOf(
            Transaction(
                id = "inc-today",
                name = "Today Paycheque",
                amount = 1500.0,
                type = TransactionType.INCOME,
                category = "Income",
                date = "2026-12-18",
                isPaid = false
            ),
            Transaction(
                id = "inc-next",
                name = "Next Paycheque",
                amount = 1500.0,
                type = TransactionType.INCOME,
                category = "Income",
                date = "2026-12-24",
                isPaid = false
            )
        )

        val forecast = ForecastEngine.compute(settings = settings, transactions = txs, today = today)
        assertEquals("2026-12-24", forecast.nextPayday)
    }

    @Test
    fun nextPayday_isNull_whenOnlyUnpaidIncomeIsTodayOrEarlier() {
        val today = LocalDate.of(2026, 12, 18)
        val settings = FinTrackSettings(
            checkingBalance = 2000.0,
            forecastBuffer = 200.0
        )
        val txs = listOf(
            Transaction(
                id = "inc-today",
                name = "Today Paycheque",
                amount = 1500.0,
                type = TransactionType.INCOME,
                category = "Income",
                date = "2026-12-18",
                isPaid = false
            )
        )

        val forecast = ForecastEngine.compute(settings = settings, transactions = txs, today = today)
        assertNull(forecast.nextPayday)
    }

    @Test
    fun nextPayday_advancesExpectedPayStrictlyPastToday() {
        val today = LocalDate.of(2026, 12, 18)
        val settings = FinTrackSettings(
            checkingBalance = 2000.0,
            forecastBuffer = 200.0,
            expectedPayAmount = 2200.0,
            expectedPayCadence = Recurrence.BI_WEEKLY,
            expectedPayNextDate = "2026-12-18"
        )

        val forecast = ForecastEngine.compute(settings = settings, transactions = emptyList(), today = today)
        assertEquals("2027-01-01", forecast.nextPayday)
    }
}
