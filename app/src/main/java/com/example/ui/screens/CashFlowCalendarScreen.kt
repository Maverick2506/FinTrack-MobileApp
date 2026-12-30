package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.domain.CashFlowCalendarEngine
import com.example.domain.FormatUtils
import com.example.ui.components.CalendarEventRow
import com.example.ui.components.CategoryRolloverListCard
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.ExpectedPayDialog
import com.example.ui.components.GlassPanel
import com.example.ui.components.MonthlyCashFlowCalendarGrid
import com.example.ui.components.PaychequeAllocationHelperCard
import com.example.ui.components.PaychequeCycleHeroCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SelectedDayAgendaCard
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.components.SummaryMetric
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import java.time.LocalDate
import java.time.YearMonth

private enum class CashFlowTab(val label: String) {
    CALENDAR("Calendar"),
    PAYCHEQUE("Paycheque Plan")
}

@Composable
fun CashFlowCalendarScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    onOpenAddTransaction: (Transaction?) -> Unit
) {
    val today = remember { FormatUtils.torontoToday() }
    var activeTab by remember { mutableStateOf(CashFlowTab.CALENDAR) }
    var viewedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today) }
    var showExpectedPayDialog by remember { mutableStateOf(false) }

    val forecast = uiState.forecast
    val calendarData = remember(uiState.snapshot, viewedMonth, today, forecast) {
        CashFlowCalendarEngine.buildMonthCalendar(uiState.snapshot, viewedMonth, today, forecast)
    }
    val paychequePlan = remember(uiState.snapshot, today, forecast) {
        CashFlowCalendarEngine.buildPaychequePlan(uiState.snapshot, today, forecast)
    }
    val forecastDaysByDate = remember(forecast.days) {
        forecast.days.associateBy { it.date }
    }
    val selectedDaySummary = calendarData.daysByDate[selectedDate.toString()]
    val selectedForecastDay = forecastDaysByDate[selectedDate.toString()]

    fun changeMonth(nextMonth: YearMonth) {
        viewedMonth = nextMonth
        selectedDate = if (nextMonth == YearMonth.from(today)) today else nextMonth.atDay(1)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cash Flow",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PrimaryActionButton(
                    text = "Add",
                    icon = Icons.Outlined.Add,
                    onClick = { onOpenAddTransaction(null) },
                    testTag = "calendar_add_transaction_button"
                )
            }
        }

        // Capsule Two-Tab Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Zinc850)
                    .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CashFlowTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) Zinc100 else Color.Transparent)
                            .clickable { activeTab = tab }
                            .testTag("cashflow_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Zinc950 else Zinc400
                        )
                    }
                }
            }
        }

        if (activeTab == CashFlowTab.CALENDAR) {
            // Forecast KPI Summary (Server Safe to Spend, Lowest Point, Next Payday)
            item {
                StaggeredEntryContainer(index = 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        CompactSummaryBar(
                            items = listOf(
                                SummaryMetric(
                                    label = "Safe to Spend",
                                    value = FormatUtils.formatCurrency(forecast.safeToSpend, false),
                                    valueColor = if (forecast.isLow) Rose400 else Emerald400,
                                    subtitle = "Buffer ${FormatUtils.formatCurrency(forecast.buffer, false)}"
                                ),
                                SummaryMetric(
                                    label = "Lowest Point",
                                    value = FormatUtils.formatCurrency(forecast.lowestBalance, false),
                                    valueColor = if (forecast.isLow) Rose400 else Zinc100,
                                    subtitle = FormatUtils.formatShortDate(forecast.lowestDate)
                                ),
                                SummaryMetric(
                                    label = "Next Payday",
                                    value = forecast.nextPayday?.let { FormatUtils.formatShortDate(it) } ?: "None",
                                    valueColor = Emerald400,
                                    subtitle = (forecast.planningAmount ?: forecast.nextPayAmount)
                                        ?.takeIf { it > 0.0 }
                                        ?.let { FormatUtils.formatCurrency(it, false) }
                                        ?: "${calendarData.unpaidBillsCount} bills due"
                                )
                            )
                        )
                        if (forecast.isLocalFallbackWhileSignedIn) {
                            Text(
                                text = "Estimated on this phone",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber400,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .testTag("calendar_forecast_fallback_note")
                            )
                        }
                    }
                }
            }

            // Interactive Monthly Calendar Grid
            item {
                StaggeredEntryContainer(index = 1) {
                    MonthlyCashFlowCalendarGrid(
                        calendarData = calendarData,
                        selectedDate = selectedDate,
                        today = today,
                        onSelectDate = { selectedDate = it },
                        onPrevMonth = { changeMonth(viewedMonth.minusMonths(1)) },
                        onNextMonth = { changeMonth(viewedMonth.plusMonths(1)) },
                        onJumpToday = {
                            viewedMonth = YearMonth.from(today)
                            selectedDate = today
                        },
                        forecastDaysByDate = forecastDaysByDate
                    )
                }
            }

            // Selected Day Agenda + Forecast Day Items
            item {
                StaggeredEntryContainer(index = 2) {
                    SelectedDayAgendaCard(
                        selectedDate = selectedDate,
                        daySummary = selectedDaySummary,
                        forecastDay = selectedForecastDay,
                        onAddTransaction = { onOpenAddTransaction(null) },
                        onEditTransaction = { onOpenAddTransaction(it) },
                        onMarkPaid = { viewModel.markTransactionPaid(it) }
                    )
                }
            }

            // Full Month Bill Schedule
            if (calendarData.upcomingBillEvents.isNotEmpty()) {
                item {
                    StaggeredEntryContainer(index = 3) {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${FormatUtils.formatYearMonthShort(viewedMonth)} bill schedule",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Zinc100
                                )
                                Text(
                                    text = "${calendarData.upcomingBillEvents.size} items · ${FormatUtils.formatCurrency(calendarData.unpaidBillsTotal, false)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Amber400
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            calendarData.upcomingBillEvents.forEachIndexed { idx, ev ->
                                CalendarEventRow(
                                    event = ev,
                                    onEditTransaction = { onOpenAddTransaction(it) },
                                    onMarkPaid = { viewModel.markTransactionPaid(it) },
                                    showDateSub = true
                                )
                                if (idx < calendarData.upcomingBillEvents.lastIndex) {
                                    HorizontalDivider(color = GlassBorder)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Paycheque-to-Paycheque Rollover & Allocation Tab
            item {
                StaggeredEntryContainer(index = 0) {
                    PaychequeCycleHeroCard(
                        plan = paychequePlan,
                        onToggleRollover = { viewModel.updatePaychequeRolloverEnabled(it) },
                        onEditPaySchedule = { showExpectedPayDialog = true }
                    )
                }
            }

            item {
                StaggeredEntryContainer(index = 1) {
                    PaychequeAllocationHelperCard(
                        plan = paychequePlan,
                        onSelectSplit = { n, w, s -> viewModel.updatePaychequeSplitPercentages(n, w, s) },
                        onEditTransaction = { onOpenAddTransaction(it) },
                        onMarkPaid = { viewModel.markTransactionPaid(it) }
                    )
                }
            }

            item {
                StaggeredEntryContainer(index = 2) {
                    CategoryRolloverListCard(
                        rollovers = paychequePlan.categoryRollovers,
                        rolloverEnabled = paychequePlan.rolloverEnabled
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (showExpectedPayDialog) {
        ExpectedPayDialog(
            currentAmount = uiState.snapshot.settings.expectedPayAmount,
            currentCadence = uiState.snapshot.settings.expectedPayCadence,
            currentNextDate = uiState.snapshot.settings.expectedPayNextDate,
            onDismiss = { showExpectedPayDialog = false },
            onSave = { amt, cad, date -> viewModel.updateExpectedPay(amt, cad, date) }
        )
    }
}
