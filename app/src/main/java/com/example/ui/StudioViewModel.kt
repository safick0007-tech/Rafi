package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MicBeepSilencer
import com.example.ai.MissingApiKeyException
import com.example.ai.MultiAgentOrchestrator
import com.example.ai.NetworkProfile
import com.example.ai.NetworkSpeedMonitor
import com.example.ai.OrchestrationResult
import com.example.ai.StopCommandDetector
import com.example.ai.TrendRadarService
import com.example.ai.VoiceQueueManager
import com.example.data.AgentRole
import com.example.data.ArtifactCategory
import com.example.data.ChatMessageDoc
import com.example.data.KeyStatus
import com.example.data.LocalStudioRepository
import com.example.data.MeetingMode
import com.example.data.ProductionArtifactDoc
import com.example.data.ProjectDoc
import com.example.data.StudioSettings
import com.example.data.TargetLanguage
import com.example.data.ThumbnailGenState
import com.example.data.TrendCacheStore
import com.example.data.TrendRadarState
import com.example.data.TrendingVideoItem
import com.example.data.VerificationReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "StudioViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val repository: LocalStudioRepository,
    private val orchestrator: MultiAgentOrchestrator,
    private val voiceQueue: VoiceQueueManager,
    val beepSilencer: MicBeepSilencer,
    private val networkMonitor: NetworkSpeedMonitor,
    private val trendStore: TrendCacheStore,
    private val trendService: TrendRadarService
) : ViewModel() {

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _meetingMode = MutableStateFlow(MeetingMode.QUICK)
    val meetingMode: StateFlow<MeetingMode> = _meetingMode.asStateFlow()

    private val _lockedAgent = MutableStateFlow<AgentRole?>(null)
    val lockedAgent: StateFlow<AgentRole?> = _lockedAgent.asStateFlow()

    private val _mutedAgents = MutableStateFlow<Set<AgentRole>>(emptySet())
    val mutedAgents: StateFlow<Set<AgentRole>> = _mutedAgents.asStateFlow()

    private val _activeSpeakingAgent = MutableStateFlow<AgentRole?>(null)
    val activeSpeakingAgent: StateFlow<AgentRole?> = _activeSpeakingAgent.asStateFlow()

    private val _captionAgent = MutableStateFlow<AgentRole>(AgentRole.FACEBOOK)
    val captionAgent: StateFlow<AgentRole> = _captionAgent.asStateFlow()

    private val _captionText = MutableStateFlow(
        "Ready! Open Settings to add your free Gemini API key(s), then tap Mic or type below."
    )
    val captionText: StateFlow<String> = _captionText.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isHandsFreeMode = MutableStateFlow(false)
    val isHandsFreeMode: StateFlow<Boolean> = _isHandsFreeMode.asStateFlow()

    private val _isAgentsSpeaking = MutableStateFlow(false)
    val isAgentsSpeaking: StateFlow<Boolean> = _isAgentsSpeaking.asStateFlow()

    private val _isCameraOn = MutableStateFlow(true)
    val isCameraOn: StateFlow<Boolean> = _isCameraOn.asStateFlow()

    // Separate Vision toggle — DEFAULT OFF so agents listen 100% to user's words instead of commenting on camera!
    private val _isVisionEnabled = MutableStateFlow(repository.settingsStore.isVisionEnabled())
    val isVisionEnabled: StateFlow<Boolean> = _isVisionEnabled.asStateFlow()

    // Unlimited friendly 6-agent roundtable — DEFAULT ON until creator says "থাম / চুপ / Stop" or toggles OFF
    private val _isUnlimitedDiscussion = MutableStateFlow(repository.settingsStore.isUnlimitedDiscussionEnabled())
    val isUnlimitedDiscussion: StateFlow<Boolean> = _isUnlimitedDiscussion.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _promptOpenSettings = MutableStateFlow(false)
    val promptOpenSettings: StateFlow<Boolean> = _promptOpenSettings.asStateFlow()

    private val _thumbnailGenState = MutableStateFlow<ThumbnailGenState>(ThumbnailGenState.Idle)
    val thumbnailGenState: StateFlow<ThumbnailGenState> = _thumbnailGenState.asStateFlow()

    val keyStatuses: StateFlow<Map<String, KeyStatus>> = orchestrator.keyStatuses
    val activeModel: StateFlow<String> = orchestrator.activeModel
    val routerStatus: StateFlow<String?> = orchestrator.routerStatus
    val settings: StateFlow<StudioSettings> = repository.settingsFlow

    val groqKeyStatuses: StateFlow<Map<String, KeyStatus>> = orchestrator.groqKeyStatuses
        ?: MutableStateFlow(emptyMap())
    val groqActiveModel: StateFlow<String> = orchestrator.groqActiveModel
        ?: MutableStateFlow(StudioSettings.DEFAULT_GROQ_MODEL)

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _isHearingVoice = MutableStateFlow(false)
    val isHearingVoice: StateFlow<Boolean> = _isHearingVoice.asStateFlow()

    private val _networkLabel = MutableStateFlow(networkMonitor.currentProfile().label)
    val networkLabel: StateFlow<String> = _networkLabel.asStateFlow()

    val trends: StateFlow<List<TrendingVideoItem>> = trendStore.trends
    val trendsLastUpdatedMs: StateFlow<Long> = trendStore.lastUpdatedMs
    val trendsNiche: StateFlow<String> = trendStore.lastNiche
    val trendsIsGrounded: StateFlow<Boolean> = trendStore.isGrounded

    private val _trendRadarState = MutableStateFlow<TrendRadarState>(TrendRadarState.Idle)
    val trendRadarState: StateFlow<TrendRadarState> = _trendRadarState.asStateFlow()

    fun currentNetworkProfile(): NetworkProfile = networkMonitor.currentProfile()

    private val _isVerifyingKeys = MutableStateFlow(false)
    val isVerifyingKeys: StateFlow<Boolean> = _isVerifyingKeys.asStateFlow()

    private val _lastVerificationReport = MutableStateFlow<VerificationReport?>(null)
    val lastVerificationReport: StateFlow<VerificationReport?> = _lastVerificationReport.asStateFlow()

    private val _isVerifyingGroq = MutableStateFlow(false)
    val isVerifyingGroq: StateFlow<Boolean> = _isVerifyingGroq.asStateFlow()

    private val _lastGroqReport = MutableStateFlow<VerificationReport?>(null)
    val lastGroqReport: StateFlow<VerificationReport?> = _lastGroqReport.asStateFlow()

    fun updateMicLevel(level: Float) {
        _micLevel.value = level.coerceIn(0f, 1f)
    }

    fun setHearingVoice(hearing: Boolean) {
        _isHearingVoice.value = hearing
    }

    /**
     * Streams exact live Bengali/English words from Google SpeechRecognizer straight into the caption bar
     * while the creator is still speaking — matching AI Studio's live mic experience.
     */
    fun onLivePartialTranscript(partial: String) {
        val clean = partial.trim()
        if (clean.isEmpty()) return
        _captionText.value = "🎙️ $clean"
    }

    /**
     * Fires immediately when Google SpeechRecognizer locks the creator's exact Bengali sentence.
     * Zero WAV upload latency!
     */
    fun onLiveFinalTranscript(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        if (StopCommandDetector.isStopCommand(clean)) {
            executeVoiceStopCommand()
            return
        }
        sendUserMessage(clean)
    }

    fun clearGroqVerificationFeedback() {
        _lastGroqReport.value = null
    }

    private var activeAiJob: Job? = null
    private var activeSpeechJob: Job? = null
    private var activeRoundtableJob: Job? = null
    private var speechGeneration = 0
    private var roundtableGeneration = 0
    private var ensuredInitialProject = false
    private var cameraFrameCapturer: (() -> Bitmap?)? = null

    val projects: StateFlow<List<ProjectDoc>> = repository.observeProjects()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val messages: StateFlow<List<ChatMessageDoc>> = _selectedProjectId
        .flatMapLatest { projId ->
            if (projId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(projId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val artifacts: StateFlow<List<ProductionArtifactDoc>> = _selectedProjectId
        .flatMapLatest { projId ->
            if (projId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeArtifacts(projId)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    init {
        _meetingMode.value = settings.value.defaultMode
        if (settings.value.apiKeys.isNotEmpty()) {
            _captionText.value = "Ready when you are! Tap Mic, type a topic, or tap any agent card to ask them directly."
        }
        viewModelScope.launch {
            projects.collect { list ->
                val selected = _selectedProjectId.value
                if (list.isNotEmpty() && (selected == null || list.none { it.id == selected })) {
                    _selectedProjectId.value = list.first().id
                    _meetingMode.value = MeetingMode.fromWire(list.first().mode)
                } else if (list.isEmpty() && !ensuredInitialProject) {
                    ensuredInitialProject = true
                    val id = repository.createProject(
                        title = "Launch Video Project",
                        niche = "Creator Content",
                        targetLanguage = settings.value.preferredLanguage,
                        mode = settings.value.defaultMode
                    )
                    _selectedProjectId.value = id
                }
            }
        }
    }

    fun activeProject(): ProjectDoc =
        projects.value.firstOrNull { it.id == _selectedProjectId.value }
            ?: ProjectDoc(id = _selectedProjectId.value.orEmpty(), title = "Launch Video Project")

    fun selectProject(project: ProjectDoc) {
        stopRoundtableOnly()
        _selectedProjectId.value = project.id
        _meetingMode.value = MeetingMode.fromWire(project.mode)
        _lockedAgent.value = null
        _captionText.value = "Switched to \"${project.title}\". Local project memory loaded."
    }

    fun createProject(title: String, niche: String) {
        viewModelScope.launch {
            val id = repository.createProject(
                title = title,
                niche = niche,
                targetLanguage = settings.value.preferredLanguage,
                mode = _meetingMode.value
            )
            _selectedProjectId.value = id
            _statusToast.value = "Created project locally"
        }
    }

    fun renameProject(projectId: String, newTitle: String, newNiche: String) {
        viewModelScope.launch {
            repository.updateProject(projectId, title = newTitle, niche = newNiche)
            _statusToast.value = "Project updated"
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            if (_selectedProjectId.value == projectId) {
                _selectedProjectId.value = projects.value.firstOrNull { it.id != projectId }?.id
            }
            _statusToast.value = "Project deleted"
        }
    }

    fun setMeetingMode(mode: MeetingMode) {
        _meetingMode.value = mode
        val projId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.updateProject(projId, mode = mode)
        }
    }

    fun toggleLockAgent(role: AgentRole) {
        stopRoundtableOnly()
        val next = if (_lockedAgent.value == role) null else role
        _lockedAgent.value = next
        _captionAgent.value = role
        _captionText.value = if (next != null) {
            "Locked onto ${role.displayName} (${role.voicePersona}). Next question goes only to ${if (role.prefersFemaleVoice) "her" else "him"}!"
        } else {
            "Full Team Meeting mode active. Riya, Saif, Tania, Rahul, Soniya & Raju are listening!"
        }
    }

    fun toggleMuteAgent(role: AgentRole) {
        val current = _mutedAgents.value
        val updated = if (role in current) current - role else current + role
        _mutedAgents.value = updated
        if (role in updated && _activeSpeakingAgent.value == role) {
            voiceQueue.stop()
        }
        _statusToast.value = if (role in updated) {
            "${role.personName} muted"
        } else {
            "${role.personName} unmuted"
        }
    }

    fun registerCameraFrameCapturer(capturer: (() -> Bitmap?)?) {
        cameraFrameCapturer = capturer
    }

    fun setListening(listening: Boolean) {
        _isListening.value = listening
    }

    fun setHandsFreeMode(enabled: Boolean) {
        _isHandsFreeMode.value = enabled
    }

    fun toggleCamera() {
        _isCameraOn.value = !_isCameraOn.value
    }

    fun toggleVision() {
        val next = !_isVisionEnabled.value
        _isVisionEnabled.value = next
        repository.settingsStore.setVisionEnabled(next)
        if (next && !_isCameraOn.value) {
            _isCameraOn.value = true
        }
        _statusToast.value = if (next) {
            "Vision ON — জিজ্ঞেস করলে ক্যামেরাও দেখবে"
        } else {
            "Vision OFF — শুধু আপনার কথা শুনে উত্তর দেবে"
        }
    }

    fun toggleUnlimitedDiscussion() {
        val next = !_isUnlimitedDiscussion.value
        _isUnlimitedDiscussion.value = next
        repository.settingsStore.setUnlimitedDiscussionEnabled(next)
        if (!next) {
            stopRoundtableOnly()
        }
        _statusToast.value = if (next) {
            "∞ Auto Chat ON — ৬ এজেন্ট আনলিমিটেড আলোচনা করবে"
        } else {
            "1 Round mode — প্রতিবার শুধু ১ রাউন্ড উত্তর দেবে"
        }
    }

    fun clearError() {
        _errorBanner.value = null
    }

    fun clearToast() {
        _statusToast.value = null
    }

    fun showToast(message: String) {
        _statusToast.value = message
    }

    fun consumeSettingsPrompt() {
        _promptOpenSettings.value = false
    }

    fun clearRouterStatus() {
        orchestrator.clearRouterStatus()
    }

    fun clearVerificationFeedback() {
        _lastVerificationReport.value = null
    }

    fun executeVoiceStopCommand() {
        roundtableGeneration++
        speechGeneration++
        activeRoundtableJob?.cancel()
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isThinking.value = false
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
        _captionText.value = "থেমে গেছি! আপনার পরের কথার জন্য অপেক্ষা করছি…"
        _statusToast.value = "থেমে গেছে — নতুন কথা বলুন"
    }

    fun interruptOrEndCall() {
        roundtableGeneration++
        speechGeneration++
        activeRoundtableJob?.cancel()
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isThinking.value = false
        _isListening.value = false
        _isHandsFreeMode.value = false
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
        _captionText.value = "সেশন থামানো হয়েছে। Mic ট্যাপ করুন বা কিছু লিখুন।"
    }

    fun sendUserMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (StopCommandDetector.isStopCommand(text)) {
            executeVoiceStopCommand()
            return
        }
        val projId = _selectedProjectId.value ?: return

        if (settings.value.apiKeys.isEmpty() && settings.value.groqApiKeys.isEmpty()) {
            _errorBanner.value = "Add a Gemini or Groq API key in Settings."
            _promptOpenSettings.value = true
            return
        }

        interruptSpeechOnly()
        _errorBanner.value = null
        val profile = networkMonitor.currentProfile()
        _networkLabel.value = profile.label
        val isBn = MultiAgentOrchestrator.containsBengali(text)
        val project = activeProject()
        // Only capture camera frame when the creator explicitly turned Vision ON!
        val liveFrame = if (_isVisionEnabled.value && _isCameraOn.value && settings.value.apiKeys.isNotEmpty()) {
            try {
                cameraFrameCapturer?.invoke()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val currentMuted = _mutedAgents.value
        val usingGroq = orchestrator.hasGroqKeys()
        val mentionedSingle = _lockedAgent.value != null || AgentRole.detectMentionedAgents(text).size == 1

        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionText.value = when {
                usingGroq && profile.isLowBandwidth -> "⚡ Groq Turbo • উত্তর আসছে…"
                usingGroq -> "⚡ Groq + Gemini • উত্তর আসছে…"
                profile.isLowBandwidth -> "2G/3G Turbo • উত্তর আসছে…"
                liveFrame != null -> "Crew is watching & thinking…"
                else -> "৬ এজেন্ট আপনার কথা শুনছে…"
            }
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                repository.addMessage(
                    projectId = projId,
                    sender = "CREATOR (HOST)",
                    agentId = "host",
                    text = text,
                    language = if (isBn) "BN" else "EN"
                )
            }
            try {
                val result = orchestrator.askCrew(
                    userMessage = text,
                    project = project,
                    history = messages.value,
                    mode = _meetingMode.value,
                    language = settings.value.preferredLanguage,
                    lockedAgent = _lockedAgent.value,
                    mutedAgents = currentMuted,
                    liveCameraFrame = liveFrame,
                    networkProfile = profile,
                    trendingVideos = trends.value
                )
                handleOrchestrationResult(
                    projectId = projId,
                    result = result,
                    allowUnlimitedContinuation = !mentionedSingle,
                    topicAnchor = text
                )
            } catch (e: MissingApiKeyException) {
                _errorBanner.value = e.message
                _promptOpenSettings.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Crew orchestration failed", e)
                _errorBanner.value = e.localizedMessage ?: "AI request failed."
                _captionText.value = e.localizedMessage ?: "Check your API key in Settings."
            } finally {
                _isThinking.value = false
            }
        }
    }

    /**
     * Hybrid Turbo Voice Turn:
     * 1) If Groq key(s) are set: Groq Whisper (`whisper-large-v3-turbo`) transcribes in ~0.3s,
     *    displays "You: ..." immediately, then routes through Groq Llama (~0.4s) or Gemini Vision!
     * 2) Seamless fallback to Gemini single-roundtrip multimodal audio whenever Groq isn't set or fails.
     */
    fun sendUserAudio(wavBytes: ByteArray, sampleRateHz: Int) {
        if (wavBytes.isEmpty()) return
        val projId = _selectedProjectId.value ?: return

        val hasGemini = settings.value.apiKeys.isNotEmpty()
        val hasGroq = orchestrator.hasGroqKeys()
        if (!hasGemini && !hasGroq) {
            _isHandsFreeMode.value = false
            _errorBanner.value = "Add a Gemini or Groq API key in Settings."
            _promptOpenSettings.value = true
            return
        }

        val profile = networkMonitor.currentProfile()
        _networkLabel.value = profile.label

        interruptSpeechOnly()
        _isHearingVoice.value = false
        _errorBanner.value = null
        val project = activeProject()
        // Only capture camera frame when creator explicitly turned Vision ON!
        val liveFrame = if (_isVisionEnabled.value && _isCameraOn.value && hasGemini) {
            try {
                cameraFrameCapturer?.invoke()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val currentMuted = _mutedAgents.value
        val previousCaption = _captionText.value

        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionText.value = when {
                hasGroq -> "⚡ Groq Whisper hearing your voice…"
                profile.isLowBandwidth -> "2G/3G Turbo • listening & replying…"
                liveFrame != null -> "Crew is watching & replying…"
                else -> "Crew is listening & replying…"
            }
            try {
                // PATH 1: Ultra-fast Groq Whisper STT -> immediate transcript echo -> Groq/Gemini reply
                if (hasGroq) {
                    val groqTranscript = try {
                        orchestrator.transcribeWithGroq(wavBytes, settings.value.preferredLanguage)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Groq Whisper failed; falling back to Gemini audio: ${e.message}")
                        if (!hasGemini) throw e
                        null
                    }
                    if (groqTranscript != null) {
                        val clean = groqTranscript.trim()
                        if (clean.isEmpty()) {
                            _captionText.value = previousCaption
                            _statusToast.value = "স্পষ্ট বাংলা কথা শোনা যায়নি — আরেকটু কাছে বলুন"
                            return@launch
                        }
                        if (StopCommandDetector.isStopCommand(clean)) {
                            executeVoiceStopCommand()
                            return@launch
                        }
                        // Instant visual confirmation so creator KNOWS their exact Bengali words were heard!
                        _captionText.value = "আপনি: \"$clean\" • উত্তর আসছে…"
                        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            repository.addMessage(
                                projectId = projId,
                                sender = "CREATOR (HOST)",
                                agentId = "host",
                                text = clean,
                                language = if (MultiAgentOrchestrator.containsBengali(clean)) "BN" else "EN"
                            )
                        }
                        val result = orchestrator.askCrew(
                            userMessage = clean,
                            project = project,
                            history = messages.value,
                            mode = _meetingMode.value,
                            language = settings.value.preferredLanguage,
                            lockedAgent = _lockedAgent.value,
                            mutedAgents = currentMuted,
                            liveCameraFrame = liveFrame,
                            networkProfile = profile,
                            trendingVideos = trends.value
                        )
                        val mentionedSingle = _lockedAgent.value != null ||
                            AgentRole.detectMentionedAgents(clean).size == 1
                        handleOrchestrationResult(
                            projectId = projId,
                            result = result,
                            allowUnlimitedContinuation = !mentionedSingle,
                            topicAnchor = clean
                        )
                        return@launch
                    }
                }

                // PATH 2: Gemini single-roundtrip multimodal audio (primary when no Groq key, or fallback)
                val result = orchestrator.askCrewFromAudio(
                    audioWavBytes = wavBytes,
                    project = project,
                    history = messages.value,
                    mode = _meetingMode.value,
                    language = settings.value.preferredLanguage,
                    lockedAgent = _lockedAgent.value,
                    mutedAgents = currentMuted,
                    liveCameraFrame = liveFrame,
                    networkProfile = profile,
                    trendingVideos = trends.value
                )
                val transcript = result.userTranscript?.trim().orEmpty()
                if (transcript.isNotEmpty()) {
                    if (StopCommandDetector.isStopCommand(transcript)) {
                        executeVoiceStopCommand()
                        return@launch
                    }
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        repository.addMessage(
                            projectId = projId,
                            sender = "CREATOR (HOST)",
                            agentId = "host",
                            text = transcript,
                            language = if (MultiAgentOrchestrator.containsBengali(transcript)) "BN" else "EN"
                        )
                    }
                }
                if (result.turns.isEmpty()) {
                    if (transcript.isEmpty()) {
                        _captionText.value = previousCaption
                        _statusToast.value = "স্পষ্ট কথা শোনা যায়নি — মাইকের কাছে পরিষ্কারভাবে বলুন"
                    }
                    return@launch
                }
                val mentionedSingle = _lockedAgent.value != null ||
                    (transcript.isNotEmpty() && AgentRole.detectMentionedAgents(transcript).size == 1)
                handleOrchestrationResult(
                    projectId = projId,
                    result = result,
                    allowUnlimitedContinuation = !mentionedSingle && transcript.isNotEmpty(),
                    topicAnchor = transcript
                )
            } catch (e: MissingApiKeyException) {
                _isHandsFreeMode.value = false
                _errorBanner.value = e.message
                _promptOpenSettings.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio crew orchestration failed (rate=${sampleRateHz}Hz)", e)
                _errorBanner.value = e.localizedMessage ?: "Gemini voice request failed."
                _captionText.value = e.localizedMessage ?: "Slow connection — please speak again."
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun auditUploadedThumbnail(context: Context, uri: Uri, notes: String) {
        val projId = _selectedProjectId.value ?: return
        if (settings.value.apiKeys.isEmpty()) {
            _errorBanner.value = "Add a Gemini API key in Settings first."
            _promptOpenSettings.value = true
            return
        }
        interruptSpeechOnly()
        _errorBanner.value = null
        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionAgent.value = AgentRole.THUMBNAIL
            _captionText.value = "Soniya — Thumbnail Agent is scoring CTR & visual impact…"
            try {
                val bitmap = orchestrator.decodeBitmapFromUri(context, uri)
                val result = orchestrator.auditThumbnail(
                    bitmap = bitmap,
                    notes = notes,
                    project = activeProject(),
                    history = messages.value,
                    mode = _meetingMode.value,
                    language = settings.value.preferredLanguage
                )
                handleOrchestrationResult(projId, result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail audit failed", e)
                _errorBanner.value = e.localizedMessage ?: "Thumbnail audit failed."
                _captionText.value = e.localizedMessage ?: "Thumbnail audit failed."
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun auditUploadedVideo(context: Context, uri: Uri, notes: String) {
        val projId = _selectedProjectId.value ?: return
        if (settings.value.apiKeys.isEmpty()) {
            _errorBanner.value = "Add a Gemini API key in Settings first."
            _promptOpenSettings.value = true
            return
        }
        interruptSpeechOnly()
        _errorBanner.value = null
        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionAgent.value = AgentRole.EDITOR
            _captionText.value = "৬ এজেন্ট ভিডিওটি যাচাই করছে… (Viral Score /100)"
            try {
                val result = orchestrator.auditVideoFrames(
                    context = context,
                    videoUri = uri,
                    notes = notes,
                    project = activeProject(),
                    history = messages.value,
                    mode = _meetingMode.value,
                    language = settings.value.preferredLanguage
                )
                handleOrchestrationResult(
                    projectId = projId,
                    result = result,
                    allowUnlimitedContinuation = true,
                    topicAnchor = "Uploaded Video Million-View Check, CTR & Monetization Audit: ${notes.ifBlank { "How can this finished video hit millions of views, boost CTR, and monetize safely on YouTube & Facebook?" }}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video audit failed", e)
                _errorBanner.value = e.localizedMessage ?: "Video audit failed."
                _captionText.value = e.localizedMessage ?: "Video audit failed."
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun generateThumbnailConcept(prompt: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        if (settings.value.apiKeys.isEmpty()) {
            _thumbnailGenState.value = ThumbnailGenState.Error("Add a Gemini API key in Settings first.")
            return
        }
        viewModelScope.launch {
            _thumbnailGenState.value = ThumbnailGenState.Loading
            try {
                val bitmap = orchestrator.generateSampleThumbnail(clean)
                _thumbnailGenState.value = ThumbnailGenState.Success(bitmap, clean)
                val projId = _selectedProjectId.value
                if (projId != null) {
                    repository.saveArtifact(
                        projectId = projId,
                        category = ArtifactCategory.PROMPTS,
                        title = "Thumbnail Concept",
                        agentId = AgentRole.THUMBNAIL.id,
                        content = "Generated 16:9 thumbnail prompt:\n$clean"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Thumbnail image generation failed", e)
                _thumbnailGenState.value = ThumbnailGenState.Error(
                    e.localizedMessage ?: "Image generation unavailable on this Gemini API key."
                )
            }
        }
    }

    fun resetThumbnailGenState() {
        _thumbnailGenState.value = ThumbnailGenState.Idle
    }

    fun deleteArtifact(artifactId: String) {
        viewModelScope.launch {
            repository.deleteArtifact(artifactId)
            _statusToast.value = "Removed from Production Pack"
        }
    }

    fun clearAllArtifacts() {
        val projId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            repository.clearArtifactsForProject(projId)
            _statusToast.value = "All files cleared"
        }
    }

    fun generateMasterPack() {
        val projId = _selectedProjectId.value ?: return
        if (settings.value.apiKeys.isEmpty() && settings.value.groqApiKeys.isEmpty()) {
            _errorBanner.value = "Add a Gemini or Groq API key in Settings."
            _promptOpenSettings.value = true
            return
        }

        interruptSpeechOnly()
        _errorBanner.value = null
        val profile = networkMonitor.currentProfile()
        _networkLabel.value = profile.label
        val project = activeProject()
        val masterPrompt = buildString {
            append("A-TO-Z VIRAL MASTER PACK BUILD REQUEST (save ONE complete final bundle in artifactCategory=\"MASTER_PACK\" AND set integer score 1-100 for viral potential): ")
            append("Combine everything all 6 agents discussed for this video project into ONE copy-paste-ready bundle with these 5 clearly labeled sections:\n")
            append("[1] ALL-IN-ONE VIDEO PROMPT — GOOGLE VEO / GEMINI (include visuals, camera, Bengali voiceover & tone, background music mood, sound effects SFX, and negative prompt together; also works in Sora/Kling/Runway)\n")
            append("[2] FULL BANGLA SCRIPT & VOICEOVER (high-retention script with hook & emotion cues; optional standalone Gemini Voiceover / ElevenLabs)\n")
            append("[3] THUMBNAIL IMAGE PROMPT — GEMINI IMAGE (16:9 & 9:16 high-CTR image prompt + bold 2-4 word overlay text)\n")
            append("[4] YOUTUBE & FACEBOOK VIRAL SEO PACK (titles, description/caption, hashtags, pinned comment, CTA)\n")
            append("[5] VIRAL SCORE & MILLION-VIEW BLUEPRINT (Viral Score X/100 + Hook/10, Retention/10, CTR/10, Audio+BGM/10, Shareability/10 + exact steps to maximize views on YouTube & Facebook and push score to 95+)\n")
            append("Keep spoken dialogue brief in Bengali sharing the Viral Score out of 100 and confirming the A-to-Z Master Pack is saved in Files.")
        }

        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionText.value = "⭐ Master Pack তৈরি হচ্ছে… (6 Agents)"
            try {
                val result = orchestrator.askCrew(
                    userMessage = masterPrompt,
                    project = project,
                    history = messages.value,
                    mode = MeetingMode.DEEP,
                    language = settings.value.preferredLanguage,
                    lockedAgent = null,
                    mutedAgents = _mutedAgents.value,
                    liveCameraFrame = null,
                    networkProfile = profile,
                    trendingVideos = trends.value
                )
                handleOrchestrationResult(
                    projectId = projId,
                    result = result,
                    allowUnlimitedContinuation = false,
                    topicAnchor = ""
                )
                _statusToast.value = "Master Pack saved permanently in Files"
            } catch (e: MissingApiKeyException) {
                _errorBanner.value = e.message
                _promptOpenSettings.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Master Pack generation failed", e)
                _errorBanner.value = e.localizedMessage ?: "Master Pack generation failed."
                _captionText.value = e.localizedMessage ?: "Check your API key in Settings."
            } finally {
                _isThinking.value = false
            }
        }
    }

    fun refreshLiveTrends(niche: String) {
        if (settings.value.apiKeys.isEmpty()) {
            _trendRadarState.value = TrendRadarState.Error("Add a Gemini API key in Settings first.")
            _promptOpenSettings.value = true
            return
        }
        val profile = networkMonitor.currentProfile()
        _networkLabel.value = profile.label
        viewModelScope.launch {
            _trendRadarState.value = TrendRadarState.Loading
            try {
                val res = trendService.fetchLiveTrends(
                    niche = niche,
                    language = settings.value.preferredLanguage,
                    networkProfile = profile
                )
                trendStore.replaceFetchedTrends(
                    fetched = res.items,
                    niche = niche,
                    grounded = res.isLiveGrounded
                )
                _trendRadarState.value = TrendRadarState.Idle
                _statusToast.value = res.note ?: "Trends synced to Riya"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Trend radar fetch failed", e)
                _trendRadarState.value = TrendRadarState.Error(
                    e.localizedMessage ?: "Couldn't fetch live trends right now."
                )
            }
        }
    }

    fun addCustomTrend(input: String) {
        val clean = input.trim()
        if (clean.isEmpty()) return
        if (settings.value.apiKeys.isEmpty()) {
            _trendRadarState.value = TrendRadarState.Error("Add a Gemini API key in Settings first.")
            _promptOpenSettings.value = true
            return
        }
        viewModelScope.launch {
            _trendRadarState.value = TrendRadarState.Loading
            try {
                val analyzed = trendService.analyzeCustomTrend(
                    input = clean,
                    language = settings.value.preferredLanguage
                )
                trendStore.addOrUpdateCustomTrend(analyzed)
                _trendRadarState.value = TrendRadarState.Idle
                _statusToast.value = "Added to Riya's Trend Memory!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Custom trend analysis failed", e)
                _trendRadarState.value = TrendRadarState.Error(
                    e.localizedMessage ?: "Couldn't analyze that link or topic."
                )
            }
        }
    }

    fun removeTrend(id: String) {
        trendStore.removeTrend(id)
    }

    fun clearTrendError() {
        if (_trendRadarState.value is TrendRadarState.Error) {
            _trendRadarState.value = TrendRadarState.Idle
        }
    }

    fun saveTrendToPack(item: TrendingVideoItem) {
        val projId = _selectedProjectId.value ?: return
        viewModelScope.launch {
            val content = buildString {
                append("${item.platform.label} • ${item.format.label}")
                if (item.viewsSignal.isNotBlank()) append(" • ${item.viewsSignal}")
                if (item.creatorOrChannel.isNotBlank()) append("\nCreator: ${item.creatorOrChannel}")
                if (item.whyViral.isNotBlank()) append("\n\nWhy Viral:\n${item.whyViral}")
                if (item.hookAnalysis.isNotBlank()) append("\n\n0:03 Hook Breakdown:\n${item.hookAnalysis}")
                if (item.remakeIdea.isNotBlank()) append("\n\nOur Remake Angle:\n${item.remakeIdea}")
                if (item.sourceUrl.isNotBlank()) append("\n\nSource: ${item.sourceUrl}")
            }
            repository.saveArtifact(
                projectId = projId,
                category = ArtifactCategory.RESEARCH,
                title = "Trend: ${item.title.take(40)}",
                agentId = AgentRole.RESEARCH.id,
                content = content
            )
            _statusToast.value = "Trend saved to Production Pack"
        }
    }

    fun discussTrendWithRiya(item: TrendingVideoItem) {
        _lockedAgent.value = AgentRole.RESEARCH
        _captionAgent.value = AgentRole.RESEARCH
        val prompt = if (settings.value.preferredLanguage == TargetLanguage.EN) {
            "Riya, let's break down this trending ${item.platform.label} ${item.format.label}: \"${item.title}\" (${item.viewsSignal}). Why is it getting so many views, and give me a step-by-step original idea & 0:03 hook we can make next!"
        } else {
            "রিয়া, ${item.platform.label} ${item.format.label}-এর এই ট্রেন্ডিং ভিডিওটা নিয়ে ধাপে ধাপে আলোচনা করি: \"${item.title}\" (${item.viewsSignal})। এটা কেন এত ভিউ পাচ্ছে আর আমরা এটা থেকে কীভাবে ইউনিক আইডিয়া ও দারুণ ০:০৩ হুক বানাবো?"
        }
        sendUserMessage(prompt)
    }

    fun discussTopTrendsWithRiya() {
        val top = trends.value.take(4)
        if (top.isEmpty()) return
        _lockedAgent.value = AgentRole.RESEARCH
        _captionAgent.value = AgentRole.RESEARCH
        val summaryList = top.joinToString("; ") { "${it.platform.label} ${it.format.label}: ${it.title}" }
        val prompt = if (settings.value.preferredLanguage == TargetLanguage.EN) {
            "Riya, review our synced live YouTube & Facebook trending videos ($summaryList). Pick the #1 highest-potential topic for us right now and guide me step-by-step!"
        } else {
            "রিয়া, ইউটিউব ও ফেসবুকের এই লেটেস্ট ট্রেন্ডিং ভিডিওগুলো দেখে বলো ($summaryList) — এখন আমাদের জন্য কোন টপিকটা সবচেয়ে বেশি ভাইরাল হবে, ধাপে ধাপে আলোচনা শুরু করো!"
        }
        sendUserMessage(prompt)
    }

    fun verifyAndSaveSettings(
        preferredLanguage: TargetLanguage,
        voiceEnabled: Boolean,
        defaultMode: MeetingMode,
        selectedModel: String,
        rawKeys: List<String>
    ) {
        val cleanModel = selectedModel.trim().ifBlank { StudioSettings.DEFAULT_MODEL }
        val cleanKeys = rawKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        if (cleanKeys.isEmpty()) {
            repository.settingsStore.updatePreferences(
                preferredLanguage = preferredLanguage,
                voiceEnabled = voiceEnabled,
                defaultMode = defaultMode,
                selectedModel = cleanModel,
                apiKeys = emptyList(),
                isVerified = false,
                verificationBanner = "",
                verificationDetail = "",
                activeModelName = cleanModel
            )
            _meetingMode.value = defaultMode
            _lastVerificationReport.value = null
            _statusToast.value = "Settings saved"
            return
        }

        viewModelScope.launch {
            _isVerifyingKeys.value = true
            _lastVerificationReport.value = null
            try {
                val report = orchestrator.verifyKeys(cleanKeys, cleanModel)
                _lastVerificationReport.value = report
                if (report.isSuccess) {
                    repository.settingsStore.updatePreferences(
                        preferredLanguage = preferredLanguage,
                        voiceEnabled = voiceEnabled,
                        defaultMode = defaultMode,
                        selectedModel = cleanModel,
                        apiKeys = report.validKeys,
                        isVerified = true,
                        verificationBanner = report.bannerText,
                        verificationDetail = report.detailText,
                        activeModelName = report.activeModel
                    )
                    _meetingMode.value = defaultMode
                    _errorBanner.value = null
                    _captionText.value = "Ready! ${report.validKeys.size} Gemini key(s) verified • ${StudioSettings.shortModelName(report.activeModel)}"
                } else {
                    repository.settingsStore.updatePreferences(
                        preferredLanguage = preferredLanguage,
                        voiceEnabled = voiceEnabled,
                        defaultMode = defaultMode,
                        selectedModel = cleanModel,
                        apiKeys = settings.value.apiKeys,
                        isVerified = false,
                        verificationBanner = "",
                        verificationDetail = "",
                        activeModelName = cleanModel
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _lastVerificationReport.value = VerificationReport(
                    validKeys = emptyList(),
                    removedInvalidCount = 0,
                    rateLimitedKeysCount = 0,
                    respondingModels = emptyList(),
                    primaryModel = cleanModel,
                    activeModel = cleanModel,
                    bannerText = "",
                    detailText = e.localizedMessage ?: "Verification failed. Check your network and try again.",
                    isSuccess = false
                )
            } finally {
                _isVerifyingKeys.value = false
            }
        }
    }

    fun clearAllApiKeys() {
        orchestrator.resetHealthState()
        repository.settingsStore.clearKeysAndVerification()
        _lastVerificationReport.value = null
        _statusToast.value = "Gemini API keys cleared"
    }

    fun verifyAndSaveGroqKeys(
        selectedGroqModel: String,
        rawKeys: List<String>
    ) {
        val cleanModel = selectedGroqModel.trim().ifBlank { StudioSettings.DEFAULT_GROQ_MODEL }
        val cleanKeys = rawKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanKeys.isEmpty()) {
            repository.settingsStore.updateGroqSettings(
                groqKeys = emptyList(),
                selectedGroqModel = cleanModel,
                isVerified = false,
                verificationBanner = "",
                verificationDetail = "",
                activeModelName = cleanModel
            )
            _lastGroqReport.value = null
            _statusToast.value = "Groq settings cleared"
            return
        }
        viewModelScope.launch {
            _isVerifyingGroq.value = true
            _lastGroqReport.value = null
            try {
                val report = orchestrator.verifyGroqKeys(cleanKeys, cleanModel)
                _lastGroqReport.value = report
                if (report.isSuccess) {
                    repository.settingsStore.updateGroqSettings(
                        groqKeys = report.validKeys,
                        selectedGroqModel = cleanModel,
                        isVerified = true,
                        verificationBanner = report.bannerText,
                        verificationDetail = report.detailText,
                        activeModelName = report.activeModel
                    )
                    _errorBanner.value = null
                    _captionText.value = "⚡ Groq Turbo active! Whisper STT + instant chat ready with Gemini voices."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _lastGroqReport.value = VerificationReport(
                    validKeys = emptyList(),
                    removedInvalidCount = 0,
                    rateLimitedKeysCount = 0,
                    respondingModels = emptyList(),
                    primaryModel = cleanModel,
                    activeModel = cleanModel,
                    bannerText = "",
                    detailText = e.localizedMessage ?: "Groq verification failed.",
                    isSuccess = false
                )
            } finally {
                _isVerifyingGroq.value = false
            }
        }
    }

    fun clearAllGroqKeys() {
        orchestrator.resetGroqHealthState()
        repository.settingsStore.clearGroqKeysAndVerification()
        _lastGroqReport.value = null
        _statusToast.value = "Groq API keys cleared"
    }

    private suspend fun handleOrchestrationResult(
        projectId: String,
        result: OrchestrationResult,
        allowUnlimitedContinuation: Boolean = false,
        topicAnchor: String = ""
    ) {
        // Show Turn 1 caption & start Gemini voice IMMEDIATELY — zero waiting for Room DB writes!
        val firstTurn = result.turns.firstOrNull()
        val myGen = ++speechGeneration
        if (firstTurn != null) {
            _activeSpeakingAgent.value = firstTurn.agent
            _captionAgent.value = firstTurn.agent
            _captionText.value = firstTurn.text
            _isAgentsSpeaking.value = true
        }

        // Persist memory, messages, and artifacts asynchronously in the background
        persistRoundAsync(projectId, result)

        val currentSpeechJob = viewModelScope.launch {
            try {
                voiceQueue.speakTurnsSequentially(
                    turns = result.turns,
                    voiceEnabled = settings.value.voiceEnabled,
                    mutedAgents = _mutedAgents.value,
                    onActiveTurn = { turn ->
                        if (speechGeneration == myGen) {
                            _activeSpeakingAgent.value = turn.agent
                            _captionAgent.value = turn.agent
                            _captionText.value = turn.text
                        }
                    },
                    onAllDone = {
                        if (speechGeneration == myGen && !allowUnlimitedContinuation) {
                            _activeSpeakingAgent.value = null
                            _isAgentsSpeaking.value = false
                        }
                    }
                )
            } finally {
                if (speechGeneration == myGen && !allowUnlimitedContinuation) {
                    _activeSpeakingAgent.value = null
                    _isAgentsSpeaking.value = false
                }
            }
        }
        activeSpeechJob = currentSpeechJob

        // Launch seamless unlimited 6-agent roundtable loop (pre-fetches Round k+1 while Round k speaks!)
        if (allowUnlimitedContinuation &&
            _isUnlimitedDiscussion.value &&
            _lockedAgent.value == null &&
            result.turns.isNotEmpty() &&
            topicAnchor.isNotBlank()
        ) {
            startUnlimitedRoundtable(
                projectId = projectId,
                topicAnchor = topicAnchor,
                initialResult = result,
                initialSpeechJob = currentSpeechJob
            )
        }
    }

    private fun startUnlimitedRoundtable(
        projectId: String,
        topicAnchor: String,
        initialResult: OrchestrationResult,
        initialSpeechJob: Job
    ) {
        val myRtGen = ++roundtableGeneration
        activeRoundtableJob?.cancel()
        activeRoundtableJob = viewModelScope.launch {
            var roundNumber = 2
            var lastSpeakers = initialResult.turns.map { it.agent }
            val rollingDialogue = initialResult.turns
                .map { "${it.agent.personName}: ${it.text}" }
                .toMutableList()
            var speakingJob: Job = initialSpeechJob

            try {
                while (roundtableGeneration == myRtGen &&
                    _isUnlimitedDiscussion.value &&
                    _lockedAgent.value == null
                ) {
                    val projectSnap = activeProject()
                    val profileSnap = networkMonitor.currentProfile()
                    val modeSnap = _meetingMode.value
                    val langSnap = settings.value.preferredLanguage
                    val mutedSnap = _mutedAgents.value
                    val trendsSnap = trends.value
                    val dialogueSnap = rollingDialogue.toList()
                    val speakersSnap = lastSpeakers

                    // PRE-FETCH the next round silently WHILE the current round is still speaking!
                    val nextRoundResult = try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            orchestrator.askCrewContinuationRound(
                                topicAnchor = topicAnchor,
                                roundNumber = roundNumber,
                                lastSpeakers = speakersSnap,
                                recentDialogueLines = dialogueSnap,
                                project = projectSnap,
                                mode = modeSnap,
                                language = langSnap,
                                mutedAgents = mutedSnap,
                                networkProfile = profileSnap,
                                trendingVideos = trendsSnap
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Roundtable pre-fetch stopped gracefully: ${e.message}")
                        break
                    }

                    // Wait for current speaking round to finish cleanly before starting next round
                    speakingJob.join()

                    if (roundtableGeneration != myRtGen ||
                        !_isUnlimitedDiscussion.value ||
                        _lockedAgent.value != null ||
                        nextRoundResult.turns.isEmpty()
                    ) {
                        break
                    }

                    persistRoundAsync(projectId, nextRoundResult)
                    lastSpeakers = nextRoundResult.turns.map { it.agent }
                    nextRoundResult.turns.forEach { t ->
                        rollingDialogue.add("${t.agent.personName}: ${t.text}")
                    }
                    while (rollingDialogue.size > 10) {
                        rollingDialogue.removeAt(0)
                    }
                    roundNumber++

                    val nextSpeechGen = ++speechGeneration
                    val firstNext = nextRoundResult.turns.first()
                    _activeSpeakingAgent.value = firstNext.agent
                    _captionAgent.value = firstNext.agent
                    _captionText.value = firstNext.text
                    _isAgentsSpeaking.value = true

                    speakingJob = viewModelScope.launch {
                        voiceQueue.speakTurnsSequentially(
                            turns = nextRoundResult.turns,
                            voiceEnabled = settings.value.voiceEnabled,
                            mutedAgents = _mutedAgents.value,
                            onActiveTurn = { turn ->
                                if (speechGeneration == nextSpeechGen) {
                                    _activeSpeakingAgent.value = turn.agent
                                    _captionAgent.value = turn.agent
                                    _captionText.value = turn.text
                                }
                            },
                            onAllDone = { /* Next round takes over or finally clears */ }
                        )
                    }
                    activeSpeechJob = speakingJob
                }
            } finally {
                if (roundtableGeneration == myRtGen) {
                    speakingJob.join()
                    if (roundtableGeneration == myRtGen) {
                        _activeSpeakingAgent.value = null
                        _isAgentsSpeaking.value = false
                    }
                }
            }
        }
    }

    private fun persistRoundAsync(projectId: String, result: OrchestrationResult) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            if (result.updatedMemorySummary.isNotBlank()) {
                repository.updateProject(
                    projectId = projectId,
                    summary = result.updatedMemorySummary
                )
            }
            val savedCategories = linkedSetOf<ArtifactCategory>()
            for (turn in result.turns) {
                repository.addMessage(
                    projectId = projectId,
                    sender = turn.agent.displayName,
                    agentId = turn.agent.id,
                    text = turn.text,
                    language = turn.language
                )
                if (!turn.artifactContent.isNullOrBlank()) {
                    val category = turn.artifactCategory ?: ArtifactCategory.PROMPTS
                    repository.saveArtifact(
                        projectId = projectId,
                        category = category,
                        title = turn.artifactTitle ?: "${turn.agent.displayName} Output",
                        agentId = turn.agent.id,
                        content = turn.artifactContent,
                        score = turn.score
                    )
                    savedCategories.add(category)
                }
            }
            if (savedCategories.isNotEmpty()) {
                val labels = savedCategories.joinToString(", ") { it.label }
                _statusToast.value = "Saved to Files → $labels"
            }
        }
    }

    private fun stopRoundtableOnly() {
        roundtableGeneration++
        activeRoundtableJob?.cancel()
        activeRoundtableJob = null
    }

    fun interruptSpeechOnly() {
        roundtableGeneration++
        speechGeneration++
        activeRoundtableJob?.cancel()
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        roundtableGeneration++
        activeRoundtableJob?.cancel()
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        beepSilencer.forceRestore()
        voiceQueue.release()
    }
}
