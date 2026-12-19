package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.example.data.ObservedAppRecord
import com.example.data.ObservedAppsEngine
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ResolvedAppInfo(
    val packageName: String,
    val displayName: String,
    val icon: ImageBitmap?,
    val isInstalled: Boolean
)

/**
 * Resolves real app names and icons via [android.content.pm.PackageManager] off the main thread.
 * Falls back to well-known names or the package name when an app cannot be read or was uninstalled.
 */
@Composable
internal fun rememberResolvedAppInfoMap(packageNames: List<String>): Map<String, ResolvedAppInfo> {
    val context = LocalContext.current
    var cache by remember { mutableStateOf<Map<String, ResolvedAppInfo>>(emptyMap()) }
    val normalizedKeys = remember(packageNames) {
        packageNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    LaunchedEffect(normalizedKeys) {
        val missing = normalizedKeys.filter { it !in cache }
        if (missing.isEmpty()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            missing.associateWith { pkg -> loadAppInfoOffMainThread(context, pkg) }
        }
        cache = cache + loaded
    }

    return cache
}

private fun loadAppInfoOffMainThread(context: Context, packageName: String): ResolvedAppInfo {
    val pm = context.packageManager
    val fallbackLabel = ObservedAppsEngine.defaultDisplayName(packageName)
    val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
        ?: return ResolvedAppInfo(
            packageName = packageName,
            displayName = fallbackLabel,
            icon = null,
            isInstalled = false
        )

    val label = runCatching {
        pm.getApplicationLabel(appInfo)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }.getOrNull() ?: fallbackLabel

    val iconBitmap = runCatching {
        pm.getApplicationIcon(appInfo).toBitmap(width = 96, height = 96).asImageBitmap()
    }.getOrNull()

    return ResolvedAppInfo(
        packageName = packageName,
        displayName = label,
        icon = iconBitmap,
        isInstalled = true
    )
}

@Composable
internal fun PaymentPromptAppIcon(
    icon: ImageBitmap?,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Zinc800),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = contentDescription,
                tint = Zinc400,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun PaymentPromptAppToggleRow(
    displayName: String,
    packageName: String,
    icon: ImageBitmap?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTagName: String,
    explanation: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Zinc850)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaymentPromptAppIcon(
            icon = icon,
            contentDescription = null
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Zinc100,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = packageName,
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!explanation.isNullOrBlank()) {
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.labelSmall,
                    color = Amber400
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Zinc950,
                checkedTrackColor = Emerald400,
                uncheckedThumbColor = Zinc400,
                uncheckedTrackColor = Zinc800
            ),
            modifier = Modifier.testTag(testTagName)
        )
    }
}

/**
 * Scrollable dialog for adding another app to Payment prompts:
 * - Search box at top matching app name or package name
 * - Lists other apps FinTrack has seen sorted by most recently seen, plus Google Play services with explanation
 * - Clear list button to remove seen apps that are turned off
 * - Manual package name input inside the same screen
 * - Designed for 360dp width with 48dp minimum touch targets
 */
@Composable
internal fun AddPaymentPromptAppDialog(
    observedApps: List<ObservedAppRecord>,
    enabledPackages: Set<String>,
    resolvedApps: Map<String, ResolvedAppInfo>,
    onEnablePackage: (String) -> Unit,
    onClearDisabledObservedApps: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AddPaymentPromptAppDialogContent(
            observedApps = observedApps,
            enabledPackages = enabledPackages,
            resolvedApps = resolvedApps,
            onEnablePackage = onEnablePackage,
            onClearDisabledObservedApps = onClearDisabledObservedApps,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun AddPaymentPromptAppDialogContent(
    observedApps: List<ObservedAppRecord>,
    enabledPackages: Set<String>,
    resolvedApps: Map<String, ResolvedAppInfo>,
    onEnablePackage: (String) -> Unit,
    onClearDisabledObservedApps: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var manualPackage by remember { mutableStateOf("") }

    val allCandidates by remember(observedApps, enabledPackages, resolvedApps) {
        derivedStateOf {
            ObservedAppsEngine.buildAddAppCandidates(
                observedApps = observedApps,
                enabledPackages = enabledPackages,
                labelResolver = { pkg ->
                    resolvedApps[pkg]?.displayName ?: ObservedAppsEngine.defaultDisplayName(pkg)
                }
            )
        }
    }
    val filteredCandidates by remember(allCandidates, searchQuery) {
        derivedStateOf {
            ObservedAppsEngine.filterCandidates(allCandidates, searchQuery)
        }
    }

    val disabledSeenCount = remember(observedApps, enabledPackages) {
        val enabledKeys = enabledPackages.map { it.trim().lowercase() }.toSet()
        observedApps.count { it.packageName.trim().lowercase() !in enabledKeys }
    }
    val seenNonGmsCount = remember(allCandidates) {
        allCandidates.count { !it.isGooglePlayServices }
    }
    val manualValid = manualPackage.trim().contains(".")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .widthIn(max = 520.dp)
            .imePadding()
            .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
            .testTag("add_payment_app_picker_dialog"),
        color = Zinc900,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add another app",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Zinc100,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_add_payment_app_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = Zinc400
                        )
                    }
                }

                // Search box
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search app or package name",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = Zinc400
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("clear_payment_app_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = Zinc400
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_prompts_app_search_input")
                )

                // Seen list header + Clear list button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (seenNonGmsCount > 0) {
                            "Recently seen ($seenNonGmsCount)"
                        } else {
                            "Recently seen"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Zinc400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        enabled = disabledSeenCount > 0,
                        onClick = onClearDisabledObservedApps,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("payment_prompts_clear_list_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = if (disabledSeenCount > 0) Zinc300 else Zinc500,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Clear list",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (disabledSeenCount > 0) Zinc300 else Zinc500
                        )
                    }
                }

                // Scrollable candidates list — weight(1f, fill = false) shrinks cleanly when keyboard is open
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp)
                        .testTag("payment_prompts_seen_apps_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (searchQuery.isNotBlank() && filteredCandidates.isEmpty()) {
                        item(key = "search_empty") {
                            Surface(
                                color = Zinc850,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("payment_prompts_search_empty_state")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "No matching apps found",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Zinc100
                                    )
                                    Text(
                                        text = "Nothing in your seen list matches \"${searchQuery.trim()}\". You can enter a package name manually below.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc400
                                    )
                                }
                            }
                        }
                    } else {
                        if (searchQuery.isBlank() && seenNonGmsCount == 0) {
                            item(key = "seen_empty") {
                                Surface(
                                    color = Zinc850,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("payment_prompts_seen_empty_state")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "No other apps seen yet",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = Zinc100
                                        )
                                        Text(
                                            text = "Once another app (like your bank) sends a notification while Payment prompts is on, it will appear here sorted by most recently seen.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Zinc400
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            items = filteredCandidates,
                            key = { it.packageName.lowercase() }
                        ) { candidate ->
                            val resolved = resolvedApps[candidate.packageName]
                            val label = resolved?.displayName ?: candidate.displayName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Zinc850)
                                    .minimumInteractiveComponentSize()
                                    .clickable { onEnablePackage(candidate.packageName) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("picker_payment_app_${candidate.packageName.replace('.', '_')}"),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PaymentPromptAppIcon(
                                    icon = resolved?.icon,
                                    contentDescription = null
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = Zinc100,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = candidate.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc400,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!candidate.explanation.isNullOrBlank()) {
                                        Text(
                                            text = candidate.explanation,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Amber400
                                        )
                                    }
                                }
                                Surface(
                                    color = EmeraldSurface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, EmeraldBorder),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onEnablePackage(candidate.packageName) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = "Add $label",
                                            tint = Emerald400,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Add",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Emerald400
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = GlassBorder)

                // Manual package entry inside the same screen
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualPackage,
                        onValueChange = { manualPackage = it },
                        placeholder = {
                            Text(
                                text = "Or type package (com.example.bank)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_payment_app_package_input")
                    )
                    Surface(
                        color = if (manualValid) EmeraldSurface else Zinc850,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (manualValid) EmeraldBorder else GlassBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = manualValid) {
                                onEnablePackage(manualPackage.trim())
                                manualPackage = ""
                            }
                            .testTag("confirm_add_payment_app_package_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 56.dp)
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (manualValid) Emerald400 else Zinc500
                            )
                        }
                    }
                }
        }
    }
}
