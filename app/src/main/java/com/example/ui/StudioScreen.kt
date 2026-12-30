package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.StopCommandDetector
import com.example.data.TargetLanguage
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
import com.example.ui.components.UploadAuditSheet
import com.example.ui.components.createEmojiBurst
import com.example.ui.theme.EndCallRed
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.StudioDeep
import com.example.ui.theme.StudioVoid
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay

private const val AUTO_SUBMIT_SILENCE_MS = 920L
private const val BARGE_IN_RESTART_DELAY_MS = 320L
private const val NORMAL_RESTART_DELAY_MS = 250L
private const val BARGE_IN_BACKOFF_MS = 5000L

private class VoiceSessionState {
    var lastPartial: String = ""
    var hasSubmitted: Boolean = false
    var didRetryBusy: Boolean = false
    var isBargeIn: Boolean = false
    var recognizerRunning: Boolean = false
    var consecutiveBargeInErrors: Int = 0
    var bargeInBackoffUntilMs: Long = 0L
    var autoSubmitRunnable: Runnable? = null
    var restartRunnable: Runnable? = null
}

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
    val mutedAgents by viewModel.mutedAgents.collectAsStateWithLifecycle()
    val activeSpeakingAgent by viewModel.activeSpeakingAgent.collectAsStateWithLifecycle()
    val captionAgent by viewModel.captionAgent.collectAsStateWithLifecycle()
    val captionText by viewModel.captionText.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isHandsFreeMode by viewModel.isHandsFreeMode.collectAsStateWithLifecycle()
    val isAgentsSpeaking by viewModel.isAgentsSpeaking.collectAsStateWithLifecycle()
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

    val voiceHandler = remember { Handler(Looper.getMainLooper()) }
    val session = remember { VoiceSessionState() }

    val latestSettings by rememberUpdatedState(settings)
    val latestIsHandsFree by rememberUpdatedState(isHandsFreeMode)
    val latestIsAgentsSpeaking by rememberUpdatedState(isAgentsSpeaking)
    val latestIsThinking by rememberUpdatedState(isThinking)
    val latestHasAudioPermission by rememberUpdatedState(hasAudioPermission)

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    fun cancelVoiceTimers() {
        session.autoSubmitRunnable?.let { voiceHandler.removeCallbacks(it) }
        session.autoSubmitRunnable = null
        session.restartRunnable?.let { voiceHandler.removeCallbacks(it) }
        session.restartRunnable = null
    }

    fun stopRecognizerSilently(muteStopBeepMs: Long = 320L) {
        cancelVoiceTimers()
        session.recognizerRunning = false
        viewModel.setListening(false)
        val recognizer = speechRecognizer ?: return
        try {
            viewModel.beepSilencer.muteBrieflyForMicEvent(muteStopBeepMs)
            recognizer.cancel()
        } catch (_: Exception) {
            // Safe cancel
        }
    }

    fun submitVoiceTranscript(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || session.hasSubmitted) return
        cancelVoiceTimers()
        session.hasSubmitted = true
        session.lastPartial = ""
        draftMessage = ""
        viewModel.beepSilencer.scheduleRestoreAfter(220L)
        if (StopCommandDetector.isStopCommand(clean)) {
            viewModel.executeVoiceStopCommand()
            return
        }
        viewModel.sendUserMessage(clean)
    }

    fun startVoiceCapture(bargeInOnly: Boolean) {
        val recognizer = speechRecognizer ?: run {
            if (!bargeInOnly) {
                if (draftMessage.isNotBlank()) {
                    viewModel.sendUserMessage(draftMessage)
                    draftMessage = ""
                } else {
                    viewModel.showToast("Speech recognition unavailable on this device")
                }
            }
            return
        }

        if (!bargeInOnly) {
            // Stop any speaking agent immediately when user explicitly initiates normal listening
            viewModel.interruptSpeechOnly()
        } else if (System.currentTimeMillis() < session.bargeInBackoffUntilMs) {
            return
        }

        cancelVoiceTimers()
        session.hasSubmitted = false
        session.lastPartial = ""
        session.isBargeIn = bargeInOnly

        val langTag = when (latestSettings.preferredLanguage) {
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
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 350L)
        }
        try {
            // Mute ONLY STREAM_SYSTEM and STREAM_NOTIFICATION (never STREAM_MUSIC)
            viewModel.beepSilencer.muteBrieflyForMicEvent(650L)
            recognizer.cancel()
            session.recognizerRunning = true
            recognizer.startListening(intent)
        } catch (_: Exception) {
            session.recognizerRunning = false
            viewModel.setListening(false)
            viewModel.beepSilencer.scheduleRestoreAfter(150L)
            if (bargeInOnly) {
                session.consecutiveBargeInErrors++
                if (session.consecutiveBargeInErrors >= 2) {
                    session.bargeInBackoffUntilMs = System.currentTimeMillis() + BARGE_IN_BACKOFF_MS
                }
            } else {
                viewModel.showToast("Couldn't start mic — tap again")
            }
        }
    }

    fun scheduleRestartIfHandsFree(delayMs: Long, expectBargeIn: Boolean) {
        session.restartRunnable?.let { voiceHandler.removeCallbacks(it) }
        val runnable = Runnable {
            session.restartRunnable = null
            if (!latestIsHandsFree || !latestHasAudioPermission) return@Runnable
            if (expectBargeIn) {
                if (latestIsAgentsSpeaking && !session.recognizerRunning) {
                    startVoiceCapture(bargeInOnly = true)
                }
            } else {
                if (!latestIsAgentsSpeaking && !latestIsThinking && !session.recognizerRunning) {
                    startVoiceCapture(bargeInOnly = false)
                }
            }
        }
        session.restartRunnable = runnable
        voiceHandler.postDelayed(runnable, delayMs)
    }

    fun handleInstantStopBargeIn() {
        if (session.hasSubmitted) return
        session.hasSubmitted = true
        stopRecognizerSilently(muteStopBeepMs = 320L)
        session.lastPartial = ""
        draftMessage = ""
        viewModel.executeVoiceStopCommand()
        // Wait silently and arm normal listening right away for the next command
        if (latestIsHandsFree && latestHasAudioPermission) {
            scheduleRestartIfHandsFree(delayMs = NORMAL_RESTART_DELAY_MS + 70L, expectBargeIn = false)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            viewModel.setHandsFreeMode(true)
            startVoiceCapture(bargeInOnly = false)
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                session.didRetryBusy = false
                session.recognizerRunning = true
                if (session.isBargeIn) {
                    session.consecutiveBargeInErrors = 0
                }
                // Only light up the UI mic indicator in normal listening mode, not silent barge-in
                viewModel.setListening(!session.isBargeIn)
                // Restore system/notification streams shortly after start chime window completes
                viewModel.beepSilencer.scheduleRestoreAfter(150L)
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                session.autoSubmitRunnable?.let { voiceHandler.removeCallbacks(it) }
                session.autoSubmitRunnable = null
                session.recognizerRunning = false
                // Suppress Android's stop-listening chime without touching STREAM_MUSIC
                viewModel.beepSilencer.muteBrieflyForMicEvent(320L)
                viewModel.setListening(false)
            }

            override fun onError(error: Int) {
                session.autoSubmitRunnable?.let { voiceHandler.removeCallbacks(it) }
                session.autoSubmitRunnable = null
                val wasBargeIn = session.isBargeIn
                session.recognizerRunning = false
                viewModel.setListening(false)

                if (wasBargeIn) {
                    if (error == SpeechRecognizer.ERROR_AUDIO || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        session.consecutiveBargeInErrors++
                        if (session.consecutiveBargeInErrors >= 2) {
                            session.bargeInBackoffUntilMs = System.currentTimeMillis() + BARGE_IN_BACKOFF_MS
                            viewModel.beepSilencer.scheduleRestoreAfter(180L)
                            return
                        }
                    }
                    viewModel.beepSilencer.scheduleRestoreAfter(180L)
                    if (latestIsHandsFree && latestIsAgentsSpeaking) {
                        scheduleRestartIfHandsFree(BARGE_IN_RESTART_DELAY_MS, expectBargeIn = true)
                    }
                    return
                }

                // Never drop spoken words if partial transcription already captured speech!
                if (session.lastPartial.isNotBlank() && !session.hasSubmitted) {
                    submitVoiceTranscript(session.lastPartial)
                    return
                }

                viewModel.beepSilencer.scheduleRestoreAfter(180L)
                when (error) {
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        if (!session.didRetryBusy) {
                            session.didRetryBusy = true
                            try {
                                speechRecognizer.cancel()
                            } catch (_: Exception) {
                                // Safe cancel
                            }
                            if (latestIsHandsFree) {
                                scheduleRestartIfHandsFree(BARGE_IN_RESTART_DELAY_MS, expectBargeIn = latestIsAgentsSpeaking)
                            } else {
                                viewModel.beepSilencer.forceRestore()
                                viewModel.showToast("Mic resetting — please tap once more")
                            }
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        viewModel.setHandsFreeMode(false)
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        if (!latestIsHandsFree) {
                            viewModel.showToast("Voice needs internet — check connection")
                        } else {
                            scheduleRestartIfHandsFree(1200L, expectBargeIn = latestIsAgentsSpeaking)
                        }
                    }
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        if (latestIsHandsFree && !latestIsThinking && !latestIsAgentsSpeaking) {
                            scheduleRestartIfHandsFree(NORMAL_RESTART_DELAY_MS, expectBargeIn = false)
                        } else if (!latestIsHandsFree) {
                            viewModel.showToast("Didn't catch that — tap Mic & speak clearly")
                        }
                    }
                    SpeechRecognizer.ERROR_AUDIO -> {
                        if (!latestIsHandsFree) {
                            viewModel.showToast("Mic audio busy — try again")
                        }
                    }
                    else -> Unit
                }
            }

            override fun onResults(results: Bundle?) {
                session.autoSubmitRunnable?.let { voiceHandler.removeCallbacks(it) }
                session.autoSubmitRunnable = null
                val wasBargeIn = session.isBargeIn
                session.recognizerRunning = false
                viewModel.setListening(false)

                val finalSpoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                val bestText = if (!finalSpoken.isNullOrEmpty()) finalSpoken else session.lastPartial.trim()

                // Check instant voice Stop/Chup barge-in command FIRST
                if (bestText.isNotEmpty() && StopCommandDetector.isStopCommand(bestText)) {
                    handleInstantStopBargeIn()
                    return
                }

                // In barge-in mode (while agents are speaking), strictly ignore all non-stop echo!
                if (wasBargeIn || latestIsAgentsSpeaking) {
                    viewModel.beepSilencer.scheduleRestoreAfter(150L)
                    if (latestIsHandsFree && latestIsAgentsSpeaking) {
                        scheduleRestartIfHandsFree(BARGE_IN_RESTART_DELAY_MS, expectBargeIn = true)
                    }
                    return
                }

                if (bestText.isNotEmpty()) {
                    submitVoiceTranscript(bestText)
                } else {
                    viewModel.beepSilencer.scheduleRestoreAfter(180L)
                    if (latestIsHandsFree && !latestIsThinking) {
                        scheduleRestartIfHandsFree(NORMAL_RESTART_DELAY_MS, expectBargeIn = false)
                    } else if (!latestIsHandsFree) {
                        viewModel.showToast("Didn't catch that — tap Mic & speak clearly")
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (partial.isNullOrEmpty()) return

                // Zero-latency Stop/Chup command detection on partial transcripts
                if (StopCommandDetector.isStopCommand(partial)) {
                    handleInstantStopBargeIn()
                    return
                }

                // Strictly ignore agent echo while agents are speaking
                if (session.isBargeIn || latestIsAgentsSpeaking) return

                session.lastPartial = partial
                draftMessage = partial

                // Client-side ~920ms VAD silence timer for instant hands-free turn-taking
                session.autoSubmitRunnable?.let { voiceHandler.removeCallbacks(it) }
                val submitRunnable = Runnable {
                    session.autoSubmitRunnable = null
                    if (!session.hasSubmitted && session.lastPartial.isNotBlank() && !session.isBargeIn) {
                        val captured = session.lastPartial
                        session.recognizerRunning = false
                        viewModel.setListening(false)
                        try {
                            viewModel.beepSilencer.muteBrieflyForMicEvent(320L)
                            speechRecognizer.stopListening()
                        } catch (_: Exception) {
                            // Safe stop
                        }
                        submitVoiceTranscript(captured)
                    }
                }
                session.autoSubmitRunnable = submitRunnable
                voiceHandler.postDelayed(submitRunnable, AUTO_SUBMIT_SILENCE_MS)
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            cancelVoiceTimers()
            voiceHandler.removeCallbacksAndMessages(null)
            session.recognizerRunning = false
            viewModel.beepSilencer.forceRestore()
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {
                // Safe destroy
            }
        }
    }

    // Hands-free lifecycle controller: seamlessly transitions between normal listening & silent Stop/Chup barge-in
    LaunchedEffect(isHandsFreeMode, isAgentsSpeaking, isThinking, hasAudioPermission) {
        if (!isHandsFreeMode || !hasAudioPermission) {
            return@LaunchedEffect
        }
        if (isAgentsSpeaking) {
            if (!session.isBargeIn && session.recognizerRunning) {
                stopRecognizerSilently(muteStopBeepMs = 280L)
            }
            if (System.currentTimeMillis() >= session.bargeInBackoffUntilMs && !session.recognizerRunning) {
                delay(350L)
                if (latestIsHandsFree && latestIsAgentsSpeaking && !session.recognizerRunning) {
                    startVoiceCapture(bargeInOnly = true)
                }
            }
        } else if (!isThinking) {
            // Reset barge-in backoff once crew finishes speaking so next reply supports barge-in again
            session.consecutiveBargeInErrors = 0
            session.bargeInBackoffUntilMs = 0L
            if (session.isBargeIn && session.recognizerRunning) {
                stopRecognizerSilently(muteStopBeepMs = 240L)
            }
            delay(NORMAL_RESTART_DELAY_MS)
            if (latestIsHandsFree && !latestIsAgentsSpeaking && !latestIsThinking && !session.recognizerRunning) {
                startVoiceCapture(bargeInOnly = false)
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
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraHostCard(
                    isCameraOn = isCameraOn,
                    hasCameraPermission = hasCameraPermission,
                    projectTitle = activeProjectTitle,
                    isListening = isListening,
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
                        cancelVoiceTimers()
                        viewModel.executeVoiceStopCommand()
                        if (hasAudioPermission) {
                            viewModel.setHandsFreeMode(true)
                            startVoiceCapture(bargeInOnly = false)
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
                onMicClick = {
                    if (isListening && !isAgentsSpeaking) {
                        viewModel.setHandsFreeMode(false)
                        stopRecognizerSilently(muteStopBeepMs = 320L)
                    } else if (hasAudioPermission) {
                        viewModel.setHandsFreeMode(true)
                        startVoiceCapture(bargeInOnly = false)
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
                    cancelVoiceTimers()
                    session.recognizerRunning = false
                    viewModel.beepSilencer.forceRestore()
                    try {
                        speechRecognizer?.cancel()
                    } catch (_: Exception) {
                        // Safe cancel
                    }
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
