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
import com.example.ai.OrchestrationResult
import com.example.ai.StopCommandDetector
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
    val beepSilencer: MicBeepSilencer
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

    private val _isVerifyingKeys = MutableStateFlow(false)
    val isVerifyingKeys: StateFlow<Boolean> = _isVerifyingKeys.asStateFlow()

    private val _lastVerificationReport = MutableStateFlow<VerificationReport?>(null)
    val lastVerificationReport: StateFlow<VerificationReport?> = _lastVerificationReport.asStateFlow()

    private var activeAiJob: Job? = null
    private var activeSpeechJob: Job? = null
    private var speechGeneration = 0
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
        speechGeneration++
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isThinking.value = false
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
        _captionText.value = "Silenced. Waiting for your next command…"
        _statusToast.value = "Silenced — listening for next command"
    }

    fun interruptOrEndCall() {
        speechGeneration++
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isThinking.value = false
        _isListening.value = false
        _isHandsFreeMode.value = false
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
        _captionText.value = "Session paused. Tap Mic or ask a new question anytime."
    }

    fun sendUserMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (StopCommandDetector.isStopCommand(text)) {
            executeVoiceStopCommand()
            return
        }
        val projId = _selectedProjectId.value ?: return

        if (settings.value.apiKeys.isEmpty()) {
            _errorBanner.value = "Add at least one free Gemini API key in Settings."
            _promptOpenSettings.value = true
            return
        }

        interruptSpeechOnly()
        _errorBanner.value = null
        val isBn = MultiAgentOrchestrator.containsBengali(text)
        val project = activeProject()
        val liveFrame = if (_isCameraOn.value) {
            try {
                cameraFrameCapturer?.invoke()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        val currentMuted = _mutedAgents.value

        activeAiJob = viewModelScope.launch {
            _isThinking.value = true
            _captionText.value = if (liveFrame != null) {
                "Crew is watching & thinking…"
            } else {
                "Crew is thinking…"
            }
            repository.addMessage(
                projectId = projId,
                sender = "CREATOR (HOST)",
                agentId = "host",
                text = text,
                language = if (isBn) "BN" else "EN"
            )
            try {
                val result = orchestrator.askCrew(
                    userMessage = text,
                    project = project,
                    history = messages.value,
                    mode = _meetingMode.value,
                    language = settings.value.preferredLanguage,
                    lockedAgent = _lockedAgent.value,
                    mutedAgents = currentMuted,
                    liveCameraFrame = liveFrame
                )
                handleOrchestrationResult(projId, result)
            } catch (e: MissingApiKeyException) {
                _errorBanner.value = e.message
                _promptOpenSettings.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Crew orchestration failed", e)
                _errorBanner.value = e.localizedMessage ?: "Gemini API request failed."
                _captionText.value = e.localizedMessage ?: "Check your Gemini API key in Settings."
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
            _captionText.value = "Raju — Editor Agent is sampling frames & auditing pacing…"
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
                handleOrchestrationResult(projId, result)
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
        _statusToast.value = "API keys cleared"
    }

    private suspend fun handleOrchestrationResult(
        projectId: String,
        result: OrchestrationResult
    ) {
        if (result.updatedMemorySummary.isNotBlank()) {
            repository.updateProject(
                projectId = projectId,
                summary = result.updatedMemorySummary
            )
        }

        for (turn in result.turns) {
            repository.addMessage(
                projectId = projectId,
                sender = turn.agent.displayName,
                agentId = turn.agent.id,
                text = turn.text,
                language = turn.language
            )
            if (turn.artifactCategory != null && !turn.artifactContent.isNullOrBlank()) {
                repository.saveArtifact(
                    projectId = projectId,
                    category = turn.artifactCategory,
                    title = turn.artifactTitle ?: "${turn.agent.displayName} Output",
                    agentId = turn.agent.id,
                    content = turn.artifactContent,
                    score = turn.score
                )
            }
        }

        val myGen = ++speechGeneration
        _isAgentsSpeaking.value = result.turns.isNotEmpty()
        activeSpeechJob = viewModelScope.launch {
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
                        if (speechGeneration == myGen) {
                            _activeSpeakingAgent.value = null
                            _isAgentsSpeaking.value = false
                        }
                    }
                )
            } finally {
                if (speechGeneration == myGen) {
                    _activeSpeakingAgent.value = null
                    _isAgentsSpeaking.value = false
                }
            }
        }
    }

    fun interruptSpeechOnly() {
        speechGeneration++
        activeSpeechJob?.cancel()
        voiceQueue.stop()
        _isAgentsSpeaking.value = false
        _activeSpeakingAgent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        activeAiJob?.cancel()
        activeSpeechJob?.cancel()
        beepSilencer.forceRestore()
        voiceQueue.release()
    }
}
