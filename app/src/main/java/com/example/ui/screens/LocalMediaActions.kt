package com.example.ui.screens

import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.Toast
import com.example.data.model.MediaItemModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal data class LocalMediaDeleteResult(
    val deletedItems: List<MediaItemModel>,
    val failedItems: List<MediaItemModel>,
    val recoverableExceptions: List<Pair<MediaItemModel, RecoverableSecurityException>> = emptyList()
)

internal fun isMediaStoreMediaUri(uri: Uri): Boolean {
    if (!uri.scheme.equals("content", ignoreCase = true)) return false
    val authority = uri.authority ?: return false
    return authority.equals(MediaStore.AUTHORITY, ignoreCase = true) ||
        authority.endsWith(".media", ignoreCase = true)
}

internal fun resolveShareMimeType(items: List<MediaItemModel>): String {
    if (items.isEmpty()) return "*/*"
    val hasAudio = items.any { it.isAudio }
    val hasVideo = items.any { !it.isAudio }
    return when {
        hasVideo && !hasAudio -> "video/*"
        hasAudio && !hasVideo -> "audio/*"
        else -> "*/*"
    }
}

internal fun formatSelectionSizeSummary(items: List<MediaItemModel>): String {
    val totalBytes = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    return formatLibraryFileSize(totalBytes)
}

internal fun buildShareMediaIntent(items: List<MediaItemModel>): Intent? {
    val validPairs = items.mapNotNull { item ->
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return@mapNotNull null
        item to uri
    }
    if (validPairs.isEmpty()) return null

    val mimeType = resolveShareMimeType(validPairs.map { it.first })
    val intent = if (validPairs.size == 1) {
        val (item, uri) = validPairs.first()
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, item.title)
            clipData = ClipData.newRawUri(item.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else {
        val uriList = ArrayList(validPairs.map { it.second })
        val clip = ClipData.newRawUri(validPairs.first().first.title, validPairs.first().second).apply {
            validPairs.drop(1).forEach { (item, uri) ->
                addItem(ClipData.Item(uri))
            }
        }
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uriList)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    return intent
}

internal fun launchShareMediaChooser(context: Context, items: List<MediaItemModel>): Boolean {
    val shareIntent = buildShareMediaIntent(items) ?: return false
    val chooserTitle = if (items.size == 1) {
        "Share ${items.first().title}"
    } else {
        "Share ${items.size} media files"
    }
    return try {
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to share these files", Toast.LENGTH_SHORT).show()
        false
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to share selected media", Toast.LENGTH_SHORT).show()
        false
    }
}

internal suspend fun deleteLocalMediaItemsDirect(
    context: Context,
    items: List<MediaItemModel>
): LocalMediaDeleteResult = withContext(Dispatchers.IO) {
    val deleted = mutableListOf<MediaItemModel>()
    val failed = mutableListOf<MediaItemModel>()
    val recoverable = mutableListOf<Pair<MediaItemModel, RecoverableSecurityException>>()
    val resolver = context.contentResolver

    items.forEach { item ->
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull()
        if (uri == null) {
            failed += item
            return@forEach
        }
        try {
            val removed = when {
                uri.scheme.equals("file", ignoreCase = true) -> {
                    val path = uri.path
                    if (!path.isNullOrBlank()) File(path).delete() else false
                }
                DocumentsContract.isDocumentUri(context, uri) -> {
                    runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
                }
                else -> {
                    resolver.delete(uri, null, null) > 0
                }
            }
            if (removed) deleted += item else failed += item
        } catch (securityEx: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && securityEx is RecoverableSecurityException) {
                recoverable += item to securityEx
            } else {
                failed += item
            }
        } catch (_: Exception) {
            failed += item
        }
    }

    LocalMediaDeleteResult(
        deletedItems = deleted,
        failedItems = failed,
        recoverableExceptions = recoverable
    )
}
