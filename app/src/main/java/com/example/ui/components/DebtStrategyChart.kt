package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.MultiStrategyChartPoint
import com.example.domain.PayoffStrategy
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Sky400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc950
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun DebtStrategyComparisonChart(
    series: List<MultiStrategyChartPoint>,
    selectedStrategy: PayoffStrategy,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp
) {
    if (series.size < 2) return
    var scrubIndex by remember(series) { mutableStateOf<Int?>(null) }
    val activePoint = scrubIndex?.let { series.getOrNull(it) }

    val activeColor by animateColorAsState(
        targetValue = if (selectedStrategy == PayoffStrategy.AVALANCHE) Emerald400 else Sky400,
        animationSpec = tween(durationMillis = 280),
        label = "debt_strategy_color"
    )
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(series) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Legend + live scrub readout
        if (activePoint != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Zinc950)
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Month ${activePoint.month} · ${FormatUtils.formatMonthYear(activePoint.date)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Zinc100
                    )
                    Text(
                        text = "Min: ${FormatUtils.formatCurrency(activePoint.baselineBalance, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Avalanche", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                        MoneyText(
                            text = FormatUtils.formatCurrency(activePoint.avalancheBalance, false),
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc100
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Snowball", style = MaterialTheme.typography.labelSmall, color = Sky400)
                        MoneyText(
                            text = FormatUtils.formatCurrency(activePoint.snowballBalance, false),
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc100
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChartSeriesLegendDot("Avalanche", Emerald400)
                    ChartSeriesLegendDot("Snowball", Sky400)
                    ChartSeriesLegendDot("Minimums", Zinc500)
                }
                Text(
                    text = "Tap chart to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc500
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .testTag("debt_strategy_comparison_canvas")
                .pointerInput(series) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val idx = (ratio * (series.size - 1)).roundToInt().coerceIn(0, series.lastIndex)
                        scrubIndex = if (scrubIndex == idx) null else idx
                    }
                }
                .pointerInput(series) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, _ ->
                            val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            scrubIndex = (ratio * (series.size - 1)).roundToInt().coerceIn(0, series.lastIndex)
                        }
                    )
                }
        ) {
            val maxBal = series.maxOf {
                max(it.baselineBalance, max(it.avalancheBalance, it.snowballBalance))
            }.coerceAtLeast(1.0)

            val padTop = 12.dp.toPx()
            val padBottom = 10.dp.toPx()
            val usableH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val stepX = size.width / (series.size - 1).coerceAtLeast(1)

            fun yFor(value: Double): Float {
                val ratio = (value / maxBal).toFloat().coerceIn(0f, 1f)
                return padTop + usableH * (1f - ratio)
            }

            // Horizontal reference gridlines
            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(
                    color = Zinc800.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val basePath = Path()
            val avalanchePath = Path()
            val snowballPath = Path()
            val activeFillPath = Path()

            series.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val by = yFor(pt.baselineBalance)
                val ay = yFor(pt.avalancheBalance)
                val sy = yFor(pt.snowballBalance)
                val actY = if (selectedStrategy == PayoffStrategy.AVALANCHE) ay else sy

                if (idx == 0) {
                    basePath.moveTo(x, by)
                    avalanchePath.moveTo(x, ay)
                    snowballPath.moveTo(x, sy)
                    activeFillPath.moveTo(x, size.height - padBottom)
                    activeFillPath.lineTo(x, actY)
                } else {
                    basePath.lineTo(x, by)
                    avalanchePath.lineTo(x, ay)
                    snowballPath.lineTo(x, sy)
                    activeFillPath.lineTo(x, actY)
                }
            }
            activeFillPath.lineTo(size.width, size.height - padBottom)
            activeFillPath.close()

            // Progressive left-to-right curve reveal
            clipRect(right = size.width * revealProgress.value.coerceIn(0f, 1f)) {
                // Area fill under the active strategy curve
                drawPath(
                    path = activeFillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.24f),
                            activeColor.copy(alpha = 0.0f)
                        ),
                        startY = padTop,
                        endY = size.height - padBottom
                    )
                )

                // Minimums baseline (dashed)
                drawPath(
                    path = basePath,
                    color = Zinc500,
                    style = Stroke(
                        width = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                )

                // Draw secondary strategy behind primary strategy
                val avSelected = selectedStrategy == PayoffStrategy.AVALANCHE
                if (avSelected) {
                    drawPath(
                        path = snowballPath,
                        color = Sky400.copy(alpha = 0.65f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = avalanchePath,
                        color = Emerald400,
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else {
                    drawPath(
                        path = avalanchePath,
                        color = Emerald400.copy(alpha = 0.65f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = snowballPath,
                        color = Sky400,
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            // Scrubber vertical line & marker dots
            scrubIndex?.let { idx ->
                val pt = series[idx]
                val x = idx * stepX
                drawLine(
                    color = Zinc300.copy(alpha = 0.45f),
                    start = Offset(x, padTop),
                    end = Offset(x, size.height - padBottom),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawCircle(color = Zinc500, radius = 3.5.dp.toPx(), center = Offset(x, yFor(pt.baselineBalance)))
                drawCircle(color = Sky400, radius = 4.dp.toPx(), center = Offset(x, yFor(pt.snowballBalance)))
                drawCircle(color = Emerald400, radius = 4.5.dp.toPx(), center = Offset(x, yFor(pt.avalancheBalance)))
            }
        }

        // X-axis date ticks
        val midPt = series[series.size / 2]
        val endPt = series.last()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Now", style = MaterialTheme.typography.labelSmall, color = Zinc500)
            Text(
                FormatUtils.formatMonthYear(midPt.date),
                style = MaterialTheme.typography.labelSmall,
                color = Zinc500
            )
            Text(
                FormatUtils.formatMonthYear(endPt.date),
                style = MaterialTheme.typography.labelSmall,
                color = Zinc500
            )
        }
    }
}

@Composable
private fun ChartSeriesLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400
        )
    }
}
