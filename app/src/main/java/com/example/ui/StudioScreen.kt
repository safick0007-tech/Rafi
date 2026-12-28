package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.TargetLanguage
import com.example.ui.components.AgentGrid
import com.example.ui.components.BottomControlBar
import com.example.ui.components.CameraHostCard
import com.example.ui.components.LiveCaptionBar
import com.example.ui.components.ProductionPackSheet
import com.example.ui.components.ProjectsSheet
import com.example.ui.components.StudioSettingsSheet
import com.example.ui.components.TopStudioBar
import com.example.ui.components.UploadAuditSheet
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
    val routerStatus by viewModel.routerStatus.collectAsStateWithLifecycle()
    val isVerifyingKeys by viewModel.isVerifyingKeys.collectAsStateWithLifecycle()
    val lastVerificationReport by viewModel.lastVerificationReport.collectAsStateWithLifecycle()
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val meetingMode by viewModel.meetingMode.collectAsStateWithLifecycle()
    val lockedAgent by viewModel.lockedAgent.collectAsStateWithLifecycle()
    val activeSpeakingAgent by viewModel.activeSpeakingAgent.collectAsStateWithLifecycle()
    val captionAgent by viewModel.captionAgent.collectAsStateWithLifecycle()
    val captionText by viewModel.captionText.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isCameraOn by viewModel.isCameraOn.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val promptOpenSettings by viewModel.promptOpenSettings.collectAsStateWithLifecycle()
    val thumbnailGenState by viewModel.thumbnailGenState.collectAsStateWithLifecycle()

    var draftMessage by remember { mutableStateOf("") }
    var showProjects by remember { mutableStateOf(false) }
    var showUpload by remember { mutableStateOf(false) }
    var showFiles by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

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

    var lastPartialTranscript by remember { mutableStateOf("") }
    var hasSubmittedSession by remember { mutableStateOf(false) }
    var didRetryBusy by remember { mutableStateOf(false) }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    fun submitVoiceTranscript(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || hasSubmittedSession) return
        hasSubmittedSession = true
        lastPartialTranscript = ""
        draftMessage = ""
        viewModel.beepSilencer.scheduleRestoreAfter(320L)
        viewModel.sendUserMessage(clean)
    }

    fun startVoiceCapture() {
        val recognizer = speechRecognizer ?: run {
            viewModel.sendUserMessage(draftMessage.ifBlank {
                viewModel.showToast("Speech recognition unavailable on this device")
                return
            })
            return
        }
        // Stop any speaking agent immediately so mic never picks up echo
        viewModel.interruptSpeechOnly()
        hasSubmittedSession = false
        lastPartialTranscript = ""

        val langTag = when (settings.preferredLanguage) {
            TargetLanguage.BN -> "bn-BD"
            TargetLanguage.EN -> "en-US"
            TargetLanguage.AUTO -> "bn-BD"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 450L)
        }
        try {
            // Suppress Android's system mic start beep cleanly
            viewModel.beepSilencer.muteBrieflyForMicEvent(950L)
            recognizer.cancel()
            recognizer.startListening(intent)
        } catch (_: Exception) {
            viewModel.beepSilencer.forceRestore()
            viewModel.setListening(false)
            viewModel.showToast("Couldn't start mic — tap again")
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) startVoiceCapture()
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                didRetryBusy = false
                viewModel.setListening(true)
                // Restore audio right after start chime window completes
                viewModel.beepSilencer.scheduleRestoreAfter(180L)
            }

            override fun onBeginningOfSpeech() {
                viewModel.beepSilencer.forceRestore()
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                // Briefly suppress Android's stop-listening chime
                viewModel.beepSilencer.muteBrieflyForMicEvent(380L)
                viewModel.setListening(false)
            }

            override fun onError(error: Int) {
                viewModel.setListening(false)
                // Never drop spoken words if partial transcription already captured speech!
                if (lastPartialTranscript.isNotBlank() && !hasSubmittedSession) {
                    submitVoiceTranscript(lastPartialTranscript)
                    return
                }
                viewModel.beepSilencer.scheduleRestoreAfter(220L)
                when (error) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        if (!didRetryBusy) {
                            didRetryBusy = true
                            try {
                                speechRecognizer.cancel()
                            } catch (_: Exception) {
                                // Safe cancel
                            }
                            viewModel.beepSilencer.forceRestore()
                            viewModel.showToast("Mic resetting — please tap once more")
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        viewModel.showToast("Voice needs internet — check connection")
                    }
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        viewModel.showToast("Didn't catch that — tap Mic & speak clearly")
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        viewModel.showToast("Mic audio busy — try again")
                    }
                    else -> Unit
                }
            }

            override fun onResults(results: Bundle?) {
                viewModel.setListening(false)
                val finalSpoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                val bestText = if (!finalSpoken.isNullOrEmpty()) finalSpoken else lastPartialTranscript.trim()
                if (bestText.isNotEmpty()) {
                    submitVoiceTranscript(bestText)
                } else {
                    viewModel.beepSilencer.scheduleRestoreAfter(200L)
                    viewModel.showToast("Didn't catch that — tap Mic & speak clearly")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrEmpty()) {
                    lastPartialTranscript = partial
                    draftMessage = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            viewModel.beepSilencer.forceRestore()
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
                // Safe destroy
            }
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
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CameraHostCard(
                    isCameraOn = isCameraOn,
                    hasCameraPermission = hasCameraPermission,
                    projectTitle = activeProjectTitle,
                    isListening = isListening,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.32f)
                )

                AgentGrid(
                    activeSpeakingAgent = activeSpeakingAgent,
                    lockedAgent = lockedAgent,
                    onAgentClick = { viewModel.toggleLockAgent(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.68f)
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
                    }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            BottomControlBar(
                isListening = isListening,
                isCameraOn = isCameraOn && hasCameraPermission,
                onMicClick = {
                    if (isListening) {
                        viewModel.beepSilencer.muteBrieflyForMicEvent(380L)
                        speechRecognizer?.stopListening()
                        viewModel.setListening(false)
                    } else if (hasAudioPermission) {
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
                    viewModel.beepSilencer.forceRestore()
                    speechRecognizer?.cancel()
                    viewModel.interruptOrEndCall()
                }
            )
        }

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
            onCopiedToast = { viewModel.showToast("Copied to clipboard") },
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
            onDismiss = {
                viewModel.clearVerificationFeedback()
                showSettings = false
            }
        )
    }
}
