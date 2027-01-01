package com.prismplay.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.prismplay.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object AppLogger {
    private const val TAG = "PrismDiagnostics"
    private const val MAX_IN_MEMORY_LOGS = 400
    private const val MAX_DISK_LOG_LINES = 600
    private const val MAX_LOG_FILE_BYTES = 512 * 1024L
    private const val MAX_CRASH_REPORTS = 15

    private val lock = Any()
    private val inMemoryLogs = ArrayDeque<DiagnosticLogEntry>(MAX_IN_MEMORY_LOGS)
    private val crashReportsList = mutableListOf<CrashReport>()
    private val idGenerator = AtomicLong(1L)
    private val initialized = AtomicBoolean(false)
    private val crashHandlerInstalled = AtomicBoolean(false)
    @Volatile
    private var clearGeneration = 0L

    private val writeDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val writeScope = CoroutineScope(SupervisorJob() + writeDispatcher)

    private var appContext: Context? = null
    private var logFile: File? = null
    private var rotatedLogFile: File? = null
    private var crashFile: File? = null
    private var previousExceptionHandler: Thread.UncaughtExceptionHandler? = null

    @Volatile
    var latestPlaybackSnapshot: PlaybackDiagnosticSnapshot = PlaybackDiagnosticSnapshot()
        private set

    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    private val _crashReports = MutableStateFlow<List<CrashReport>>(emptyList())
    val crashReports: StateFlow<List<CrashReport>> = _crashReports.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val dir = File(ctx.filesDir, "diagnostics").apply { mkdirs() }
        logFile = File(dir, "prism_logs.jsonl")
        rotatedLogFile = File(dir, "prism_logs.prev.jsonl")
        crashFile = File(dir, "crash_reports.json")

        if (initialized.compareAndSet(false, true)) {
            installUncaughtCrashHandler()
            val targetGen = clearGeneration
            writeScope.launch {
                loadFromDisk(targetGen)
            }
            info(
                category = LogCategory.LIFECYCLE,
                component = "AppLogger",
                message = "Application diagnostics initialized",
                details = "Version=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), " +
                    "Device=${deviceModel()}, Android=${androidVersionLabel()}, ${captureMemorySummary(ctx)}"
            )
        }
    }

    fun updatePlaybackSnapshot(snapshot: PlaybackDiagnosticSnapshot) {
        latestPlaybackSnapshot = snapshot
    }

    fun debug(
        category: LogCategory,
        component: String,
        message: String,
        details: String = "",
        protocol: String = latestPlaybackSnapshot.protocol,
        positionMs: Long = latestPlaybackSnapshot.positionMs,
        bufferedMs: Long = latestPlaybackSnapshot.bufferedMs
    ) = record(LogLevel.DEBUG, category, component, message, details, protocol, positionMs, bufferedMs)

    fun info(
        category: LogCategory,
        component: String,
        message: String,
        details: String = "",
        protocol: String = latestPlaybackSnapshot.protocol,
        positionMs: Long = latestPlaybackSnapshot.positionMs,
        bufferedMs: Long = latestPlaybackSnapshot.bufferedMs
    ) = record(LogLevel.INFO, category, component, message, details, protocol, positionMs, bufferedMs)

    fun warn(
        category: LogCategory,
        component: String,
        message: String,
        details: String = "",
        protocol: String = latestPlaybackSnapshot.protocol,
        positionMs: Long = latestPlaybackSnapshot.positionMs,
        bufferedMs: Long = latestPlaybackSnapshot.bufferedMs
    ) = record(LogLevel.WARN, category, component, message, details, protocol, positionMs, bufferedMs)

    fun error(
        category: LogCategory,
        component: String,
        message: String,
        details: String = "",
        throwable: Throwable? = null,
        protocol: String = latestPlaybackSnapshot.protocol,
        positionMs: Long = latestPlaybackSnapshot.positionMs,
        bufferedMs: Long = latestPlaybackSnapshot.bufferedMs
    ) {
        val combinedDetails = buildString {
            if (details.isNotBlank()) append(details)
            if (throwable != null) {
                if (isNotEmpty()) append("\n")
                append("${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"}")
                append("\n")
                append(throwableToTrace(throwable).take(1500))
            }
        }
        record(LogLevel.ERROR, category, component, message, combinedDetails, protocol, positionMs, bufferedMs)
    }

    private fun record(
        level: LogLevel,
        category: LogCategory,
        component: String,
        message: String,
        details: String,
        protocol: String,
        positionMs: Long,
        bufferedMs: Long
    ) {
        val entry = DiagnosticLogEntry(
            id = idGenerator.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category,
            component = component,
            message = message,
            details = details,
            protocol = protocol,
            positionMs = positionMs,
            bufferedMs = bufferedMs
        )

        when (level) {
            LogLevel.DEBUG -> Log.d(TAG, "[$component] $message")
            LogLevel.INFO -> Log.i(TAG, "[$component] $message")
            LogLevel.WARN -> Log.w(TAG, "[$component] $message | $details")
            LogLevel.ERROR, LogLevel.CRASH -> Log.e(TAG, "[$component] $message | $details")
        }

        val snapshotList: List<DiagnosticLogEntry>
        synchronized(lock) {
            while (inMemoryLogs.size >= MAX_IN_MEMORY_LOGS) {
                inMemoryLogs.removeFirst()
            }
            inMemoryLogs.addLast(entry)
            snapshotList = inMemoryLogs.toList().asReversed()
        }
        _logs.value = snapshotList

        if (logFile != null) {
            writeScope.launch {
                appendEntryToDisk(entry)
            }
        }
    }

    private fun installUncaughtCrashHandler() {
        if (!crashHandlerInstalled.compareAndSet(false, true)) return
        val existing = Thread.getDefaultUncaughtExceptionHandler()
        if (existing is PrismUncaughtExceptionHandler) return
        previousExceptionHandler = existing
        Thread.setDefaultUncaughtExceptionHandler(PrismUncaughtExceptionHandler())
    }

    private class PrismUncaughtExceptionHandler : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                captureUncaughtCrashSync(thread, throwable)
            } catch (_: Throwable) {
            } finally {
                previousExceptionHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    internal fun captureUncaughtCrashSync(thread: Thread, throwable: Throwable): CrashReport {
        val snap = latestPlaybackSnapshot
        val trace = throwableToTrace(throwable)
        val isOom = throwable is OutOfMemoryError || generateSequence(throwable) { it.cause }
            .any { it is OutOfMemoryError }
        val memStats = captureMemorySummary(appContext)
        val recentSnapshot: List<DiagnosticLogEntry>

        val crashEntry = DiagnosticLogEntry(
            id = idGenerator.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = LogLevel.CRASH,
            category = LogCategory.CRASH,
            component = if (isOom) "Memory/OOM" else "UncaughtException",
            message = "${throwable.javaClass.simpleName} on thread '${thread.name}': ${throwable.message ?: "fatal error"}",
            details = "$memStats\n$trace",
            protocol = snap.protocol,
            positionMs = snap.positionMs,
            bufferedMs = snap.bufferedMs
        )

        synchronized(lock) {
            while (inMemoryLogs.size >= MAX_IN_MEMORY_LOGS) {
                inMemoryLogs.removeFirst()
            }
            inMemoryLogs.addLast(crashEntry)
            recentSnapshot = inMemoryLogs.toList().takeLast(30).asReversed()
        }
        _logs.value = synchronized(lock) { inMemoryLogs.toList().asReversed() }

        val stateSummary = buildString {
            append("title=${snap.mediaTitle.ifBlank { "none" }}, ")
            append("uri=${snap.sanitizedUri.ifBlank { "none" }}, ")
            append("isStream=${snap.isStream}, ")
            append("playing=${snap.isPlaying}, ")
            append("buffering=${snap.isBuffering}, ")
            append("posMs=${snap.positionMs}/${snap.durationMs}, ")
            append("bufferedMs=${snap.bufferedMs}, ")
            append("res=${snap.resolution}, ")
            append("codec=${snap.videoCodec}, ")
            append("audio=${snap.audioFormat}, ")
            append("audioOnly=${snap.isAudioOnlyMode}")
        }

        val report = CrashReport(
            id = "crash_${UUID.randomUUID().toString().take(8)}",
            timestampMs = crashEntry.timestampMs,
            threadName = thread.name,
            exceptionType = throwable.javaClass.name,
            message = throwable.message ?: "Uncaught exception",
            stackTrace = trace,
            appVersion = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            deviceModel = deviceModel(),
            androidVersion = androidVersionLabel(),
            memorySummary = memStats,
            playbackConfig = "bufferMode=${snap.bufferMode}, qualityLimit=${snap.qualityLimit}",
            streamingProtocol = snap.protocol.ifBlank { "None" },
            lastPlaybackState = stateSummary,
            lastPlaybackError = snap.lastError,
            recentLogs = recentSnapshot
        )

        synchronized(lock) {
            crashReportsList.add(0, report)
            if (crashReportsList.size > MAX_CRASH_REPORTS) {
                crashReportsList.subList(MAX_CRASH_REPORTS, crashReportsList.size).clear()
            }
            _crashReports.value = crashReportsList.toList()
        }

        // Synchronous write required during fatal process crash
        appendEntryToDisk(crashEntry)
        writeCrashReportsToDiskSync()
        return report
    }

    fun clearAll() {
        synchronized(lock) {
            clearGeneration++
            inMemoryLogs.clear()
            crashReportsList.clear()
        }
        _logs.value = emptyList()
        _crashReports.value = emptyList()

        writeScope.launch {
            try {
                logFile?.delete()
                rotatedLogFile?.delete()
                crashFile?.delete()
            } catch (_: Throwable) {
            }
        }
    }

    fun buildDiagnosticReportText(): String {
        val snap = latestPlaybackSnapshot
        val logsSnapshot = _logs.value
        val crashesSnapshot = _crashReports.value
        val dateStr = formatTimestamp(System.currentTimeMillis())
        val memStats = captureMemorySummary(appContext)

        return buildString {
            appendLine("=== PrismPlay Diagnostic Report ===")
            appendLine("Generated: $dateStr")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
            appendLine("Device Model: ${deviceModel()}")
            appendLine("Android Version: ${androidVersionLabel()}")
            appendLine("Memory Telemetry: $memStats")
            appendLine()
            appendLine("--- Playback Configuration ---")
            appendLine("Buffer Profile: ${snap.bufferMode}")
            appendLine("Streaming Quality Limit: ${snap.qualityLimit}")
            appendLine("Streaming Protocol: ${snap.protocol.ifBlank { "None" }}")
            appendLine("Media Target: ${snap.sanitizedUri.ifBlank { "None" }}")
            appendLine("State: playing=${snap.isPlaying}, buffering=${snap.isBuffering}, pos=${snap.positionMs}ms, dur=${snap.durationMs}ms, buffered=${snap.bufferedMs}ms")
            appendLine("Stream Metrics: res=${snap.resolution}, codec=${snap.videoCodec}, audio=${snap.audioFormat}")
            if (!snap.lastError.isNullOrBlank()) {
                appendLine("Last Playback Error: ${snap.lastError}")
            }
            appendLine()
            if (crashesSnapshot.isNotEmpty()) {
                val latestCrash = crashesSnapshot.first()
                appendLine("--- Latest Crash Report (${formatTimestamp(latestCrash.timestampMs)}) ---")
                appendLine("Exception: ${latestCrash.exceptionType}: ${latestCrash.message}")
                appendLine("Thread: ${latestCrash.threadName}")
                appendLine("Last Playback State: ${latestCrash.lastPlaybackState}")
                if (!latestCrash.lastPlaybackError.isNullOrBlank()) {
                    appendLine("Last Playback Error: ${latestCrash.lastPlaybackError}")
                }
                appendLine("Stack Trace:")
                appendLine(latestCrash.stackTrace.trim())
                appendLine()
            }
            appendLine("--- Recent Diagnostic Events (${logsSnapshot.size}) ---")
            logsSnapshot.take(250).forEach { entry ->
                append("[${formatTimestamp(entry.timestampMs)}] ")
                append("[${entry.level.label}/${entry.category.label}] ")
                append("[${entry.component}] ")
                append(entry.message)
                if (entry.protocol.isNotBlank()) append(" (proto=${entry.protocol})")
                if (entry.positionMs >= 0L) append(" (pos=${entry.positionMs}ms, buf=${entry.bufferedMs}ms)")
                appendLine()
                if (entry.details.isNotBlank()) {
                    entry.details.lines().forEach { line ->
                        appendLine("    $line")
                    }
                }
            }
        }
    }

    fun buildDiagnosticReportJson(): String {
        val snap = latestPlaybackSnapshot
        val root = JSONObject().apply {
            put("generatedAt", formatTimestamp(System.currentTimeMillis()))
            put("generatedTimestampMs", System.currentTimeMillis())
            put("appVersion", BuildConfig.VERSION_NAME)
            put("buildNumber", BuildConfig.VERSION_CODE)
            put("deviceModel", deviceModel())
            put("androidVersion", androidVersionLabel())
            put("memorySummary", captureMemorySummary(appContext))
            put("playbackConfiguration", JSONObject().apply {
                put("bufferMode", snap.bufferMode)
                put("qualityLimit", snap.qualityLimit)
                put("streamingProtocol", snap.protocol)
                put("sanitizedUri", snap.sanitizedUri)
                put("isStream", snap.isStream)
                put("isPlaying", snap.isPlaying)
                put("isBuffering", snap.isBuffering)
                put("positionMs", snap.positionMs)
                put("durationMs", snap.durationMs)
                put("bufferedMs", snap.bufferedMs)
                put("resolution", snap.resolution)
                put("videoCodec", snap.videoCodec)
                put("audioFormat", snap.audioFormat)
                put("lastError", snap.lastError ?: "")
            })
            val crashesArr = JSONArray()
            _crashReports.value.forEach { crashesArr.put(it.toJson()) }
            put("crashReports", crashesArr)
            val logsArr = JSONArray()
            _logs.value.take(300).forEach { logsArr.put(it.toJson()) }
            put("recentLogs", logsArr)
        }
        return root.toString(2)
    }

    fun writeExportFileToCache(context: Context, useJson: Boolean): File {
        val exportDir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val ext = if (useJson) "json" else "txt"
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(exportDir, "prismplay_diagnostic_$stamp.$ext")
        val content = if (useJson) buildDiagnosticReportJson() else buildDiagnosticReportText()
        outFile.writeText(content)
        return outFile
    }

    fun captureMemorySummary(context: Context?): String {
        val rt = Runtime.getRuntime()
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val maxMb = rt.maxMemory() / (1024 * 1024)
        val sysPart = if (context != null) {
            try {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                if (am != null) {
                    val availMb = mi.availMem / (1024 * 1024)
                    val totalMb = mi.totalMem / (1024 * 1024)
                    ", sysAvail=${availMb}MB/${totalMb}MB, lowMem=${mi.lowMemory}, lowRamDevice=${am.isLowRamDevice}"
                } else ""
            } catch (_: Throwable) {
                ""
            }
        } else ""
        return "heap=${usedMb}MB/${maxMb}MB$sysPart"
    }

    fun formatTimestamp(tsMs: Long): String {
        if (tsMs <= 0L) return "--"
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(tsMs))
    }

    private fun deviceModel(): String {
        val mfr = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        return if (model.startsWith(mfr, ignoreCase = true)) model else "$mfr $model".trim()
    }

    private fun androidVersionLabel(): String =
        "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})"

    private fun throwableToTrace(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    private fun appendEntryToDisk(entry: DiagnosticLogEntry) {
        val file = logFile ?: return
        try {
            synchronized(lock) {
                if (file.exists() && file.length() > MAX_LOG_FILE_BYTES) {
                    val rotated = rotatedLogFile
                    if (rotated != null) {
                        rotated.delete()
                        file.renameTo(rotated)
                    } else {
                        trimLogFileLinesLocked(file)
                    }
                }
                file.appendText(entry.toJson().toString() + "\n")
            }
        } catch (_: Throwable) {
        }
    }

    private fun trimLogFileLinesLocked(file: File) {
        try {
            val lines = file.readLines()
            if (lines.size > MAX_DISK_LOG_LINES) {
                val keep = lines.takeLast(MAX_DISK_LOG_LINES / 2)
                file.writeText(keep.joinToString("\n") + "\n")
            }
        } catch (_: Throwable) {
        }
    }

    private fun writeCrashReportsToDiskSync() {
        val file = crashFile ?: return
        try {
            val arr = JSONArray()
            synchronized(lock) {
                crashReportsList.forEach { arr.put(it.toJson()) }
            }
            file.writeText(arr.toString())
        } catch (_: Throwable) {
        }
    }

    private fun loadFromDisk(expectedClearGeneration: Long) {
        val loadedLogs = mutableListOf<DiagnosticLogEntry>()
        try {
            listOfNotNull(rotatedLogFile, logFile).forEach { f ->
                if (f.exists()) {
                    f.forEachLine { line ->
                        if (line.isNotBlank()) {
                            runCatching {
                                DiagnosticLogEntry.fromJson(JSONObject(line))
                            }.getOrNull()?.let { loadedLogs.add(it) }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }

        val loadedCrashes = mutableListOf<CrashReport>()
        try {
            val cf = crashFile
            if (cf != null && cf.exists()) {
                val raw = cf.readText()
                if (raw.isNotBlank()) {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { CrashReport.fromJson(it) }?.let { loadedCrashes.add(it) }
                    }
                }
            }
        } catch (_: Throwable) {
        }

        synchronized(lock) {
            if (clearGeneration != expectedClearGeneration) return
            val existingNewLogs = inMemoryLogs.toList()
            val combinedLogs = (loadedLogs + existingNewLogs).takeLast(MAX_IN_MEMORY_LOGS)
            inMemoryLogs.clear()
            combinedLogs.forEach { inMemoryLogs.addLast(it) }
            val maxId = (combinedLogs.maxOfOrNull { it.id } ?: 0L)
            idGenerator.set(maxOf(idGenerator.get(), maxId + 1L))

            val existingNewCrashes = crashReportsList.toList()
            val mergedCrashes = (existingNewCrashes + loadedCrashes)
                .distinctBy { it.id }
                .take(MAX_CRASH_REPORTS)
            crashReportsList.clear()
            crashReportsList.addAll(mergedCrashes)
            _logs.value = inMemoryLogs.toList().asReversed()
            _crashReports.value = crashReportsList.toList()
        }
    }
}
