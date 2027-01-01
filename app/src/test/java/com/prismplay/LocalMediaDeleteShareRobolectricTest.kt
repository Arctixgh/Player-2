package com.prismplay

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.model.MediaItemModel
import com.prismplay.ui.screens.DeleteMediaConfirmationDialog
import com.prismplay.ui.screens.VideoLibraryScreen
import com.prismplay.ui.screens.buildDeleteDialogTitle
import com.prismplay.ui.screens.buildShareMediaIntent
import com.prismplay.ui.screens.deleteLocalMediaItemsDirect
import com.prismplay.ui.screens.isMediaStoreMediaUri
import com.prismplay.ui.screens.resolveShareMimeType
import com.prismplay.ui.screens.supportsMediaStoreTrash
import com.prismplay.ui.theme.ApexPlayerTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class LocalMediaDeleteShareRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val videoOne = MediaItemModel(
        uri = "content://media/external/video/media/101",
        title = "Sunset Timelapse",
        durationMs = 120_000L,
        sizeBytes = 40L * 1024L * 1024L,
        folderName = "Camera",
        format = "MP4",
        isAudio = false
    )

    private val audioOne = MediaItemModel(
        uri = "content://media/external/audio/media/202",
        title = "LoFi Session",
        durationMs = 180_000L,
        sizeBytes = 8L * 1024L * 1024L,
        folderName = "Music",
        format = "MP3",
        isAudio = true
    )

    @Test
    fun `resolveShareMimeType distinguishes video audio and mixed selections`() {
        assertEquals("video/*", resolveShareMimeType(listOf(videoOne)))
        assertEquals("audio/*", resolveShareMimeType(listOf(audioOne)))
        assertEquals("*/*", resolveShareMimeType(listOf(videoOne, audioOne)))
        assertEquals("*/*", resolveShareMimeType(emptyList()))
    }

    @Test
    fun `buildShareMediaIntent creates ACTION_SEND for single and ACTION_SEND_MULTIPLE for batch`() {
        val singleIntent = buildShareMediaIntent(listOf(videoOne))
        assertNotNull(singleIntent)
        assertEquals(Intent.ACTION_SEND, singleIntent!!.action)
        assertEquals("video/*", singleIntent.type)
        assertTrue((singleIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertEquals(1, singleIntent.clipData?.itemCount)

        val multiIntent = buildShareMediaIntent(listOf(videoOne, audioOne))
        assertNotNull(multiIntent)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, multiIntent!!.action)
        assertEquals("*/*", multiIntent.type)
        assertTrue((multiIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertEquals(2, multiIntent.clipData?.itemCount)
    }

    @Test
    fun `isMediaStoreMediaUri detects only MediaStore content uris`() {
        assertTrue(isMediaStoreMediaUri(Uri.parse("content://media/external/video/media/1")))
        assertTrue(isMediaStoreMediaUri(Uri.parse("content://media/external/audio/media/2")))
        assertFalse(isMediaStoreMediaUri(Uri.parse("file:///sdcard/Movies/test.mp4")))
        assertFalse(isMediaStoreMediaUri(Uri.parse("https://example.com/video.mp4")))
    }

    @Test
    fun `deleteLocalMediaItemsDirect deletes local file uri safely`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File.createTempFile("prism_delete_test", ".mp4", context.cacheDir)
        tempFile.writeText("sample")
        val item = MediaItemModel(
            uri = Uri.fromFile(tempFile).toString(),
            title = tempFile.name,
            isAudio = false
        )

        val result = deleteLocalMediaItemsDirect(context, listOf(item))
        assertEquals(1, result.deletedItems.size)
        assertTrue(result.failedItems.isEmpty())
        assertFalse(tempFile.exists())
    }

    @Test
    fun `multi-select mode activates on long-press toggles all and clears cleanly`() {
        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = listOf(videoOne),
                    audioItems = listOf(audioOne),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onPlayVideo = { _, _, _, _ -> },
                    onToggleFavorite = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylist = {},
                    onRefresh = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_grid_item_0").performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_selection_bar").assertIsDisplayed()
        composeRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("library_selection_share").assertIsDisplayed()
        composeRule.onNodeWithTag("library_selection_delete").assertIsDisplayed()

        // Tap Select All
        composeRule.onNodeWithTag("library_selection_select_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()

        // Tap Close to exit selection mode
        composeRule.onNodeWithTag("library_selection_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_selection_bar").assertDoesNotExist()
    }

    @Test
    fun `overflow menu exposes Share Select and Delete and confirms non-MediaStore delete`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File.createTempFile("prism_ui_delete", ".mp3", context.cacheDir)
        tempFile.writeText("audio-bytes")
        val fileItem = MediaItemModel(
            uri = Uri.fromFile(tempFile).toString(),
            title = "Voice Memo",
            sizeBytes = 1024L * 1024L,
            format = "MP3",
            isAudio = true
        )
        var deletedUris: Set<String> = emptySet()

        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = emptyList(),
                    audioItems = listOf(fileItem),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onPlayVideo = { _, _, _, _ -> },
                    onToggleFavorite = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylist = {},
                    onRefresh = {},
                    onMediaDeleted = { deletedUris = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("More options for Voice Memo", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Share").assertIsDisplayed()
        composeRule.onNodeWithText("Select").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertIsDisplayed()

        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        val dialogBounds = composeRule
            .onNodeWithTag("library_delete_confirm_dialog", useUnmergedTree = true)
            .assertExists()
            .getUnclippedBoundsInRoot()
        assertTrue(dialogBounds.width > 0.dp && dialogBounds.height > 0.dp)

        composeRule.onNodeWithTag("library_delete_confirm_button", useUnmergedTree = true).performClick()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            deletedUris.isNotEmpty()
        }
        assertEquals(setOf(fileItem.uri), deletedUris)
        assertFalse(tempFile.exists())
    }

    @Test
    fun `buildDeleteDialogTitle produces clear labels for video audio and mixed selections`() {
        assertEquals("Delete Video?", buildDeleteDialogTitle(listOf(videoOne)))
        assertEquals("Delete Audio?", buildDeleteDialogTitle(listOf(audioOne)))
        assertEquals("Delete 2 Videos?", buildDeleteDialogTitle(listOf(videoOne, videoOne.copy(uri = "content://media/external/video/media/102"))))
        assertEquals("Delete 2 Audio Files?", buildDeleteDialogTitle(listOf(audioOne, audioOne.copy(uri = "content://media/external/audio/media/203"))))
        assertEquals("Delete 2 Items?", buildDeleteDialogTitle(listOf(videoOne, audioOne)))
    }

    @Test
    fun `supportsMediaStoreTrash requires API 30+ and all MediaStore uris`() {
        val fileItem = videoOne.copy(uri = "file:///sdcard/Movies/clip.mp4")
        assertTrue(supportsMediaStoreTrash(listOf(videoOne, audioOne), sdkInt = 30))
        assertFalse(supportsMediaStoreTrash(listOf(videoOne), sdkInt = 29))
        assertFalse(supportsMediaStoreTrash(listOf(videoOne, fileItem), sdkInt = 34))
        assertFalse(supportsMediaStoreTrash(emptyList(), sdkInt = 34))
    }

    @Test
    fun `DeleteMediaConfirmationDialog offers Move to Trash and Delete Forever for MediaStore items`() {
        var trashClicked = false
        var deleteClicked = false
        composeRule.setContent {
            ApexPlayerTheme {
                DeleteMediaConfirmationDialog(
                    items = listOf(videoOne),
                    supportsTrash = true,
                    onMoveToTrash = { trashClicked = true },
                    onConfirm = { deleteClicked = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Delete Video?", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("library_delete_trash_button", useUnmergedTree = true).performClick()
        assertTrue(trashClicked)
        assertFalse(deleteClicked)

        composeRule.onNodeWithTag("library_delete_confirm_button", useUnmergedTree = true).performClick()
        assertTrue(deleteClicked)
    }
}
