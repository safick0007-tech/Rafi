package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.MultiAgentOrchestrator
import com.example.data.AgentRole
import com.example.data.ApiKeyEntry
import com.example.data.ArtifactCategory
import com.example.data.KeyStatus
import com.example.data.MeetingMode
import com.example.data.ProductionArtifactDoc
import com.example.data.ProjectDoc
import com.example.data.StudioSettings
import com.example.data.TargetLanguage
import com.example.data.ThumbnailGenState
import com.example.data.VerificationReport
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.EditorPrimary
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.FacebookPrimary
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.ScriptPrimary
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioGlassStrong
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThumbnailPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsSheet(
    projects: List<ProjectDoc>,
    selectedProjectId: String?,
    onSelect: (ProjectDoc) -> Unit,
    onCreate: (title: String, niche: String) -> Unit,
    onRename: (id: String, title: String, niche: String) -> Unit,
    onDelete: (id: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectDoc?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Projects", style = MaterialTheme.typography.headlineSmall)
                    Text("Saved locally on this device", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookPrimary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("create_project_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(projects, key = { it.id }) { project ->
                    val isSelected = project.id == selectedProjectId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) FacebookPrimary.copy(alpha = 0.16f) else StudioGlass,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) FacebookPrimary else StudioGlassBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(project)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Active project",
                                    tint = LiveGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = project.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (project.niche.isNotBlank()) {
                                    Text(
                                        text = project.niche,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FacebookPrimary
                                    )
                                }
                                if (project.summary.isNotBlank()) {
                                    Text(
                                        text = project.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { editingProject = project }) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Rename project",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (projects.size > 1) {
                                IconButton(onClick = { onDelete(project.id) }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete project",
                                        tint = EndCallRed.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        ProjectEditorDialog(
            dialogTitle = "New Video Project",
            initialTitle = "",
            initialNiche = "",
            onConfirm = { title, niche ->
                onCreate(title, niche)
                showCreateDialog = false
                onDismiss()
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    editingProject?.let { proj ->
        ProjectEditorDialog(
            dialogTitle = "Rename Project",
            initialTitle = proj.title,
            initialNiche = proj.niche,
            onConfirm = { title, niche ->
                onRename(proj.id, title, niche)
                editingProject = null
            },
            onDismiss = { editingProject = null }
        )
    }
}

@Composable
private fun ProjectEditorDialog(
    dialogTitle: String,
    initialTitle: String,
    initialNiche: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var niche by remember { mutableStateOf(initialNiche) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(dialogTitle, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text("Project Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = niche,
                    onValueChange = { niche = it.take(120) },
                    label = { Text("Niche / Topic (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.ifBlank { "Untitled Video" }, niche) },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookPrimary)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadAuditSheet(
    thumbnailGenState: ThumbnailGenState,
    onAuditThumbnail: (Uri, String) -> Unit,
    onAuditVideo: (Uri, String) -> Unit,
    onGenerateThumbnail: (String) -> Unit,
    onResetGenState: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var notes by remember { mutableStateOf("") }
    var genPrompt by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAuditThumbnail(uri, notes)
            onDismiss()
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAuditVideo(uri, notes)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Media Audit & Thumbnail Lab", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = StudioGlass,
                contentColor = TextPrimary,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Audit Media", maxLines = 1) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Create Thumbnail", maxLines = 1) }
                )
            }

            Spacer(Modifier.height(16.dp))

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(400) },
                    label = { Text("Notes for your crew (optional)") },
                    placeholder = { Text("e.g., Check 0:03 hook or Bangla text contrast") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ThumbnailPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ThumbnailPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_thumbnail_button")
                            .clickable {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = ThumbnailPrimary, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Thumbnail Check", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("CTR Score /10", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = EditorPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, EditorPrimary.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_video_button")
                            .clickable {
                                videoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = EditorPrimary, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("6-Agent Video Check", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Viral Score /100 + YT/FB", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = genPrompt,
                    onValueChange = { genPrompt = it.take(400) },
                    label = { Text("Thumbnail Concept Prompt") },
                    placeholder = { Text("Shocked creator looking at glowing smartphone hologram") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onGenerateThumbnail(genPrompt) },
                    enabled = genPrompt.isNotBlank() && thumbnailGenState !is ThumbnailGenState.Loading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ThumbnailPrimary, contentColor = Color(0xFF0B0D15)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_thumbnail_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Generate 16:9 Sample Thumbnail", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
                when (thumbnailGenState) {
                    is ThumbnailGenState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(StudioGlass),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = ThumbnailPrimary)
                                Spacer(Modifier.height(8.dp))
                                Text("Designing concept…", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                    is ThumbnailGenState.Success -> {
                        Image(
                            bitmap = thumbnailGenState.bitmap.asImageBitmap(),
                            contentDescription = "Generated sample thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onResetGenState, modifier = Modifier.fillMaxWidth()) {
                            Text("Generate Another Concept")
                        }
                    }
                    is ThumbnailGenState.Error -> {
                        Text(
                            text = thumbnailGenState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    is ThumbnailGenState.Idle -> Unit
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductionPackSheet(
    artifacts: List<ProductionArtifactDoc>,
    onDeleteArtifact: (String) -> Unit,
    onClearAllArtifacts: () -> Unit = {},
    onCopiedToast: () -> Unit,
    onGenerateMasterPack: () -> Unit = {},
    onOpenThumbnailStudio: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<ArtifactCategory?>(null) }
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showGuideExpanded by remember { mutableStateOf(true) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val filtered = remember(artifacts, selectedCategory) {
        if (selectedCategory == null) artifacts
        else artifacts.filter { it.category == selectedCategory?.wireValue }
    }
    val categoryCounts = remember(artifacts) {
        artifacts.groupingBy { it.category }.eachCount()
    }

    // Latest saved item per workflow slot for 1-tap copy
    val latestMasterPack = remember(artifacts) {
        artifacts.firstOrNull { it.category == ArtifactCategory.MASTER_PACK.wireValue }
    }
    val latestViralScore = remember(latestMasterPack, artifacts) {
        latestMasterPack?.score ?: artifacts.firstOrNull { it.score != null }?.score
    }
    val latestViralScoreLabel = remember(latestViralScore, latestMasterPack) {
        latestViralScore?.let { s ->
            if (s > 10) "Viral $s/100"
            else if (latestMasterPack != null) "Viral $s/10"
            else "CTR $s/10"
        }
    }
    val latestVideoPrompt = remember(artifacts, latestMasterPack) {
        artifacts.firstOrNull { it.category == ArtifactCategory.PROMPTS.wireValue } ?: latestMasterPack
    }
    val latestScript = remember(artifacts, latestMasterPack) {
        artifacts.firstOrNull { it.category == ArtifactCategory.SCRIPT.wireValue } ?: latestMasterPack
    }
    val latestThumbPrompt = remember(artifacts, latestMasterPack) {
        artifacts.firstOrNull { it.category == ArtifactCategory.THUMBNAIL_AUDIT.wireValue }
            ?: artifacts.firstOrNull {
                it.category == ArtifactCategory.PROMPTS.wireValue &&
                    (it.title.contains("thumb", ignoreCase = true) || it.content.contains("thumbnail", ignoreCase = true))
            }
            ?: latestMasterPack
    }
    val latestSeoOrFb = remember(artifacts, latestMasterPack) {
        artifacts.firstOrNull {
            it.category == ArtifactCategory.YOUTUBE_SEO.wireValue ||
                it.category == ArtifactCategory.FACEBOOK_PACK.wireValue
        } ?: latestMasterPack
    }
    val combinedMasterCopy = remember(
        latestMasterPack,
        latestVideoPrompt,
        latestScript,
        latestThumbPrompt,
        latestSeoOrFb
    ) {
        if (latestMasterPack != null) {
            "${latestMasterPack.title}\n\n${latestMasterPack.content}"
        } else {
            buildString {
                latestVideoPrompt?.let {
                    appendLine("=== [1] ALL-IN-ONE VIDEO PROMPT (Google Veo / Gemini — Video + Voice + BGM + SFX) ===")
                    appendLine(it.content.trim())
                    appendLine()
                }
                latestScript?.let {
                    appendLine("=== [2] FULL BANGLA SCRIPT & VOICEOVER (Optional Gemini Voiceover / ElevenLabs) ===")
                    appendLine(it.content.trim())
                    appendLine()
                }
                latestThumbPrompt?.let {
                    appendLine("=== [3] THUMBNAIL IMAGE PROMPT (Gemini Image / In-App Thumbnail Studio) ===")
                    appendLine(it.content.trim())
                    appendLine()
                }
                latestSeoOrFb?.let {
                    appendLine("=== [4] YOUTUBE & FACEBOOK VIRAL SEO PACK (Title, Caption, Hashtags) ===")
                    appendLine(it.content.trim())
                }
            }.trim()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Production Pack",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                if (artifacts.isNotEmpty()) {
                    TextButton(
                        onClick = { showClearAllConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = EndCallRed),
                        modifier = Modifier.testTag("clear_all_artifacts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Clear All",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = LiveGreen,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Saved permanently on this device • Never auto-deleted",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiveGreen
                )
            }
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${artifacts.size})") },
                        modifier = Modifier.testTag("pack_filter_all")
                    )
                }
                items(ArtifactCategory.entries) { cat ->
                    val count = categoryCounts[cat.wireValue] ?: 0
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = {
                            Text(if (count > 0) "${cat.label} ($count)" else cat.label)
                        },
                        modifier = Modifier.testTag("pack_filter_${cat.wireValue.lowercase()}")
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier.heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "master_copy_guide_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioGlassStrong,
                        border = BorderStroke(1.dp, ThumbnailPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("master_copy_guide_card")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showGuideExpanded = !showGuideExpanded }
                                    .testTag("toggle_master_guide")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = ThumbnailPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "A-to-Z Viral Master Pack",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (latestViralScoreLabel != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = LiveGreen.copy(alpha = 0.2f),
                                                border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = latestViralScoreLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp
                                                    ),
                                                    color = LiveGreen,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "ভিডিও + ভয়েস + BGM + SFX + থাম্বনেইল + ভাইরাল স্কোর",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = BengaliFontFamily,
                                            fontSize = 11.sp
                                        ),
                                        color = TextSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (showGuideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showGuideExpanded) "Collapse guide" else "Expand guide",
                                    tint = ThumbnailPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (showGuideExpanded) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = StudioGlassBorder)
                                Spacer(Modifier.height(8.dp))

                                MasterCopyRow(
                                    label = "1. All-in-One Video (Voice + BGM + SFX)",
                                    destination = "Google Veo / Gemini (also Sora / Kling / Runway)",
                                    hasContent = latestVideoPrompt != null,
                                    testTag = "master_copy_video_prompt",
                                    onCopy = {
                                        latestVideoPrompt?.let {
                                            clipboard.setText(AnnotatedString(it.content))
                                            onCopiedToast()
                                        }
                                    }
                                )
                                MasterCopyRow(
                                    label = "2. Bangla Script & Voiceover",
                                    destination = "Read aloud • Optional Gemini VO / ElevenLabs",
                                    hasContent = latestScript != null,
                                    testTag = "master_copy_script",
                                    onCopy = {
                                        latestScript?.let {
                                            clipboard.setText(AnnotatedString(it.content))
                                            onCopiedToast()
                                        }
                                    }
                                )
                                MasterCopyRow(
                                    label = "3. Thumbnail Image Prompt",
                                    destination = "Gemini Image / In-App Studio / Midjourney",
                                    hasContent = latestThumbPrompt != null,
                                    testTag = "master_copy_thumbnail",
                                    onCopy = {
                                        latestThumbPrompt?.let {
                                            clipboard.setText(AnnotatedString(it.content))
                                            onCopiedToast()
                                        }
                                    },
                                    actionLabel = "Make",
                                    actionTestTag = "open_thumbnail_studio_shortcut",
                                    onAction = onOpenThumbnailStudio
                                )
                                MasterCopyRow(
                                    label = "4. YT & FB Title, Caption & Viral Tags",
                                    destination = "Paste on YouTube / Facebook upload",
                                    hasContent = latestSeoOrFb != null,
                                    testTag = "master_copy_seo",
                                    onCopy = {
                                        latestSeoOrFb?.let {
                                            clipboard.setText(AnnotatedString(it.content))
                                            onCopiedToast()
                                        }
                                    }
                                )
                                MasterCopyRow(
                                    label = "5. Viral Score & Million-View Plan",
                                    destination = "Hook, Retention, CTR & YT/FB growth blueprint",
                                    hasContent = latestMasterPack != null,
                                    testTag = "master_copy_viral_plan",
                                    onCopy = {
                                        latestMasterPack?.let {
                                            clipboard.setText(AnnotatedString(it.content))
                                            onCopiedToast()
                                        }
                                    }
                                )

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            if (combinedMasterCopy.isNotBlank()) {
                                                clipboard.setText(AnnotatedString(combinedMasterCopy))
                                                onCopiedToast()
                                            }
                                        },
                                        enabled = combinedMasterCopy.isNotBlank(),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("copy_all_master_pack_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Copy All",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = onGenerateMasterPack,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ThumbnailPrimary,
                                            contentColor = StudioVoid
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .testTag("generate_master_pack_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Build Master Pack",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_artifacts_notice") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (selectedCategory) {
                                    ArtifactCategory.MASTER_PACK ->
                                        "No Master Pack saved yet.\nTap \"Build Master Pack\" above so all 6 agents combine your full video prompt, script, thumbnail & SEO into one file!"
                                    ArtifactCategory.PROMPTS ->
                                        "No AI video prompts saved yet.\nAsk the crew for a Reality Cinematic, 3D Animation, 2D Animation, or Motion Graphics video prompt!"
                                    else ->
                                        "No saved deliverables in this tab yet.\nTap \"Build Master Pack\" above or ask the crew for a script, prompt, or thumbnail audit!"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { art ->
                        val role = AgentRole.fromIdOrName(art.agentId)
                        val isExpanded = art.id in expandedIds
                        val isBengali = MultiAgentOrchestrator.containsBengali(art.title + art.content)
                        val textFont = if (isBengali) BengaliFontFamily else MaterialTheme.typography.bodySmall.fontFamily
                        val isLongContent = art.content.length > 260 || art.content.count { it == '\n' } >= 6

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioGlass,
                            border = BorderStroke(1.dp, role.accent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("artifact_card_${art.id}")
                                .clickable {
                                    expandedIds = if (isExpanded) expandedIds - art.id else expandedIds + art.id
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = role.accent.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = ArtifactCategory.fromWire(art.category).label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = role.accent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    if (art.score != null) {
                                        Spacer(Modifier.width(6.dp))
                                        val isMaster = art.category == ArtifactCategory.MASTER_PACK.wireValue
                                        val scoreText = when {
                                            art.score > 10 -> "Viral ${art.score}/100"
                                            isMaster -> "Viral ${art.score}/10"
                                            else -> "CTR ${art.score}/10"
                                        }
                                        val scoreColor = if (art.score > 10 || isMaster) LiveGreen else ThumbnailPrimary
                                        Surface(
                                            shape = CircleShape,
                                            color = scoreColor.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = scoreText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scoreColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(art.content))
                                            onCopiedToast()
                                        },
                                        modifier = Modifier.testTag("copy_artifact_${art.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy deliverable",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, art.title)
                                                putExtra(Intent.EXTRA_TEXT, "${art.title}\n\n${art.content}")
                                            }
                                            try {
                                                context.startActivity(
                                                    Intent.createChooser(shareIntent, "Share ${art.title}")
                                                )
                                            } catch (_: Exception) {
                                                // No share target available
                                            }
                                        },
                                        modifier = Modifier.testTag("share_artifact_${art.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = "Share deliverable",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteArtifact(art.id) },
                                        modifier = Modifier.testTag("delete_artifact_${art.id}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete deliverable",
                                            tint = EndCallRed.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = art.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = textFont,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${role.personName} • ${formatPackAge(art.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextMuted
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = art.content,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = textFont,
                                        lineHeight = 18.sp
                                    ),
                                    color = TextSecondary,
                                    maxLines = if (isExpanded) Int.MAX_VALUE else 8,
                                    overflow = if (isExpanded) TextOverflow.Visible else TextOverflow.Ellipsis
                                )
                                if (isLongContent) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = role.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isExpanded) "Show less" else "Tap to view full prompt",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = role.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            containerColor = StudioSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Clear All Files?") },
            text = {
                Text(
                    text = "এই প্রজেক্টের সব সেভ করা ফাইল (${artifacts.size}টি) মুছে যাবে। ভিডিও তৈরি শেষ হয়ে থাকলে তবেই Clear করুন—আপনি নিজে Clear না করা পর্যন্ত ফাইল কখনো মুছবে না।",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = BengaliFontFamily)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllConfirm = false
                        expandedIds = emptySet()
                        selectedCategory = null
                        onClearAllArtifacts()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EndCallRed,
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier.testTag("confirm_clear_all_artifacts")
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllConfirm = false },
                    modifier = Modifier.testTag("cancel_clear_all_artifacts")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MasterCopyRow(
    label: String,
    destination: String,
    hasContent: Boolean,
    testTag: String,
    onCopy: () -> Unit,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (hasContent) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (hasContent) destination else "$destination • not saved yet",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (hasContent) TextSecondary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = ThumbnailPrimary
                )
            }
        }
        IconButton(
            onClick = onCopy,
            enabled = hasContent,
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy $label",
                tint = if (hasContent) ThumbnailPrimary else TextMuted.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun formatPackAge(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Saved"
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudioSettingsSheet(
    settings: StudioSettings,
    keyStatuses: Map<String, KeyStatus>,
    activeModel: String,
    isVerifying: Boolean,
    verificationReport: VerificationReport?,
    onSaveAndVerify: (TargetLanguage, Boolean, MeetingMode, String, List<String>) -> Unit,
    onClearKeys: () -> Unit,
    groqKeyStatuses: Map<String, KeyStatus> = emptyMap(),
    groqActiveModel: String = StudioSettings.DEFAULT_GROQ_MODEL,
    isVerifyingGroq: Boolean = false,
    groqVerificationReport: VerificationReport? = null,
    onSaveAndVerifyGroq: (String, List<String>) -> Unit = { _, _ -> },
    onClearGroqKeys: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var language by remember(settings) { mutableStateOf(settings.preferredLanguage) }
    var voiceEnabled by remember(settings) { mutableStateOf(settings.voiceEnabled) }
    var defaultMode by remember(settings) { mutableStateOf(settings.defaultMode) }
    var selectedModel by remember(settings.selectedModel) {
        mutableStateOf(settings.selectedModel.ifBlank { StudioSettings.DEFAULT_MODEL })
    }
    var keysText by remember(settings.apiKeys) {
        mutableStateOf(settings.apiKeys.joinToString("\n"))
    }
    val parsedKeys = remember(keysText) {
        StudioSettings.parseKeysInput(keysText)
    }

    var selectedGroqModel by remember(settings.selectedGroqModel) {
        mutableStateOf(settings.selectedGroqModel.ifBlank { StudioSettings.DEFAULT_GROQ_MODEL })
    }
    var groqKeysText by remember(settings.groqApiKeys) {
        mutableStateOf(settings.groqApiKeys.joinToString("\n"))
    }
    val parsedGroqKeys = remember(groqKeysText) {
        StudioSettings.parseKeysInput(groqKeysText)
    }
    val showGroqGreenBanner = groqVerificationReport?.isSuccess == true ||
        (groqVerificationReport == null && settings.isGroqVerified && settings.groqApiKeys.isNotEmpty())
    val groqBannerTitle = groqVerificationReport?.bannerText?.takeIf { it.isNotBlank() }
        ?: settings.groqVerificationBanner.ifBlank { StudioSettings.GROQ_VERIFIED_BANNER_TEXT }
    val groqBannerDetail = groqVerificationReport?.detailText?.takeIf { it.isNotBlank() }
        ?: settings.groqVerificationDetail

    val showGreenBanner = verificationReport?.isSuccess == true ||
        (verificationReport == null && settings.isVerified && settings.apiKeys.isNotEmpty())
    val bannerTitle = verificationReport?.bannerText?.takeIf { it.isNotBlank() }
        ?: settings.verificationBanner.ifBlank { StudioSettings.VERIFIED_BANNER_TEXT }
    val bannerDetail = verificationReport?.detailText?.takeIf { it.isNotBlank() }
        ?: settings.verificationDetail

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Studio Settings", style = MaterialTheme.typography.headlineSmall)
                Surface(
                    shape = CircleShape,
                    color = ScriptPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ScriptPrimary.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Dual Auto-Rotate",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = ScriptPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 1. Top Green Verification Banner
            if (showGreenBanner) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LiveGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verified_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Keys verified",
                            tint = LiveGreen,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = bannerTitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                ),
                                color = LiveGreen
                            )
                            if (bannerDetail.isNotBlank()) {
                                Text(
                                    text = bannerDetail,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                    color = TextPrimary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            } else if (verificationReport != null && !verificationReport.isSuccess) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EndCallRed.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, EndCallRed.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = verificationReport.detailText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFCA5A5),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // 2. Multi-Key Input Box
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioGlass,
                border = BorderStroke(1.dp, StudioGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = null,
                            tint = ScriptPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Gemini API Keys (Comma or New-Line Separated)",
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                            color = TextPrimary
                        )
                    }

                    OutlinedTextField(
                        value = keysText,
                        onValueChange = { keysText = it },
                        placeholder = {
                            Text(
                                text = "AIzaSy...\nAIzaSy...\nAIzaSy...",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_keys_textarea")
                    )

                    // 3. Active Keys Status Pill
                    val activeCount = parsedKeys.size
                    val pillColor = if (activeCount > 0) LiveGreen else ThumbnailPrimary
                    val pillLabel = when (activeCount) {
                        0 -> "0 Gemini Keys • Paste keys above to enable auto-rotation"
                        1 -> "1 Gemini Key Active • Auto-Rotation Ready"
                        else -> "$activeCount Gemini Keys Active • Auto-Rotation Ready"
                    }
                    Surface(
                        shape = CircleShape,
                        color = pillColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("active_keys_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(pillColor)
                            )
                            Text(
                                text = pillLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = pillColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Compact masked health chips for saved keys
                    if (settings.apiKeys.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            settings.apiKeys.forEachIndexed { idx, rawKey ->
                                val status = keyStatuses[rawKey]
                                    ?: if (idx == settings.activeKeyIndex) KeyStatus.ACTIVE else KeyStatus.READY
                                val dotColor = when (status) {
                                    KeyStatus.ACTIVE -> LiveGreen
                                    KeyStatus.RATE_LIMITED -> ThumbnailPrimary
                                    KeyStatus.INVALID -> EndCallRed
                                    KeyStatus.READY -> TextSecondary
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x1EFFFFFF),
                                    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = "Key #${idx + 1} (${ApiKeyEntry(rawKey).masked()})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = LiveGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Saved privately on this device. No login or cloud server required.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = TextSecondary
                        )
                    }
                }
            }

            // 4. Gemini Model Selector & Quick-Select Chips
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioGlass,
                border = BorderStroke(1.dp, StudioGlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = selectedModel,
                        onValueChange = { selectedModel = it.trim() },
                        label = {
                            Text(
                                text = "Gemini Model Name (default: gemini-3.8-flash)",
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_name_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StudioSettings.MODEL_CHIPS.forEach { option ->
                            val isSelected = selectedModel.equals(option.fullName, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) ScriptPrimary.copy(alpha = 0.20f) else Color(0x18FFFFFF),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) ScriptPrimary else StudioGlassBorder
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("model_chip_${option.shortLabel}")
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedModel = option.fullName }
                            ) {
                                Text(
                                    text = option.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) ScriptPrimary else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "Auto-fallback order: ${StudioSettings.shortModelName(selectedModel.ifBlank { StudioSettings.DEFAULT_MODEL })} → 3.8-flash-lite → 3.5-flash-lite → 2.5-flash-lite" +
                            if (activeModel.isNotBlank() && !activeModel.equals(selectedModel, ignoreCase = true)) {
                                "\nCurrently routing via: ${StudioSettings.shortModelName(activeModel)}"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                        color = TextSecondary
                    )
                }
            }

            // 5. Bottom Primary Action Row: Cyan "Save & Verify [N] Gemini Keys" + Dark "Clear"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        onSaveAndVerify(
                            language,
                            voiceEnabled,
                            defaultMode,
                            selectedModel.ifBlank { StudioSettings.DEFAULT_MODEL },
                            parsedKeys
                        )
                    },
                    enabled = !isVerifying,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ScriptPrimary,
                        contentColor = Color(0xFF07111A)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("save_verify_keys_button")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(
                            color = Color(0xFF07111A),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Verifying…", fontWeight = FontWeight.Bold, maxLines = 1)
                    } else {
                        val n = parsedKeys.size
                        val keyWord = if (n == 1) "Key" else "Keys"
                        Text(
                            text = "Save & Verify $n Gemini $keyWord",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        keysText = ""
                        onClearKeys()
                    },
                    enabled = !isVerifying,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioGlassBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF141824),
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("clear_keys_button")
                ) {
                    Text("Clear", fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(color = StudioDivider)

            // 6. Groq Turbo Engine Card (Whisper Bengali STT + Instant 6-Agent Chat)
            val groqAccent = Color(0xFFFB923C)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = groqAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Groq Turbo (Voice + Speed)",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = TextPrimary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = groqAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, groqAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Whisper • 0.3s",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = groqAccent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (showGroqGreenBanner) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LiveGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, LiveGreen.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("groq_verified_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Groq verified",
                            tint = LiveGreen,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = groqBannerTitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                ),
                                color = LiveGreen
                            )
                            if (groqBannerDetail.isNotBlank()) {
                                Text(
                                    text = groqBannerDetail,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                    color = TextPrimary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            } else if (groqVerificationReport != null && !groqVerificationReport.isSuccess) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = EndCallRed.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, EndCallRed.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = groqVerificationReport.detailText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFCA5A5),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioGlass,
                border = BorderStroke(1.dp, groqAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Groq API Keys (gsk_..., Comma or New-Line Separated)",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp),
                        color = TextPrimary
                    )

                    OutlinedTextField(
                        value = groqKeysText,
                        onValueChange = { groqKeysText = it },
                        placeholder = {
                            Text(
                                text = "gsk_...\ngsk_...",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("groq_keys_textarea")
                    )

                    val groqCount = parsedGroqKeys.size
                    val groqPillColor = if (groqCount > 0) groqAccent else TextSecondary
                    val groqPillLabel = when (groqCount) {
                        0 -> "Optional • Free key at console.groq.com"
                        1 -> "1 Groq Key Ready • Whisper + Instant Chat"
                        else -> "$groqCount Groq Keys Active • Auto-Rotation Ready"
                    }
                    Surface(
                        shape = CircleShape,
                        color = groqPillColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, groqPillColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(groqPillColor)
                            )
                            Text(
                                text = groqPillLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = groqPillColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (settings.groqApiKeys.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            settings.groqApiKeys.forEachIndexed { idx, rawKey ->
                                val status = groqKeyStatuses[rawKey]
                                    ?: if (idx == settings.groqActiveKeyIndex) KeyStatus.ACTIVE else KeyStatus.READY
                                val dotColor = when (status) {
                                    KeyStatus.ACTIVE -> LiveGreen
                                    KeyStatus.RATE_LIMITED -> ThumbnailPrimary
                                    KeyStatus.INVALID -> EndCallRed
                                    KeyStatus.READY -> TextSecondary
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0x1EFFFFFF),
                                    border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = "Groq #${idx + 1} (${ApiKeyEntry(rawKey).masked()})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StudioSettings.GROQ_MODEL_CHIPS.forEach { option ->
                            val isSelected = selectedGroqModel.equals(option.fullName, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) groqAccent.copy(alpha = 0.22f) else Color(0x18FFFFFF),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) groqAccent else StudioGlassBorder
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("groq_model_chip_${option.shortLabel}")
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedGroqModel = option.fullName }
                            ) {
                                Text(
                                    text = option.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) groqAccent else TextPrimary,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "Optional free key from console.groq.com — adds 0.3s Bengali hearing & instant chat alongside Gemini Vision, Trends & 6 studio voices." +
                            if (groqActiveModel.isNotBlank() && settings.groqApiKeys.isNotEmpty() && !groqActiveModel.equals(selectedGroqModel, ignoreCase = true)) {
                                "\nCurrently routing via: ${StudioSettings.shortGroqModelName(groqActiveModel)}"
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        onSaveAndVerifyGroq(
                            selectedGroqModel.ifBlank { StudioSettings.DEFAULT_GROQ_MODEL },
                            parsedGroqKeys
                        )
                    },
                    enabled = !isVerifyingGroq,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = groqAccent,
                        contentColor = Color(0xFF1A0D02)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_verify_groq_button")
                ) {
                    if (isVerifyingGroq) {
                        CircularProgressIndicator(
                            color = Color(0xFF1A0D02),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Verifying…", fontWeight = FontWeight.Bold, maxLines = 1)
                    } else {
                        val n = parsedGroqKeys.size
                        val keyWord = if (n == 1) "Key" else "Keys"
                        Text(
                            text = "Save & Verify $n Groq $keyWord",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        groqKeysText = ""
                        onClearGroqKeys()
                    },
                    enabled = !isVerifyingGroq,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StudioGlassBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFF141824),
                        contentColor = TextPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("clear_groq_keys_button")
                ) {
                    Text("Clear", fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(color = StudioDivider)

            Text("Language", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { language = lang },
                        label = { Text(lang.label, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }

            Text("Default Response Depth", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MeetingMode.entries.forEach { mode ->
                    FilterChip(
                        selected = defaultMode == mode,
                        onClick = { defaultMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.RecordVoiceOver,
                        contentDescription = null,
                        tint = FacebookPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Google Gemini Voices", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "6 studio voices (3 Female, 3 Male) • No phone TTS",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Switch(checked = voiceEnabled, onCheckedChange = { voiceEnabled = it })
            }

            HorizontalDivider(color = StudioDivider)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AgentRole.entries.forEach { role ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = role.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = role.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${role.gender} • Gemini ${role.geminiVoiceName} • ${role.voicePersona}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
