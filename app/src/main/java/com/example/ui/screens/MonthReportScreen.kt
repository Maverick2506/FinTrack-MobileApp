package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.MonthReportField
import com.example.data.remote.MonthReportSection
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MonthReportScreen(
    uiState: FinTrackUiState,
    connectionState: BackendConnectionState,
    viewModel: FinTrackViewModel,
    onOpenLogin: () -> Unit
) {
    val reportState by viewModel.monthReportState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            viewModel.loadMonthCloseReport()
            viewModel.refreshAiUsage()
        }
    }

    if (!isSignedIn) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Outlined.CloudOff,
                title = "Connect to FinTrack Backend",
                description = "Sign in to view your server month-end close report and generate AI commentary for any month.",
                actionLabel = "Sign In to Backend",
                onAction = onOpenLogin,
                testTag = "month_report_sign_in_button"
            )
        }
        return
    }

    val monthLabel = reportState.selectedMonth.format(
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    )
    val monthKey = reportState.selectedMonth.toString()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("month_report_list"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Month Picker Header
        item(key = "month_picker") {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.prevReportMonth() },
                        modifier = Modifier.testTag("prev_report_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "Previous month",
                            tint = Zinc100
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Zinc100
                        )
                        Text(
                            text = monthKey,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = Zinc500
                        )
                    }
                    IconButton(
                        onClick = { viewModel.nextReportMonth() },
                        modifier = Modifier.testTag("next_report_month_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Next month",
                            tint = Zinc100
                        )
                    }
                }
            }
        }

        // Loading State
        if (reportState.isLoading) {
            item(key = "loading") {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Emerald400
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Loading $monthLabel report...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc400
                        )
                    }
                }
            }
        } else if (reportState.error != null && reportState.report == null) {
            // Error State
            item(key = "error") {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = RoseBorder
                ) {
                    Text(
                        text = "Couldn't load month report",
                        style = MaterialTheme.typography.titleSmall,
                        color = Rose400
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = reportState.error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc300
                    )
                    Spacer(Modifier.height(12.dp))
                    SecondaryActionButton(
                        text = "Retry",
                        icon = Icons.Outlined.Refresh,
                        onClick = { viewModel.loadMonthCloseReport() },
                        contentColor = Emerald400,
                        testTag = "month_report_retry_button"
                    )
                }
            }
        } else {
            val report = reportState.report
            if (report == null) {
                item(key = "empty") {
                    EmptyStateCard(
                        icon = Icons.Outlined.Assessment,
                        title = "No report data for $monthLabel",
                        description = "Try another month or refresh to pull the latest summary from the server.",
                        actionLabel = "Refresh",
                        onAction = { viewModel.loadMonthCloseReport() },
                        testTag = "month_report_empty_refresh"
                    )
                }
            } else {
                // Headline if present
                if (!report.headline.isNullOrBlank()) {
                    item(key = "headline") {
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = EmeraldBorder
                        ) {
                            Text(
                                text = "MONTH-END OVERVIEW",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald400
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = report.headline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Zinc100
                            )
                        }
                    }
                }

                // Summary Metrics Grid
                if (report.summaryFields.isNotEmpty()) {
                    item(key = "summary_metrics") {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "SUMMARY",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc400
                            )
                            Spacer(Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                report.summaryFields.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { field ->
                                            SummaryMetricTile(
                                                field = field,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (pair.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Dynamic Report Sections
                items(
                    items = report.sections,
                    key = { "section_${it.title}" }
                ) { section ->
                    MonthReportSectionCard(section = section)
                }

                // AI Commentary Card
                item(key = "ai_commentary") {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = EmeraldBorder
                    ) {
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
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "AI Commentary",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Zinc100
                                )
                            }
                            uiState.aiUsage?.let { usage ->
                                Text(
                                    text = usage.formattedShort(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = Zinc400
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (reportState.isLoadingCommentary) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Emerald400
                                )
                                Text(
                                    text = "Generating commentary for $monthLabel...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Zinc400
                                )
                            }
                        } else if (!reportState.commentary.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldSurface)
                                    .border(0.75.dp, EmeraldBorder, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = reportState.commentary.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Zinc100
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            SecondaryActionButton(
                                text = "Refresh AI Commentary",
                                icon = Icons.Outlined.AutoAwesome,
                                onClick = { viewModel.loadMonthCloseCommentary() },
                                contentColor = Emerald400,
                                testTag = "month_report_ai_commentary_button"
                            )
                        } else {
                            Text(
                                text = "Get a plain-language summary of what went well and what shifted in $monthLabel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                            Spacer(Modifier.height(12.dp))
                            PrimaryActionButton(
                                text = "Get AI commentary",
                                icon = Icons.Outlined.AutoAwesome,
                                onClick = { viewModel.loadMonthCloseCommentary() },
                                testTag = "month_report_ai_commentary_button"
                            )
                        }

                        if (!reportState.commentaryError.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(RoseSurface)
                                    .border(0.75.dp, RoseBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = reportState.commentaryError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Rose400
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SummaryMetricTile(
    field: MonthReportField,
    modifier: Modifier = Modifier
) {
    val accent = when {
        field.label.contains("Expense", ignoreCase = true) ||
            field.label.contains("Debt", ignoreCase = true) -> Rose400
        field.label.contains("Income", ignoreCase = true) ||
            field.label.contains("Saving", ignoreCase = true) -> Emerald400
        field.numericValue != null && field.numericValue < 0.0 -> Rose400
        field.numericValue != null && field.numericValue > 0.0 &&
            (field.label.contains("Net", ignoreCase = true) || field.label.contains("Change", ignoreCase = true)) -> Emerald400
        else -> Zinc100
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Zinc900)
            .border(0.75.dp, GlassBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = field.label,
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = field.value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = if (field.isCurrency) MonoFontFamily else MaterialTheme.typography.titleSmall.fontFamily
            ),
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MonthReportSectionCard(section: MonthReportSection) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = section.title.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = Sky400
        )
        Spacer(Modifier.height(10.dp))

        section.fields.forEachIndexed { idx, field ->
            if (idx > 0) {
                HorizontalDivider(
                    color = GlassBorder,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc300,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = field.value,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = if (field.isCurrency) MonoFontFamily else MaterialTheme.typography.labelLarge.fontFamily
                    ),
                    color = Zinc100
                )
            }
        }

        if (section.fields.isNotEmpty() && section.bullets.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(Modifier.height(10.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            section.bullets.forEach { bullet ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Emerald400
                    )
                    Text(
                        text = bullet,
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc300,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
