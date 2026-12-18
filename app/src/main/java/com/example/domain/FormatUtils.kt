package com.example.domain

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    private val TORONTO_ZONE: ZoneId = ZoneId.of("America/Toronto")
    private val ISO_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val SHORT_DATE_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val FULL_MONTH_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

    fun torontoToday(): LocalDate = LocalDate.now(TORONTO_ZONE)

    fun torontoTodayStr(): String = torontoToday().format(ISO_FORMAT)

    fun torontoYearMonth(): YearMonth = YearMonth.from(torontoToday())

    fun parseDateOrNull(dateStr: String?): LocalDate? {
        if (dateStr.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(dateStr.take(10), ISO_FORMAT) }.getOrNull()
    }

    fun formatCurrency(amount: Double, showCents: Boolean = true): String {
        val nf = NumberFormat.getCurrencyInstance(Locale.US)
        nf.minimumFractionDigits = if (showCents) 2 else 0
        nf.maximumFractionDigits = if (showCents) 2 else 0
        val negative = amount < -0.004
        val formatted = nf.format(abs(amount))
        return if (negative) "-$formatted" else formatted
    }

    fun formatSignedCurrency(amount: Double, showCents: Boolean = true): String {
        val base = formatCurrency(abs(amount), showCents)
        return when {
            amount > 0.004 -> "+$base"
            amount < -0.004 -> "-$base"
            else -> base
        }
    }

    fun formatShortDate(dateStr: String?): String {
        val d = parseDateOrNull(dateStr) ?: return dateStr.orEmpty()
        return d.format(SHORT_DATE)
    }

    fun formatShortDateWithYear(dateStr: String?): String {
        val d = parseDateOrNull(dateStr) ?: return dateStr.orEmpty()
        return d.format(SHORT_DATE_YEAR)
    }

    fun formatMonthYear(dateStr: String?): String {
        val d = parseDateOrNull(dateStr) ?: return dateStr.orEmpty()
        return d.format(MONTH_YEAR)
    }

    fun formatYearMonthFull(ym: YearMonth): String = ym.format(FULL_MONTH_YEAR)

    fun formatYearMonthShort(ym: YearMonth): String = ym.format(MONTH_YEAR)

    fun formatDayLabel(dateStr: String, today: LocalDate = torontoToday()): String {
        val d = parseDateOrNull(dateStr) ?: return dateStr
        return when (d) {
            today -> "Today · ${d.format(SHORT_DATE)}"
            today.minusDays(1) -> "Yesterday · ${d.format(SHORT_DATE)}"
            today.plusDays(1) -> "Tomorrow · ${d.format(SHORT_DATE)}"
            else -> if (d.year == today.year) d.format(SHORT_DATE) else d.format(SHORT_DATE_YEAR)
        }
    }
}
