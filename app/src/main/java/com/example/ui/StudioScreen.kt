package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.GoogleLiveVoiceEngine
import com.example.ai.SilentVadAudioEngine
import com.example.ui.components.AgentGrid
import com.example.ui.components.BottomControlBar
import com.example.ui.components.CameraHostCard
import com.example.ui.components.FloatingEmojiBurst
import com.example.ui.components.FloatingEmojiOverlay
import com.example.ui.components.LiveCaptionBar
import com.example.ui.components.ProductionPackSheet
import com.example.ui.components.ProjectsSheet
import com.example.ui.components.StudioSettingsSheet
import com.example.ui.components.TopStudioBar
import com.example.ui.components.TrendRadarSheet
import com.example.ui.components.UploadAuditSheet
import com.example.ui.components.createEmojiBurst
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.StudioDeep
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@Composable
fun StudioScreen(
    viewModel: StudioViewModel
) {
    val context = LocalContext.current

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.selectedProjectId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val keyStatuses by viewModel.keyStatuses.collectAsStateWithLifecycle()
    val activeModel by viewModel.activeModel.collectAsStateWithLifecycle()
    val groqKeyStatuses by viewModel.groqKeyStatuses.collectAsStateWithLifecycle()
    val groqActiveModel by viewModel.groqActiveModel.collectAsStateWithLifecycle()
    val isVerifyingGroq by viewModel.isVerifyingGroq.collectAsStateWithLifecycle()
    val lastGroqReport by viewModel.lastGroqReport.collectAsStateWithLifecycle()
    val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
    val isHearingVoice by viewModel.isHearingVoice.collectAsStateWithLifecycle()
    val routerStatus by viewModel.routerStatus.collectAsStateWithLifecycle()
    val isVerifyingKeys by viewModel.isVerifyingKeys.collectAsStateWithLifecycle()
    val lastVerificationReport by viewModel.lastVerificationReport.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val meetingMode by viewModel.meetingMode.collectAsStateWithLifecycle()
    val lockedAgent by viewModel.lockedAgent.collectAsStateWithLifecycle()
    val mutedAgents by viewModel.mutedAgents.collectAsStateWithLifecycle()
    val activeSpeakingAgent by viewModel.activeSpeakingAgent.collectAsStateWithLifecycle()
    val captionAgent by viewModel.captionAgent.collectAsStateWithLifecycle()
    val captionText by viewModel.captionText.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isHandsFreeMode by viewModel.isHandsFreeMode.collectAsStateWithLifecycle()
    val isAgentsSpeaking by viewModel.isAgentsSpeaking.collectAsStateWithLifecycle()
    val isCameraOn by viewModel.isCameraOn.collectAsStateWithLifecycle()
    val isVisionEnabled by viewModel.isVisionEnabled.collectAsStateWithLifecycle()
    val isUnlimitedDiscussion by viewModel.isUnlimitedDiscussion.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val promptOpenSettings by viewModel.promptOpenSettings.collectAsStateWithLifecycle()
    val thumbnailGenState by viewModel.thumbnailGenState.collectAsStateWithLifecycle()
    val trends by viewModel.trends.collectAsStateWithLifecycle()
    val trendsLastUpdatedMs by viewModel.trendsLastUpdatedMs.collectAsStateWithLifecycle()
    val trendsNiche by viewModel.trendsNiche.collectAsStateWithLifecycle()
    val trendsIsGrounded by viewModel.trendsIsGrounded.collectAsStateWithLifecycle()
    val trendRadarState by viewModel.trendRadarState.collectAsStateWithLifecycle()

    var draftMessage by remember { mutableStateOf("") }
    var showProjects by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    var showFiles by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showTrends by remember { mutableStateOf(false) }
    var floatingEmojis by remember { mutableStateOf<List<FloatingEmojiBurst>>(emptyList()) }
    var emojiSeed by remember { mutableStateOf(0L) }

    LaunchedEffect(promptOpenSettings) {
        if (promptOpenSettings) {
            showSettings = true
            viewModel.consumeSettingsPrompt()
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted && isCameraOn) {
            viewModel.toggleCamera()
        }
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val latestIsHandsFree by rememberUpdatedState(isHandsFreeMode)
    val latestHasAudioPermission by rememberUpdatedState(hasAudioPermission)
    val latestLanguage by rememberUpdatedState(settings.preferredLanguage)
    val latestIsAgentsSpeaking by rememberUpdatedState(isAgentsSpeaking)
    val latestIsThinking by rememberUpdatedState(isThinking)

    // PRIMARY: Exact AI-Studio-style Google native bn-BD/bn-IN live streaming SpeechRecognizer
    // Streams exact Bengali words LIVE as you speak with zero WAV upload delay!
    val googleVoiceEngine = remember {
        GoogleLiveVoiceEngine(
            context = context,
            beepSilencer = viewModel.beepSilencer,
            onPartialTranscript = { partial ->
                draftMessage = partial
                viewModel.onLivePartialTranscript(partial)
            },
            onFinalTranscript = { finalText ->
                draftMessage = ""
                viewModel.onLiveFinalTranscript(finalText)
            },
            onRmsLevel = { lvl ->
                viewModel.updateMicLevel(lvl)
            },
            onHearingChanged = { hearing ->
                viewModel.setHearingVoice(hearing)
            },
            onListeningStateChanged = { listening ->
                viewModel.setListening(listening)
            },
            onSoftError = { msg ->
                viewModel.showToast(msg)
            }
        )
    }
    val useGoogleLiveVoice = remember { googleVoiceEngine.isAvailable() }

    // FALLBACK ONLY: used on rare devices without Google Speech Services installed
    val vadEngine = remember {
        SilentVadAudioEngine(
            onSpeechStarted = {
                viewModel.setHearingVoice(true)
                mainHandler.post {
                    if (latestIsHandsFree && !useGoogleLiveVoice) {
                        viewModel.setListening(true)
                    }
                }
            },
            onSpeechEnded = {
                viewModel.setHearingVoice(false)
            },
            onBargeInDetected = {
                viewModel.setHearingVoice(true)
                mainHandler.post {
                    if (latestIsHandsFree && !useGoogleLiveVoice) {
                        viewModel.interruptSpeechOnly()
                        viewModel.setListening(true)
                    }
                }
            },
            onUtteranceReady = { wavBytes, sampleRateHz ->
                viewModel.setHearingVoice(false)
                mainHandler.post {
                    if (latestIsHandsFree && latestHasAudioPermission && !useGoogleLiveVoice) {
                        viewModel.sendUserAudio(wavBytes, sampleRateHz)
                    }
                }
            },
            onRmsLevel = { lvl ->
                if (!useGoogleLiveVoice) viewModel.updateMicLevel(lvl)
            },
            onListeningStateChanged = { running ->
                if (!useGoogleLiveVoice) {
                    if (!running) {
                        viewModel.setHearingVoice(false)
                        viewModel.updateMicLevel(0f)
                    }
                    mainHandler.post {
                        viewModel.setListening(running)
                    }
                }
            },
            onError = { message ->
                if (!useGoogleLiveVoice) {
                    viewModel.setHearingVoice(false)
                    viewModel.updateMicLevel(0f)
                    mainHandler.post {
                        viewModel.setHandsFreeMode(false)
                        viewModel.showToast(message)
                    }
                }
            }
        )
    }

    val startVoiceCapture: () -> Unit = {
        if (useGoogleLiveVoice) {
            googleVoiceEngine.start(latestLanguage)
        } else {
            vadEngine.start(viewModel.currentNetworkProfile().vadSampleRateHz)
        }
    }

    val stopVoiceCapture: () -> Unit = {
        if (useGoogleLiveVoice) {
            googleVoiceEngine.stop()
        } else {
            vadEngine.stop()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.interruptSpeechOnly()
            viewModel.setHandsFreeMode(true)
            startVoiceCapture()
        }
    }

    LaunchedEffect(settings.preferredLanguage) {
        googleVoiceEngine.updateLanguage(settings.preferredLanguage)
    }

    // Keep engines coordinated with AI thinking & speaking so mic NEVER hears its own speakers
    LaunchedEffect(isAgentsSpeaking, isThinking, isHandsFreeMode, hasAudioPermission) {
        if (!useGoogleLiveVoice) {
            vadEngine.setAgentsSpeaking(isAgentsSpeaking)
            vadEngine.setPausedForProcessing(isThinking)
            if (isHandsFreeMode && hasAudioPermission) {
                vadEngine.start(viewModel.currentNetworkProfile().vadSampleRateHz)
            } else {
                vadEngine.stop()
            }
        } else {
            if (!isHandsFreeMode || !hasAudioPermission) {
                googleVoiceEngine.stop()
            } else if (isAgentsSpeaking || isThinking) {
                googleVoiceEngine.pauseForPlayback()
            } else {
                // Smoothly re-arm Google Live Bengali mic right after crew finishes speaking
                delay(350L)
                if (latestIsHandsFree && latestHasAudioPermission && !latestIsAgentsSpeaking && !latestIsThinking) {
                    googleVoiceEngine.start(latestLanguage)
                }
            }
        }
    }

    DisposableEffect(googleVoiceEngine, vadEngine) {
        onDispose {
            googleVoiceEngine.release()
            vadEngine.stop()
            mainHandler.removeCallbacksAndMessages(null)
            viewModel.beepSilencer.forceRestore()
        }
    }

    LaunchedEffect(statusToast) {
        if (statusToast != null) {
            delay(2500L)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(routerStatus) {
        if (routerStatus != null) {
            delay(4000L)
            viewModel.clearRouterStatus()
        }
    }

    val activeProjectTitle = projects.firstOrNull { it.id == selectedProjectId }?.title
        ?: "CreatorCrew Studio"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(StudioDeep, StudioVoid, StudioVoid)
                )
            )
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TopStudioBar(
                meetingMode = meetingMode,
                onOpenProjects = { showProjects = true },
                onToggleMode = { viewModel.setMeetingMode(it) },
                onOpenSettings = { showSettings = true }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraHostCard(
                    isCameraOn = isCameraOn,
                    hasCameraPermission = hasCameraPermission,
                    projectTitle = activeProjectTitle,
                    isListening = isListening,
                    isVisionEnabled = isVisionEnabled,
                    isAgentsSpeaking = isAgentsSpeaking,
                    isAutoDiscussion = isUnlimitedDiscussion,
                    micLevel = micLevel,
                    isHearingVoice = isHearingVoice,
                    trendCount = trends.size,
                    onToggleVision = {
                        if (!isVisionEnabled && !hasCameraPermission) {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                        viewModel.toggleVision()
                    },
                    onToggleAutoDiscussion = { viewModel.toggleUnlimitedDiscussion() },
                    onOpenTrends = { showTrends = true },
                    onRegisterFrameCapture = { capturer ->
                        viewModel.registerCameraFrameCapturer(capturer)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.42f)
                )

                AgentGrid(
                    activeSpeakingAgent = activeSpeakingAgent,
                    lockedAgent = lockedAgent,
                    mutedAgents = mutedAgents,
                    syncedTrendCount = trends.size,
                    onAgentClick = { viewModel.toggleLockAgent(it) },
                    onToggleMuteAgent = { viewModel.toggleMuteAgent(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.58f)
                )

                LiveCaptionBar(
                    agent = captionAgent,
                    captionText = captionText,
                    isThinking = isThinking,
                    draftMessage = draftMessage,
                    onDraftChange = { draftMessage = it },
                    onSend = {
                        val toSend = draftMessage
                        draftMessage = ""
                        viewModel.sendUserMessage(toSend)
                    },
                    onRaiseHand = {
                        viewModel.executeVoiceStopCommand()
                        if (hasAudioPermission) {
                            viewModel.setHandsFreeMode(true)
                            startVoiceCapture()
                        } else {
                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onEmojiSelected = { emoji ->
                        emojiSeed++
                        val burst = createEmojiBurst(emoji, emojiSeed)
                        floatingEmojis = floatingEmojis + burst
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            BottomControlBar(
                isListening = isListening,
                isCameraOn = isCameraOn && hasCameraPermission,
                savedFilesCount = artifacts.size,
                onMicClick = {
                    if (isHandsFreeMode && !isAgentsSpeaking) {
                        viewModel.setHandsFreeMode(false)
                        stopVoiceCapture()
                    } else if (hasAudioPermission) {
                        viewModel.interruptSpeechOnly()
                        viewModel.setHandsFreeMode(true)
                        startVoiceCapture()
                    } else {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onCameraClick = {
                    if (!hasCameraPermission) {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        viewModel.toggleCamera()
                    }
                },
                onUploadClick = { showUpload = true },
                onFilesClick = { showFiles = true },
                onEndClick = {
                    stopVoiceCapture()
                    viewModel.beepSilencer.forceRestore()
                    viewModel.interruptOrEndCall()
                }
            )
        }

        FloatingEmojiOverlay(
            emojis = floatingEmojis,
            onEmojiFinished = { id ->
                floatingEmojis = floatingEmojis.filterNot { it.id == id }
            }
        )

        AnimatedVisibility(
            visible = errorBanner != null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EndCallRed.copy(alpha = 0.94f)
            ) {
                Box(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                    Text(
                        text = errorBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(end = 56.dp)
                    )
                    TextButton(
                        onClick = { viewModel.clearError() },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Text("OK", color = TextPrimary)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = statusToast != null && errorBanner == null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = LiveGreen.copy(alpha = 0.92f)
            ) {
                Text(
                    text = statusToast.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioVoid,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }

        // Tiny non-blocking rotation indicator pill (zero-interruption UX)
        AnimatedVisibility(
            visible = routerStatus != null && statusToast == null && errorBanner == null,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 54.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = StudioDeep.copy(alpha = 0.90f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    com.example.ui.theme.ScriptPrimary.copy(alpha = 0.65f)
                )
            ) {
                Text(
                    text = routerStatus.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = com.example.ui.theme.ScriptPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }

    if (showProjects) {
        ProjectsSheet(
            projects = projects,
            selectedProjectId = selectedProjectId,
            onSelect = { viewModel.selectProject(it) },
            onCreate = { title, niche -> viewModel.createProject(title, niche) },
            onRename = { id, title, niche -> viewModel.renameProject(id, title, niche) },
            onDelete = { viewModel.deleteProject(it) },
            onDismiss = { showProjects = false }
        )
    }

    if (showUpload) {
        UploadAuditSheet(
            thumbnailGenState = thumbnailGenState,
            onAuditThumbnail = { uri, notes -> viewModel.auditUploadedThumbnail(context, uri, notes) },
            onAuditVideo = { uri, notes -> viewModel.auditUploadedVideo(context, uri, notes) },
            onGenerateThumbnail = { prompt -> viewModel.generateThumbnailConcept(prompt) },
            onResetGenState = { viewModel.resetThumbnailGenState() },
            onDismiss = { showUpload = false }
        )
    }

    if (showFiles) {
        ProductionPackSheet(
            artifacts = artifacts,
            onDeleteArtifact = { viewModel.deleteArtifact(it) },
            onClearAllArtifacts = { viewModel.clearAllArtifacts() },
            onCopiedToast = { viewModel.showToast("Copied to clipboard") },
            onGenerateMasterPack = {
                showFiles = false
                viewModel.generateMasterPack()
            },
            onOpenThumbnailStudio = {
                showFiles = false
                showUpload = true
            },
            onDismiss = { showFiles = false }
        )
    }

    if (showSettings) {
        StudioSettingsSheet(
            settings = settings,
            keyStatuses = keyStatuses,
            activeModel = activeModel,
            isVerifying = isVerifyingKeys,
            verificationReport = lastVerificationReport,
            onSaveAndVerify = { lang, voice, mode, model, keys ->
                viewModel.verifyAndSaveSettings(lang, voice, mode, model, keys)
            },
            onClearKeys = {
                viewModel.clearAllApiKeys()
            },
            groqKeyStatuses = groqKeyStatuses,
            groqActiveModel = groqActiveModel,
            isVerifyingGroq = isVerifyingGroq,
            groqVerificationReport = lastGroqReport,
            onSaveAndVerifyGroq = { model, keys ->
                viewModel.verifyAndSaveGroqKeys(model, keys)
            },
            onClearGroqKeys = {
                viewModel.clearAllGroqKeys()
            },
            onDismiss = {
                viewModel.clearVerificationFeedback()
                viewModel.clearGroqVerificationFeedback()
                showSettings = false
            }
        )
    }

    if (showTrends) {
        TrendRadarSheet(
            trends = trends,
            lastUpdatedMs = trendsLastUpdatedMs,
            lastNiche = trendsNiche,
            isGrounded = trendsIsGrounded,
            radarState = trendRadarState,
            onRefreshLive = { niche -> viewModel.refreshLiveTrends(niche) },
            onAddCustom = { input -> viewModel.addCustomTrend(input) },
            onRemoveTrend = { id -> viewModel.removeTrend(id) },
            onSaveTrend = { item -> viewModel.saveTrendToPack(item) },
            onDiscussTrend = { item ->
                showTrends = false
                viewModel.discussTrendWithRiya(item)
            },
            onDiscussTopTrends = {
                showTrends = false
                viewModel.discussTopTrendsWithRiya()
            },
            onClearError = { viewModel.clearTrendError() },
            onDismiss = { showTrends = false }
        )
    }
}
