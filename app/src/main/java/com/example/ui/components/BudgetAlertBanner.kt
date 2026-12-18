package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BudgetAlert
import com.example.domain.BudgetAlertEngine
import com.example.domain.BudgetAlertSeverity
import com.example.domain.FormatUtils
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950

@Composable
fun BudgetWarningBanner(
    alerts: List<BudgetAlert>,
    warningThresholdPercent: Int,
    notificationsEnabled: Boolean,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onReviewBudgets: (() -> Unit)? = null,
    compact: Boolean = false
) {
    if (alerts.isEmpty()) return

    val exceeded = alerts.filter { it.severity == BudgetAlertSeverity.EXCEEDED }
    val approaching = alerts.filter { it.severity == BudgetAlertSeverity.APPROACHING }
    val hasExceeded = exceeded.isNotEmpty()

    val accentColor = if (hasExceeded) Rose400 else Amber400
    val surfaceColor = if (hasExceeded) RoseSurface else AmberSurface
    val borderColor = if (hasExceeded) RoseBorder else AmberBorder
    val icon = if (hasExceeded) Icons.Outlined.ErrorOutline else Icons.Outlined.WarningAmber

    var expanded by rememberSaveable { mutableStateOf(!compact && alerts.size <= 2) }

    val headline = when {
        alerts.size == 1 -> {
            val only = alerts.first()
            if (only.severity == BudgetAlertSeverity.EXCEEDED) {
                "${only.category} exceeded its monthly limit"
            } else {
                "${only.category} is nearing its monthly limit"
            }
        }
        exceeded.isNotEmpty() && approaching.isNotEmpty() ->
            "${exceeded.size} budget${if (exceeded.size > 1) "s" else ""} exceeded · ${approaching.size} approaching"
        exceeded.isNotEmpty() ->
            "${exceeded.size} monthly budgets exceeded"
        else ->
            "${approaching.size} monthly budgets at $warningThresholdPercent%+"
    }

    val summarySubline = if (alerts.size == 1) {
        val only = alerts.first()
        if (only.severity == BudgetAlertSeverity.EXCEEDED) {
            "${FormatUtils.formatCurrency(only.spent)} of ${FormatUtils.formatCurrency(only.limit)} · " +
                "${FormatUtils.formatCurrency(only.overAmount)} over (${only.percentUsed.toInt()}%)"
        } else {
            "${FormatUtils.formatCurrency(only.spent)} of ${FormatUtils.formatCurrency(only.limit)} · " +
                "${FormatUtils.formatCurrency(only.remaining)} left (${only.percentUsed.toInt()}%)"
        }
    } else {
        alerts.take(3).joinToString(" · ") { "${it.category} ${it.percentUsed.toInt()}%" }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("budget_warning_banner"),
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Zinc950.copy(alpha = 0.55f))
                        .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = if (hasExceeded) "Budget exceeded alert" else "Budget approaching warning",
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Zinc100,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summarySubline,
                        style = MaterialTheme.typography.bodySmall,
                        color = accentColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("budget_banner_expand_button")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse budget warnings" else "Expand budget warnings",
                        tint = Zinc300
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("budget_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss budget warning",
                        tint = Zinc400,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = borderColor)
                    alerts.forEach { alert ->
                        val itemColor = if (alert.severity == BudgetAlertSeverity.EXCEEDED) Rose400 else Amber400
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = alert.category,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Zinc100,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Zinc950.copy(alpha = 0.65f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (alert.severity == BudgetAlertSeverity.EXCEEDED) {
                                                "OVER ${FormatUtils.formatCurrency(alert.overAmount, showCents = false)}"
                                            } else {
                                                "${alert.percentUsed.toInt()}%"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = itemColor
                                        )
                                    }
                                }
                                MoneyText(
                                    text = "${FormatUtils.formatCurrency(alert.spent, false)} / ${FormatUtils.formatCurrency(alert.limit, false)}",
                                    color = Zinc300,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            FinTrackProgressBar(
                                progress = (alert.percentUsed / 100.0).toFloat(),
                                color = itemColor,
                                height = 5.dp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onReviewBudgets != null) {
                            TextButton(
                                onClick = onReviewBudgets,
                                modifier = Modifier.testTag("budget_banner_review_button")
                            ) {
                                Text(
                                    text = "Review Budgets",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Zinc100
                                )
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (notificationsEnabled && !hasNotificationPermission) {
                            TextButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("budget_banner_enable_push_button")
                            ) {
                                Icon(
                                    Icons.Outlined.NotificationsActive,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Enable Push Alerts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BudgetAlertSettingsCard(
    warningThresholdPercent: Int,
    notificationsEnabled: Boolean,
    hasNotificationPermission: Boolean,
    onSelectThreshold: (Int) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (notificationsEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = if (notificationsEnabled) Emerald400 else Zinc500,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "BUDGET ALERTS & WARNINGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                    Text(
                        text = "Notify when spending nears or exceeds a limit",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                }
            }
            Switch(
                checked = notificationsEnabled,
                onCheckedChange = onToggleNotifications,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Zinc950,
                    checkedTrackColor = Emerald400,
                    uncheckedThumbColor = Zinc400,
                    uncheckedTrackColor = Zinc800
                ),
                modifier = Modifier.testTag("budget_notifications_switch")
            )
        }

        if (notificationsEnabled && !hasNotificationPermission) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmberSurface)
                    .border(1.dp, AmberBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Allow Android notifications to get system alerts for budget limits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Amber400,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onRequestPermission,
                    modifier = Modifier.testTag("budget_settings_allow_notifications_button")
                ) {
                    Text("Allow", style = MaterialTheme.typography.labelLarge, color = Zinc100)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(10.dp))

        Text(
            text = "Warning threshold",
            style = MaterialTheme.typography.labelMedium,
            color = Zinc300
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BudgetAlertEngine.SUPPORTED_THRESHOLDS.forEach { pct ->
                val selected = warningThresholdPercent == pct
                FilterChip(
                    selected = selected,
                    onClick = { onSelectThreshold(pct) },
                    label = { Text("$pct%") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("budget_threshold_chip_$pct"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberSurface,
                        selectedLabelColor = Amber400,
                        containerColor = Zinc850,
                        labelColor = Zinc400
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = GlassBorder,
                        selectedBorderColor = AmberBorder
                    )
                )
            }
        }
    }
}
