package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.domain.FormatUtils
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.CategorySpendingItem
import kotlin.math.max
import kotlin.math.roundToInt

enum class CategoryChartMode(val label: String) {
    DONUT("Donut"),
    BARS("Bars")
}

@Composable
fun ExpenseCategoryBreakdownCard(
    items: List<CategorySpendingItem>,
    totalExpenses: Double,
    monthLabel: String,
    warningThresholdPercent: Int = 80,
    compact: Boolean = false,
    title: String = "EXPENSES BY CATEGORY",
    onEditTransaction: ((Transaction) -> Unit)? = null,
    onAddExpense: (() -> Unit)? = null,
    onOpenFullBreakdown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var chartMode by remember { mutableStateOf(CategoryChartMode.DONUT) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }

    // Clear selection if selected category no longer exists in the active month
    LaunchedEffect(items) {
        if (selectedCategory != null && items.none { it.category == selectedCategory }) {
            selectedCategory = null
        }
    }

    val total = remember(items, totalExpenses) {
        val sum = items.sumOf { it.amount }
        if (sum > 0.0) sum else totalExpenses.coerceAtLeast(0.01)
    }
    val selectedIndex = remember(items, selectedCategory) {
        items.indexOfFirst { it.category == selectedCategory }
    }
    val selectedItem = if (selectedIndex >= 0) items[selectedIndex] else null
    val displayedLegendItems = remember(items, compact, selectedCategory, warningThresholdPercent) {
        if (!compact || items.size <= 5) {
            items
        } else {
            val top = items.take(5)
            val extraUrgentOrSelected = items.drop(5).filter { item ->
                val limit = item.budgetLimit
                val isNearOrOver = limit != null && limit > 0.0 &&
                    (item.amount / limit) * 100.0 >= warningThresholdPercent
                isNearOrOver || item.category == selectedCategory
            }
            top + extraUrgentOrSelected
        }
    }

    GlassPanel(
        modifier = modifier
            .fillMaxWidth()
            .testTag(if (compact) "dashboard_category_breakdown_card" else "analytics_category_breakdown_card")
    ) {
        // Card Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (title == "EXPENSES BY CATEGORY") {
                        MaterialTheme.typography.labelSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = if (title == "EXPENSES BY CATEGORY") Zinc400 else Zinc100,
                    modifier = Modifier.testTag("category_breakdown_title")
                )
                Text(
                    text = if (items.isEmpty()) {
                        monthLabel
                    } else {
                        "${items.size} ${if (items.size == 1) "category" else "categories"} · Tap slice to inspect"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
            }
            if (onOpenFullBreakdown != null) {
                TextButton(
                    onClick = onOpenFullBreakdown,
                    modifier = Modifier.testTag("open_full_category_breakdown_button")
                ) {
                    Text(
                        text = "Full view",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400
                    )
                }
            }
        }

        if (items.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Zinc850)
                        .border(1.dp, GlassBorderStrong, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PieChart,
                        contentDescription = null,
                        tint = Zinc500,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "No expenses in $monthLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc300,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Record an expense to see how your spending splits across categories.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500,
                    textAlign = TextAlign.Center
                )
                if (onAddExpense != null) {
                    Spacer(Modifier.height(12.dp))
                    SecondaryActionButton(
                        text = "Add Expense",
                        icon = Icons.Outlined.Add,
                        onClick = onAddExpense,
                        testTag = "empty_breakdown_add_expense_button"
                    )
                }
            }
            return@GlassPanel
        }

        Spacer(Modifier.height(10.dp))

        // Chart Mode Toggle (Donut vs Bars)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryChartMode.entries.forEach { mode ->
                val isSelected = chartMode == mode
                FilterChip(
                    selected = isSelected,
                    onClick = { chartMode = mode },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (mode == CategoryChartMode.DONUT) {
                                Icons.Outlined.PieChart
                            } else {
                                Icons.Outlined.BarChart
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Zinc100,
                        selectedLabelColor = Zinc950,
                        selectedLeadingIconColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc400,
                        iconColor = Zinc400
                    ),
                    modifier = Modifier.testTag("category_chart_mode_${mode.name.lowercase()}")
                )
            }
            Spacer(Modifier.weight(1f))
            if (selectedItem != null) {
                TextButton(
                    onClick = { selectedCategory = null },
                    modifier = Modifier.testTag("category_chart_clear_selection")
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelMedium,
                        color = Zinc400
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Main Canvas Visualization Area with smooth mode transition
        AnimatedContent(
            targetState = chartMode,
            transitionSpec = {
                val enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing))
                val exit = fadeOut(tween(170, easing = FastOutSlowInEasing))
                (enter togetherWith exit).using(SizeTransform(clip = false))
            },
            label = "category_chart_mode_transition"
        ) { mode ->
            when (mode) {
            CategoryChartMode.DONUT -> {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isWide = maxWidth >= 520.dp
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DonutWithCenterReadout(
                                items = items,
                                total = total,
                                selectedItem = selectedItem,
                                selectedIndex = selectedIndex,
                                onSelectCategory = { selectedCategory = it },
                                modifier = Modifier.width(210.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CategoryLegendList(
                                    items = displayedLegendItems,
                                    allItems = items,
                                    total = total,
                                    selectedCategory = selectedCategory,
                                    warningThresholdPercent = warningThresholdPercent,
                                    onSelectCategory = { cat ->
                                        selectedCategory = if (selectedCategory == cat) null else cat
                                    }
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DonutWithCenterReadout(
                                items = items,
                                total = total,
                                selectedItem = selectedItem,
                                selectedIndex = selectedIndex,
                                onSelectCategory = { selectedCategory = it },
                                modifier = Modifier.fillMaxWidth()
                            )
                            CategoryCompositionStrip(
                                items = items,
                                selectedCategory = selectedCategory,
                                height = 8.dp
                            )
                            CategoryLegendList(
                                items = displayedLegendItems,
                                allItems = items,
                                total = total,
                                selectedCategory = selectedCategory,
                                warningThresholdPercent = warningThresholdPercent,
                                onSelectCategory = { cat ->
                                    selectedCategory = if (selectedCategory == cat) null else cat
                                }
                            )
                        }
                    }
                }
            }

            CategoryChartMode.BARS -> {
                val barItems = if (!compact || items.size <= 6) {
                    items
                } else {
                    val top = items.take(6)
                    val extraUrgentOrSelected = items.drop(6).filter { item ->
                        val limit = item.budgetLimit
                        val isNearOrOver = limit != null && limit > 0.0 &&
                            (item.amount / limit) * 100.0 >= warningThresholdPercent
                        isNearOrOver || item.category == selectedCategory
                    }
                    top + extraUrgentOrSelected
                }
                val maxScale = barItems.maxOf { max(it.amount, it.budgetLimit ?: 0.0) }.coerceAtLeast(1.0)
                val hasBudgets = barItems.any { (it.budgetLimit ?: 0.0) > 0.0 }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasBudgets) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Amber400)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Budget limit tick",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc400
                            )
                        }
                    }

                    // Canvas horizontal bar chart aligned alongside category labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.width(102.dp)
                        ) {
                            barItems.forEachIndexed { idx, item ->
                                val isSel = selectedCategory == item.category
                                val dotColor = categoryChartColor(item.category, idx)
                                Row(
                                    modifier = Modifier
                                        .height(48.dp)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedCategory = if (isSel) null else item.category
                                        }
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = item.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSel || selectedCategory == null) Zinc100 else Zinc500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            CategoryHorizontalBarChart(
                                items = barItems,
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                barHeight = 16.dp,
                                rowSpacing = 32.dp,
                                modifier = Modifier.testTag("spending_bars_canvas")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("$0", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                                Text(
                                    FormatUtils.formatCurrency(maxScale / 2.0, showCents = false),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500
                                )
                                Text(
                                    FormatUtils.formatCurrency(maxScale, showCents = false),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = GlassBorder)
                    CategoryLegendList(
                        items = displayedLegendItems,
                        allItems = items,
                        total = total,
                        selectedCategory = selectedCategory,
                        warningThresholdPercent = warningThresholdPercent,
                        onSelectCategory = { cat ->
                            selectedCategory = if (selectedCategory == cat) null else cat
                        }
                    )
                }
            }
            }
        }

        if (compact && items.size > displayedLegendItems.size) {
            Spacer(Modifier.height(6.dp))
            val remainingCount = items.size - displayedLegendItems.size
            Text(
                text = "+ $remainingCount more ${if (remainingCount == 1) "category" else "categories"} in Analytics",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc500
            )
        }

        // Animated Category Drill-Down Panel
        AnimatedVisibility(
            visible = selectedItem != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            selectedItem?.let { chosen ->
                val accent = categoryChartColor(chosen.category, selectedIndex.coerceAtLeast(0))
                val sharePct = ((chosen.amount / total) * 100.0).roundToInt()
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Zinc950)
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                        .testTag("selected_category_detail_panel"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(category = chosen.category, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chosen.category,
                                style = MaterialTheme.typography.titleSmall,
                                color = Zinc100,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${FormatUtils.formatCurrency(chosen.amount)} · $sharePct% of spending · ${chosen.transactionCount} ${if (chosen.transactionCount == 1) "expense" else "expenses"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                        IconButton(
                            onClick = { selectedCategory = null },
                            modifier = Modifier.testTag("close_category_detail_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear selected category",
                                tint = Zinc400,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    chosen.budgetLimit?.takeIf { it > 0.0 }?.let { limit ->
                        val pct = (chosen.amount / limit) * 100.0
                        val barColor = when {
                            pct >= 100.0 -> Rose400
                            pct >= warningThresholdPercent -> Amber400
                            else -> Emerald400
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Monthly budget",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500
                                )
                                Text(
                                    text = "${FormatUtils.formatCurrency(chosen.amount, false)} / ${FormatUtils.formatCurrency(limit, false)} (${pct.roundToInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = barColor
                                )
                            }
                            FinTrackProgressBar(progress = (pct / 100.0).toFloat(), color = barColor)
                        }
                    }

                    if (chosen.transactions.isNotEmpty()) {
                        HorizontalDivider(color = GlassBorder)
                        val visibleTxs = if (compact) chosen.transactions.take(4) else chosen.transactions.take(8)
                        visibleTxs.forEachIndexed { txIdx, tx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .let { mod ->
                                        if (onEditTransaction != null) {
                                            mod.clickable { onEditTransaction(tx) }
                                        } else {
                                            mod
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Zinc100,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${FormatUtils.formatShortDate(tx.date)} · ${tx.accountName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                MoneyText(
                                    text = FormatUtils.formatCurrency(tx.amount),
                                    color = accent,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            if (txIdx < visibleTxs.lastIndex) {
                                HorizontalDivider(color = GlassBorder)
                            }
                        }
                        if (chosen.transactions.size > visibleTxs.size) {
                            Text(
                                text = "+ ${chosen.transactions.size - visibleTxs.size} more transactions in ${chosen.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutWithCenterReadout(
    items: List<CategorySpendingItem>,
    total: Double,
    selectedItem: CategorySpendingItem?,
    selectedIndex: Int,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        InteractiveSpendingDonutChart(
            items = items,
            selectedCategory = selectedItem?.category,
            onSelectCategory = onSelectCategory,
            size = 204.dp,
            modifier = Modifier.testTag("spending_donut_canvas")
        )
        AnimatedContent(
            targetState = selectedItem,
            transitionSpec = {
                (fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220))) togetherWith
                    fadeOut(tween(150))
            },
            contentAlignment = Alignment.Center,
            label = "donut_center_readout"
        ) { chosen ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 36.dp)
            ) {
                if (chosen != null) {
                    val accent = categoryChartColor(chosen.category, selectedIndex.coerceAtLeast(0))
                    val pct = ((chosen.amount / total) * 100.0).roundToInt()
                    Text(
                        text = chosen.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    AnimatedCurrencyText(
                        amount = chosen.amount,
                        showCents = false,
                        style = MaterialTheme.typography.titleLarge,
                        color = Zinc100
                    )
                    Text(
                        text = "$pct% · ${chosen.transactionCount} tx",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                } else {
                    Text(
                        text = "TOTAL SPENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500
                    )
                    AnimatedCurrencyText(
                        amount = total,
                        showCents = false,
                        style = MaterialTheme.typography.titleLarge,
                        color = Zinc100
                    )
                    Text(
                        text = "${items.sumOf { it.transactionCount }} expenses",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryLegendList(
    items: List<CategorySpendingItem>,
    allItems: List<CategorySpendingItem>,
    total: Double,
    selectedCategory: String?,
    warningThresholdPercent: Int,
    onSelectCategory: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            val originalIndex = allItems.indexOfFirst { it.category == item.category }.coerceAtLeast(0)
            val color = categoryChartColor(item.category, originalIndex)
            val share = (item.amount / total) * 100.0
            val isSelected = selectedCategory == item.category
            val dimmed = selectedCategory != null && !isSelected

            val budgetLimit = item.budgetLimit?.takeIf { it > 0.0 }
            val budgetPct = budgetLimit?.let { (item.amount / it) * 100.0 }
            val budgetPill: Pair<String, Color>? = budgetPct?.let { pct ->
                when {
                    pct >= 100.0 -> "Over" to Rose400
                    pct >= warningThresholdPercent -> "${pct.roundToInt()}%" to Amber400
                    else -> null
                }
            }
            val budgetTextColor = when {
                budgetPct == null -> Zinc500
                budgetPct >= 100.0 -> Rose400
                budgetPct >= warningThresholdPercent -> Amber400
                else -> Zinc400
            }
            val budgetBarColor = when {
                budgetPct == null -> Emerald400
                budgetPct >= 100.0 -> Rose400
                budgetPct >= warningThresholdPercent -> Amber400
                else -> Emerald400
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) Zinc850 else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) color.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectCategory(item.category) }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("category_legend_row_${item.category.lowercase().replace(" ", "_")}"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color.copy(alpha = if (dimmed) 0.35f else 1f))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (dimmed) Zinc500 else Zinc100,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (budgetPill != null) {
                                val pillBg = if (budgetPill.second == Rose400) RoseSurface else AmberSurface
                                Text(
                                    text = budgetPill.first,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = budgetPill.second,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(pillBg)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (budgetLimit != null) {
                            Text(
                                text = "${FormatUtils.formatCurrency(item.amount, false)} / ${FormatUtils.formatCurrency(budgetLimit, false)} budget",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (dimmed) Zinc500 else budgetTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "${item.transactionCount} ${if (item.transactionCount == 1) "expense" else "expenses"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${share.roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) color else Zinc400,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Zinc950)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    MoneyText(
                        text = FormatUtils.formatCurrency(item.amount),
                        color = if (dimmed) Zinc500 else Zinc100,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                if (budgetPct != null) {
                    FinTrackProgressBar(
                        progress = (budgetPct / 100.0).toFloat(),
                        color = budgetBarColor,
                        modifier = Modifier.padding(start = 20.dp)
                    )
                }
            }
        }
    }
}
