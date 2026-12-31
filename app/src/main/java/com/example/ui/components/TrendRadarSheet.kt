package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.MultiAgentOrchestrator
import com.example.data.TrendFormat
import com.example.data.TrendPlatform
import com.example.data.TrendRadarState
import com.example.data.TrendingVideoItem
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.FacebookPrimary
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.ResearchPrimary
import com.example.ui.theme.StudioDeep
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.YouTubePrimary

private enum class PlatformFilter(val label: String) {
    ALL("All"),
    YOUTUBE("YouTube"),
    FACEBOOK("Facebook")
}

private enum class FormatFilter(val label: String) {
    ALL("All"),
    SHORT("Shorts / Reels"),
    LONG("Long")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrendRadarSheet(
    trends: List<TrendingVideoItem>,
    lastUpdatedMs: Long,
    lastNiche: String,
    isGrounded: Boolean,
    radarState: TrendRadarState,
    onRefreshLive: (String) -> Unit,
    onAddCustom: (String) -> Unit,
    onRemoveTrend: (String) -> Unit,
    onSaveTrend: (TrendingVideoItem) -> Unit,
    onDiscussTrend: (TrendingVideoItem) -> Unit,
    onDiscussTopTrends: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nicheQuery by remember(lastNiche) { mutableStateOf(lastNiche) }
    var customInput by remember { mutableStateOf("") }
    var showAddBox by remember { mutableStateOf(false) }
    var platformFilter by remember { mutableStateOf(PlatformFilter.ALL) }
    var formatFilter by remember { mutableStateOf(FormatFilter.ALL) }

    val isLoading = radarState is TrendRadarState.Loading
    val errorMsg = (radarState as? TrendRadarState.Error)?.message

    val filtered = remember(trends, platformFilter, formatFilter) {
        trends.filter { item ->
            val platformMatch = when (platformFilter) {
                PlatformFilter.ALL -> true
                PlatformFilter.YOUTUBE -> item.platform == TrendPlatform.YOUTUBE
                PlatformFilter.FACEBOOK -> item.platform == TrendPlatform.FACEBOOK
            }
            val formatMatch = when (formatFilter) {
                FormatFilter.ALL -> true
                FormatFilter.SHORT -> item.format == TrendFormat.SHORT
                FormatFilter.LONG -> item.format == TrendFormat.LONG
            }
            platformMatch && formatMatch
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioDeep,
        contentColor = TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(StudioGlassBorder)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "🔥 Trend Radar • Riya",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        if (trends.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = if (isGrounded) LiveGreen.copy(alpha = 0.2f) else ResearchPrimary.copy(alpha = 0.2f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isGrounded) LiveGreen.copy(alpha = 0.65f) else ResearchPrimary.copy(alpha = 0.65f)
                                )
                            ) {
                                Text(
                                    text = if (isGrounded) "LIVE WEB" else "${trends.size} SYNCED",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isGrounded) LiveGreen else ResearchPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (lastUpdatedMs > 0L) {
                            "Connected to Riya — Research & Idea Agent • ${formatRelativeAge(lastUpdatedMs)}"
                        } else {
                            "Sync viral YouTube & Facebook Shorts/Long videos for Riya"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showAddBox = !showAddBox },
                    modifier = Modifier.testTag("trend_toggle_add_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddLink,
                        contentDescription = "Add trending video link or topic",
                        tint = if (showAddBox) ResearchPrimary else TextSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("trend_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Trend Radar",
                        tint = TextSecondary
                    )
                }
            }

            // Niche input + Sync Live Trends button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nicheQuery,
                    onValueChange = { nicheQuery = it },
                    placeholder = {
                        Text(
                            "Niche (e.g. Tech, Comedy, Vlog) or blank",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ResearchPrimary,
                        unfocusedBorderColor = StudioGlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = ResearchPrimary,
                        focusedContainerColor = StudioGlass,
                        unfocusedContainerColor = StudioGlass
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trend_niche_input")
                )
                Button(
                    onClick = { onRefreshLive(nicheQuery) },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ResearchPrimary,
                        contentColor = StudioVoid
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    modifier = Modifier.testTag("trend_refresh_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = StudioVoid,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Sync live trends",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isLoading) "Sync…" else "Sync",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Optional expandable "Add trending link / topic" box
            AnimatedVisibility(visible = showAddBox) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioGlass,
                    border = BorderStroke(1.dp, ResearchPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Paste a viral YouTube/Facebook link or video title for Riya:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customInput,
                                onValueChange = { customInput = it },
                                placeholder = {
                                    Text(
                                        "https://youtube.com/shorts/... or viral topic",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        maxLines = 1
                                    )
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ResearchPrimary,
                                    unfocusedBorderColor = StudioGlassBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    cursorColor = ResearchPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trend_custom_input")
                            )
                            Button(
                                onClick = {
                                    val value = customInput
                                    customInput = ""
                                    onAddCustom(value)
                                },
                                enabled = customInput.isNotBlank() && !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LiveGreen,
                                    contentColor = StudioVoid
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("trend_add_custom_button")
                            ) {
                                Text("Add", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Error banner if grounding/sync failed
            AnimatedVisibility(visible = errorMsg != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EndCallRed.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, EndCallRed.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearError) {
                            Text("OK", color = TextPrimary)
                        }
                    }
                }
            }

            // Filter chips row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PlatformFilter.entries.forEach { pf ->
                    FilterChip(
                        selected = platformFilter == pf,
                        onClick = { platformFilter = pf },
                        label = { Text(pf.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = when (pf) {
                                PlatformFilter.YOUTUBE -> YouTubePrimary.copy(alpha = 0.28f)
                                PlatformFilter.FACEBOOK -> FacebookPrimary.copy(alpha = 0.28f)
                                PlatformFilter.ALL -> ResearchPrimary.copy(alpha = 0.25f)
                            },
                            selectedLabelColor = TextPrimary,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = platformFilter == pf,
                            borderColor = StudioGlassBorder,
                            selectedBorderColor = when (pf) {
                                PlatformFilter.YOUTUBE -> YouTubePrimary
                                PlatformFilter.FACEBOOK -> FacebookPrimary
                                PlatformFilter.ALL -> ResearchPrimary
                            }
                        )
                    )
                }
                FormatFilter.entries.forEach { ff ->
                    FilterChip(
                        selected = formatFilter == ff,
                        onClick = { formatFilter = ff },
                        label = { Text(ff.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioGlass,
                            selectedLabelColor = TextPrimary,
                            labelColor = TextSecondary
                        )
                    )
                }
            }

            // Trending videos list
            if (filtered.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioGlass,
                    border = BorderStroke(1.dp, StudioGlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isLoading) "Searching live YouTube & Facebook trends…" else "No trends synced yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap Sync above to fetch trending Shorts/Reels & Long videos directly into Riya's memory, or tap the link icon to add any viral video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        TrendingVideoCard(
                            item = item,
                            onDiscuss = { onDiscussTrend(item) },
                            onSave = { onSaveTrend(item) },
                            onOpenSource = { url ->
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (_: Exception) {
                                    // Safe no-op if no browser available
                                }
                            },
                            onDelete = { onRemoveTrend(item.id) }
                        )
                    }
                }

                // Primary CTA to discuss top synced trends step-by-step with Riya
                Button(
                    onClick = onDiscussTopTrends,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ResearchPrimary,
                        contentColor = StudioVoid
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("trend_discuss_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Discuss Top Trends with Riya",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendingVideoCard(
    item: TrendingVideoItem,
    onDiscuss: () -> Unit,
    onSave: () -> Unit,
    onOpenSource: (String) -> Unit,
    onDelete: () -> Unit
) {
    val platformColor = if (item.platform == TrendPlatform.YOUTUBE) YouTubePrimary else FacebookPrimary
    val isBengali = MultiAgentOrchestrator.containsBengali(item.title + item.whyViral + item.remakeIdea)
    val textFont = if (isBengali) BengaliFontFamily else MaterialTheme.typography.bodyMedium.fontFamily

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StudioGlass,
        border = BorderStroke(1.dp, StudioGlassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trend_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = platformColor.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, platformColor.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = item.platform.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = StudioVoid.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, StudioGlassBorder)
                ) {
                    Text(
                        text = if (item.format == TrendFormat.SHORT) {
                            if (item.platform == TrendPlatform.FACEBOOK) "REEL" else "SHORT"
                        } else {
                            "LONG"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (item.viewsSignal.isNotBlank()) {
                    Text(
                        text = item.viewsSignal,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = LiveGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (item.isLiveGrounded) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(LiveGreen)
                    )
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = textFont,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 19.sp
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.creatorOrChannel.isNotBlank()) {
                Text(
                    text = item.creatorOrChannel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ResearchPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.whyViral.isNotBlank()) {
                Text(
                    text = item.whyViral,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = textFont,
                        lineHeight = 16.sp
                    ),
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.hookAnalysis.isNotBlank()) {
                Text(
                    text = "0:03 Hook: ${item.hookAnalysis}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = textFont,
                        fontSize = 11.sp
                    ),
                    color = TextPrimary.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.remakeIdea.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ResearchPrimary.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "Idea: ${item.remakeIdea}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = textFont,
                            fontSize = 11.sp
                        ),
                        color = ResearchPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onDiscuss,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ResearchPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = "Discuss with Riya",
                        tint = ResearchPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Discuss w/ Riya",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = ResearchPrimary,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onSave) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Save trend to Production Pack",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (item.sourceUrl.isNotBlank()) {
                    IconButton(onClick = { onOpenSource(item.sourceUrl) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open source video",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove trend",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun formatRelativeAge(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}
