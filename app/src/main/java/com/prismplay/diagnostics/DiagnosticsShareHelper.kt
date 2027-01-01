package com.prismplay.diagnostics

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider

object DiagnosticsShareHelper {

    fun writeDiagnosticToUri(context: Context, uri: Uri, useJson: Boolean): Boolean {
        return try {
            val content = if (useJson) {
                AppLogger.buildDiagnosticReportJson()
            } else {
                AppLogger.buildDiagnosticReportText()
            }
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: return false
            Toast.makeText(
                context,
                if (useJson) "Diagnostic JSON exported" else "Diagnostic TXT exported",
                Toast.LENGTH_SHORT
            ).show()
            true
        } catch (t: Throwable) {
            AppLogger.error(
                category = LogCategory.SYSTEM,
                component = "DiagnosticsExport",
                message = "Failed writing diagnostic report to URI",
                throwable = t
            )
            Toast.makeText(context, "Export failed: ${t.localizedMessage}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shareDiagnosticReport(context: Context, useJson: Boolean = false) {
        try {
            val outFile = AppLogger.writeExportFileToCache(context, useJson = useJson)
            val fileUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val mimeType = if (useJson) "application/json" else "text/plain"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_SUBJECT, "PrismPlay Diagnostic Report")
                putExtra(Intent.EXTRA_STREAM, fileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Diagnostic Report").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (t: Throwable) {
            // Text fallback if share target or FileProvider cannot attach stream
            try {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "PrismPlay Diagnostic Report")
                    putExtra(Intent.EXTRA_TEXT, AppLogger.buildDiagnosticReportText().take(48_000))
                }
                context.startActivity(
                    Intent.createChooser(fallback, "Share Diagnostic Report").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            } catch (_: Throwable) {
                Toast.makeText(
                    context,
                    "Unable to open share sheet: ${t.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
