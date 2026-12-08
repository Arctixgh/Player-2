package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.diagnostics.AppLogger
import com.example.diagnostics.CrashReport
import com.example.diagnostics.DiagnosticLogEntry
import com.example.diagnostics.DiagnosticsShareHelper
import com.example.diagnostics.LogCategory
import com.example.diagnostics.LogLevel
import com.example.diagnostics.LogViewerFilter
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassDialog
import com.example.ui.components.GlassSurface
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint

@Composable
fun DiagnosticsScreen(
    logs: List<DiagnosticLogEntry>,
    crashReports: List<CrashReport>,
    selectedFilter: LogViewerFilter,
    onSelectFilter: (LogViewerFilter) -> Unit,
    onClearLogs: () -> Unit,
    onBack: () -> Unit,
    bottomNavClearance: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var inspectedLog by remember { mutableStateOf<DiagnosticLogEntry?>(null) }
    var inspectedCrash by remember { mutableStateOf<CrashReport?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = true)
        }
    }

    val filteredLogs = remember(logs, selectedFilter, searchQuery) {
        val base = when (selectedFilter) {
            LogViewerFilter.ALL -> logs
            LogViewerFilter.ERRORS -> logs.filter { it.level == LogLevel.ERROR || it.level == LogLevel.CRASH }
            LogViewerFilter.WARNINGS -> logs.filter { it.level == LogLevel.WARN }
            LogViewerFilter.PLAYBACK -> logs.filter {
                it.category == LogCategory.PLAYER ||
                    it.category == LogCategory.STREAMING ||
                    it.category == LogCategory.BUFFER ||
                    it.category == LogCategory.TRACK ||
                    it.category == LogCategory.DECODER
            }
            LogViewerFilter.NETWORK -> logs.filter { it.category == LogCategory.NETWORK }
            LogViewerFilter.CRASHES -> logs.filter { it.level == LogLevel.CRASH || it.category == LogCategory.CRASH }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.message.lowercase().contains(q) ||
                it.component.lowercase().contains(q) ||
                it.details.lowercase().contains(q) ||
                it.protocol.lowercase().contains(q) ||
                it.level.label.lowercase().contains(q)
        }
    }

    val filteredCrashes = remember(crashReports, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) crashReports
        else crashReports.filter {
            it.exceptionType.lowercase().contains(q) ||
                it.message.lowercase().contains(q) ||
                it.stackTrace.lowercase().contains(q) ||
                it.lastPlaybackState.lowercase().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 12.dp)
            .testTag("diagnostics_screen")
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassSurface(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable(onClick = onBack)
                        .testTag("diagnostics_back_button"),
                    shape = CircleShape,
                    fillColor = GlassFillLight
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = LiquidTextPrimary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Logs & Diagnostics",
                        color = LiquidTextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = "${logs.size} events • ${crashReports.size} crash reports (local only)",
                        color = PrismMint,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            IconButton(
                onClick = { showClearConfirm = true },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("diagnostics_clear_button")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Clear Logs",
                    tint = LiquidCoral
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Export & Native Share Actions Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { exportTxtLauncher.launch("prismplay_diagnostics.txt") }
                    .testTag("diagnostics_export_txt_button"),
                shape = RoundedCornerShape(14.dp),
                fillColor = GlassFillSubtle
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Download, null, tint = LiquidAccentBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export TXT", color = LiquidTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { exportJsonLauncher.launch("prismplay_diagnostics.json") }
                    .testTag("diagnostics_export_json_button"),
                shape = RoundedCornerShape(14.dp),
                fillColor = GlassFillSubtle
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Download, null, tint = PrismMint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export JSON", color = LiquidTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            GlassSurface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false) }
                    .testTag("diagnostics_share_button"),
                shape = RoundedCornerShape(14.dp),
                fillColor = LiquidAccentSoft,
                accentHighlight = true
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Share, null, tint = LiquidAccentBright, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", color = LiquidAccentBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Input
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("diagnostics_search_input"),
            shape = RoundedCornerShape(15.dp),
            fillColor = GlassFillSubtle
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, null, tint = LiquidTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search logs, HTTP codes, codecs, errors...",
                            color = LiquidTextMuted,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        textStyle = TextStyle(
                            color = LiquidTextPrimary,
                            fontSize = 13.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        cursorBrush = SolidColor(LiquidAccent),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear search",
                        tint = LiquidTextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogViewerFilter.entries.forEach { filter ->
                val selected = selectedFilter == filter
                val countSuffix = if (filter == LogViewerFilter.CRASHES && crashReports.isNotEmpty()) {
                    " (${crashReports.size})"
                } else ""
                GlassSurface(
                    modifier = Modifier
                        .clickable { onSelectFilter(filter) }
                        .testTag("diagnostics_filter_${filter.name.lowercase()}"),
                    shape = CircleShape,
                    fillColor = if (selected) LiquidAccentSoft else GlassFillSubtle,
                    accentHighlight = selected
                ) {
                    Text(
                        text = "${filter.label}$countSuffix",
                        color = if (selected) LiquidAccentBright else LiquidTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = OutfitFontFamily,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main Feed (Crash Reports view vs Log Entries view)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomNavClearance + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedFilter == LogViewerFilter.CRASHES) {
                if (filteredCrashes.isEmpty()) {
                    item {
                        EmptyDiagnosticsState(
                            title = "No Crash Reports Recorded",
                            subtitle = "Uncaught exceptions and fatal memory errors are captured safely on device for inspection."
                        )
                    }
                } else {
                    items(filteredCrashes, key = { it.id }) { report ->
                        CrashReportCard(
                            report = report,
                            onClick = { inspectedCrash = report }
                        )
                    }
                }
            } else {
                if (filteredLogs.isEmpty()) {
                    item {
                        EmptyDiagnosticsState(
                            title = "No Matching Logs",
                            subtitle = "Playback events, network status transitions, ABR switches, and decoder errors appear here."
                        )
                    }
                } else {
                    items(filteredLogs, key = { it.id }) { entry ->
                        DiagnosticLogCard(
                            entry = entry,
                            onClick = { inspectedLog = entry }
                        )
                    }
                }
            }
        }
    }

    // Full Log Entry Detail Modal
    inspectedLog?.let { entry ->
        GlassDialog(onDismissRequest = { inspectedLog = null }) {
            Text(
                text = "${entry.level.label} • ${entry.category.label}",
                color = levelAccentColor(entry.level),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${AppLogger.formatTimestamp(entry.timestampMs)} • ${entry.component}",
                color = LiquidTextSecondary,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = entry.message,
                    color = LiquidTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily
                )
                if (entry.protocol.isNotBlank() || entry.positionMs >= 0L) {
                    Text(
                        text = buildString {
                            if (entry.protocol.isNotBlank()) append("Protocol: ${entry.protocol}  ")
                            if (entry.positionMs >= 0L) append("Pos: ${entry.positionMs}ms  Buf: ${entry.bufferedMs}ms")
                        },
                        color = PrismMint,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                if (entry.details.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x66040A12))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = entry.details,
                            color = LiquidTextSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            GlassButton(
                text = "Close",
                onClick = { inspectedLog = null },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Full Crash Report Detail Modal
    inspectedCrash?.let { report ->
        GlassDialog(onDismissRequest = { inspectedCrash = null }) {
            Text(
                text = report.exceptionType.substringAfterLast('.'),
                color = PrismMagenta,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${AppLogger.formatTimestamp(report.timestampMs)} • ${report.appVersion} (${report.buildNumber})",
                color = LiquidTextSecondary,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = report.message,
                    color = LiquidTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Device: ${report.deviceModel} • ${report.androidVersion}\n" +
                        "Config: ${report.playbackConfig} • Proto: ${report.streamingProtocol}\n" +
                        "Memory: ${report.memorySummary}\n" +
                        "Playback State: ${report.lastPlaybackState}" +
                        if (!report.lastPlaybackError.isNullOrBlank()) "\nLast Error: ${report.lastPlaybackError}" else "",
                    color = PrismMint,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x66040A12))
                        .padding(10.dp)
                ) {
                    Text(
                        text = report.stackTrace,
                        color = LiquidTextSecondary,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Share",
                    isPrimary = false,
                    onClick = {
                        inspectedCrash = null
                        DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false)
                    },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Close",
                    onClick = { inspectedCrash = null },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Clear Confirmation Dialog
    if (showClearConfirm) {
        GlassDialog(onDismissRequest = { showClearConfirm = false }) {
            Text(
                text = "Clear Diagnostic Data?",
                color = LiquidTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently deletes all locally stored playback logs and crash reports from this device.",
                color = LiquidTextSecondary,
                fontSize = 13.sp,
                fontFamily = PlusJakartaFontFamily
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Cancel",
                    isPrimary = false,
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Clear All",
                    onClick = {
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
    val accent = levelAccentColor(entry.level)
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        fillColor = GlassFillSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.2f))
                            .border(0.6.dp, accent.copy(alpha = 0.65f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = entry.level.label,
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Text(
                        text = "${entry.category.label} • ${entry.component}",
                        color = LiquidAccentBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = AppLogger.formatTimestamp(entry.timestampMs).substringAfter(" "),
                    color = LiquidTextMuted,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Text(
                text = entry.message,
                color = LiquidTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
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
                    color = LiquidTextSecondary,
                    fontSize = 11.sp,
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
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        fillColor = GlassFillMedium,
        accentHighlight = true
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.BugReport, null, tint = PrismMagenta, modifier = Modifier.size(16.dp))
                    Text(
                        text = report.exceptionType.substringAfterLast('.'),
                        color = PrismMagenta,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = AppLogger.formatTimestamp(report.timestampMs),
                    color = LiquidTextMuted,
                    fontSize = 10.sp,
                    fontFamily = JetBrainsMonoFontFamily
                )
            }
            Text(
                text = report.message,
                color = LiquidTextPrimary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${report.streamingProtocol} • ${report.playbackConfig}",
                color = PrismMint,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
    }
}

@Composable
private fun EmptyDiagnosticsState(title: String, subtitle: String) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        fillColor = GlassFillSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                color = LiquidTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = subtitle,
                color = LiquidTextSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
        }
    }
}

@Composable
private fun levelAccentColor(level: LogLevel): Color = when (level) {
    LogLevel.CRASH -> PrismMagenta
    LogLevel.ERROR -> LiquidCoral
    LogLevel.WARN -> LiquidAmber
    LogLevel.INFO -> PrismMint
    LogLevel.DEBUG -> LiquidAccentBright
}
