package com.example.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardNetBalanceTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun computeDashboardNetBalance_positiveSum() {
        val summary = MonthlySummaryDto(
            previousMonthNetFlow = 825.40,
            netFlow = 412.15
        )
        assertEquals(1237.55, FinTrackParityParsers.computeDashboardNetBalance(summary)!!, 0.0001)

        val mixedPositive = MonthlySummaryDto(
            previousMonthNetFlow = 900.00,
            netFlow = -250.25
        )
        assertEquals(649.75, FinTrackParityParsers.computeDashboardNetBalance(mixedPositive)!!, 0.0001)
    }

    @Test
    fun computeDashboardNetBalance_negativeSum() {
        val bothNegative = MonthlySummaryDto(
            previousMonthNetFlow = -310.50,
            netFlow = -145.25
        )
        assertEquals(-455.75, FinTrackParityParsers.computeDashboardNetBalance(bothNegative)!!, 0.0001)

        val mixedNegative = MonthlySummaryDto(
            previousMonthNetFlow = 150.00,
            netFlow = -475.80
        )
        assertEquals(-325.80, FinTrackParityParsers.computeDashboardNetBalance(mixedNegative)!!, 0.0001)
    }

    @Test
    fun computeDashboardNetBalance_zeroSumReturnsZeroNotNull() {
        val cancelled = MonthlySummaryDto(
            previousMonthNetFlow = 250.0,
            netFlow = -250.0
        )
        val result = FinTrackParityParsers.computeDashboardNetBalance(cancelled)
        assertEquals(0.0, result!!, 0.0)
    }

    @Test
    fun computeDashboardNetBalance_missingValuesReturnNull() {
        assertNull(FinTrackParityParsers.computeDashboardNetBalance(null))
        assertNull(
            FinTrackParityParsers.computeDashboardNetBalance(
                MonthlySummaryDto(previousMonthNetFlow = null, netFlow = 100.0)
            )
        )
        assertNull(
            FinTrackParityParsers.computeDashboardNetBalance(
                MonthlySummaryDto(previousMonthNetFlow = 100.0, netFlow = null)
            )
        )
        assertNull(
            FinTrackParityParsers.computeDashboardNetBalance(
                MonthlySummaryDto(previousMonthNetFlow = null, netFlow = null)
            )
        )
        assertNull(
            FinTrackParityParsers.computeDashboardNetBalance(
                MonthlySummaryDto(previousMonthNetFlow = Double.NaN, netFlow = 10.0)
            )
        )
    }

    @Test
    fun dashboardResponseDto_deserializesNumbersStringsAndMissingFieldsCorrectly() {
        val numericDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "totalIncome": 4000,
                "totalSpending": 2800,
                "previousMonthNetFlow": 600.25,
                "netFlow": -140.10
              },
              "checkingAccount": { "currentBalance": 9999.99 },
              "balancesSummary": { "netWorth": 55555.55 }
            }
            """.trimIndent()
        )
        assertEquals(
            460.15,
            FinTrackParityParsers.computeDashboardNetBalance(numericDto.monthlySummary)!!,
            0.0001
        )

        val stringDecimalDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "previousMonthNetFlow": "-800.50",
                "netFlow": "200.25"
              }
            }
            """.trimIndent()
        )
        assertEquals(
            -600.25,
            FinTrackParityParsers.computeDashboardNetBalance(stringDecimalDto.monthlySummary)!!,
            0.0001
        )

        val missingFieldDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "netFlow": 125.00
              }
            }
            """.trimIndent()
        )
        assertNull(FinTrackParityParsers.computeDashboardNetBalance(missingFieldDto.monthlySummary))

        val nullFieldDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "previousMonthNetFlow": null,
                "netFlow": 125.00
              }
            }
            """.trimIndent()
        )
        assertNull(FinTrackParityParsers.computeDashboardNetBalance(nullFieldDto.monthlySummary))

        val emptyDto = json.decodeFromString<DashboardResponseDto>("{}")
        assertNull(FinTrackParityParsers.computeDashboardNetBalance(emptyDto.monthlySummary))
    }

    @Test
    fun parseDashboardMonthlyIncomeAndSpending_handlesNumbersStringsZeroAndMissingValues() {
        val numericDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "totalIncome": 4200.5,
                "totalSpending": "1990.11"
              }
            }
            """.trimIndent()
        )
        assertEquals(4200.50, FinTrackParityParsers.parseDashboardMonthIncome(numericDto.monthlySummary)!!, 0.0001)
        assertEquals(1990.11, FinTrackParityParsers.parseDashboardMonthSpending(numericDto.monthlySummary)!!, 0.0001)

        val zeroDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "totalIncome": 0,
                "totalSpending": "0.00"
              }
            }
            """.trimIndent()
        )
        assertEquals(0.0, FinTrackParityParsers.parseDashboardMonthIncome(zeroDto.monthlySummary)!!, 0.0)
        assertEquals(0.0, FinTrackParityParsers.parseDashboardMonthSpending(zeroDto.monthlySummary)!!, 0.0)

        val missingFieldsDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "netFlow": 125.00
              }
            }
            """.trimIndent()
        )
        assertNull(FinTrackParityParsers.parseDashboardMonthIncome(missingFieldsDto.monthlySummary))
        assertNull(FinTrackParityParsers.parseDashboardMonthSpending(missingFieldsDto.monthlySummary))

        val nullFieldsDto = json.decodeFromString<DashboardResponseDto>(
            """
            {
              "monthlySummary": {
                "totalIncome": null,
                "totalSpending": null
              }
            }
            """.trimIndent()
        )
        assertNull(FinTrackParityParsers.parseDashboardMonthIncome(nullFieldsDto.monthlySummary))
        assertNull(FinTrackParityParsers.parseDashboardMonthSpending(nullFieldsDto.monthlySummary))
        assertNull(FinTrackParityParsers.parseDashboardMonthIncome(null))
        assertNull(FinTrackParityParsers.parseDashboardMonthSpending(null))
        assertNull(
            FinTrackParityParsers.parseDashboardMonthIncome(
                MonthlySummaryDto(totalIncome = Double.NaN, totalSpending = Double.POSITIVE_INFINITY)
            )
        )
        assertNull(
            FinTrackParityParsers.parseDashboardMonthSpending(
                MonthlySummaryDto(totalIncome = Double.NaN, totalSpending = Double.POSITIVE_INFINITY)
            )
        )
    }
}
