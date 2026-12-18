package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AssetMixSlice
import com.example.domain.FormatUtils
import com.example.domain.NetWorthSummary
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan300
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Indigo300
import com.example.ui.theme.Orange300
import com.example.ui.theme.Pink300
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky400
import com.example.ui.theme.Teal300
import com.example.ui.theme.Violet400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500

fun assetSliceColor(sliceId: String): Color = when (sliceId) {
    "checking" -> Sky400
    "savings" -> Emerald400
    "stocks_etfs" -> Violet400
    "registered" -> Teal300
    "retirement" -> Indigo300
    "crypto" -> Amber400
    "real_estate" -> Orange300
    "other" -> Pink300
    else -> Cyan300
}

@Composable
fun AssetAllocationCard(
    summary: NetWorthSummary,
    modifier: Modifier = Modifier
) {
    val slices = summary.assetMix
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(slices) {
        revealProgress.snapTo(0f)
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
        )
    }

    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ASSET ALLOCATION",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400
            )
            Text(
                text = "Debt ratio ${"%.0f".format(summary.debtToAssetPercent)}%",
                style = MaterialTheme.typography.labelMedium,
                color = if (summary.debtToAssetPercent <= 35.0) Emerald400 else Amber400
            )
        }

        Spacer(Modifier.height(12.dp))

        if (slices.isEmpty()) {
            Text(
                text = "Add checking, savings goals, or investment accounts to visualize your asset mix.",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500
            )
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(999.dp))
            ) {
                val gapPx = 3.dp.toPx()
                val totalGaps = gapPx * (slices.size - 1).coerceAtLeast(0)
                val availableWidth = (size.width - totalGaps).coerceAtLeast(1f)
                val progress = revealProgress.value.coerceIn(0f, 1f)
                var currentX = 0f

                slices.forEach { slice ->
                    val segWidth = (availableWidth * slice.share * progress).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        color = assetSliceColor(slice.id),
                        topLeft = Offset(currentX, 0f),
                        size = Size(segWidth, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    currentX += segWidth + gapPx
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                slices.forEach { slice ->
                    AssetSliceRow(slice = slice)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Total Assets", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                MoneyText(
                    text = FormatUtils.formatCurrency(summary.totalAssets, showCents = false),
                    color = Emerald400,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total Liabilities", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                MoneyText(
                    text = FormatUtils.formatCurrency(summary.totalLiabilities, showCents = false),
                    color = Rose400,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

@Composable
private fun AssetSliceRow(slice: AssetMixSlice) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(assetSliceColor(slice.id))
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = slice.label,
                style = MaterialTheme.typography.bodyMedium,
                color = Zinc300,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${"%.0f".format(slice.share * 100f)}%",
                style = MaterialTheme.typography.labelMedium,
                color = Zinc500
            )
            MoneyText(
                text = FormatUtils.formatCurrency(slice.amount, showCents = false),
                color = Zinc100,
                style = MaterialTheme.typography.titleSmall
            )
        }
    }
}
