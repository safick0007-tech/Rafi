package com.example.ui.components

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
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
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.EditorPrimary
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.FacebookPrimary
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.StudioDivider
import com.example.ui.theme.StudioGlass
import com.example.ui.theme.StudioGlassBorder
import com.example.ui.theme.StudioSurface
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
                            Text("Video Audit", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Frame + Pacing Fixes", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
    onCopiedToast: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var selectedCategory by remember { mutableStateOf<ArtifactCategory?>(null) }
    val filtered = remember(artifacts, selectedCategory) {
        if (selectedCategory == null) artifacts
        else artifacts.filter { it.category == selectedCategory?.wireValue }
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
            Text("Production Pack", style = MaterialTheme.typography.headlineSmall)
            Text("Stored offline on your device", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${artifacts.size})") }
                    )
                }
                items(ArtifactCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No saved deliverables yet.\nAsk in Deep Mode or upload a video/thumbnail!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { art ->
                        val role = AgentRole.fromIdOrName(art.agentId)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StudioGlass,
                            border = BorderStroke(1.dp, role.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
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
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = ThumbnailPrimary.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = "CTR ${art.score}/10",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ThumbnailPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(art.content))
                                        onCopiedToast()
                                    }) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy deliverable",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteArtifact(art.id) }) {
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
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = art.content,
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                                    color = TextSecondary,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioSettingsSheet(
    settings: StudioSettings,
    keyStatuses: Map<String, KeyStatus>,
    onSave: (TargetLanguage, Boolean, MeetingMode, String, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var language by remember(settings) { mutableStateOf(settings.preferredLanguage) }
    var voiceEnabled by remember(settings) { mutableStateOf(settings.voiceEnabled) }
    var defaultMode by remember(settings) { mutableStateOf(settings.defaultMode) }
    var selectedModel by remember(settings) { mutableStateOf(settings.selectedModel) }
    val apiKeys = remember(settings.apiKeys) {
        mutableStateListOf<String>().apply { addAll(settings.apiKeys) }
    }
    var newKeyInput by remember { mutableStateOf("") }

    fun addKeysFromInput() {
        val parsed = newKeyInput
            .split(',', '\n', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        parsed.forEach { key ->
            if (!apiKeys.contains(key)) apiKeys.add(key)
        }
        newKeyInput = ""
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Studio Settings", style = MaterialTheme.typography.headlineSmall)

            // Multi-Key Gemini API Pool Section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioGlass,
                border = BorderStroke(1.dp, FacebookPrimary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = FacebookPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Gemini API Keys (Auto-Rotate on 429)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Paste one or multiple free keys separated by comma/line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newKeyInput,
                            onValueChange = { newKeyInput = it },
                            placeholder = { Text("AIza…", fontSize = 12.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("api_key_input")
                        )
                        Button(
                            onClick = { addKeysFromInput() },
                            enabled = newKeyInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FacebookPrimary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier.testTag("add_api_key_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add key", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Add")
                        }
                    }

                    if (apiKeys.isEmpty()) {
                        Text(
                            text = "No API keys added yet. Keys are saved privately on this device only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ThumbnailPrimary
                        )
                    } else {
                        apiKeys.forEachIndexed { idx, rawKey ->
                            val status = keyStatuses[rawKey] ?: if (idx == settings.activeKeyIndex) KeyStatus.ACTIVE else KeyStatus.READY
                            val statusColor = when (status) {
                                KeyStatus.ACTIVE -> LiveGreen
                                KeyStatus.RATE_LIMITED -> ThumbnailPrimary
                                KeyStatus.INVALID -> EndCallRed
                                KeyStatus.READY -> TextSecondary
                            }
                            val statusLabel = when (status) {
                                KeyStatus.ACTIVE -> "ACTIVE"
                                KeyStatus.RATE_LIMITED -> "429 WAIT"
                                KeyStatus.INVALID -> "INVALID"
                                KeyStatus.READY -> "BACKUP"
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0x22FFFFFF),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Key #${idx + 1} • ${ApiKeyEntry(rawKey).masked()}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = statusColor
                                        )
                                    }
                                    IconButton(onClick = { apiKeys.removeAt(idx) }) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Remove API key",
                                            tint = EndCallRed.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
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
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = LiveGreen, modifier = Modifier.size(13.dp))
                        Text(
                            text = "100% local device storage. No login or cloud account required.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = TextSecondary
                        )
                    }
                }
            }

            Text("Gemini Model", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(StudioSettings.SUPPORTED_MODELS) { model ->
                    FilterChip(
                        selected = selectedModel == model,
                        onClick = { selectedModel = model },
                        label = { Text(model, fontSize = 11.sp, maxLines = 1) }
                    )
                }
            }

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
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = FacebookPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Spoken Agent Voices", style = MaterialTheme.typography.titleSmall)
                        Text("6 tuned personas (3 Female, 3 Male)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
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
                                text = "${role.gender} voice • ${role.voicePersona}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (newKeyInput.isNotBlank()) addKeysFromInput()
                    onSave(language, voiceEnabled, defaultMode, selectedModel, apiKeys.toList())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = FacebookPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_settings_button")
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}
