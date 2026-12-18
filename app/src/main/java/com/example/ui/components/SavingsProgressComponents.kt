package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.GoalMilestoneBadge
import com.example.domain.GoalMilestoneSummary
import com.example.domain.PortfolioMilestoneSummary
import com.example.domain.SavingsMilestoneTier
import com.example.ui.theme.Amber300
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Pink300
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Teal300
import com.example.ui.theme.Violet400
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val GoalAccentPalette = listOf(
    Emerald400,
    Sky400,
    Violet400,
    Amber400,
    Teal300,
    Pink300
)

fun savingsGoalAccentColor(index: Int): Color =
    GoalAccentPalette[index.coerceAtLeast(0) % GoalAccentPalette.size]

/**
 * Animated circular progress ring with 25/50/75% radial ticks and live rolling percentage readout.
 */
@Composable
fun SavingsGoalProgressRing(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (revealed) clamped else 0f,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "goal_ring_sweep"
    )
    val ringColor = if (clamped >= 1f) Amber400 else accentColor

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcDiameter = this.size.minDimension - inset * 2f
            val topLeft = Offset(
                x = (this.size.width - arcDiameter) / 2f,
                y = (this.size.height - arcDiameter) / 2f
            )
            val arcSize = Size(arcDiameter, arcDiameter)

            // Base track
            drawArc(
                color = Zinc800,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Soft outer glow behind active arc
            if (animatedProgress > 0.005f) {
                drawArc(
                    color = ringColor.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(ringColor.copy(alpha = 0.78f), ringColor, ringColor)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Subtle 25 / 50 / 75% radial tick dots on the track
            val radius = arcDiameter / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            listOf(0.25f, 0.50f, 0.75f).forEach { mark ->
                val angleRad = ((-90f + mark * 360f) * PI / 180.0)
                val dotPos = Offset(
                    x = center.x + (radius * cos(angleRad)).toFloat(),
                    y = center.y + (radius * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = if (animatedProgress >= mark) Zinc950 else Zinc700,
                    radius = 1.8.dp.toPx(),
                    center = dotPos
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedPercentText(
                percent = (clamped * 100.0),
                color = if (clamped >= 1f) Amber300 else Zinc100,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
            if (clamped >= 1f) {
                Text(
                    text = "DONE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Amber400
                )
            }
        }
    }
}

/**
 * Horizontal segmented progress track with animated fill and glowing 25% / 50% / 75% / 100% milestone checkpoints.
 */
@Composable
fun MilestoneProgressTrack(
    progress: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = if (revealed) clamped else 0f,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "milestone_track_fill"
    )
    val activeColor = if (clamped >= 1f) Amber400 else accentColor
    val checkpoints = listOf(0.25f, 0.50f, 0.75f, 1.0f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val barHeight = 6.dp.toPx()
            val dotRadius = 5.5.dp.toPx()
            val horizontalPad = dotRadius + 2.dp.toPx()
            val usableWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f

            // Background rail
            drawRoundRect(
                color = Zinc800,
                topLeft = Offset(horizontalPad, centerY - barHeight / 2f),
                size = Size(usableWidth, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
            )

            // Active animated fill
            val fillWidth = usableWidth * animatedProgress
            if (fillWidth > 0.5f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(activeColor.copy(alpha = 0.75f), activeColor)
                    ),
                    topLeft = Offset(horizontalPad, centerY - barHeight / 2f),
                    size = Size(fillWidth, barHeight),
                    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
                )
            }

            // Milestone checkpoint nodes
            checkpoints.forEach { cp ->
                val cx = horizontalPad + usableWidth * cp
                val reached = animatedProgress >= cp - 0.002f
                if (reached) {
                    drawCircle(
                        color = activeColor.copy(alpha = 0.25f),
                        radius = dotRadius + 3.5.dp.toPx(),
                        center = Offset(cx, centerY)
                    )
                    drawCircle(
                        color = activeColor,
                        radius = dotRadius,
                        center = Offset(cx, centerY)
                    )
                    drawCircle(
                        color = Zinc950,
                        radius = 2.dp.toPx(),
                        center = Offset(cx, centerY)
                    )
                } else {
                    drawCircle(
                        color = Zinc950,
                        radius = dotRadius,
                        center = Offset(cx, centerY)
                    )
                    drawCircle(
                        color = Zinc700,
                        radius = dotRadius,
                        center = Offset(cx, centerY),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("0%", "25%", "50%", "75%", "100%").forEachIndexed { idx, label ->
                val threshold = idx * 0.25f
                val unlocked = clamped >= threshold && (idx > 0 || clamped > 0f)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = if (unlocked) activeColor else Zinc500
                )
            }
        }
    }
}

/**
 * Goal-level milestone badge strip + next-milestone callout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MilestoneBadgesSection(
    summary: GoalMilestoneSummary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MILESTONES · ${summary.unlockedCount}/${summary.totalCount}",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400
            )
            val nextCopy = when {
                summary.nextMilestoneTier == null -> "All milestones unlocked"
                summary.nextMilestoneTier == SavingsMilestoneTier.FIRST_DEPOSIT -> "Add 1st deposit to unlock"
                else -> "${FormatUtils.formatCurrency(summary.amountToNextMilestone, false)} to ${summary.nextMilestoneTier.shortLabel}"
            }
            Text(
                text = nextCopy,
                style = MaterialTheme.typography.labelSmall,
                color = if (summary.nextMilestoneTier == null) Amber400 else Zinc500
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            summary.badges.forEach { badge ->
                MilestoneBadgePill(badge = badge)
            }
        }
    }
}

@Composable
private fun MilestoneBadgePill(badge: GoalMilestoneBadge) {
    val icon: ImageVector = when (badge.tier) {
        SavingsMilestoneTier.FIRST_DEPOSIT -> Icons.Outlined.Flag
        SavingsMilestoneTier.QUARTER -> Icons.Outlined.TrendingUp
        SavingsMilestoneTier.HALFWAY -> Icons.Outlined.StarOutline
        SavingsMilestoneTier.THREE_QUARTERS -> Icons.Outlined.WorkspacePremium
        SavingsMilestoneTier.FUNDED -> Icons.Outlined.EmojiEvents
        SavingsMilestoneTier.ON_TRACK -> Icons.Outlined.Verified
    }

    val (fg, bg, brd) = if (badge.unlocked) {
        when (badge.tier) {
            SavingsMilestoneTier.FUNDED -> Triple(Amber300, AmberSurface, AmberBorder)
            SavingsMilestoneTier.THREE_QUARTERS -> Triple(Violet400, VioletSurface, Violet400.copy(alpha = 0.35f))
            SavingsMilestoneTier.HALFWAY -> Triple(Sky400, SkySurface, Sky400.copy(alpha = 0.35f))
            else -> Triple(Emerald400, EmeraldSurface, EmeraldBorder)
        }
    } else {
        Triple(Zinc500, Zinc850, GlassBorder)
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, brd, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (badge.unlocked) icon else Icons.Outlined.Lock,
            contentDescription = "${badge.tier.title}: ${if (badge.unlocked) "Unlocked" else "Locked"}",
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = badge.tier.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = if (badge.unlocked) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/**
 * Portfolio-wide milestone trophy banner summarizing unlocked achievements across all savings goals.
 */
@Composable
fun PortfolioMilestonesBanner(
    portfolio: PortfolioMilestoneSummary,
    modifier: Modifier = Modifier
) {
    val ratio = if (portfolio.totalPossibleBadges > 0) {
        portfolio.totalUnlockedBadges.toFloat() / portfolio.totalPossibleBadges.toFloat()
    } else 0f

    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
        borderColor = if (portfolio.fundedGoalsCount > 0) AmberBorder else EmeraldBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (portfolio.fundedGoalsCount > 0) AmberSurface else EmeraldSurface)
                        .border(
                            1.dp,
                            if (portfolio.fundedGoalsCount > 0) AmberBorder else EmeraldBorder,
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEvents,
                        contentDescription = "Savings milestones",
                        tint = if (portfolio.fundedGoalsCount > 0) Amber400 else Emerald400,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = "${portfolio.totalUnlockedBadges} of ${portfolio.totalPossibleBadges} Milestones Unlocked",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Text(
                        text = "${portfolio.fundedGoalsCount} funded · ${portfolio.onTrackGoalsCount}/${portfolio.totalGoalsCount} on target pace",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            AnimatedPercentText(
                percent = ratio * 100.0,
                color = if (portfolio.fundedGoalsCount > 0) Amber400 else Emerald400,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        Spacer(Modifier.height(10.dp))
        FinTrackProgressBar(
            progress = ratio,
            color = if (portfolio.fundedGoalsCount > 0) Amber400 else Emerald400,
            height = 6.dp
        )
    }
}
