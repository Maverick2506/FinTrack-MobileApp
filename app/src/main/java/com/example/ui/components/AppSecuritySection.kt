package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AppLockAvailability
import com.example.domain.SettingsStatus
import com.example.domain.SettingsStatusSummary
import com.example.security.BiometricAvailability
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.BiometricLockState

internal fun BiometricAvailability.toAppLockAvailability(): AppLockAvailability = when (this) {
    BiometricAvailability.READY -> AppLockAvailability.READY
    BiometricAvailability.NONE_ENROLLED -> AppLockAvailability.NONE_ENROLLED
    BiometricAvailability.UNAVAILABLE -> AppLockAvailability.UNAVAILABLE
    BiometricAvailability.NO_HARDWARE -> AppLockAvailability.NO_HARDWARE
}

/**
 * App Security panel rendered inside the More bottom sheet for configuring startup biometric unlock,
 * background auto-relock timeout, and manual one-tap locking.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSecuritySection(
    lockState: BiometricLockState,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSelectRelockTimeout: (Int) -> Unit,
    onLockNow: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    status: SettingsStatusSummary = SettingsStatus.appLock(
        enabled = lockState.isEnabled,
        availability = lockState.availability.toAppLockAvailability(),
        relockTimeoutSeconds = lockState.relockTimeoutSeconds
    )
) {
    val isReady = lockState.availability == BiometricAvailability.READY
    val isNoneEnrolled = lockState.availability == BiometricAvailability.NONE_ENROLLED

    SettingsGroup(
        title = stringResource(R.string.settings_app_lock_title),
        status = status.text,
        isWarning = status.isWarning,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (lockState.isEnabled && isReady) EmeraldSurface else Zinc850)
                                .border(1.dp, GlassBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = "Biometric unlock",
                                tint = if (lockState.isEnabled && isReady) Emerald400 else Zinc400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Biometric App Lock",
                                style = MaterialTheme.typography.titleSmall,
                                color = Zinc100
                            )
                            val statusText = when (lockState.availability) {
                                BiometricAvailability.READY ->
                                    if (lockState.isEnabled) "Fingerprint, face, or passcode on startup"
                                    else "Disabled · tap switch to protect startup"
                                BiometricAvailability.NONE_ENROLLED ->
                                    "No fingerprint, face, or screen lock enrolled"
                                BiometricAvailability.NO_HARDWARE,
                                BiometricAvailability.UNAVAILABLE ->
                                    "Biometric hardware unavailable on this device"
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isNoneEnrolled) Amber400 else Zinc400
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = lockState.isEnabled,
                        enabled = isReady || isNoneEnrolled,
                        onCheckedChange = onToggleBiometricLock,
                        modifier = Modifier.testTag("more_biometric_lock_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Zinc950,
                            checkedTrackColor = Emerald400,
                            uncheckedThumbColor = Zinc400,
                            uncheckedTrackColor = Zinc800
                        )
                    )
                }

                if (lockState.isEnabled && isReady) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Re-lock after leaving app",
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc400
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                0 to "Immediately",
                                30 to "30 seconds",
                                120 to "2 minutes"
                            ).forEach { (sec, label) ->
                                FilterChip(
                                    selected = lockState.relockTimeoutSeconds == sec,
                                    onClick = { onSelectRelockTimeout(sec) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("relock_timeout_$sec")
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onLockNow)
                            .testTag("more_lock_now_button"),
                        color = Zinc850,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = Emerald400,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Lock FinTrack Now",
                                style = MaterialTheme.typography.labelLarge,
                                color = Zinc100
                            )
                        }
                    }
                } else if (isNoneEnrolled) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenDeviceSecuritySettings)
                            .testTag("more_open_device_security_button"),
                        color = AmberSurface,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp, horizontal = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                tint = Amber400,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Set Up Fingerprint / Face in Settings",
                                style = MaterialTheme.typography.labelLarge,
                                color = Amber400
                            )
                        }
                    }
                } else if (!isReady) {
                    Spacer(Modifier.height(0.dp))
                    Text(
                        text = "Biometric protection activates automatically on devices with fingerprint, face unlock, or a screen lock.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc300.copy(alpha = 0.7f)
                    )
                }
    }
}
