package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.ComparisonChartPoint
import com.example.domain.ForecastDayPoint
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan300
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Fuchsia300
import com.example.ui.theme.Pink300
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Violet400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.viewmodel.CategorySpendingItem
import com.example.ui.viewmodel.MonthlyTrendPoint
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Composable
fun CashFlowForecastChart(
    days: List<ForecastDayPoint>,
    buffer: Double,
    isLow: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val lineColor = if (isLow) Rose400 else Emerald400
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(days, buffer) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (days.size < 2) return@Canvas
        val padTop = 12.dp.toPx()
        val padBottom = 14.dp.toPx()
        val usableHeight = (size.height - padTop - padBottom).coerceAtLeast(1f)
        val rawMin = min(days.minOf { it.balance }, buffer)
        val rawMax = max(days.maxOf { it.balance }, buffer)
        val span = (rawMax - rawMin).let { if (it < 10.0) 100.0 else it }
        val minVal = rawMin - span * 0.08
        val maxVal = rawMax + span * 0.08
        val range = (maxVal - minVal).coerceAtLeast(1.0)

        fun yFor(value: Double): Float {
            val ratio = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
            return padTop + usableHeight * (1f - ratio)
        }

        // Subtle horizontal grid lines
        for (i in 0..2) {
            val y = padTop + usableHeight * (i / 2f)
            drawLine(
                color = Zinc800,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx()
            )
        }

        // Dashed safety buffer threshold
        val bufferY = yFor(buffer)
        drawLine(
            color = Amber400.copy(alpha = 0.6f),
            start = Offset(0f, bufferY),
            end = Offset(size.width, bufferY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        )

        val stepX = size.width / (days.size - 1).coerceAtLeast(1)
        val strokePath = Path()
        val fillPath = Path()

        days.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val y = yFor(pt.balance)
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, size.height - padBottom)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height - padBottom)
        fillPath.close()

        val reveal = revealProgress.value.coerceIn(0f, 1f)
        clipRect(right = size.width * reveal) {
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        lineColor.copy(alpha = 0.28f),
                        lineColor.copy(alpha = 0.0f)
                    ),
                    startY = padTop,
                    endY = size.height - padBottom
                )
            )
            drawPath(
                path = strokePath,
                color = lineColor,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }

        // Animated end point indicator dot & soft glow
        if (reveal > 0.85f) {
            val dotAlpha = ((reveal - 0.85f) / 0.15f).coerceIn(0f, 1f)
            val lastY = yFor(days.last().balance)
            val endCenter = Offset(size.width - 2.dp.toPx(), lastY)
            drawCircle(
                color = lineColor.copy(alpha = 0.22f * dotAlpha),
                radius = 8.dp.toPx(),
                center = endCenter
            )
            drawCircle(
                color = lineColor.copy(alpha = dotAlpha),
                radius = 4.dp.toPx(),
                center = endCenter
            )
        }
    }
}

private val DONUT_PALETTE = listOf(
    Sky400,
    Amber400,
    Pink300,
    Violet400,
    Cyan300,
    Fuchsia300,
    Rose400,
    Emerald400
)

fun donutColorForIndex(index: Int): Color = DONUT_PALETTE[index % DONUT_PALETTE.size]

fun categoryChartColor(category: String, index: Int): Color {
    return when (category) {
        "Essentials" -> Sky400
        "Food & Drink" -> Amber400
        "Shopping" -> Pink300
        "Subscription" -> Violet400
        "Transportation" -> Cyan300
        "Entertainment" -> Fuchsia300
        "Debt" -> Rose400
        "Other" -> Emerald400
        else -> donutColorForIndex(index)
    }
}

@Composable
fun SpendingDonutChart(
    items: List<CategorySpendingItem>,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp
) {
    InteractiveSpendingDonutChart(
        items = items,
        selectedCategory = null,
        onSelectCategory = {},
        modifier = modifier,
        size = size
    )
}

@Composable
fun InteractiveSpendingDonutChart(
    items: List<CategorySpendingItem>,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp
) {
    val total = items.sumOf { it.amount }.coerceAtLeast(0.01)
    val sweepProgress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 550,
                easing = FastOutSlowInEasing
            )
        )
    }

    Canvas(
        modifier = modifier
            .height(size)
            .fillMaxWidth()
            .pointerInput(items, selectedCategory) {
                detectTapGestures { tapOffset ->
                    if (items.isEmpty()) return@detectTapGestures
                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    val dx = tapOffset.x - cx
                    val dy = tapOffset.y - cy
                    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val outerRadius = (min(this.size.width, this.size.height) - 24.dp.toPx()) / 2f
                    val innerRadius = outerRadius - 42.dp.toPx()

                    if (dist < innerRadius) {
                        if (selectedCategory != null) onSelectCategory(null)
                        return@detectTapGestures
                    }
                    if (dist > outerRadius + 16.dp.toPx()) {
                        return@detectTapGestures
                    }

                    // Convert atan2 angle into [0, 360) clockwise from 12 o'clock (-90 deg)
                    val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    val normalized = (deg + 90f + 360f) % 360f

                    var accum = 0f
                    for (item in items) {
                        val sweep = ((item.amount / total) * 360.0).toFloat()
                        if (normalized >= accum && normalized <= accum + sweep) {
                            val next = if (selectedCategory == item.category) null else item.category
                            onSelectCategory(next)
                            break
                        }
                        accum += sweep
                    }
                }
            }
    ) {
        val baseStroke = 24.dp.toPx()
        val selectedStroke = 31.dp.toPx()
        val diameter = (min(this.size.width, this.size.height) - selectedStroke - 14.dp.toPx()).coerceAtLeast(48f)
        val topLeft = Offset(
            (this.size.width - diameter) / 2f,
            (this.size.height - diameter) / 2f
        )
        val arcSize = Size(diameter, diameter)

        // Subtle recessed obsidian track ring
        drawArc(
            color = Zinc800.copy(alpha = 0.7f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = baseStroke)
        )

        if (items.isEmpty()) return@Canvas

        val anim = sweepProgress.value
        val hasSelection = selectedCategory != null
        var startAngle = -90f
        items.forEachIndexed { idx, item ->
            val fullSweep = ((item.amount / total) * 360.0).toFloat()
            val animatedSweep = fullSweep * anim
            val gap = if (items.size > 1) 2.8f else 0f
            val isSelected = selectedCategory == item.category
            val baseColor = categoryChartColor(item.category, idx)
            val sliceColor = when {
                !hasSelection -> baseColor
                isSelected -> baseColor
                else -> baseColor.copy(alpha = 0.28f)
            }
            val actualSweep = (animatedSweep - gap).coerceAtLeast(if (animatedSweep > 0.5f) 1f else 0f)

            if (actualSweep > 0f) {
                if (isSelected) {
                    // Soft ambient outer halo for the selected slice
                    drawArc(
                        color = baseColor.copy(alpha = 0.22f),
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = actualSweep,
                        useCenter = false,
                        topLeft = Offset(topLeft.x - 3.dp.toPx(), topLeft.y - 3.dp.toPx()),
                        size = Size(diameter + 6.dp.toPx(), diameter + 6.dp.toPx()),
                        style = Stroke(width = selectedStroke + 8.dp.toPx(), cap = StrokeCap.Butt)
                    )
                }
                drawArc(
                    color = sliceColor,
                    startAngle = startAngle + gap / 2f,
                    sweepAngle = actualSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = if (isSelected) selectedStroke else baseStroke,
                        cap = StrokeCap.Butt
                    )
                )
            }
            startAngle += animatedSweep
        }
    }
}

@Composable
fun CategoryCompositionStrip(
    items: List<CategorySpendingItem>,
    selectedCategory: String?,
    modifier: Modifier = Modifier,
    height: Dp = 10.dp
) {
    val total = items.sumOf { it.amount }.coerceAtLeast(0.01)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 480)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val corner = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(
            color = Zinc800,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner
        )
        if (items.isEmpty()) return@Canvas

        val gapPx = if (items.size > 1) 2.dp.toPx() else 0f
        val totalGap = gapPx * (items.size - 1)
        val availableWidth = (size.width - totalGap).coerceAtLeast(1f) * progress.value
        val hasSelection = selectedCategory != null
        var x = 0f

        items.forEachIndexed { idx, item ->
            val segWidth = ((item.amount / total) * availableWidth).toFloat().coerceAtLeast(3.dp.toPx())
            val color = categoryChartColor(item.category, idx)
            val alpha = if (!hasSelection || selectedCategory == item.category) 1f else 0.25f
            val clampedWidth = segWidth.coerceAtMost((size.width - x).coerceAtLeast(0f))
            if (clampedWidth > 0f) {
                drawRoundRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(x, 0f),
                    size = Size(clampedWidth, size.height),
                    cornerRadius = corner
                )
            }
            x += clampedWidth + gapPx
        }
    }
}

@Composable
fun CategoryHorizontalBarChart(
    items: List<CategorySpendingItem>,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = 14.dp,
    rowSpacing: Dp = 18.dp
) {
    if (items.isEmpty()) return
    val maxScale = items.maxOf { item ->
        max(item.amount, item.budgetLimit ?: 0.0)
    }.coerceAtLeast(1.0)

    val progress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 520,
                easing = FastOutSlowInEasing
            )
        )
    }

    val totalHeight = (barHeight + rowSpacing) * items.size

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .pointerInput(items, selectedCategory) {
                detectTapGestures { tapOffset ->
                    val slotHeight = (barHeight + rowSpacing).toPx()
                    val index = (tapOffset.y / slotHeight).toInt().coerceIn(0, items.lastIndex)
                    val tapped = items[index].category
                    onSelectCategory(if (selectedCategory == tapped) null else tapped)
                }
            }
    ) {
        val slotHeight = (barHeight + rowSpacing).toPx()
        val barPx = barHeight.toPx()
        val corner = CornerRadius(barPx / 2f, barPx / 2f)
        val hasSelection = selectedCategory != null

        // Subtle vertical reference gridlines at 25%, 50%, 75%, 100%
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
            val gx = size.width * fraction
            drawLine(
                color = Zinc800.copy(alpha = 0.65f),
                start = Offset(gx, 0f),
                end = Offset(gx, size.height - rowSpacing.toPx() * 0.4f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        }

        items.forEachIndexed { idx, item ->
            val topY = idx * slotHeight + (slotHeight - barPx) / 2f
            val isSelected = selectedCategory == item.category
            val baseColor = categoryChartColor(item.category, idx)
            val alpha = when {
                !hasSelection -> 1f
                isSelected -> 1f
                else -> 0.28f
            }

            // Track background
            drawRoundRect(
                color = Zinc800.copy(alpha = if (isSelected) 0.95f else 0.55f),
                topLeft = Offset(0f, topY),
                size = Size(size.width, barPx),
                cornerRadius = corner
            )

            // Filled spending bar with soft horizontal gradient
            val ratio = (item.amount / maxScale).toFloat().coerceIn(0f, 1f)
            val fillWidth = (size.width * ratio * progress.value).coerceAtLeast(barPx)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        baseColor.copy(alpha = alpha * 0.72f),
                        baseColor.copy(alpha = alpha)
                    ),
                    startX = 0f,
                    endX = fillWidth
                ),
                topLeft = Offset(0f, topY),
                size = Size(fillWidth.coerceAtMost(size.width), barPx),
                cornerRadius = corner
            )

            // Optional budget limit marker tick on the canvas
            val limit = item.budgetLimit
            if (limit != null && limit > 0.0) {
                val markerX = ((limit / maxScale).toFloat().coerceIn(0f, 1f) * size.width)
                    .coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                val overBudget = item.amount >= limit
                drawLine(
                    color = (if (overBudget) Rose400 else Amber400).copy(alpha = alpha),
                    start = Offset(markerX, topY - 3.dp.toPx()),
                    end = Offset(markerX, topY + barPx + 3.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun MonthlyTrendsBarChart(
    trends: List<MonthlyTrendPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp
) {
    val riseProgress = remember { Animatable(0f) }
    LaunchedEffect(trends) {
        riseProgress.snapTo(0f)
        riseProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (trends.isEmpty()) return@Canvas
        val maxVal = trends.maxOf { max(it.income, it.expense) }.coerceAtLeast(100.0)
        val padTop = 10.dp.toPx()
        val padBottom = 6.dp.toPx()
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)

        // Gridlines
        for (i in 0..2) {
            val y = padTop + usableH * (i / 2f)
            drawLine(Zinc800, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }

        val groupWidth = size.width / trends.size
        val barWidth = (groupWidth * 0.28f).coerceAtMost(16.dp.toPx())
        val gap = 4.dp.toPx()
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        val globalT = riseProgress.value

        trends.forEachIndexed { index, pt ->
            val staggerStart = (index * 0.07f).coerceAtMost(0.35f)
            val localT = ((globalT - staggerStart) / (1f - staggerStart)).coerceIn(0f, 1f)
            val centerX = groupWidth * index + groupWidth / 2f
            val incH = (((pt.income / maxVal) * usableH).toFloat() * localT).coerceAtLeast(2f)
            val expH = (((pt.expense / maxVal) * usableH).toFloat() * localT).coerceAtLeast(2f)

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Emerald400, Emerald400.copy(alpha = 0.65f)),
                    startY = size.height - padBottom - incH,
                    endY = size.height - padBottom
                ),
                topLeft = Offset(centerX - barWidth - gap / 2f, size.height - padBottom - incH),
                size = Size(barWidth, incH),
                cornerRadius = corner
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Rose400, Rose400.copy(alpha = 0.65f)),
                    startY = size.height - padBottom - expH,
                    endY = size.height - padBottom
                ),
                topLeft = Offset(centerX + gap / 2f, size.height - padBottom - expH),
                size = Size(barWidth, expH),
                cornerRadius = corner
            )
        }
    }
}

@Composable
fun DebtPayoffComparisonChart(
    series: List<ComparisonChartPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        if (series.size < 2) return@Canvas
        val maxBal = series.maxOf { max(it.baselineBalance, it.plannedBalance) }.coerceAtLeast(1.0)
        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
        val stepX = size.width / (series.size - 1).coerceAtLeast(1)

        fun yFor(v: Double): Float {
            val ratio = (v / maxBal).toFloat().coerceIn(0f, 1f)
            return padTop + usableH * (1f - ratio)
        }

        // Baseline (dashed muted line)
        val basePath = Path()
        val planPath = Path()
        series.forEachIndexed { idx, pt ->
            val x = idx * stepX
            val by = yFor(pt.baselineBalance)
            val py = yFor(pt.plannedBalance)
            if (idx == 0) {
                basePath.moveTo(x, by)
                planPath.moveTo(x, py)
            } else {
                basePath.lineTo(x, by)
                planPath.lineTo(x, py)
            }
        }

        drawPath(
            path = basePath,
            color = Zinc500,
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        )
        drawPath(
            path = planPath,
            color = Emerald400,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
