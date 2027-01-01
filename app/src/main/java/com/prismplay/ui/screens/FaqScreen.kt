package com.prismplay.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismplay.BuildConfig
import com.prismplay.R
import com.prismplay.diagnostics.DiagnosticsShareHelper
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismSpacing
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.updater.AppUpdateConfig

@Composable
fun FaqScreen(
    onBack: () -> Unit,
    categories: List<FaqCategory> = FaqContentRepository.categories,
    onShareDiagnostics: (() -> Unit)? = null,
    onOpenRepository: (() -> Unit)? = null
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var expandedIds by rememberSaveable { mutableStateOf(emptySet<String>()) }

    val filteredCategories = remember(categories, searchQuery) {
        FaqSearchEngine.filterCategories(categories, searchQuery)
    }
    val totalMatches = remember(filteredCategories) {
        FaqSearchEngine.countItems(filteredCategories)
    }

    val handleShareDiagnostics = onShareDiagnostics ?: {
        DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false)
    }
    val handleOpenRepository = onOpenRepository ?: {
        try {
            uriHandler.openUri(AppUpdateConfig.REPO_URL)
        } catch (_: Throwable) {
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("faq_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("faq_list"),
            contentPadding = PaddingValues(
                start = PrismSpacing.Space4,
                end = PrismSpacing.Space4,
                top = PrismSpacing.Space1,
                bottom = PrismSpacing.Space8
            ),
            verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space4)
        ) {
            item(key = "faq_header") {
                PrismTopBar(
                    title = "Frequently Asked Questions",
                    subtitle = "Find answers, explore features and solve common problems.",
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    modifier = Modifier.testTag("faq_header"),
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Settings",
                            onClick = onBack,
                            modifier = Modifier.testTag("faq_back_button")
                        )
                    }
                )
            }

            item(key = "faq_search") {
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)) {
                    PrismSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search questions and answers",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("faq_search_input")
                    )
                    if (searchQuery.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PrismSpacing.Space1),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when (totalMatches) {
                                    0 -> "No matching questions"
                                    1 -> "1 matching question"
                                    else -> "$totalMatches matching questions"
                                },
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("faq_search_count")
                            )
                            Text(
                                text = "Clear",
                                color = colors.accent,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { searchQuery = "" }
                                    .padding(horizontal = PrismSpacing.Space2, vertical = PrismSpacing.Space1)
                                    .testTag("faq_search_clear_action")
                            )
                        }
                    }
                }
            }

            if (filteredCategories.isEmpty()) {
                item(key = "faq_empty") {
                    PrismEmptyState(
                        icon = Icons.Default.Search,
                        title = "No matching answers",
                        description = "Try a shorter keyword like \"HLS\", \"M3U\", \"PiP\", \"headers\", or \"theme\".",
                        actionLabel = "Clear Search",
                        onActionClick = { searchQuery = "" },
                        modifier = Modifier.testTag("faq_empty_state")
                    )
                }
            } else {
                filteredCategories.forEach { category ->
                    item(key = "faq_cat_${category.id.name}") {
                        FaqCategorySection(
                            category = category,
                            expandedIds = expandedIds,
                            reducedMotion = reducedMotion,
                            onToggleItem = { itemId ->
                                expandedIds = if (itemId in expandedIds) {
                                    expandedIds - itemId
                                } else {
                                    expandedIds + itemId
                                }
                            },
                            onOpenLink = { url ->
                                try {
                                    uriHandler.openUri(url)
                                } catch (_: Throwable) {
                                }
                            }
                        )
                    }
                }
            }

            item(key = "faq_support_footer") {
                FaqSupportCard(
                    onShareDiagnostics = handleShareDiagnostics,
                    onOpenRepository = handleOpenRepository
                )
            }
        }
    }
}

@Composable
private fun FaqCategorySection(
    category: FaqCategory,
    expandedIds: Set<String>,
    reducedMotion: Boolean,
    onToggleItem: (String) -> Unit,
    onOpenLink: (String) -> Unit
) {
    val colors = PrismTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("faq_category_${category.id.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PrismSpacing.Space1)
                .semantics { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
        ) {
            Icon(
                imageVector = faqCategoryIcon(category.id),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.id.title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = category.subtitle,
                    color = colors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            containerColor = colors.surface,
            borderColor = colors.borderSubtle
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                category.items.forEachIndexed { index, item ->
                    val isExpanded = item.id in expandedIds
                    FaqAccordionRow(
                        item = item,
                        expanded = isExpanded,
                        reducedMotion = reducedMotion,
                        onToggle = { onToggleItem(item.id) },
                        onOpenLink = onOpenLink
                    )
                    if (index < category.items.lastIndex) {
                        PrismDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun FaqAccordionRow(
    item: FaqItem,
    expanded: Boolean,
    reducedMotion: Boolean,
    onToggle: () -> Unit,
    onOpenLink: (String) -> Unit
) {
    val colors = PrismTheme.colors
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
        ),
        label = "faq_chevron_${item.id}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("faq_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }
                .padding(horizontal = PrismSpacing.Space4, vertical = PrismSpacing.Space3)
                .testTag("faq_question_${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space3)
        ) {
            Text(
                text = item.question,
                color = if (expanded) colors.accent else colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                contentDescription = if (expanded) "Collapse answer" else "Expand answer",
                tint = if (expanded) colors.accent else colors.textSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                tween(PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion))
            ) + fadeIn(
                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
            ),
            exit = shrinkVertically(
                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
            ) + fadeOut(
                tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceSubtle.copy(alpha = 0.65f))
                    .padding(
                        start = PrismSpacing.Space4,
                        end = PrismSpacing.Space4,
                        top = PrismSpacing.Space3,
                        bottom = PrismSpacing.Space4
                    )
                    .testTag("faq_answer_${item.id}"),
                verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
            ) {
                item.answerParagraphs.forEach { paragraph ->
                    Text(
                        text = paragraph,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Start
                    )
                }

                if (item.bullets.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = PrismSpacing.Space1, top = PrismSpacing.Space1),
                        verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space1)
                    ) {
                        item.bullets.forEach { bullet ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent)
                                )
                                Text(
                                    text = bullet,
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                val label = item.linkLabel
                val url = item.linkUrl
                if (!label.isNullOrBlank() && !url.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .padding(top = PrismSpacing.Space1)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) { onOpenLink(url) }
                            .padding(horizontal = PrismSpacing.Space2, vertical = PrismSpacing.Space1)
                            .testTag("faq_link_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space1)
                    ) {
                        Text(
                            text = label,
                            color = colors.accent,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                            contentDescription = "Open external link",
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FaqSupportCard(
    onShareDiagnostics: () -> Unit,
    onOpenRepository: () -> Unit
) {
    val colors = PrismTheme.colors

    PrismCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("faq_support_card"),
        shape = RoundedCornerShape(16.dp),
        containerColor = colors.surface,
        borderColor = colors.borderSubtle
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PrismSpacing.Space4),
            verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space3)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space3)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Still need help?",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Start
                    )
                    Text(
                        text = "Couldn't find the answer you're looking for? Share a diagnostic report or visit the project repository.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Start
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackVertically = maxWidth < 380.dp
                if (stackVertically) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
                    ) {
                        PrismButton(
                            text = "Share Diagnostics",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_description),
                            onClick = onShareDiagnostics,
                            style = PrismButtonStyle.TONAL,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("faq_share_diagnostics_button")
                        )
                        PrismButton(
                            text = "Open GitHub",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                            onClick = onOpenRepository,
                            style = PrismButtonStyle.OUTLINED,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("faq_open_github_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PrismSpacing.Space2)
                    ) {
                        PrismButton(
                            text = "Share Diagnostics",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_description),
                            onClick = onShareDiagnostics,
                            style = PrismButtonStyle.TONAL,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("faq_share_diagnostics_button")
                        )
                        PrismButton(
                            text = "Open GitHub",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_open_in_new),
                            onClick = onOpenRepository,
                            style = PrismButtonStyle.OUTLINED,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("faq_open_github_button")
                        )
                    }
                }
            }

            Text(
                text = "PrismPlay v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · No dedicated support email is configured in this app.",
                color = colors.textMuted,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                textAlign = TextAlign.Start
            )
        }
    }
}

@Composable
private fun faqCategoryIcon(categoryId: FaqCategoryId): ImageVector {
    val resId = when (categoryId) {
        FaqCategoryId.GETTING_STARTED -> R.drawable.ic_m_home_outlined
        FaqCategoryId.ONLINE_STREAMING -> R.drawable.ic_m_public_outlined
        FaqCategoryId.IPTV -> R.drawable.ic_m_live_tv_outlined
        FaqCategoryId.DISCOVER -> R.drawable.ic_m_explore_outlined
        FaqCategoryId.PLAYLISTS -> R.drawable.ic_m_playlist_play
        FaqCategoryId.PLAYER -> R.drawable.ic_m_videocam
        FaqCategoryId.APPEARANCE -> R.drawable.ic_m_palette
        FaqCategoryId.TROUBLESHOOTING -> R.drawable.ic_m_bug_report
        FaqCategoryId.PRIVACY_SECURITY -> R.drawable.ic_m_security
        FaqCategoryId.UPDATES_SUPPORT -> R.drawable.ic_m_system_update
    }
    return ImageVector.vectorResource(resId)
}
