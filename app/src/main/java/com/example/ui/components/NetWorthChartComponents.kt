package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.NetWorthSnapshotPoint
import com.example.domain.FormatUtils
import com.example.domain.NetWorthSummary
import com.example.domain.NetWorthTimeframe
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NetWorthChartMode(val label: String) {
    ASSETS_VS_LIABILITIES("Assets vs Debt"),
    BAR_COMPARISON("Bars"),
    NET_WORTH_ONLY("Net Worth")
}

@Composable
fun NetWorthHistoryChartCard(
    summary: NetWorthSummary,
    timeframe: NetWorthTimeframe,
    onSelectTimeframe: (NetWorthTimeframe) -> Unit,
    modifier: Modifier = Modifier,
    externalSelectedDate: String? = null,
    onSelectedDateChanged: ((String?) -> Unit)? = null
) {
    val points = summary.historyPoints
    var chartMode by remember { mutableStateOf(NetWorthChartMode.ASSETS_VS_LIABILITIES) }
    var showAssetsSeries by remember { mutableStateOf(true) }
    var showLiabilitiesSeries by remember { mutableStateOf(true) }
    var showNetWorthSeries by remember { mutableStateOf(true) }

    var internalSelectedIndex by remember(points, timeframe) { mutableStateOf<Int?>(null) }

    // Sync with external selection (e.g., tapping a snapshot in the timeline below)
    LaunchedEffect(externalSelectedDate, points) {
        if (externalSelectedDate != null) {
            val matchIdx = points.indexOfFirst { it.date == externalSelectedDate }
            if (matchIdx >= 0) internalSelectedIndex = matchIdx
        }
    }

    val activeIndex = (internalSelectedIndex ?: points.lastIndex).coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points.getOrNull(activeIndex)
    val previousPoint = if (activeIndex > 0) points.getOrNull(activeIndex - 1) else null
    val isPinned = internalSelectedIndex != null

    val isPositiveTrend = summary.periodChangeAmount >= 0.0
    val trendColor = if (isPositiveTrend) Emerald400 else Rose400

    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(points, timeframe, chartMode) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
    }

    fun selectIndex(idx: Int?) {
        internalSelectedIndex = idx
        onSelectedDateChanged?.invoke(idx?.let { points.getOrNull(it)?.date })
    }

    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = remember {
        TextStyle(
            fontSize = 10.sp,
            fontFamily = MonoFontFamily,
            color = Zinc500
        )
    }

    GlassPanel(modifier = modifier.fillMaxWidth()) {
        // Header + Period Net Worth Delta
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ASSETS VS LIABILITIES HISTORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Text(
                    text = if (points.size >= 2) {
                        "Tap or drag any data point to inspect"
                    } else {
                        "Log historical snapshots to compare over time"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
            }
            if (points.size >= 2) {
                val pctSuffix = summary.periodChangePercent?.let {
                    val sign = if (it >= 0) "+" else ""
                    " ($sign${"%.1f".format(it)}%)"
                } ?: ""
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isPositiveTrend) EmeraldSurface else RoseSurface)
                        .border(
                            1.dp,
                            if (isPositiveTrend) EmeraldBorder else RoseBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${FormatUtils.formatSignedCurrency(summary.periodChangeAmount, false)}$pctSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = trendColor
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Chart Mode Selector + Timeframe Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetWorthChartMode.entries.forEach { mode ->
                FilterChip(
                    selected = chartMode == mode,
                    onClick = { chartMode = mode },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Emerald400,
                        selectedLabelColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc300
                    ),
                    modifier = Modifier.testTag("networth_mode_${mode.name.lowercase()}")
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetWorthTimeframe.entries.forEach { tf ->
                FilterChip(
                    selected = timeframe == tf,
                    onClick = {
                        selectIndex(null)
                        onSelectTimeframe(tf)
                    },
                    label = { Text(tf.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Zinc100,
                        selectedLabelColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc400
                    ),
                    modifier = Modifier.testTag("networth_tf_${tf.name.lowercase()}")
                )
            }
        }

        // Interactive Series Toggles for Dual-Series Modes
        if (chartMode != NetWorthChartMode.NET_WORTH_ONLY) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeriesToggleChip(
                    label = "Assets",
                    color = Emerald400,
                    selected = showAssetsSeries,
                    onClick = {
                        if (!showAssetsSeries || showLiabilitiesSeries || showNetWorthSeries) {
                            showAssetsSeries = !showAssetsSeries
                        }
                    },
                    testTag = "networth_series_assets"
                )
                SeriesToggleChip(
                    label = "Liabilities",
                    color = Rose400,
                    selected = showLiabilitiesSeries,
                    onClick = {
                        if (!showLiabilitiesSeries || showAssetsSeries || showNetWorthSeries) {
                            showLiabilitiesSeries = !showLiabilitiesSeries
                        }
                    },
                    testTag = "networth_series_liabilities"
                )
                SeriesToggleChip(
                    label = "Net Worth",
                    color = Sky400,
                    selected = showNetWorthSeries,
                    onClick = {
                        if (!showNetWorthSeries || showAssetsSeries || showLiabilitiesSeries) {
                            showNetWorthSeries = !showNetWorthSeries
                        }
                    },
                    testTag = "networth_series_networth"
                )
            }
        }

        // Interactive Data Point Inspector Card with Stepper Controls
        if (activePoint != null) {
            Spacer(Modifier.height(8.dp))
            InteractivePointInspector(
                point = activePoint,
                previousPoint = previousPoint,
                isPinned = isPinned,
                canStepPrev = points.size > 1 && activeIndex > 0,
                canStepNext = points.size > 1 && activeIndex < points.lastIndex,
                onStepPrev = { selectIndex((activeIndex - 1).coerceAtLeast(0)) },
                onStepNext = { selectIndex((activeIndex + 1).coerceAtMost(points.lastIndex)) }
            )
        }

        Spacer(Modifier.height(12.dp))

        // Interactive Multi-Series Canvas Chart
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .pointerInput(points, chartMode) {
                    if (points.size < 2) return@pointerInput
                    val leftInset = 44.dp.toPx()
                    val rightInset = 10.dp.toPx()
                    fun indexForX(x: Float): Int {
                        val chartW = (size.width - leftInset - rightInset).coerceAtLeast(1f)
                        val rel = ((x - leftInset) / chartW).coerceIn(0f, 1f)
                        return (rel * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    }
                    detectTapGestures { offset ->
                        val tapped = indexForX(offset.x)
                        selectIndex(if (internalSelectedIndex == tapped) null else tapped)
                    }
                }
                .pointerInput(points, chartMode) {
                    if (points.size < 2) return@pointerInput
                    val leftInset = 44.dp.toPx()
                    val rightInset = 10.dp.toPx()
                    fun indexForX(x: Float): Int {
                        val chartW = (size.width - leftInset - rightInset).coerceAtLeast(1f)
                        val rel = ((x - leftInset) / chartW).coerceIn(0f, 1f)
                        return (rel * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    }
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        selectIndex(indexForX(change.position.x))
                    }
                }
                .testTag("networth_history_canvas")
        ) {
            val padLeft = 44.dp.toPx()
            val padRight = 10.dp.toPx()
            val padTop = 14.dp.toPx()
            val padBottom = 14.dp.toPx()
            val usableW = (size.width - padLeft - padRight).coerceAtLeast(1f)
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

            if (points.isEmpty()) return@Canvas

            val allPlottedValues = buildList {
                if (chartMode == NetWorthChartMode.NET_WORTH_ONLY) {
                    points.forEach { add(it.netWorth) }
                } else {
                    if (showAssetsSeries) points.forEach { add(it.totalAssets) }
                    if (showLiabilitiesSeries) points.forEach { add(it.totalLiabilities) }
                    if (showNetWorthSeries) points.forEach { add(it.netWorth) }
                    if (chartMode == NetWorthChartMode.BAR_COMPARISON) add(0.0)
                }
            }
            val rawMin = allPlottedValues.minOrNull() ?: 0.0
            val rawMax = allPlottedValues.maxOrNull() ?: 100.0
            val span = (rawMax - rawMin).let { if (it < 50.0) maxOf(abs(rawMax) * 0.2, 250.0) else it }
            val minVal = if (chartMode == NetWorthChartMode.BAR_COMPARISON) {
                minOf(0.0, rawMin - span * 0.06)
            } else {
                rawMin - span * 0.1
            }
            val maxVal = rawMax + span * 0.1
            val range = (maxVal - minVal).coerceAtLeast(1.0)

            fun xFor(index: Int): Float = if (points.size <= 1) {
                padLeft + usableW / 2f
            } else if (chartMode == NetWorthChartMode.BAR_COMPARISON) {
                val slotW = usableW / points.size
                padLeft + slotW * index + slotW / 2f
            } else {
                padLeft + usableW * (index.toFloat() / (points.size - 1))
            }

            fun yFor(value: Double): Float {
                val ratio = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
                return padTop + usableH * (1f - ratio)
            }

            // Horizontal gridlines + Y-axis labels
            for (i in 0..2) {
                val frac = i / 2f
                val y = padTop + usableH * frac
                val labelVal = maxVal - range * frac
                drawLine(
                    color = Zinc800,
                    start = Offset(padLeft, y),
                    end = Offset(size.width - padRight, y),
                    strokeWidth = 1.dp.toPx()
                )
                val measured = textMeasurer.measure(
                    text = formatCompactAxisCurrency(labelVal),
                    style = axisLabelStyle
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (padLeft - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height)
                    )
                )
            }

            // Optional zero baseline
            if (minVal < 0.0 && maxVal > 0.0) {
                val zeroY = yFor(0.0)
                drawLine(
                    color = Zinc500.copy(alpha = 0.55f),
                    start = Offset(padLeft, zeroY),
                    end = Offset(size.width - padRight, zeroY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
            }

            val reveal = revealProgress.value.coerceIn(0f, 1f)
            val focusIdx = activeIndex.coerceIn(0, points.lastIndex)

            if (points.size == 1) {
                val pt = points.first()
                val cx = xFor(0)
                if (chartMode == NetWorthChartMode.NET_WORTH_ONLY) {
                    drawFocusDot(Offset(cx, yFor(pt.netWorth)), trendColor)
                } else {
                    if (showAssetsSeries) drawFocusDot(Offset(cx, yFor(pt.totalAssets)), Emerald400)
                    if (showLiabilitiesSeries) drawFocusDot(Offset(cx, yFor(pt.totalLiabilities)), Rose400)
                    if (showNetWorthSeries) drawFocusDot(Offset(cx, yFor(pt.netWorth)), Sky400)
                }
                return@Canvas
            }

            // Selection column highlight
            val focusX = xFor(focusIdx)
            if (chartMode == NetWorthChartMode.BAR_COMPARISON) {
                val slotW = usableW / points.size
                drawRoundRect(
                    color = Zinc100.copy(alpha = 0.06f),
                    topLeft = Offset(focusX - slotW * 0.44f, padTop),
                    size = Size(slotW * 0.88f, usableH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            } else {
                drawLine(
                    color = Zinc400.copy(alpha = if (isPinned) 0.65f else 0.3f),
                    start = Offset(focusX, padTop),
                    end = Offset(focusX, size.height - padBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            when (chartMode) {
                NetWorthChartMode.NET_WORTH_ONLY -> {
                    clipRect(right = padLeft + usableW * reveal) {
                        drawSmoothAreaSeries(
                            values = points.map { it.netWorth },
                            color = trendColor,
                            fillAlpha = 0.28f,
                            bottomY = size.height - padBottom,
                            xFor = ::xFor,
                            yFor = ::yFor,
                            drawNodes = points.size <= 16
                        )
                    }
                    if (reveal > 0.85f) {
                        drawFocusDot(Offset(focusX, yFor(points[focusIdx].netWorth)), trendColor)
                    }
                }

                NetWorthChartMode.ASSETS_VS_LIABILITIES -> {
                    clipRect(right = padLeft + usableW * reveal) {
                        if (showAssetsSeries) {
                            drawSmoothAreaSeries(
                                values = points.map { it.totalAssets },
                                color = Emerald400,
                                fillAlpha = 0.22f,
                                bottomY = size.height - padBottom,
                                xFor = ::xFor,
                                yFor = ::yFor,
                                drawNodes = points.size <= 16
                            )
                        }
                        if (showLiabilitiesSeries) {
                            drawSmoothAreaSeries(
                                values = points.map { it.totalLiabilities },
                                color = Rose400,
                                fillAlpha = 0.20f,
                                bottomY = size.height - padBottom,
                                xFor = ::xFor,
                                yFor = ::yFor,
                                drawNodes = points.size <= 16
                            )
                        }
                        if (showNetWorthSeries) {
                            drawSmoothAreaSeries(
                                values = points.map { it.netWorth },
                                color = Sky400,
                                fillAlpha = 0f,
                                bottomY = size.height - padBottom,
                                xFor = ::xFor,
                                yFor = ::yFor,
                                dashed = true,
                                drawNodes = points.size <= 16
                            )
                        }
                    }
                    if (reveal > 0.85f) {
                        val pt = points[focusIdx]
                        if (showAssetsSeries) drawFocusDot(Offset(focusX, yFor(pt.totalAssets)), Emerald400)
                        if (showLiabilitiesSeries) drawFocusDot(Offset(focusX, yFor(pt.totalLiabilities)), Rose400)
                        if (showNetWorthSeries) drawFocusDot(Offset(focusX, yFor(pt.netWorth)), Sky400)
                    }
                }

                NetWorthChartMode.BAR_COMPARISON -> {
                    val slotW = usableW / points.size
                    val baselineY = yFor(0.0)
                    val activeBarSeries = (if (showAssetsSeries) 1 else 0) + (if (showLiabilitiesSeries) 1 else 0)
                    val barGap = 3.dp.toPx()
                    val singleBarW = if (activeBarSeries == 2) {
                        ((slotW * 0.68f - barGap) / 2f).coerceIn(4.dp.toPx(), 18.dp.toPx())
                    } else {
                        (slotW * 0.48f).coerceIn(6.dp.toPx(), 24.dp.toPx())
                    }

                    points.forEachIndexed { idx, pt ->
                        val cx = xFor(idx)
                        val isFocused = idx == focusIdx
                        val alphaMult = if (isFocused) 1f else 0.72f

                        if (showAssetsSeries && showLiabilitiesSeries) {
                            val assetTopY = baselineY - (baselineY - yFor(pt.totalAssets)) * reveal
                            val liabTopY = baselineY - (baselineY - yFor(pt.totalLiabilities)) * reveal
                            drawRoundRect(
                                color = Emerald400.copy(alpha = alphaMult),
                                topLeft = Offset(cx - barGap / 2f - singleBarW, assetTopY),
                                size = Size(singleBarW, (baselineY - assetTopY).coerceAtLeast(2.dp.toPx())),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                            drawRoundRect(
                                color = Rose400.copy(alpha = alphaMult),
                                topLeft = Offset(cx + barGap / 2f, liabTopY),
                                size = Size(singleBarW, (baselineY - liabTopY).coerceAtLeast(2.dp.toPx())),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        } else if (showAssetsSeries) {
                            val assetTopY = baselineY - (baselineY - yFor(pt.totalAssets)) * reveal
                            drawRoundRect(
                                color = Emerald400.copy(alpha = alphaMult),
                                topLeft = Offset(cx - singleBarW / 2f, assetTopY),
                                size = Size(singleBarW, (baselineY - assetTopY).coerceAtLeast(2.dp.toPx())),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        } else if (showLiabilitiesSeries) {
                            val liabTopY = baselineY - (baselineY - yFor(pt.totalLiabilities)) * reveal
                            drawRoundRect(
                                color = Rose400.copy(alpha = alphaMult),
                                topLeft = Offset(cx - singleBarW / 2f, liabTopY),
                                size = Size(singleBarW, (baselineY - liabTopY).coerceAtLeast(2.dp.toPx())),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            )
                        }
                    }

                    if (showNetWorthSeries) {
                        clipRect(right = padLeft + usableW * reveal) {
                            drawSmoothAreaSeries(
                                values = points.map { it.netWorth },
                                color = Sky400,
                                fillAlpha = 0f,
                                bottomY = size.height - padBottom,
                                xFor = ::xFor,
                                yFor = ::yFor,
                                drawNodes = true
                            )
                        }
                        if (reveal > 0.85f) {
                            drawFocusDot(Offset(focusX, yFor(points[focusIdx].netWorth)), Sky400)
                        }
                    }
                }
            }
        }

        // Date axis labels
        if (points.size >= 2) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp, end = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = FormatUtils.formatShortDate(points.first().date),
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc500
                )
                if (points.size >= 3) {
                    Text(
                        text = FormatUtils.formatShortDate(points[points.size / 2].date),
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500
                    )
                }
                Text(
                    text = FormatUtils.formatShortDate(points.last().date),
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc500
                )
            }

            // Period Assets vs Liabilities movement summary
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Emerald400))
                    Text("Assets", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatSignedCurrency(summary.periodAssetsChange, false),
                        color = if (summary.periodAssetsChange >= 0) Emerald400 else Rose400,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(Rose400))
                    Text("Liabilities", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatSignedCurrency(summary.periodLiabilitiesChange, false),
                        color = if (summary.periodLiabilitiesChange <= 0) Emerald400 else Rose400,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractivePointInspector(
    point: NetWorthSnapshotPoint,
    previousPoint: NetWorthSnapshotPoint?,
    isPinned: Boolean,
    canStepPrev: Boolean,
    canStepNext: Boolean,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit
) {
    val deltaFromPrev = previousPoint?.let { point.netWorth - it.netWorth }
    val debtRatio = if (point.totalAssets > 0.0) (point.totalLiabilities / point.totalAssets) * 100.0 else 0.0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Zinc850)
            .border(1.dp, if (isPinned) EmeraldBorder else GlassBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onStepPrev,
                enabled = canStepPrev,
                modifier = Modifier.testTag("networth_point_prev")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "Previous snapshot",
                    tint = if (canStepPrev) Zinc300 else Zinc800
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = FormatUtils.formatShortDate(point.date),
                        style = MaterialTheme.typography.labelLarge,
                        color = Zinc100,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isPinned) "INSPECTING" else "LATEST",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPinned) Sky400 else Emerald400,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (isPinned) SkySurface else EmeraldSurface)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                if (deltaFromPrev != null) {
                    Text(
                        text = "${FormatUtils.formatSignedCurrency(deltaFromPrev, false)} vs prior snapshot",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (deltaFromPrev >= 0) Emerald400 else Rose400
                    )
                }
            }
            IconButton(
                onClick = onStepNext,
                enabled = canStepNext,
                modifier = Modifier.testTag("networth_point_next")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Next snapshot",
                    tint = if (canStepNext) Zinc300 else Zinc800
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = point,
            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
            label = "inspector_metrics"
        ) { pt ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Net Worth", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(pt.netWorth, false),
                        color = if (pt.netWorth >= 0) Sky400 else Rose400,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Assets", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(pt.totalAssets, false),
                        color = Emerald400,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Inv ${FormatUtils.formatCurrency(pt.investmentsValue, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Liabilities", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(pt.totalLiabilities, false),
                        color = Rose400,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${"%.0f".format(debtRatio)}% ratio",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesToggleChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) color else Zinc500)
            )
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color.copy(alpha = 0.16f),
            selectedLabelColor = Zinc100,
            containerColor = Zinc850,
            labelColor = Zinc500
        ),
        modifier = Modifier.testTag(testTag)
    )
}

private fun DrawScope.drawSmoothAreaSeries(
    values: List<Double>,
    color: Color,
    fillAlpha: Float,
    bottomY: Float,
    xFor: (Int) -> Float,
    yFor: (Double) -> Float,
    dashed: Boolean = false,
    drawNodes: Boolean = true
) {
    if (values.size < 2) return
    val strokePath = Path()
    val fillPath = Path()

    values.forEachIndexed { idx, value ->
        val x = xFor(idx)
        val y = yFor(value)
        if (idx == 0) {
            strokePath.moveTo(x, y)
            fillPath.moveTo(x, bottomY)
            fillPath.lineTo(x, y)
        } else {
            val prevX = xFor(idx - 1)
            val prevY = yFor(values[idx - 1])
            val midX = (prevX + x) / 2f
            strokePath.cubicTo(midX, prevY, midX, y, x, y)
            fillPath.cubicTo(midX, prevY, midX, y, x, y)
        }
    }
    fillPath.lineTo(xFor(values.lastIndex), bottomY)
    fillPath.close()

    if (fillAlpha > 0f) {
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = fillAlpha), color.copy(alpha = 0f)),
                startY = 0f,
                endY = bottomY
            )
        )
    }

    drawPath(
        path = strokePath,
        color = color,
        style = Stroke(
            width = if (dashed) 2.2.dp.toPx() else 2.5.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 6f)) else null
        )
    )

    if (drawNodes) {
        values.forEachIndexed { idx, value ->
            val c = Offset(xFor(idx), yFor(value))
            drawCircle(color = Zinc950, radius = 3.8.dp.toPx(), center = c)
            drawCircle(color = color, radius = 2.4.dp.toPx(), center = c)
        }
    }
}

private fun DrawScope.drawFocusDot(center: Offset, color: Color) {
    drawCircle(color = color.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = center)
    drawCircle(color = Zinc100, radius = 4.2.dp.toPx(), center = center)
    drawCircle(color = color, radius = 2.5.dp.toPx(), center = center)
}

private fun formatCompactAxisCurrency(value: Double): String {
    val sign = if (value < 0) "-" else ""
    val absVal = abs(value)
    return when {
        absVal >= 1_000_000.0 -> "$sign$${"%.1f".format(absVal / 1_000_000.0)}M"
        absVal >= 10_000.0 -> "$sign$${(absVal / 1_000.0).roundToInt()}k"
        absVal >= 1_000.0 -> "$sign$${"%.1f".format(absVal / 1_000.0)}k"
        else -> "$sign$${absVal.roundToInt()}"
    }
}
