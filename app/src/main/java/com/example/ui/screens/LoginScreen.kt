package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.GlassPanel
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.BackendConnectionState

@Composable
fun LoginScreen(
    connectionState: BackendConnectionState,
    onSignIn: (password: String, serverUrl: String) -> Unit,
    onTestConnection: (serverUrl: String) -> Unit,
    onResetServerUrl: () -> Unit,
    onContinueOffline: () -> Unit
) {
    var password by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var serverUrl by rememberSaveable(connectionState.baseUrl) {
        mutableStateOf(connectionState.baseUrl)
    }
    var showServerSettings by rememberSaveable { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Emerald400,
        unfocusedBorderColor = GlassBorderStrong,
        focusedTextColor = Zinc100,
        unfocusedTextColor = Zinc100,
        cursorColor = Emerald400,
        focusedContainerColor = Zinc950,
        unfocusedContainerColor = Zinc950,
        focusedLabelColor = Emerald400,
        unfocusedLabelColor = Zinc400
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Zinc950)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Brand Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Zinc100),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "F",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Zinc950
                    )
                }
                Text(
                    text = "FinTrack",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Zinc100,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Sign in to sync your live accounts, forecast, and AI advisor with your FinTrack backend.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400,
                    textAlign = TextAlign.Center
                )
            }

            // Main Login Card
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Backend Password") },
                        placeholder = { Text("Enter your FinTrack password", color = Zinc500) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = Zinc400)
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                    tint = Zinc400
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!connectionState.isLoggingIn) {
                                    onSignIn(password, serverUrl)
                                }
                            }
                        ),
                        colors = fieldColors,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_password_input")
                    )

                    if (connectionState.authError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(RoseSurface)
                                .border(1.dp, RoseBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = connectionState.authError,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400
                            )
                        }
                    }

                    if (connectionState.healthStatusMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldSurface)
                                .border(1.dp, EmeraldBorder, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CloudDone,
                                contentDescription = null,
                                tint = Emerald400,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = connectionState.healthStatusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Emerald400
                            )
                        }
                    }

                    Button(
                        onClick = { onSignIn(password, serverUrl) },
                        enabled = !connectionState.isLoggingIn && password.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Zinc100,
                            contentColor = Zinc950,
                            disabledContainerColor = Zinc900,
                            disabledContentColor = Zinc500
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("login_submit_button")
                    ) {
                        if (connectionState.isLoggingIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Zinc950
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Signing in...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Text(
                                text = "Sign In & Sync",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    HorizontalDivider(color = GlassBorder)

                    // Collapsible Backend Server Settings
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showServerSettings = !showServerSettings }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("toggle_server_settings_button"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Dns,
                                contentDescription = null,
                                tint = Zinc400,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Backend Server",
                                style = MaterialTheme.typography.labelLarge,
                                color = Zinc300
                            )
                        }
                        Icon(
                            imageVector = if (showServerSettings) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = "Toggle server URL settings",
                            tint = Zinc400
                        )
                    }

                    AnimatedVisibility(visible = showServerSettings) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = serverUrl,
                                onValueChange = { serverUrl = it },
                                label = { Text("HTTPS API URL") },
                                singleLine = true,
                                colors = fieldColors,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_server_url_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onTestConnection(serverUrl) },
                                    enabled = !connectionState.isTestingHealth,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("test_connection_button")
                                ) {
                                    if (connectionState.isTestingHealth) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                            color = Emerald400
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Checking...", color = Zinc300)
                                    } else {
                                        Text("Test Server", color = Emerald400)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onResetServerUrl()
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Default", color = Zinc400)
                                }
                            }
                            Text(
                                text = "Connected to Maverick2506/Fintrack-backend on Render. Cold starts may take up to 30–60s.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc500
                            )
                        }
                    }
                }
            }

            // Local Offline Fallback Option
            TextButton(
                onClick = onContinueOffline,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("continue_offline_button")
            ) {
                Text(
                    text = "Continue Offline (Local Device Only)",
                    style = MaterialTheme.typography.labelLarge,
                    color = Zinc400
                )
            }
        }
    }
}
