package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.BillReminderEngine
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.GlassBorder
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

        if (!hasNotificationPermission) {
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
