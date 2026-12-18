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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NotificationImportant
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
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
import com.example.domain.BillReminderEngine
import com.example.domain.FormatUtils
import com.example.domain.PaymentReminder
import com.example.domain.ReminderUrgency
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky300
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950

@Composable
fun UpcomingRemindersBanner(
    reminders: List<PaymentReminder>,
    leadDays: Int,
    remindersEnabled: Boolean,
    hasNotificationPermission: Boolean,
    onMarkPaid: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onManageReminders: (() -> Unit)? = null
) {
    if (reminders.isEmpty()) return

    val overdueCount = reminders.count { it.urgency == ReminderUrgency.OVERDUE }
    val dueTodayCount = reminders.count { it.urgency == ReminderUrgency.DUE_TODAY }
    val totalAmount = reminders.sumOf { it.amount }

    val (accentColor, surfaceColor, borderColor, icon) = when {
        overdueCount > 0 -> QuadStyle(Rose400, RoseSurface, RoseBorder, Icons.Outlined.NotificationImportant)
        dueTodayCount > 0 -> QuadStyle(Amber400, AmberSurface, AmberBorder, Icons.Outlined.NotificationsActive)
        else -> QuadStyle(Sky400, SkySurface, Sky400.copy(alpha = 0.28f), Icons.Outlined.EventNote)
    }

    var expanded by rememberSaveable { mutableStateOf(reminders.size <= 2 || overdueCount > 0) }

    val headline = when {
        reminders.size == 1 -> {
            val only = reminders.first()
            when (only.urgency) {
                ReminderUrgency.OVERDUE -> "${only.title} is overdue"
                ReminderUrgency.DUE_TODAY -> "${only.title} is due today"
                ReminderUrgency.UPCOMING -> "${only.title} due ${if (only.daysUntilDue == 1) "tomorrow" else "in ${only.daysUntilDue} days"}"
            }
        }
        overdueCount > 0 ->
            "$overdueCount overdue · ${reminders.size - overdueCount} upcoming within ${leadDays}d"
        dueTodayCount > 0 ->
            "$dueTodayCount due today · ${reminders.size} upcoming payments"
        else ->
            "${reminders.size} upcoming bills & subscriptions (${leadDays}d window)"
    }

    val summarySubline = if (reminders.size == 1) {
        val only = reminders.first()
        "${only.kind.label} · ${FormatUtils.formatCurrency(only.amount)} · ${FormatUtils.formatShortDate(only.dueDate)} (${only.accountName})"
    } else {
        "Total ${FormatUtils.formatCurrency(totalAmount)} · " +
            reminders.take(2).joinToString(", ") { it.title }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bill_reminders_banner"),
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
                        contentDescription = "Upcoming payment reminder",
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
                    modifier = Modifier.testTag("reminder_banner_expand_button")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse reminders" else "Expand reminders",
                        tint = Zinc300
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("reminder_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss payment reminders",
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = borderColor)
                    reminders.take(5).forEach { item ->
                        val pillColor = when (item.urgency) {
                            ReminderUrgency.OVERDUE -> Rose400
                            ReminderUrgency.DUE_TODAY -> Amber400
                            ReminderUrgency.UPCOMING -> Sky300
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                        fontWeight = FontWeight.Medium,
                                        color = Zinc100,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Zinc950.copy(alpha = 0.65f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.countdownLabel(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = pillColor
                                        )
                                    }
                                }
                                Text(
                                    text = "${item.kind.label} · ${FormatUtils.formatShortDate(item.dueDate)} · ${item.accountName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Zinc400,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            MoneyText(
                                text = FormatUtils.formatCurrency(item.amount),
                                color = Zinc100,
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (item.transactionId != null) {
                                IconButton(
                                    onClick = { onMarkPaid(item.transactionId) },
                                    modifier = Modifier.testTag("reminder_mark_paid_${item.transactionId}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Check,
                                        contentDescription = "Mark ${item.title} paid",
                                        tint = Emerald400,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onManageReminders != null) {
                            TextButton(
                                onClick = onManageReminders,
                                modifier = Modifier.testTag("reminder_banner_manage_button")
                            ) {
                                Text(
                                    text = "Reminder Settings",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Zinc100
                                )
                            }
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }

                        if (remindersEnabled && !hasNotificationPermission) {
                            TextButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.testTag("reminder_banner_enable_push_button")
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
fun BillReminderSettingsCard(
    remindersEnabled: Boolean,
    leadDays: Int,
    activeReminderCount: Int,
    hasNotificationPermission: Boolean,
    onToggleReminders: (Boolean) -> Unit,
    onSelectLeadDays: (Int) -> Unit,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (remindersEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = if (remindersEnabled) Sky400 else Zinc500,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "BILL & SUBSCRIPTION REMINDERS",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                    Text(
                        text = "$activeReminderCount due within ${leadDays}d · Checks automatically in background",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                }
            }
            Switch(
                checked = remindersEnabled,
                onCheckedChange = onToggleReminders,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Zinc950,
                    checkedTrackColor = Sky400,
                    uncheckedThumbColor = Zinc400,
                    uncheckedTrackColor = Zinc800
                ),
                modifier = Modifier.testTag("bill_reminders_switch")
            )
        }

        if (remindersEnabled && !hasNotificationPermission) {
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
                    text = "Allow notifications to receive alerts before subscriptions and bills are due.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Amber400,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onRequestPermission,
                    modifier = Modifier.testTag("bill_reminders_allow_notifications_button")
                ) {
                    Text("Allow", style = MaterialTheme.typography.labelLarge, color = Zinc100)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(10.dp))

        Text(
            text = "Remind me before due date",
            style = MaterialTheme.typography.labelMedium,
            color = Zinc300
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BillReminderEngine.SUPPORTED_LEAD_DAYS.forEach { days ->
                val selected = leadDays == days
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLeadDays(days) },
                    label = { Text("${days}d") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bill_reminder_lead_chip_$days"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SkySurface,
                        selectedLabelColor = Sky300,
                        containerColor = Zinc850,
                        labelColor = Zinc400
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = GlassBorder,
                        selectedBorderColor = Sky400.copy(alpha = 0.45f)
                    )
                )
            }
        }
    }
}

private data class QuadStyle(
    val accent: androidx.compose.ui.graphics.Color,
    val surface: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
