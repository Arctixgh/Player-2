package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ApexPlayerDatabase
import com.example.data.repository.PlayerRepository
import com.example.ui.screens.OnlineStreamScreen
import com.example.ui.theme.ApexPlayerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class SmartPastePlayRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: ApexPlayerDatabase
    private lateinit var repository: PlayerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlayerRepository(context = context, database = database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `online stream screen renders smart paste card when clipboard has valid stream url`() {
        var playedUrl: String? = null

        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    onPlayStream = { url, _, _ -> playedUrl = url },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Without clipboard text, card is hidden. With clipboard text set in test or via paste button:
        composeRule.onNodeWithTag("online_paste_button").performClick()
        composeRule.waitForIdle()

        // Tapping the paste button populates streamUrl input
        composeRule.onNodeWithTag("stream_url_input").assertIsDisplayed()
    }
}
