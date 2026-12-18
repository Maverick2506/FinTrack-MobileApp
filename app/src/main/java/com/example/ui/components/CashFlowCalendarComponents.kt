package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.CalendarDaySummary
import com.example.domain.CalendarEventItem
import com.example.domain.CalendarEventKind
import com.example.domain.FormatUtils
import com.example.domain.MonthlyCalendarData
import com.example.ui.theme.Amber300
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

private val WEEKDAY_LABELS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

@Composable
fun MonthlyCashFlowCalendarGrid(
    calendarData: MonthlyCalendarData,
    selectedDate: LocalDate,
    today: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToday: () -> Unit,
    forecastDaysByDate: Map<String, com.example.domain.ForecastDayPoint> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val ym = calendarData.yearMonth
    val firstDayOfMonth = ym.atDay(1)
    // DayOfWeek: MONDAY=1..SUNDAY=7 -> convert so SUNDAY=0..SATURDAY=6
    val leadingBlanks = firstDayOfMonth.dayOfWeek.value % 7
    val totalDays = ym.lengthOfMonth()
    val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7
    val rows = totalCells / 7
    val isCurrentMonth = ym == FormatUtils.torontoYearMonth()

    GlassPanel(modifier = modifier.fillMaxWidth()) {
        // Month Switcher Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.testTag("calendar_prev_month")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = Zinc300
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isCurrentMonth) { onJumpToday() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                AnimatedMonthLabel(
                    yearMonth = ym,
                    labelProvider = { FormatUtils.formatYearMonthFull(it) },
                    style = MaterialTheme.typography.titleMedium,
                    color = Zinc100
                )
                if (!isCurrentMonth) {
                    Text(
                        text = "Tap for today",
                        style = MaterialTheme.typography.labelSmall,
                        color = Emerald400
                    )
                }
            }
            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.testTag("calendar_next_month")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = Zinc300
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Weekday Header Row
        Row(modifier = Modifier.fillMaxWidth()) {
            WEEKDAY_LABELS.forEach { dayName ->
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc500,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Calendar Matrix
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val dayNum = cellIndex - leadingBlanks + 1
                        if (dayNum in 1..totalDays) {
                            val cellDate = ym.atDay(dayNum)
                            val dateKey = cellDate.toString()
                            val daySummary = calendarData.daysByDate[dateKey]
                            val forecastDay = forecastDaysByDate[dateKey]
                            CalendarDayCell(
                                dayNum = dayNum,
                                summary = daySummary,
                                forecastDay = forecastDay,
                                isToday = cellDate == today,
                                isSelected = cellDate == selectedDate,
                                onClick = { onSelectDate(cellDate) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        // Compact Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendItem("Payday", Emerald400)
            CalendarLegendItem("Bill Due", Amber400)
            CalendarLegendItem("Overdue", Rose400)
            CalendarLegendItem("Activity", Sky400)
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNum: Int,
    summary: CalendarDaySummary?,
    forecastDay: com.example.domain.ForecastDayPoint?,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val forecastHasIn = forecastDay?.items?.any { it.amount > 0.0 } == true
    val forecastHasOut = forecastDay?.items?.any { it.amount < 0.0 } == true
    val forecastNet = forecastDay?.items?.sumOf { it.amount } ?: 0.0

    val bgColor = when {
        isSelected -> EmeraldSurface
        isToday -> Zinc800
        summary?.hasOverdueBill == true -> RoseSurface.copy(alpha = 0.45f)
        else -> Zinc900
    }
    val borderColor = when {
        isSelected -> Emerald400
        isToday -> Sky400.copy(alpha = 0.7f)
        else -> GlassBorder
    }

    val netDay = (summary?.incomeTotal ?: 0.0) - (summary?.expenseTotal ?: 0.0)
    val badgeText = when {
        forecastDay != null && forecastDay.items.isNotEmpty() && forecastNet != 0.0 ->
            if (forecastNet > 0.0) "+${compactDollar(forecastNet)}" else "-${compactDollar(forecastNet)}"
        summary == null -> null
        summary.hasPayday && summary.incomeTotal > 0.0 -> "+${compactDollar(summary.incomeTotal)}"
        summary.unpaidBillsTotal > 0.0 -> "-${compactDollar(summary.unpaidBillsTotal)}"
        summary.expenseTotal > 0.0 -> "-${compactDollar(summary.expenseTotal)}"
        else -> null
    }
    val badgeColor = when {
        forecastDay != null && forecastDay.items.isNotEmpty() && forecastNet > 0.0 -> Emerald400
        forecastDay != null && forecastDay.items.isNotEmpty() && forecastNet < 0.0 -> Amber300
        summary?.hasPayday == true -> Emerald400
        summary?.hasOverdueBill == true -> Rose400
        summary?.hasDueBill == true -> Amber300
        netDay < 0.0 -> Zinc400
        else -> Zinc500
    }

    Column(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("calendar_day_$dayNum"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$dayNum",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
            color = when {
                isSelected -> Emerald400
                isToday -> Zinc100
                summary?.hasActivity == true || (forecastDay?.items?.isNotEmpty() == true) -> Zinc100
                else -> Zinc400
            }
        )

        if (badgeText != null) {
            Text(
                text = badgeText,
                fontSize = 8.sp,
                fontFamily = MonoFontFamily,
                color = badgeColor,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        } else {
            Spacer(Modifier.height(9.dp))
        }

        // Semantic Event Dots
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (summary?.hasPayday == true || forecastHasIn) {
                Box(Modifier.size(4.5.dp).clip(CircleShape).background(Emerald400))
            }
            if (summary?.hasOverdueBill == true) {
                Box(Modifier.size(4.5.dp).clip(CircleShape).background(Rose400))
            } else if (summary?.hasDueBill == true || forecastHasOut) {
                Box(Modifier.size(4.5.dp).clip(CircleShape).background(Amber400))
            }
            if (summary?.hasActivity == true && !summary.hasPayday && !summary.hasDueBill && !summary.hasOverdueBill && !forecastHasIn && !forecastHasOut) {
                Box(Modifier.size(4.5.dp).clip(CircleShape).background(Sky400))
            }
        }
    }
}

@Composable
private fun CalendarLegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Zinc400)
    }
}

@Composable
fun SelectedDayAgendaCard(
    selectedDate: LocalDate,
    daySummary: CalendarDaySummary?,
    forecastDay: com.example.domain.ForecastDayPoint? = null,
    onAddTransaction: () -> Unit,
    onEditTransaction: (Transaction) -> Unit,
    onMarkPaid: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val events = daySummary?.events ?: emptyList()
    val forecastItems = forecastDay?.items.orEmpty()

    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DAY SCHEDULE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Text(
                    text = FormatUtils.formatDayLabel(selectedDate.toString()),
                    style = MaterialTheme.typography.titleMedium,
                    color = Zinc100
                )
                if (forecastDay != null) {
                    Text(
                        text = "Projected Checking: ${FormatUtils.formatCurrency(forecastDay.balance)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (forecastDay.balance < 0.0) Rose400 else Sky400
                    )
                }
            }
            TextButton(
                onClick = onAddTransaction,
                modifier = Modifier.testTag("calendar_day_add_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Entry", style = MaterialTheme.typography.labelMedium, color = Emerald400)
            }
        }

        if (forecastItems.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "FORECAST ITEMS",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc500
            )
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                forecastItems.forEach { item ->
                    val isPositive = item.amount >= 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Zinc900)
                            .border(0.75.dp, GlassBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Zinc100,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (item.estimated) {
                                    Text(
                                        text = "Est.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Amber300,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(AmberSurface)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            item.type?.takeIf { it.isNotBlank() }?.let { rawType ->
                                Text(
                                    text = rawType.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        MoneyText(
                            text = FormatUtils.formatSignedCurrency(item.amount),
                            color = if (isPositive) Emerald400 else Rose400,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = selectedDate to events,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
            label = "selected_day_events"
        ) { (_, dayEvents) ->
            if (dayEvents.isEmpty()) {
                if (forecastItems.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            tint = Zinc500,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "No scheduled bills, paydays, or spending on this date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc400
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (forecastItems.isNotEmpty()) {
                        HorizontalDivider(color = GlassBorder)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "RECORDED & CALENDAR ITEMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc500
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    dayEvents.forEachIndexed { idx, ev ->
                        CalendarEventRow(
                            event = ev,
                            onEditTransaction = onEditTransaction,
                            onMarkPaid = onMarkPaid
                        )
                        if (idx < dayEvents.lastIndex) {
                            HorizontalDivider(color = GlassBorder)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarEventRow(
    event: CalendarEventItem,
    onEditTransaction: (Transaction) -> Unit,
    onMarkPaid: (String) -> Unit,
    showDateSub: Boolean = false
) {
    val isIncome = event.kind == CalendarEventKind.INCOME_ACTUAL || event.kind == CalendarEventKind.PAYDAY_PROJECTED
    val badgePair: Pair<String, Pair<Color, Color>>? = when (event.kind) {
        CalendarEventKind.PAYDAY_PROJECTED -> "PROJECTED" to (Emerald400 to EmeraldSurface)
        CalendarEventKind.BILL_OVERDUE -> "OVERDUE" to (Rose400 to RoseSurface)
        CalendarEventKind.BILL_UNPAID -> "DUE" to (Amber300 to AmberSurface)
        CalendarEventKind.RECURRING_PROJECTED -> "RECURRING" to (Amber300 to AmberSurface)
        CalendarEventKind.CARD_DUE -> "CARD DUE" to (Rose400 to RoseSurface)
        else -> null
    }

    val amountText = when {
        isIncome -> "+${FormatUtils.formatCurrency(event.amount)}"
        event.kind == CalendarEventKind.TRANSFER -> "⇄ ${FormatUtils.formatCurrency(event.amount)}"
        else -> "-${FormatUtils.formatCurrency(event.amount)}"
    }
    val amountColor = when {
        isIncome -> Emerald400
        event.kind == CalendarEventKind.BILL_OVERDUE || event.kind == CalendarEventKind.CARD_DUE -> Rose400
        event.kind == CalendarEventKind.TRANSFER -> Zinc400
        else -> Zinc100
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { mod ->
                if (event.transaction != null) mod.clickable { onEditTransaction(event.transaction) } else mod
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (event.transaction != null) {
            CategoryIconBadge(category = event.category, type = event.transaction.type, size = 36.dp)
        } else {
            val (icon, tint, bg) = when (event.kind) {
                CalendarEventKind.PAYDAY_PROJECTED -> Triple(Icons.Outlined.Payments, Emerald400, EmeraldSurface)
                CalendarEventKind.CARD_DUE -> Triple(Icons.Outlined.CreditCard, Rose400, RoseSurface)
                else -> Triple(Icons.Outlined.Repeat, Amber300, AmberSurface)
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badgePair != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = badgePair.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgePair.second.first,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(badgePair.second.second)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            val sub = if (showDateSub) {
                "${FormatUtils.formatShortDate(event.date)} · ${event.subtitle}"
            } else {
                event.subtitle
            }
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        MoneyText(
            text = amountText,
            color = amountColor,
            style = MaterialTheme.typography.titleSmall
        )

        if (event.transaction != null && !event.transaction.isPaid && event.transaction.type == TransactionType.EXPENSE) {
            IconButton(
                onClick = { onMarkPaid(event.transaction.id) },
                modifier = Modifier.testTag("calendar_mark_paid_${event.transaction.id}")
            ) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Mark ${event.title} paid",
                    tint = Emerald400,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun compactDollar(amount: Double): String {
    val a = abs(amount)
    return when {
        a >= 10_000.0 -> "${(a / 1_000.0).roundToInt()}k"
        a >= 1_000.0 -> "${"%.1f".format(a / 1_000.0)}k"
        else -> "${a.roundToInt()}"
    }
}
