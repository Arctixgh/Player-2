package com.prismplay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.PrismTheme

data class GestureTipItem(
    val title: String,
    val gesture: String,
    val description: String,
    val testTag: String
)

@Composable
fun GestureTutorialWalkthroughScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val colors = PrismTheme.colors
    val tips = listOf(
        GestureTipItem(
            title = "Double-Tap Seek",
            gesture = "Double tap left or right screen edge",
            description = "Instantly skips backward or forward by 10 seconds without breaking immersion.",
            testTag = "tip_double_tap"
        ),
        GestureTipItem(
            title = "Brightness & Volume Slides",
            gesture = "Vertical drag on left or right edge",
            description = "Slide up/down on the left side for screen brightness, or right side for media volume + 200% boost.",
            testTag = "tip_edge_slides"
        ),
        GestureTipItem(
            title = "2x Speed Hold & Lock",
            gesture = "Hold center & downward swipe",
            description = "Press and hold center screen or swipe down to lock playback at 2x speed; swipe up to restore.",
            testTag = "tip_speed_hold"
        ),
        GestureTipItem(
            title = "Swipeable Tab Navigation",
            gesture = "Horizontal edge-to-edge swipe",
            description = "Effortlessly swipe horizontally between Home, Library, Online, and IPTV tabs with spring physics.",
            testTag = "tip_swipe_tabs"
        ),
        GestureTipItem(
            title = "In-App Floating PiP",
            gesture = "Drag to snap to screen corners",
            description = "Float video anywhere on screen, corner-snap automatically, resize, or open queue hub.",
            testTag = "tip_floating_pip"
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("gesture_tutorial_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PrismTopBar(
                    title = "Interactive Gesture Guide",
                    subtitle = "Master all touch shortcuts, slides, and navigation controls",
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack,
                            modifier = Modifier.testTag("gesture_tutorial_back_button")
                        )
                    }
                )
            }

            // Overview Banner
            item {
                PrismCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    containerColor = colors.accentSoft,
                    borderColor = colors.accent.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pro Masterclass Tips",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Designed for seamless one-handed portrait and immersive landscape playback.",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        PrismBadge(text = "GUIDE")
                    }
                }
            }

            // Tip Cards
            tips.forEach { tip ->
                item(key = tip.testTag) {
                    PrismCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(tip.testTag),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tip.title,
                                    color = colors.textPrimary,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = tip.gesture,
                                    color = colors.accent,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(
                                    text = tip.description,
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
