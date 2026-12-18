package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.remote.AiUsageStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AdvisorUiState
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskFinTrackScreen(
    connectionState: BackendConnectionState,
    advisorState: AdvisorUiState,
    aiUsage: AiUsageStatus? = null,
    onRefreshAiUsage: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenLogin: () -> Unit
) {
    if (connectionState.authMode != AuthMode.CONNECTED) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Outlined.CloudOff,
                title = "Connect to FinTrack Backend",
                description = "Sign in to your Fintrack-backend server to chat with the Gemini financial advisor using your live balances, bills, and forecast.",
                actionLabel = "Sign In to Backend",
                onAction = onOpenLogin,
                testTag = "advisor_sign_in_button"
            )
        }
        return
    }

    LaunchedEffect(connectionState.authMode) {
        onRefreshAiUsage()
    }

    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickPrompts = listOf(
        "How's my safe-to-spend looking?",
        "Where am I spending the most this month?",
        "What bills are coming up next?",
        "How can I speed up my debt payoff?"
    )

    LaunchedEffect(advisorState.messages.size, advisorState.isSending) {
        if (advisorState.messages.isNotEmpty()) {
            listState.animateScrollToItem(advisorState.messages.size)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Header info row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Powered by Fintrack-backend AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = Zinc400
                    )
                }
                if (aiUsage != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "AI usage today: ${aiUsage.formattedShort()}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = Emerald400,
                        modifier = Modifier.testTag("advisor_ai_usage_badge")
                    )
                }
            }
            if (advisorState.messages.isNotEmpty()) {
                TextButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("advisor_clear_button")
                ) {
                    Icon(
                        Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = Zinc400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (advisorState.messages.isEmpty()) {
                item {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Ask anything about your cash flow, bills, credit cards, savings pacing, or monthly spending.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc300
                        )
                        Spacer(Modifier.height(14.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickPrompts.forEach { prompt ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Zinc950)
                                        .border(0.75.dp, GlassBorderStrong, RoundedCornerShape(999.dp))
                                        .clickable { onSendMessage(prompt) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Emerald400
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(advisorState.messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 310.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (msg.isUser) EmeraldSurface else Zinc900)
                            .border(
                                width = 0.75.dp,
                                color = if (msg.isUser) EmeraldBorder else GlassBorder,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.isUser) Zinc100 else Zinc300
                        )
                    }
                }
            }

            if (advisorState.isSending) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Zinc900)
                                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = Emerald400
                            )
                            Text(
                                text = "Analyzing your finances...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                }
            }
        }

        // Error Banner
        if (advisorState.error != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(RoseSurface)
                    .border(1.dp, RoseBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = advisorState.error,
                    style = MaterialTheme.typography.bodySmall,
                    color = Rose400
                )
            }
        }

        // Clean Input Composer
        HorizontalDivider(color = GlassBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Zinc950)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Ask FinTrack...", color = Zinc500) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (draft.isNotBlank() && !advisorState.isSending) {
                            onSendMessage(draft)
                            draft = ""
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Emerald400,
                    unfocusedBorderColor = GlassBorderStrong,
                    focusedTextColor = Zinc100,
                    unfocusedTextColor = Zinc100,
                    cursorColor = Emerald400,
                    focusedContainerColor = Zinc900,
                    unfocusedContainerColor = Zinc900
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("advisor_message_input")
            )

            IconButton(
                onClick = {
                    if (draft.isNotBlank() && !advisorState.isSending) {
                        onSendMessage(draft)
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank() && !advisorState.isSending,
                modifier = Modifier.testTag("advisor_send_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Send message",
                    tint = if (draft.isNotBlank() && !advisorState.isSending) Emerald400 else Zinc500
                )
            }
        }
    }
}
