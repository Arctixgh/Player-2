package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.CrashReport
import com.prismplay.diagnostics.DiagnosticLogEntry
import com.prismplay.diagnostics.DiagnosticsShareHelper
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.LogLevel
import com.prismplay.diagnostics.LogViewerFilter
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismHoldToConfirmButton
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme

@Composable
fun DiagnosticsScreen(
    logs: List<DiagnosticLogEntry>,
    crashReports: List<CrashReport>,
    selectedFilter: LogViewerFilter,
    onSelectFilter: (LogViewerFilter) -> Unit,
    onClearLogs: () -> Unit,
    onBack: () -> Unit,
    bottomNavClearance: Dp
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors

    var searchQuery by remember { mutableStateOf("") }
    var inspectedLog by remember { mutableStateOf<DiagnosticLogEntry?>(null) }
    var inspectedCrash by remember { mutableStateOf<CrashReport?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = true)
        }
    }

    val filteredLogs = remember(logs, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        logs.filter { entry ->
            val categoryOk = when (selectedFilter) {
                LogViewerFilter.ALL -> true
                LogViewerFilter.ERRORS -> entry.level == LogLevel.ERROR || entry.level == LogLevel.CRASH
                LogViewerFilter.WARNINGS -> entry.level == LogLevel.WARN
                LogViewerFilter.NETWORK -> entry.category == LogCategory.NETWORK || entry.category == LogCategory.STREAMING
                LogViewerFilter.PLAYBACK -> entry.category == LogCategory.PLAYER || entry.category == LogCategory.BUFFER || entry.category == LogCategory.TRACK || entry.category == LogCategory.DECODER
                LogViewerFilter.CAST -> entry.category == LogCategory.CAST
                LogViewerFilter.CRASHES -> false
            }
            val queryOk = q.isEmpty() ||
                entry.message.lowercase().contains(q) ||
                entry.component.lowercase().contains(q) ||
                entry.details.lowercase().contains(q) ||
                entry.protocol.lowercase().contains(q)
            categoryOk && queryOk
        }
    }

    val filteredCrashes = remember(crashReports, searchQuery) {
        val q = searchQuery.trim().lowercase()
        crashReports.filter { report ->
            q.isEmpty() ||
                report.exceptionType.lowercase().contains(q) ||
                report.message.lowercase().contains(q) ||
                report.stackTrace.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("diagnostics_screen")
    ) {
        PrismTopBar(
            title = "Diagnostics",
            subtitle = "${logs.size} logs • ${crashReports.size} crashes",
            applyStatusBarPadding = false,
            leading = {
                PrismIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("diagnostics_back_button")
                )
            },
            actions = {
                PrismIconButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_delete_sweep),
                    contentDescription = "Clear logs",
                    onClick = { showClearConfirm = true },
                    containerColor = colors.dangerSoft,
                    contentColor = colors.danger,
                    borderColor = colors.danger.copy(alpha = 0.3f),
                    modifier = Modifier.testTag("diagnostics_clear_button")
                )
            }
        )

        // Export & Share Action Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrismButton(
                text = "TXT",
                icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                style = PrismButtonStyle.TONAL,
                onClick = { exportTxtLauncher.launch("prismplay_diagnostics.txt") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("diagnostics_export_txt_button")
            )
            PrismButton(
                text = "JSON",
                icon = ImageVector.vectorResource(R.drawable.ic_m_download),
                style = PrismButtonStyle.TONAL,
                onClick = { exportJsonLauncher.launch("prismplay_diagnostics.json") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("diagnostics_export_json_button")
            )
            PrismButton(
                text = "Share",
                icon = Icons.Default.Share,
                onClick = { DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("diagnostics_share_button")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            PrismSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search logs, HTTP codes, codecs, errors...",
                useMonospace = true,
                modifier = Modifier.testTag("diagnostics_search_input")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogViewerFilter.entries.forEach { filter ->
                val countSuffix = if (filter == LogViewerFilter.CRASHES && crashReports.isNotEmpty()) {
                    " (${crashReports.size})"
                } else ""
                PrismChip(
                    label = "${filter.label}$countSuffix",
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    modifier = Modifier.testTag("diagnostics_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 2.dp,
                bottom = bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedFilter == LogViewerFilter.CRASHES) {
                if (filteredCrashes.isEmpty()) {
                    item {
                        PrismEmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_bug_report),
                            title = "No Crash Reports",
                            description = "Uncaught exceptions and fatal playback errors are captured locally for safe inspection."
                        )
                    }
                } else {
                    items(filteredCrashes, key = { it.id }) { report ->
                        CrashReportCard(report = report, onClick = { inspectedCrash = report })
                    }
                }
            } else {
                if (filteredLogs.isEmpty()) {
                    item {
                        PrismEmptyState(
                            icon = ImageVector.vectorResource(R.drawable.ic_m_description),
                            title = "No Matching Logs",
                            description = "Playback transitions, stream buffering events, ABR switches, and decoder messages appear here."
                        )
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { entry ->
                        DiagnosticLogCard(entry = entry, onClick = { inspectedLog = entry })
                    }
                }
            }
        }
    }

    inspectedLog?.let { entry ->
        val (accent, accentSoft) = levelColors(entry.level)
        PrismDialog(onDismissRequest = { inspectedLog = null }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismBadge(text = entry.level.label, color = accent, containerColor = accentSoft)
                Text(
                    text = entry.category.label,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${AppLogger.formatTimestamp(entry.timestampMs)} • ${entry.component}",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = entry.message,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (entry.protocol.isNotBlank() || entry.positionMs >= 0L) {
                    Text(
                        text = buildString {
                            if (entry.protocol.isNotBlank()) append("Protocol: ${entry.protocol}  ")
                            if (entry.positionMs >= 0L) append("Pos: ${entry.positionMs}ms  Buf: ${entry.bufferedMs}ms")
                        },
                        color = colors.success,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                if (entry.details.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceSubtle)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = entry.details,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            PrismButton(
                text = "Close",
                onClick = { inspectedLog = null },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    inspectedCrash?.let { report ->
        PrismDialog(onDismissRequest = { inspectedCrash = null }) {
            Text(
                text = report.exceptionType.substringAfterLast('.'),
                color = colors.danger,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${AppLogger.formatTimestamp(report.timestampMs)} • ${report.appVersion} (${report.buildNumber})",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = report.message,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Device: ${report.deviceModel} • ${report.androidVersion}\n" +
                        "Config: ${report.playbackConfig} • Proto: ${report.streamingProtocol}\n" +
                        "Memory: ${report.memorySummary}\n" +
                        "State: ${report.lastPlaybackState}" +
                        if (!report.lastPlaybackError.isNullOrBlank()) "\nLast Error: ${report.lastPlaybackError}" else "",
                    color = colors.success,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceSubtle)
                        .padding(10.dp)
                ) {
                    Text(
                        text = report.stackTrace,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Share",
                    style = PrismButtonStyle.TONAL,
                    onClick = {
                        inspectedCrash = null
                        DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false)
                    },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Close",
                    onClick = { inspectedCrash = null },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showClearConfirm) {
        PrismDialog(onDismissRequest = { showClearConfirm = false }) {
            Text(
                text = "Clear Diagnostic Data?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently deletes all locally stored playback logs and crash reports from this device.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                PrismHoldToConfirmButton(
                    text = "Hold to Clear All",
                    holdingText = "Clearing…",
                    holdDurationMs = 900,
                    onConfirm = {
                        showClearConfirm = false
                        onClearLogs()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_clear_logs_button")
                )
            }
        }
    }
}

@Composable
private fun DiagnosticLogCard(
    entry: DiagnosticLogEntry,
    onClick: () -> Unit
) {
    val colors = PrismTheme.colors
    val (accent, accentSoft) = levelColors(entry.level)

    PrismCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrismBadge(text = entry.level.label, color = accent, containerColor = accentSoft)
                    Text(
                        text = "${entry.category.label} • ${entry.component}",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = AppLogger.formatTimestamp(entry.timestampMs).substringAfter(" "),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }

            Text(
                text = entry.message,
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (entry.details.isNotBlank() || entry.protocol.isNotBlank()) {
                val meta = listOfNotNull(
                    entry.protocol.takeIf { it.isNotBlank() },
                    entry.details.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = meta,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CrashReportCard(
    report: CrashReport,
    onClick: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        borderColor = colors.danger.copy(alpha = 0.4f),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(ImageVector.vectorResource(R.drawable.ic_m_bug_report), null, tint = colors.danger, modifier = Modifier.size(16.dp))
                    Text(
                        text = report.exceptionType.substringAfterLast('.'),
                        color = colors.danger,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = AppLogger.formatTimestamp(report.timestampMs),
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Text(
                text = report.message,
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${report.streamingProtocol} • ${report.playbackConfig}",
                color = colors.success,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
    }
}

@Composable
private fun levelColors(level: LogLevel): Pair<Color, Color> {
    val c = PrismTheme.colors
    return when (level) {
        LogLevel.CRASH, LogLevel.ERROR -> c.danger to c.dangerSoft
        LogLevel.WARN -> c.warning to c.warningSoft
        LogLevel.INFO -> c.success to c.successSoft
        LogLevel.DEBUG -> c.accent to c.accentSoft
    }
}
