package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h4000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrismTopBarAuditRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private data class TopBarSpec(
        val screen: String,
        val title: String,
        val subtitle: String? = null,
        val hasBack: Boolean = true,
        val outerHorizontalPadding: Dp = 0.dp,
        val barHorizontalPadding: Dp = 16.dp,
        val titleStyle: @Composable () -> TextStyle = { MaterialTheme.typography.headlineMedium },
        val titleMaxLines: Int = 1,
        val subtitleMaxLines: Int = 1,
        val actions: @Composable RowScope.() -> Unit = {}
    )

    private fun allTopBarSpecs(): List<TopBarSpec> = listOf(
        TopBarSpec(
            screen = "FaqScreen",
            title = "Frequently Asked Questions",
            subtitle = "Find answers, explore features and solve common problems.",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "PlayerCustomizationCenter",
            title = "Player Customization",
            subtitle = "HUD controls, gestures, screen lock, video, audio & playback",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "GestureTutorialWalkthroughScreen",
            title = "Interactive Gesture Guide",
            subtitle = "Master all touch shortcuts, slides, and navigation controls",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "VideoLibraryScreen",
            title = "Library",
            subtitle = "128 videos • 42 audio",
            hasBack = false,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 3,
            actions = {
                PrismIconButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                    contentDescription = "Open Media Vault",
                    onClick = {}
                )
                PrismIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Rescan library",
                    onClick = {}
                )
                PrismIconButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_sort),
                    contentDescription = "Sort media",
                    onClick = {}
                )
                PrismIconButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                    contentDescription = "Open file from storage",
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "PlaylistsScreen_Vault_WithBack",
            title = "Media Vault",
            subtitle = "12 playlists • 34 favorites • 18 bookmarks",
            hasBack = true,
            subtitleMaxLines = 2,
            actions = {
                PrismIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Create playlist",
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "PlaylistsScreen_Detail",
            title = "Weekend Roadtrip Favorites",
            subtitle = "24 items",
            hasBack = true,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            actions = {
                PrismIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add media to playlist",
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "SettingsScreen_HUB",
            title = "Settings",
            subtitle = "Appearance, player & device setup",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp
        ),
        TopBarSpec(
            screen = "SettingsScreen_APPEARANCE_NAV",
            title = "Navigation Bar & Tabs",
            subtitle = "Bar style, swappable screen motion & tab sequence",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "SettingsScreen_CASTING",
            title = "TV Casting",
            subtitle = "Chromecast, DLNA / UPnP & local media server",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "SettingsScreen_BACKUP_DIAGNOSTICS",
            title = "Backup & Diagnostics",
            subtitle = "Settings JSON, IPTV M3U links & logs",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "SettingsScreen_UPDATES",
            title = "Software Updates",
            subtitle = "Release channel, downloads & alerts",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "ColorThemeScreen",
            title = "Color Theme",
            subtitle = "Midnight Prism · Glassmorphism",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            actions = {
                PrismIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Reset theme and visual style to default",
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "DiscoverScreen",
            title = "Discover",
            subtitle = "142 media items · 38 live channels",
            hasBack = false,
            actions = {
                PrismButton(
                    text = "Shuffle",
                    onClick = {},
                    style = PrismButtonStyle.TONAL,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        ),
        TopBarSpec(
            screen = "DiagnosticsScreen",
            title = "Diagnostics",
            subtitle = "240 logs • 3 crashes",
            hasBack = true,
            actions = {
                PrismIconButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_delete_sweep),
                    contentDescription = "Clear logs",
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "NavBarStyleScreen",
            title = "Navigation Bar Style",
            subtitle = "Floating Pill · Compact",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "CustomThemeBuilderScreen",
            title = "Theme Studio & Builder",
            subtitle = "Dynamic live color preview & swipe navigation tuning",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "SubtitleSettings_Main",
            title = "Main Player Subtitles",
            subtitle = "Plus Jakarta Sans · 18sp · SemiBold",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            actions = {
                PrismChip(
                    label = "Reset",
                    selected = false,
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "SubtitleSettings_PiP",
            title = "PiP Subtitles",
            subtitle = "Plus Jakarta Sans · 14sp · Medium",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            actions = {
                PrismChip(
                    label = "Reset",
                    selected = false,
                    onClick = {}
                )
            }
        ),
        TopBarSpec(
            screen = "CloudSyncHubScreen",
            title = "Local Backup & Restore",
            subtitle = "Export or import settings and IPTV links on this device",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            titleStyle = { MaterialTheme.typography.titleLarge },
            titleMaxLines = 2,
            subtitleMaxLines = 2
        ),
        TopBarSpec(
            screen = "OnlineStreamScreen",
            title = "Network Stream",
            subtitle = "HLS, DASH, RTSP & direct video URLs",
            hasBack = false
        ),
        TopBarSpec(
            screen = "AboutScreen",
            title = "About",
            outerHorizontalPadding = 16.dp,
            barHorizontalPadding = 0.dp,
            actions = {
                PrismBadge(text = "v${BuildConfig.VERSION_NAME}")
            }
        )
    )

    private fun collectAllDescendants(node: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(node)
        node.children.forEach { collectAllDescendants(it, out) }
    }

    @Test
    fun `audit all PrismTopBar titles and subtitles across phone widths 320 to 412dp`() {
        val widths = listOf(320, 360, 393, 412)
        val specs = allTopBarSpecs()
        val failures = mutableListOf<String>()

        val activeIdxState = androidx.compose.runtime.mutableIntStateOf(0)
        val activeWidthState = androidx.compose.runtime.mutableIntStateOf(widths.first())

        composeRule.setContent {
            ApexPlayerTheme(colorTheme = PrismColorTheme.PrismPlayBrand) {
                val idx = activeIdxState.intValue
                val w = activeWidthState.intValue
                val spec = specs[idx]
                Box(
                    modifier = Modifier
                        .width(w.dp)
                        .testTag("active_bar")
                ) {
                    PrismTopBar(
                        title = spec.title,
                        subtitle = spec.subtitle,
                        applyStatusBarPadding = false,
                        horizontalPadding = spec.barHorizontalPadding + spec.outerHorizontalPadding,
                        titleStyle = spec.titleStyle(),
                        titleMaxLines = spec.titleMaxLines,
                        subtitleMaxLines = spec.subtitleMaxLines,
                        leading = if (spec.hasBack) {
                            {
                                PrismIconButton(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    onClick = {}
                                )
                            }
                        } else null,
                        actions = spec.actions
                    )
                }
            }
        }

        specs.forEachIndexed { idx, spec ->
            widths.forEach { w ->
                composeRule.runOnIdle {
                    activeIdxState.intValue = idx
                    activeWidthState.intValue = w
                }
                composeRule.waitForIdle()
                val root = composeRule.onNodeWithTag("active_bar", useUnmergedTree = true)
                    .fetchSemanticsNode()
                val rootBounds = root.boundsInRoot
                val allNodes = mutableListOf<SemanticsNode>()
                collectAllDescendants(root, allNodes)
                val titleAndSubNodes = mutableListOf<SemanticsNode>()
                allNodes.forEach { node ->
                    val text = node.config.getOrNull(SemanticsProperties.Text)
                        ?.joinToString("") { it.text }
                    if (text == spec.title || (spec.subtitle != null && text == spec.subtitle)) {
                        titleAndSubNodes.add(node)
                        val action = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
                        val list = mutableListOf<TextLayoutResult>()
                        action?.invoke(list)
                        val layout = list.firstOrNull()
                        if (layout != null) {
                            val lastLine = layout.lineCount - 1
                            val ellipsized = (0..lastLine).any { layout.isLineEllipsized(it) }
                            val truncated = layout.getLineEnd(lastLine) < layout.layoutInput.text.length ||
                                layout.multiParagraph.didExceedMaxLines ||
                                ellipsized
                            if (truncated) {
                                val kind = if (text == spec.title) "TITLE" else "SUB"
                                failures.add("${spec.screen} @${w}dp [$kind] lines=${layout.lineCount} maxW=${layout.layoutInput.constraints.maxWidth} maxIntrinsic=${layout.multiParagraph.maxIntrinsicWidth} ellip=$ellipsized")
                            }
                        }
                    }
                }
                // Check clickable controls (leading + trailing actions) stay within root bounds
                // and do not overlap title/subtitle text nodes.
                val clickNodes = allNodes.filter {
                    it.config.getOrNull(SemanticsActions.OnClick) != null &&
                        it.config.getOrNull(SemanticsProperties.ContentDescription) != listOf("Back")
                }
                clickNodes.forEach { actionNode ->
                    val ab = actionNode.boundsInRoot
                    val label = actionNode.config.getOrNull(SemanticsProperties.ContentDescription)
                        ?.joinToString(",")
                        ?: actionNode.config.getOrNull(SemanticsProperties.Text)
                            ?.joinToString(",") { it.text }
                        ?: "action"
                    if (ab.width <= 0f || ab.height <= 0f) {
                        failures.add("${spec.screen} @${w}dp [ACTION:$label] collapsed bounds=$ab")
                    } else if (ab.right > rootBounds.right + 1f || ab.left < rootBounds.left - 1f) {
                        failures.add("${spec.screen} @${w}dp [ACTION:$label] pushed out bounds=$ab root=$rootBounds")
                    }
                    titleAndSubNodes.forEach { tn ->
                        val tb = tn.boundsInRoot
                        val overlaps = tb.left < ab.right - 0.5f &&
                            tb.right > ab.left + 0.5f &&
                            tb.top < ab.bottom - 0.5f &&
                            tb.bottom > ab.top + 0.5f
                        if (overlaps) {
                            failures.add("${spec.screen} @${w}dp [OVERLAP:$label] text=$tb action=$ab")
                        }
                    }
                }
            }
        }

        assertTrue(
            "Found ${failures.size} top-bar layout issues:\n${failures.joinToString("\n")}",
            failures.isEmpty()
        )
    }
}
