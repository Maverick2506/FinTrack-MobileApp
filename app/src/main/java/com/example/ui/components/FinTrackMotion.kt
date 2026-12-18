package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Zinc100
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * Smooth staggered entrance wrapper for dashboard cards, analytics panels, and chart containers.
 * Uses GPU-accelerated graphicsLayer alpha, translationY, and subtle scale without relayout jitter.
 */
@Composable
fun StaggeredEntryContainer(
    index: Int,
    modifier: Modifier = Modifier,
    slideDistance: Dp = 16.dp,
    stepDelayMs: Int = 45,
    maxDelayMs: Int = 270,
    content: @Composable () -> Unit
) {
    val alphaAnim = remember { Animatable(0f) }
    val slideAnim = remember { Animatable(1f) }
    val scaleAnim = remember { Animatable(0.97f) }

    LaunchedEffect(Unit) {
        val delayMs = (index * stepDelayMs).coerceAtMost(maxDelayMs).toLong()
        if (delayMs > 0L) delay(delayMs)
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
        launch {
            slideAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            alpha = alphaAnim.value
            translationY = slideAnim.value * slideDistance.toPx()
            scaleX = scaleAnim.value
            scaleY = scaleAnim.value
        }
    ) {
        content()
    }
}

/**
 * Smoothly rolls a currency value between updates using JetBrains Mono tabular digits.
 */
@Composable
fun AnimatedCurrencyText(
    amount: Double,
    modifier: Modifier = Modifier,
    color: Color = Zinc100,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    showCents: Boolean = true,
    signed: Boolean = false,
    prefix: String = ""
) {
    val animated by animateFloatAsState(
        targetValue = amount.toFloat(),
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "currency_roll"
    )
    val valueDouble = animated.toDouble()
    val formatted = when {
        signed -> FormatUtils.formatSignedCurrency(valueDouble, showCents)
        else -> "$prefix${FormatUtils.formatCurrency(valueDouble, showCents)}"
    }
    MoneyText(
        text = formatted,
        modifier = modifier,
        color = color,
        style = style
    )
}

/**
 * Smoothly rolls a percentage figure (e.g., savings rate) between updates.
 */
@Composable
fun AnimatedPercentText(
    percent: Double,
    modifier: Modifier = Modifier,
    color: Color = Zinc100,
    style: TextStyle = MaterialTheme.typography.titleMedium
) {
    val animated by animateFloatAsState(
        targetValue = percent.toFloat(),
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "percent_roll"
    )
    Text(
        text = "${animated.roundToInt()}%",
        modifier = modifier,
        color = color,
        style = style.copy(fontFamily = MonoFontFamily),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Directional slide + fade label transition when stepping backward or forward through months.
 */
@Composable
fun AnimatedMonthLabel(
    yearMonth: YearMonth,
    labelProvider: (YearMonth) -> String,
    modifier: Modifier = Modifier,
    color: Color = Zinc100,
    style: TextStyle = MaterialTheme.typography.titleMedium
) {
    AnimatedContent(
        targetState = yearMonth,
        transitionSpec = {
            val forward = targetState >= initialState
            val enter = slideInHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                initialOffsetX = { if (forward) it / 3 else -it / 3 }
            ) + fadeIn(tween(200))
            val exit = slideOutHorizontally(
                animationSpec = tween(180, easing = FastOutSlowInEasing),
                targetOffsetX = { if (forward) -it / 3 else it / 3 }
            ) + fadeOut(tween(160))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.Center,
        label = "month_label_transition",
        modifier = modifier
    ) { ym ->
        Text(
            text = labelProvider(ym),
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
