package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950

/**
 * Reusable Settings card used across the Settings tab of the More sheet.
 * - Card look: Zinc900, 14.dp corners, GlassBorder.
 * - Header row >= 56.dp high with title, one-line status, optional Switch, and rotating chevron.
 * - Tapping the header toggles expand/collapse with a short animation; tapping the Switch only switches.
 * - TalkBack exposes collapsible headers as buttons with expanded/collapsed state, and the Switch with its own label.
 */
@Composable
fun SettingsGroup(
    title: String,
    status: String,
    modifier: Modifier = Modifier,
    isWarning: Boolean = false,
    collapsible: Boolean = true,
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    switchEnabled: Boolean = true,
    switchContentDescription: String? = null,
    switchTestTag: String? = null,
    cardTestTag: String? = null,
    headerTestTag: String? = null,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val hasSwitch = checked != null && onCheckedChange != null
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "settings_group_chevron"
    )
    val stateDesc = if (expanded) {
        stringResource(R.string.settings_group_expanded)
    } else {
        stringResource(R.string.settings_group_collapsed)
    }
    val switchLabel = switchContentDescription ?: title
    val statusColor = if (isWarning) Amber400 else Zinc400

    val surfaceModifier = modifier
        .fillMaxWidth()
        .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
        .let { if (cardTestTag != null) it.testTag(cardTestTag) else it }

    Surface(
        modifier = surfaceModifier,
        color = Zinc900,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            when {
                !collapsible -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .let { if (headerTestTag != null) it.testTag(headerTestTag) else it }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsGroupHeaderText(
                            title = title,
                            status = status,
                            statusColor = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasSwitch) {
                            Spacer(Modifier.width(8.dp))
                            SettingsGroupSwitch(
                                checked = checked!!,
                                onCheckedChange = onCheckedChange!!,
                                enabled = switchEnabled,
                                label = switchLabel,
                                testTag = switchTestTag
                            )
                        }
                    }
                }

                !hasSwitch -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClick = onToggleExpanded)
                            .semantics { stateDescription = stateDesc }
                            .let { if (headerTestTag != null) it.testTag(headerTestTag) else it }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsGroupHeaderText(
                            title = title,
                            status = status,
                            statusColor = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Zinc400,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(chevronRotation)
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button, onClick = onToggleExpanded)
                                .semantics { stateDescription = stateDesc }
                                .let { if (headerTestTag != null) it.testTag(headerTestTag) else it }
                                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsGroupHeaderText(
                                title = title,
                                status = status,
                                statusColor = statusColor,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        SettingsGroupSwitch(
                            checked = checked!!,
                            onCheckedChange = onCheckedChange!!,
                            enabled = switchEnabled,
                            label = switchLabel,
                            testTag = switchTestTag
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button, onClick = onToggleExpanded)
                                .semantics {
                                    contentDescription = title
                                    stateDescription = stateDesc
                                }
                                .padding(start = 4.dp, end = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Zinc400,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }
                }
            }

            if (!collapsible) {
                HorizontalDivider(color = GlassBorder)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(contentPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            } else {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(tween(durationMillis = 200)) + fadeIn(tween(durationMillis = 180)),
                    exit = shrinkVertically(tween(durationMillis = 180)) + fadeOut(tween(durationMillis = 140))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = GlassBorder)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(contentPadding),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = content
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeaderText(
    title: String,
    status: String,
    statusColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = Zinc100
        )
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = statusColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsGroupSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    label: String,
    testTag: String?
) {
    val switchModifier = Modifier
        .semantics { contentDescription = label }
        .let { if (testTag != null) it.testTag(testTag) else it }

    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Zinc950,
            checkedTrackColor = Emerald400,
            uncheckedThumbColor = Zinc400,
            uncheckedTrackColor = Zinc800
        ),
        modifier = switchModifier
    )
}
