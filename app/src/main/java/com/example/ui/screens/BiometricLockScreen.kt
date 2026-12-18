package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.BiometricAvailability
import com.example.ui.components.GlassPanel
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.BiometricLockState

/**
 * Full-screen Obsidian biometric security gate shown at startup and after background timeout.
 * Never exposes underlying financial data until Android BiometricPrompt succeeds.
 */
@Composable
fun BiometricLockScreen(
    lockState: BiometricLockState,
    onTriggerBiometricPrompt: () -> Unit,
    onRetryBiometricCheck: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    onContinueUnenrolled: () -> Unit
) {
    // Automatically prompt on startup or whenever promptRequestId increments and biometrics are ready
    LaunchedEffect(lockState.promptRequestId, lockState.availability) {
        if (lockState.availability == BiometricAvailability.READY && lockState.promptRequestId > 0) {
            onTriggerBiometricPrompt()
        }
    }

    val isReady = lockState.availability == BiometricAvailability.READY
    val isNoneEnrolled = lockState.availability == BiometricAvailability.NONE_ENROLLED
    val isUnavailable = lockState.availability == BiometricAvailability.UNAVAILABLE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Emerald500.copy(alpha = 0.12f),
                        Zinc950
                    ),
                    radius = 950f
                )
            )
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Animated Biometric Vault Emblem
            StaggeredEntryContainer(index = 0) {
                BiometricVaultEmblem(
                    isReady = isReady,
                    hasError = lockState.lastError != null
                )
            }

            // Title & Security Subtitle
            StaggeredEntryContainer(index = 1) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isReady) EmeraldSurface else AmberSurface)
                            .border(
                                1.dp,
                                if (isReady) EmeraldBorder else AmberBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (isReady) Icons.Outlined.VerifiedUser else Icons.Outlined.Security,
                            contentDescription = null,
                            tint = if (isReady) Emerald400 else Amber400,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = when {
                                isReady -> "FINTRACK VAULT LOCKED"
                                isUnavailable -> "BIOMETRIC SENSOR UNAVAILABLE"
                                else -> "BIOMETRIC SETUP REQUIRED"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isReady) Emerald400 else Amber400,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = when {
                            isReady -> "Verify Your Identity"
                            isUnavailable -> "Biometrics Temporarily Unavailable"
                            else -> "Set Up Biometric Lock"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Zinc100,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = when {
                            isReady ->
                                "Use your fingerprint, face unlock, or device passcode to open FinTrack."
                            isUnavailable ->
                                "Your device's biometric sensor is temporarily unavailable or needs a security update. FinTrack stays locked until verification is available."
                            else ->
                                "No fingerprint, face unlock, or screen lock is enrolled on this device yet. Add one in Android Settings to lock FinTrack automatically."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc400,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Supported Methods Card
            StaggeredEntryContainer(index = 2) {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    borderColor = GlassBorder
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuthMethodPill(icon = Icons.Outlined.Fingerprint, label = "Fingerprint")
                        AuthMethodPill(icon = Icons.Outlined.Face, label = "Face Unlock")
                        AuthMethodPill(icon = Icons.Outlined.Lock, label = "Passcode")
                    }
                }
            }

            // Error Feedback Banner (if user cancelled or sensor failed)
            AnimatedVisibility(
                visible = !lockState.lastError.isNullOrBlank(),
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(RoseSurface)
                        .border(1.dp, RoseBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = lockState.lastError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Rose400,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Primary Action Buttons
            StaggeredEntryContainer(index = 3) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isReady) {
                        Button(
                            onClick = onTriggerBiometricPrompt,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("biometric_unlock_button"),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Zinc100,
                                contentColor = Zinc950
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Unlock with Biometrics",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else if (isNoneEnrolled) {
                        Button(
                            onClick = onOpenDeviceSecuritySettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("biometric_enroll_button"),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Zinc100,
                                contentColor = Zinc950
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Set Up in Device Settings",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        OutlinedButton(
                            onClick = onContinueUnenrolled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("biometric_continue_unenrolled_button"),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Continue Without Biometric Lock",
                                style = MaterialTheme.typography.labelLarge,
                                color = Zinc400
                            )
                        }
                    } else if (isUnavailable) {
                        Button(
                            onClick = onRetryBiometricCheck,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("biometric_retry_unavailable_button"),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Zinc100,
                                contentColor = Zinc950
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Security,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Retry Biometric Check",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onContinueUnenrolled,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("biometric_continue_no_hardware_button")
                        ) {
                            Text("Continue to FinTrack", color = Emerald400)
                        }
                    }

                    Text(
                        text = "Hardware-backed Android BiometricPrompt · Balances hidden while locked",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc500,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricVaultEmblem(
    isReady: Boolean,
    hasError: Boolean
) {
    val pulseTransition = rememberInfiniteTransition(label = "biometric_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "biometric_pulse_scale"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "biometric_pulse_alpha"
    )

    val ringColor = when {
        hasError -> Rose400
        isReady -> Emerald400
        else -> Amber400
    }

    Box(
        modifier = Modifier.size(136.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(136.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.38f

            // Outer pulsing halo ring
            drawCircle(
                color = ringColor.copy(alpha = pulseAlpha),
                radius = baseRadius * pulseScale * 1.2f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            // Soft ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = 0.22f), Color.Transparent),
                    center = center,
                    radius = baseRadius * 1.35f
                ),
                radius = baseRadius * 1.35f,
                center = center
            )
            // Inner crisp border ring
            drawCircle(
                color = ringColor.copy(alpha = 0.55f),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        Box(
            modifier = Modifier
                .size(86.dp)
                .clip(CircleShape)
                .background(Zinc900)
                .border(1.dp, ringColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isReady) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
                contentDescription = if (isReady) "Biometric unlock sensor" else "Security lock",
                tint = ringColor,
                modifier = Modifier.size(44.dp)
            )
        }
    }
}

@Composable
private fun AuthMethodPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Zinc800.copy(alpha = 0.65f))
                .border(1.dp, GlassBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Emerald400,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400
        )
    }
}
