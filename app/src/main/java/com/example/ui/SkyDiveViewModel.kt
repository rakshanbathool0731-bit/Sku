package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.DeviceAction
import com.example.actions.DrawStroke
import com.example.actions.DrawingExporter
import com.example.actions.DrawingLayer
import com.example.actions.SkyDiveAccessibilityService
import com.example.actions.VoiceActionExecutor
import com.example.ai.AiDrawingGenerator
import com.example.ai.AiService
import com.example.ai.ConnectionTestResult
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.ApiKeyVault
import com.example.data.BUILTIN_PROVIDER_ID
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatSessionSummary
import com.example.data.CommunicationMode
import com.example.data.CursorConfig
import com.example.data.CursorStyle
import com.example.data.MemoryRepository
import com.example.data.MessageRole
import com.example.data.PendingConfirmation
import com.example.data.PersonaPreset
import com.example.data.PersonaPresets
import com.example.data.PreferencesRepository
import com.example.data.SkyDiveDatabase
import com.example.data.TtsVoiceOption
import com.example.data.UserMemoryItem
import com.example.data.VoiceConfig
import com.example.data.VoicePhase
import com.example.skills.CommandCategory
import com.example.skills.PipelineStep
import com.example.skills.PipelineTrace
import com.example.skills.ResearchResult
import com.example.skills.SafeMathEvaluator
import com.example.skills.SkillRegistry
import com.example.skills.WebResearchClient
import com.example.ui.screens.DrawingUiState
import com.example.voice.SpeechRecognizerManager
import com.example.voice.TextToSpeechManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "SkyDiveViewModel"

data class VoiceUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val liveUserText: String = "",
    val lastUserPrompt: String = "",
    val streamingReplyText: String = "",
    val audioLevel: Float = 0f,
    val errorMessage: String? = null,
    val activeSessionId: Long? = null,
    val testingProviderId: String? = null,
    val statusToast: String? = null,
    val isVoiceLoopActive: Boolean = false,
    val lastPipelineTrace: PipelineTrace? = null,
)

class SkyDiveViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = PreferencesRepository(application)
    private val apiKeyVault = ApiKeyVault(application)
    private val chatDb = SkyDiveDatabase.getInstance(application)
    private val chatRepo = ChatRepository(chatDb.chatDao())
    private val memoryRepo = MemoryRepository(chatDb.memoryDao())
    private val aiService = AiService()
    private val drawingGenerator = AiDrawingGenerator(aiService)

    private var activeGenerationJob: Job? = null
    private var activeDrawJob: Job? = null
    private var autoRelistenJob: Job? = null
    private var consecutiveNoMatch = 0
    private var lastSearchResults: List<ResearchResult> = emptyList()

    private val _voiceUi = MutableStateFlow(VoiceUiState())
    val voiceUi: StateFlow<VoiceUiState> = _voiceUi.asStateFlow()

    private val _drawingState = MutableStateFlow(DrawingUiState())
    val drawingState: StateFlow<DrawingUiState> = _drawingState.asStateFlow()

    private val _pendingTabNavigation = MutableStateFlow<String?>(null)
    val pendingTabNavigation: StateFlow<String?> = _pendingTabNavigation.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _triggerFilePicker = MutableStateFlow(false)
    val triggerFilePicker: StateFlow<Boolean> = _triggerFilePicker.asStateFlow()

    private val _pendingDocumentDraft = MutableStateFlow<Pair<String, String>?>(null)
    val pendingDocumentDraft: StateFlow<Pair<String, String>?> = _pendingDocumentDraft.asStateFlow()

    val cursorConfig: StateFlow<CursorConfig> = prefsRepo.cursorConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, CursorConfig())

    val voiceConfig: StateFlow<VoiceConfig> = prefsRepo.voiceConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceConfig())

    val enabledSkillIds: StateFlow<Set<String>> = prefsRepo.enabledSkills
        .stateIn(viewModelScope, SharingStarted.Eagerly, SkillRegistry.defaultEnabledIds())

    val memories: StateFlow<List<UserMemoryItem>> = memoryRepo.memories
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val providers: StateFlow<List<AiProviderProfile>> = apiKeyVault.profiles

    val activeProviderId: StateFlow<String> = prefsRepo.activeProviderId
        .stateIn(viewModelScope, SharingStarted.Eagerly, BUILTIN_PROVIDER_ID)

    val activeProvider: StateFlow<AiProviderProfile> = combine(
        providers,
        activeProviderId,
    ) { list, id ->
        list.firstOrNull { it.id == id } ?: list.first()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, apiKeyVault.getProfileOrBuiltIn(BUILTIN_PROVIDER_ID))

    val sessions: StateFlow<List<ChatSessionSummary>> = chatRepo.sessions
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _selectedHistorySessionId = MutableStateFlow<Long?>(null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeSessionMessages: StateFlow<List<ChatMessage>> = _voiceUi
        .flatMapLatest { state ->
            val id = state.activeSessionId
            if (id != null) chatRepo.observeMessages(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val historyDetailMessages: StateFlow<List<ChatMessage>> = _selectedHistorySessionId
        .flatMapLatest { id ->
            if (id != null) chatRepo.observeMessages(id) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val ttsManager = TextToSpeechManager(application) {
        onAiSpeechCompleted()
    }

    val availableVoices: StateFlow<List<TtsVoiceOption>> = ttsManager.availableVoices

    private val speechManager = SpeechRecognizerManager(
        context = application,
        onFinalTranscript = { spoken ->
            consecutiveNoMatch = 0
            sendUserMessage(spoken, triggeredByVoice = true)
        },
        onSpeechError = { message, recoverable ->
            handleSpeechError(message, recoverable)
        },
    )

    init {
        viewModelScope.launch {
            voiceConfig.collect { cfg ->
                ttsManager.applyConfig(cfg)
                speechManager.setLanguageTag(cfg.languageTag)
            }
        }
        viewModelScope.launch {
            speechManager.partialText.collect { partial ->
                if (partial.isNotBlank() && _voiceUi.value.phase == VoicePhase.LISTENING) {
                    _voiceUi.update { it.copy(liveUserText = partial) }
                }
            }
        }
        viewModelScope.launch {
            speechManager.audioLevel.collect { level ->
                _voiceUi.update { it.copy(audioLevel = level) }
            }
        }
    }

    fun consumeTabNavigation() {
        _pendingTabNavigation.value = null
    }

    fun consumeFilePicker() {
        _triggerFilePicker.value = false
    }

    fun consumeDocumentDraft() {
        _pendingDocumentDraft.value = null
    }

    fun dismissConfirmation() {
        _pendingConfirmation.value = null
    }

    fun onFilePicked(displayName: String?) {
        val msg = if (!displayName.isNullOrBlank()) {
            "Selected file: $displayName"
        } else {
            "File selection canceled."
        }
        showToast(msg)
    }

    fun onDocumentSaved(success: Boolean, title: String) {
        showToast(if (success) "Saved \"$title\" to your device." else "Could not save document.")
    }

    private fun handleSpeechError(message: String, recoverable: Boolean) {
        val current = _voiceUi.value
        if (current.phase == VoicePhase.THINKING || current.phase == VoicePhase.SPEAKING) {
            return
        }
        if (recoverable && current.isVoiceLoopActive && voiceConfig.value.handsFreeLoop && consecutiveNoMatch < 2) {
            consecutiveNoMatch++
            _voiceUi.update {
                it.copy(phase = VoicePhase.IDLE, liveUserText = "", errorMessage = message)
            }
            scheduleRelisten(900L)
        } else {
            consecutiveNoMatch = 0
            _voiceUi.update {
                it.copy(
                    phase = VoicePhase.ERROR,
                    isVoiceLoopActive = false,
                    liveUserText = "",
                    errorMessage = message,
                )
            }
        }
    }

    private fun onAiSpeechCompleted() {
        val ui = _voiceUi.value
        if (ui.phase == VoicePhase.SPEAKING || ui.phase == VoicePhase.THINKING) {
            val shouldContinue = ui.isVoiceLoopActive &&
                voiceConfig.value.handsFreeLoop &&
                voiceConfig.value.communicationMode == CommunicationMode.VOICE
            _voiceUi.update {
                it.copy(phase = VoicePhase.IDLE, errorMessage = null)
            }
            if (shouldContinue) {
                scheduleRelisten(420L)
            }
        }
    }

    private fun scheduleRelisten(delayMs: Long) {
        autoRelistenJob?.cancel()
        autoRelistenJob = viewModelScope.launch {
            delay(delayMs)
            if (_voiceUi.value.phase == VoicePhase.IDLE && _voiceUi.value.isVoiceLoopActive) {
                beginListeningInternal()
            }
        }
    }

    fun onMicPrimaryTapped() {
        when (_voiceUi.value.phase) {
            VoicePhase.LISTENING -> {
                autoRelistenJob?.cancel()
                speechManager.stopListening()
                _voiceUi.update {
                    it.copy(
                        phase = VoicePhase.IDLE,
                        isVoiceLoopActive = false,
                        liveUserText = "",
                    )
                }
            }
            VoicePhase.SPEAKING, VoicePhase.THINKING -> {
                activeGenerationJob?.cancel()
                autoRelistenJob?.cancel()
                ttsManager.stop()
                _voiceUi.update {
                    it.copy(
                        streamingReplyText = "",
                        errorMessage = null,
                        isVoiceLoopActive = voiceConfig.value.handsFreeLoop &&
                            voiceConfig.value.communicationMode == CommunicationMode.VOICE,
                    )
                }
                beginListeningInternal()
            }
            VoicePhase.IDLE, VoicePhase.ERROR -> {
                consecutiveNoMatch = 0
                _voiceUi.update {
                    it.copy(
                        errorMessage = null,
                        isVoiceLoopActive = voiceConfig.value.handsFreeLoop &&
                            voiceConfig.value.communicationMode == CommunicationMode.VOICE,
                    )
                }
                beginListeningInternal()
            }
        }
    }

    fun stopAllVoiceActivity() {
        activeGenerationJob?.cancel()
        autoRelistenJob?.cancel()
        speechManager.cancel()
        ttsManager.stop()
        _voiceUi.update {
            it.copy(
                phase = VoicePhase.IDLE,
                isVoiceLoopActive = false,
                liveUserText = "",
                audioLevel = 0f,
            )
        }
    }

    private fun beginListeningInternal() {
        ttsManager.stop()
        _voiceUi.update {
            it.copy(
                phase = VoicePhase.LISTENING,
                liveUserText = "",
                errorMessage = null,
            )
        }
        speechManager.startListening()
    }

    private fun shouldSpeakForMode(triggeredByVoice: Boolean): Boolean {
        val cfg = voiceConfig.value
        return when (cfg.communicationMode) {
            CommunicationMode.VOICE -> cfg.autoSpeakReplies || triggeredByVoice
            CommunicationMode.HYBRID -> cfg.autoSpeakReplies || triggeredByVoice
            CommunicationMode.TEXT -> triggeredByVoice
        }
    }

    private fun buildSystemPromptWithMemory(basePrompt: String): String {
        val savedMemories = memories.value
        if (savedMemories.isEmpty()) return basePrompt
        val bulletBlock = savedMemories.take(20).joinToString("\n") { "- ${it.content}" }
        return "$basePrompt\n\nPersistent user memories (always respect these):\n$bulletBlock"
    }

    private fun buildTrace(
        triggeredByVoice: Boolean,
        category: CommandCategory,
        summary: String,
        planDetail: String,
        permissionDetail: String,
        executionDetail: String,
        verificationDetail: String,
        responseDetail: String,
    ): PipelineTrace {
        return PipelineTrace(
            category = category,
            summary = summary,
            steps = listOf(
                PipelineStep("Recognition", if (triggeredByVoice) "Voice transcript captured" else "Text prompt captured"),
                PipelineStep("Understanding", "Normalized command & conversation context"),
                PipelineStep("Classification", category.label),
                PipelineStep("Planning", planDetail),
                PipelineStep("Permission Check", permissionDetail),
                PipelineStep("Execution", executionDetail),
                PipelineStep("Verification", verificationDetail),
                PipelineStep("Response", responseDetail),
            ),
        )
    }

    fun sendUserMessage(rawText: String, triggeredByVoice: Boolean = false) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return

        activeGenerationJob?.cancel()
        autoRelistenJob?.cancel()
        speechManager.cancel()
        ttsManager.stop()

        val action = VoiceActionExecutor.parseVoiceCommand(clean)
        if (action != null) {
            handleVoiceAction(clean, action, triggeredByVoice)
            return
        }

        val provider = activeProvider.value
        val vCfg = voiceConfig.value
        val shouldSpeak = shouldSpeakForMode(triggeredByVoice)

        activeGenerationJob = viewModelScope.launch {
            val baseTrace = buildTrace(
                triggeredByVoice = triggeredByVoice,
                category = CommandCategory.GENERAL_AI,
                summary = "Answered with ${provider.label}",
                planDetail = "Route prompt + ${memories.value.size} memory items to ${provider.model}",
                permissionDetail = "No device permission required",
                executionDetail = "Streaming reply from ${provider.label}",
                verificationDetail = "Response received",
                responseDetail = if (shouldSpeak) "Displayed & spoken aloud" else "Displayed in chat",
            )
            _voiceUi.update {
                it.copy(
                    phase = VoicePhase.THINKING,
                    liveUserText = "",
                    lastUserPrompt = clean,
                    streamingReplyText = "",
                    errorMessage = null,
                    isVoiceLoopActive = triggeredByVoice && vCfg.handsFreeLoop && vCfg.communicationMode == CommunicationMode.VOICE,
                    lastPipelineTrace = baseTrace,
                )
            }

            try {
                val sessionId = _voiceUi.value.activeSessionId
                    ?: chatRepo.createSession(clean, provider.label).also { newId ->
                        _voiceUi.update { it.copy(activeSessionId = newId) }
                    }

                val priorHistory = chatRepo.getMessages(sessionId)
                chatRepo.appendMessage(sessionId, MessageRole.USER, clean, provider.label)

                if (shouldSpeak) {
                    ttsManager.beginStream()
                }

                val apiKey = apiKeyVault.getApiKey(provider.id)
                var hasStartedSpeaking = false
                val fullReply = aiService.streamReply(
                    profile = provider,
                    apiKey = apiKey,
                    systemPrompt = buildSystemPromptWithMemory(vCfg.customSystemPrompt),
                    history = priorHistory,
                    userMessage = clean,
                    temperature = vCfg.temperature,
                    maxOutputTokens = vCfg.maxOutputTokens,
                ) { fullText, delta ->
                    _voiceUi.update { state ->
                        state.copy(
                            phase = if (shouldSpeak) VoicePhase.SPEAKING else VoicePhase.THINKING,
                            streamingReplyText = fullText,
                        )
                    }
                    if (shouldSpeak) {
                        hasStartedSpeaking = true
                        ttsManager.pushStreamDelta(delta)
                    }
                }

                chatRepo.appendMessage(sessionId, MessageRole.ASSISTANT, fullReply, provider.label)
                _voiceUi.update { it.copy(streamingReplyText = fullReply) }

                if (shouldSpeak) {
                    if (hasStartedSpeaking) ttsManager.endStream() else ttsManager.speakFullText(fullReply)
                } else {
                    _voiceUi.update { it.copy(phase = VoicePhase.IDLE) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                ttsManager.stop()
                _voiceUi.update {
                    it.copy(
                        phase = VoicePhase.ERROR,
                        isVoiceLoopActive = false,
                        errorMessage = "Response timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI reply failed", e)
                ttsManager.stop()
                _voiceUi.update {
                    it.copy(
                        phase = VoicePhase.ERROR,
                        isVoiceLoopActive = false,
                        errorMessage = e.localizedMessage ?: "Could not reach ${provider.label}.",
                    )
                }
            }
        }
    }

    private fun requiredSkillIdFor(action: DeviceAction): String? = when (action) {
        is DeviceAction.OpenApp,
        DeviceAction.OpenGallery,
        is DeviceAction.OpenSettings,
        -> "app_control"
        is DeviceAction.SearchWeb,
        is DeviceAction.SearchYouTube,
        is DeviceAction.ResearchTopic,
        is DeviceAction.OpenSearchResult,
        is DeviceAction.OpenUrl,
        is DeviceAction.OpenMaps,
        -> "browser_research"
        is DeviceAction.DrawOnCanvas,
        DeviceAction.ClearCanvas,
        DeviceAction.UndoCanvas,
        DeviceAction.RedoCanvas,
        DeviceAction.ShareCanvas,
        -> "drawing"
        is DeviceAction.Calculate -> "calculator"
        is DeviceAction.SetAlarm,
        is DeviceAction.SetTimer,
        is DeviceAction.CreateReminder,
        -> "reminders"
        DeviceAction.OpenFilePicker,
        is DeviceAction.WriteDocument,
        -> "files"
        DeviceAction.OpenCamera -> "camera"
        is DeviceAction.DraftSms,
        is DeviceAction.DraftEmail,
        -> "communication"
        is DeviceAction.RememberFact,
        DeviceAction.RecallMemories,
        is DeviceAction.ForgetFact,
        -> "memory"
        is DeviceAction.ChangeCursorStyle,
        is DeviceAction.ChangeCursorPalette,
        is DeviceAction.SetSpeechRate,
        is DeviceAction.SwitchProvider,
        -> "voice_cursor"
        is DeviceAction.NavigateTab -> null
    }

    private fun handleVoiceAction(rawPrompt: String, action: DeviceAction, triggeredByVoice: Boolean) {
        val shouldSpeak = shouldSpeakForMode(triggeredByVoice)
        val requiredSkill = requiredSkillIdFor(action)
        if (requiredSkill != null && requiredSkill !in enabledSkillIds.value) {
            val skillName = SkillRegistry.allSkills.firstOrNull { it.id == requiredSkill }?.name ?: requiredSkill
            val trace = buildTrace(
                triggeredByVoice = triggeredByVoice,
                category = categoryForAction(action),
                summary = "$skillName skill is disabled",
                planDetail = "Blocked because modular skill '$skillName' is off",
                permissionDetail = "Skill toggle disabled by user",
                executionDetail = "Skipped execution",
                verificationDetail = "No device change made",
                responseDetail = "Prompted user to enable skill",
            )
            confirmAction(
                userPrompt = rawPrompt,
                reply = "The $skillName skill is currently turned off. Enable it in the Skills tab to use this command.",
                speak = shouldSpeak,
                trace = trace,
            )
            return
        }

        when (action) {
            is DeviceAction.Calculate -> {
                val result = SafeMathEvaluator.tryEvaluateSpokenMath(action.expressionText)
                val reply = if (result != null) {
                    "The answer is $result."
                } else {
                    "I couldn't evaluate that expression safely."
                }
                val trace = buildTrace(
                    triggeredByVoice,
                    CommandCategory.CALCULATION,
                    result ?: "Parse failed",
                    "Evaluate locally with safe arithmetic parser",
                    "Zero permissions needed",
                    "Computed locally on device",
                    if (result != null) "Finite numeric result verified" else "Invalid expression",
                    if (shouldSpeak) "Spoken & logged" else "Logged in chat",
                )
                confirmAction(rawPrompt, reply, shouldSpeak, trace)
            }

            is DeviceAction.ResearchTopic -> {
                activeGenerationJob = viewModelScope.launch {
                    val provider = activeProvider.value
                    _voiceUi.update {
                        it.copy(
                            phase = VoicePhase.THINKING,
                            lastUserPrompt = rawPrompt,
                            streamingReplyText = "Researching ${action.query}…",
                            errorMessage = null,
                        )
                    }
                    val results = WebResearchClient.search(action.query)
                    lastSearchResults = results
                    if (results.isEmpty()) {
                        val trace = buildTrace(
                            triggeredByVoice,
                            CommandCategory.RESEARCH,
                            "No instant results for ${action.query}",
                            "Query Wikipedia & DuckDuckGo HTTPS APIs",
                            "Internet permission active",
                            "0 matches returned",
                            "Verified empty payload",
                            "Suggested Google search fallback",
                        )
                        confirmAction(
                            rawPrompt,
                            "I couldn't find quick research snippets for ${action.query}. Try saying 'Search Google for ${action.query}'.",
                            shouldSpeak,
                            trace,
                        )
                        return@launch
                    }

                    val snippets = results.mapIndexed { idx, r ->
                        "${idx + 1}. ${r.title}: ${r.snippet}"
                    }.joinToString("\n")
                    val apiKey = apiKeyVault.getApiKey(provider.id)
                    val reply = try {
                        aiService.streamReply(
                            profile = provider,
                            apiKey = apiKey,
                            systemPrompt = buildSystemPromptWithMemory(
                                "Summarize the live web research clearly in 2 to 4 crisp spoken sentences. Mention that the user can say 'open the first result' to read more."
                            ),
                            history = emptyList(),
                            userMessage = "Topic: ${action.query}\n\nSources:\n$snippets",
                            temperature = voiceConfig.value.temperature,
                            maxOutputTokens = voiceConfig.value.maxOutputTokens,
                        ) { full, _ ->
                            _voiceUi.update { it.copy(streamingReplyText = full) }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "AI synthesis failed during research; returning raw summary", e)
                        "Here is what I found for ${action.query}: ${results.first().title}. ${results.first().snippet} Say 'open the first result' to visit it."
                    }

                    val trace = buildTrace(
                        triggeredByVoice,
                        CommandCategory.RESEARCH,
                        "${results.size} sources · Say 'open the first result'",
                        "Fetch HTTPS snippets & summarize with ${provider.label}",
                        "Internet permission active",
                        "Retrieved ${results.size} public sources",
                        "Stored results in session context",
                        if (shouldSpeak) "Summarized aloud" else "Displayed summary",
                    )
                    confirmAction(rawPrompt, reply, shouldSpeak, trace)
                }
            }

            is DeviceAction.OpenSearchResult -> {
                val target = lastSearchResults.getOrNull(action.index)
                if (target == null) {
                    val trace = buildTrace(
                        triggeredByVoice,
                        CommandCategory.WEB_SEARCH,
                        "No recent search result #${action.index + 1}",
                        "Look up cached search result #${action.index + 1}",
                        "No permission issue",
                        "Context cache empty",
                        "Informed user honestly",
                        "Asked user to run a research query first",
                    )
                    confirmAction(
                        rawPrompt,
                        "I don't have a recent research result #${action.index + 1} saved yet. Try saying 'Research ancient Egypt' first.",
                        shouldSpeak,
                        trace,
                    )
                } else {
                    val outcome = VoiceActionExecutor.executeSystemAction(
                        getApplication(),
                        DeviceAction.OpenUrl(target.url, target.title),
                    )
                    val trace = buildTrace(
                        triggeredByVoice,
                        CommandCategory.WEB_SEARCH,
                        "Opened ${target.title}",
                        "Launch HTTPS URL from contextual search #${action.index + 1}",
                        "Standard VIEW Intent",
                        "Opened ${target.title}",
                        if (outcome.success) "Activity launch succeeded" else "Launch failed",
                        outcome.spokenMessage,
                    )
                    confirmAction(rawPrompt, outcome.spokenMessage, shouldSpeak, trace)
                }
            }

            is DeviceAction.RememberFact -> {
                viewModelScope.launch {
                    memoryRepo.addMemory(action.fact)
                    val trace = buildTrace(
                        triggeredByVoice,
                        CommandCategory.MEMORY,
                        "Saved memory",
                        "Persist fact in local Room user_memories table",
                        "Local app storage only",
                        "Inserted 1 memory item",
                        "Memory active for future prompts",
                        "Confirmed saved memory",
                    )
                    confirmAction(rawPrompt, "Got it — I'll remember that ${action.fact}.", shouldSpeak, trace)
                }
            }

            DeviceAction.RecallMemories -> {
                val list = memories.value
                val reply = if (list.isEmpty()) {
                    "I haven't saved any memories about you yet. Say 'Remember that...' anytime!"
                } else {
                    "Here is what I remember: " + list.take(6).joinToString("; ") { it.content } + "."
                }
                val trace = buildTrace(
                    triggeredByVoice,
                    CommandCategory.MEMORY,
                    "${list.size} saved memories",
                    "Query Room user_memories table",
                    "Local app storage only",
                    "Loaded ${list.size} entries",
                    "Verified",
                    "Read aloud / displayed",
                )
                confirmAction(rawPrompt, reply, shouldSpeak, trace)
            }

            is DeviceAction.ForgetFact -> {
                viewModelScope.launch {
                    val removed = memoryRepo.deleteMatching(action.query)
                    val reply = if (removed > 0) {
                        "Removed $removed matching ${if (removed == 1) "memory" else "memories"}."
                    } else {
                        "I couldn't find any saved memory matching \"${action.query}\"."
                    }
                    val trace = buildTrace(
                        triggeredByVoice,
                        CommandCategory.MEMORY,
                        "Removed $removed matching",
                        "Delete matching rows from user_memories",
                        "Local app storage only",
                        "Deleted $removed rows",
                        "Verified",
                        reply,
                    )
                    confirmAction(rawPrompt, reply, shouldSpeak, trace)
                }
            }

            DeviceAction.OpenFilePicker -> {
                _triggerFilePicker.value = true
                val trace = buildTrace(
                    triggeredByVoice,
                    CommandCategory.FILE_OPERATION,
                    "Opened Android file picker",
                    "Launch Storage Access Framework OpenDocument",
                    "Zero broad storage permissions (SAF)",
                    "System picker launched",
                    "Awaiting user choice",
                    "Opening your file browser.",
                )
                confirmAction(rawPrompt, "Opening the secure file picker.", shouldSpeak, trace)
            }

            is DeviceAction.WriteDocument -> {
                activeGenerationJob = viewModelScope.launch {
                    val provider = activeProvider.value
                    _voiceUi.update {
                        it.copy(
                            phase = VoicePhase.THINKING,
                            lastUserPrompt = rawPrompt,
                            streamingReplyText = "Drafting ${action.title}…",
                            errorMessage = null,
                        )
                    }
                    try {
                        val apiKey = apiKeyVault.getApiKey(provider.id)
                        val docBody = aiService.streamReply(
                            profile = provider,
                            apiKey = apiKey,
                            systemPrompt = buildSystemPromptWithMemory(
                                "Write a clean, well-structured plain-text document ready to save as a .txt file."
                            ),
                            history = emptyList(),
                            userMessage = action.prompt,
                            temperature = voiceConfig.value.temperature,
                            maxOutputTokens = voiceConfig.value.maxOutputTokens.coerceAtLeast(1024),
                        ) { full, _ ->
                            _voiceUi.update { it.copy(streamingReplyText = full) }
                        }
                        val safeFileName = action.title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "SkyDive_Note" } + ".txt"
                        _pendingDocumentDraft.value = safeFileName to docBody
                        val trace = buildTrace(
                            triggeredByVoice,
                            CommandCategory.WRITING,
                            "Drafted $safeFileName",
                            "Generate document & save via SAF CreateDocument",
                            "Zero broad storage permissions (SAF)",
                            "Document generated (${docBody.length} chars)",
                            "Save dialog queued",
                            "Ready to save",
                        )
                        confirmAction(rawPrompt, "I drafted ${action.title}. Choose where to save it on your phone.", shouldSpeak, trace)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Document drafting failed", e)
                        confirmAction(rawPrompt, "I couldn't draft that document right now: ${e.localizedMessage ?: "unknown error"}.", shouldSpeak)
                    }
                }
            }

            is DeviceAction.DraftSms -> {
                _pendingConfirmation.value = PendingConfirmation(
                    title = "Open Messages Draft?",
                    description = "To: ${action.recipient}\nMessage: \"${action.body}\"\n\nGPT SKYDIVE will open your SMS app for you to review and tap Send.",
                    confirmLabel = "Open Messages",
                    onConfirm = {
                        _pendingConfirmation.value = null
                        val outcome = VoiceActionExecutor.executeSystemAction(getApplication(), action)
                        val trace = buildTrace(
                            triggeredByVoice,
                            CommandCategory.COMMUNICATION,
                            "SMS draft confirmed",
                            "Open ACTION_SENDTO smsto: after confirmation",
                            "User explicitly confirmed action",
                            "Launched Messages app",
                            if (outcome.success) "Verified launch" else "Failed to launch",
                            outcome.spokenMessage,
                        )
                        confirmAction(rawPrompt, outcome.spokenMessage, shouldSpeak, trace)
                    },
                )
            }

            is DeviceAction.DraftEmail -> {
                _pendingConfirmation.value = PendingConfirmation(
                    title = "Open Email Draft?",
                    description = "Subject: \"${action.subject}\"\n\nGPT SKYDIVE will open your email app for you to review and send.",
                    confirmLabel = "Open Email",
                    onConfirm = {
                        _pendingConfirmation.value = null
                        val outcome = VoiceActionExecutor.executeSystemAction(getApplication(), action)
                        val trace = buildTrace(
                            triggeredByVoice,
                            CommandCategory.COMMUNICATION,
                            "Email draft confirmed",
                            "Open ACTION_SENDTO mailto: after confirmation",
                            "User explicitly confirmed action",
                            "Launched email app",
                            if (outcome.success) "Verified launch" else "Failed to launch",
                            outcome.spokenMessage,
                        )
                        confirmAction(rawPrompt, outcome.spokenMessage, shouldSpeak, trace)
                    },
                )
            }

            is DeviceAction.DrawOnCanvas -> {
                _pendingTabNavigation.value = "DRAW"
                val trace = buildTrace(
                    triggeredByVoice,
                    CommandCategory.DRAWING,
                    "Drawing: ${action.prompt.take(28)}",
                    "Generate structured vector strokes & animate AI cursor",
                    "Integrated workspace (no extra permission)",
                    "Switched to Drawing Workspace",
                    "Live animation queued",
                    "Drawing now!",
                )
                _voiceUi.update { it.copy(lastPipelineTrace = trace) }
                recordActionExchange(rawPrompt, "Sure! Drawing ${action.prompt} on your GPT SKYDIVE Canvas right now.")
                generateAndAnimateDrawing(action.prompt, append = action.append)
            }

            DeviceAction.ClearCanvas -> {
                clearDrawing()
                confirmAction(rawPrompt, "Cleared the drawing canvas.", shouldSpeak)
            }

            DeviceAction.UndoCanvas -> {
                undoDrawingStroke()
                confirmAction(rawPrompt, "Undid the last stroke.", shouldSpeak)
            }

            DeviceAction.RedoCanvas -> {
                redoDrawingStroke()
                confirmAction(rawPrompt, "Redid the stroke.", shouldSpeak)
            }

            DeviceAction.ShareCanvas -> {
                shareCurrentDrawing()
                confirmAction(rawPrompt, "Opening share sheet for your drawing.", shouldSpeak)
            }

            is DeviceAction.NavigateTab -> {
                _pendingTabNavigation.value = action.tabName
                confirmAction(
                    rawPrompt,
                    "Opening ${action.tabName.lowercase().replaceFirstChar { it.uppercase() }}.",
                    shouldSpeak,
                    buildTrace(
                        triggeredByVoice,
                        CommandCategory.NAVIGATION,
                        "Navigated to ${action.tabName}",
                        "Switch active screen tab",
                        "Internal app navigation",
                        "Opened ${action.tabName}",
                        "Verified",
                        "Done",
                    ),
                )
            }

            is DeviceAction.ChangeCursorStyle -> {
                setCursorStyle(action.style)
                confirmAction(rawPrompt, "Switched your AI cursor to ${action.style.label}.", shouldSpeak)
            }

            is DeviceAction.ChangeCursorPalette -> {
                setCursorPalette(action.paletteId)
                confirmAction(rawPrompt, "Changed your cursor color to ${action.displayName}.", shouldSpeak)
            }

            is DeviceAction.SetSpeechRate -> {
                setSpeechRate(action.rate)
                confirmAction(rawPrompt, "Voice speed set to ${action.label}.", shouldSpeak)
            }

            is DeviceAction.SwitchProvider -> {
                val match = providers.value.firstOrNull {
                    it.label.contains(action.query, ignoreCase = true) ||
                        it.type.displayName.contains(action.query, ignoreCase = true) ||
                        it.model.contains(action.query, ignoreCase = true)
                }
                if (match != null) {
                    selectActiveProvider(match.id)
                    confirmAction(rawPrompt, "Switched AI brain to ${match.label}.", shouldSpeak)
                } else {
                    confirmAction(
                        rawPrompt,
                        "I couldn't find ${action.query} in your saved keys. You can add it in the Keys tab.",
                        shouldSpeak,
                    )
                }
            }

            else -> {
                val outcome = VoiceActionExecutor.executeSystemAction(getApplication(), action)
                if (action is DeviceAction.SearchWeb) {
                    // Populate contextual search results in background so "open the first result" works next.
                    viewModelScope.launch {
                        try {
                            val fetched = WebResearchClient.search(action.query)
                            if (fetched.isNotEmpty()) lastSearchResults = fetched
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Background context search failed", e)
                        }
                    }
                }
                val trace = buildTrace(
                    triggeredByVoice,
                    categoryForAction(action),
                    outcome.badgeLabel ?: if (outcome.success) "Executed" else "Action unavailable",
                    "Dispatch Android Intent for ${action::class.simpleName}",
                    "Checked PackageManager / Intent handler",
                    if (outcome.success) "Intent launched successfully" else "Handler missing or denied",
                    if (outcome.success) "Verified launch" else "Reported failure honestly",
                    outcome.spokenMessage,
                )
                confirmAction(rawPrompt, outcome.spokenMessage, shouldSpeak, trace)
            }
        }
    }

    private fun categoryForAction(action: DeviceAction): CommandCategory = when (action) {
        is DeviceAction.OpenApp, DeviceAction.OpenGallery -> CommandCategory.APP_LAUNCH
        is DeviceAction.SearchWeb, is DeviceAction.SearchYouTube, is DeviceAction.OpenUrl, is DeviceAction.OpenSearchResult -> CommandCategory.WEB_SEARCH
        is DeviceAction.ResearchTopic -> CommandCategory.RESEARCH
        is DeviceAction.DrawOnCanvas, DeviceAction.ClearCanvas, DeviceAction.UndoCanvas, DeviceAction.RedoCanvas, DeviceAction.ShareCanvas -> CommandCategory.DRAWING
        is DeviceAction.WriteDocument -> CommandCategory.WRITING
        is DeviceAction.Calculate -> CommandCategory.CALCULATION
        DeviceAction.OpenFilePicker -> CommandCategory.FILE_OPERATION
        is DeviceAction.OpenSettings, DeviceAction.OpenCamera -> CommandCategory.DEVICE_SETTINGS
        is DeviceAction.DraftSms, is DeviceAction.DraftEmail -> CommandCategory.COMMUNICATION
        is DeviceAction.OpenMaps, is DeviceAction.NavigateTab -> CommandCategory.NAVIGATION
        is DeviceAction.SetAlarm, is DeviceAction.SetTimer, is DeviceAction.CreateReminder -> CommandCategory.REMINDER
        is DeviceAction.RememberFact, DeviceAction.RecallMemories, is DeviceAction.ForgetFact -> CommandCategory.MEMORY
        is DeviceAction.ChangeCursorStyle, is DeviceAction.ChangeCursorPalette, is DeviceAction.SetSpeechRate, is DeviceAction.SwitchProvider -> CommandCategory.CURSOR_CONTROL
    }

    private fun confirmAction(
        userPrompt: String,
        reply: String,
        speak: Boolean,
        trace: PipelineTrace? = null,
    ) {
        _voiceUi.update {
            it.copy(
                lastUserPrompt = userPrompt,
                streamingReplyText = reply,
                errorMessage = null,
                liveUserText = "",
                isVoiceLoopActive = false,
                phase = if (speak) VoicePhase.SPEAKING else VoicePhase.IDLE,
                lastPipelineTrace = trace ?: it.lastPipelineTrace,
            )
        }
        recordActionExchange(userPrompt, reply)
        if (speak) {
            ttsManager.speakFullText(reply)
        } else {
            showToast(reply)
        }
    }

    private fun recordActionExchange(userText: String, replyText: String) {
        viewModelScope.launch {
            try {
                val provider = activeProvider.value
                val sessionId = _voiceUi.value.activeSessionId
                    ?: chatRepo.createSession(userText, provider.label).also { newId ->
                        _voiceUi.update { it.copy(activeSessionId = newId) }
                    }
                chatRepo.appendMessage(sessionId, MessageRole.USER, userText, provider.label)
                chatRepo.appendMessage(sessionId, MessageRole.ASSISTANT, replyText, provider.label)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to log action message", e)
            }
        }
    }

    // --- Live AI Drawing Canvas Actions ---
    fun generateAndAnimateDrawing(prompt: String, append: Boolean = false) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return

        activeDrawJob?.cancel()
        val provider = activeProvider.value
        val activeLayer = _drawingState.value.activeLayerId
        val baseStrokes = if (append) _drawingState.value.strokes else emptyList()
        val existingLabels = baseStrokes.mapNotNull { it.label.takeIf { l -> l.isNotBlank() } }

        activeDrawJob = viewModelScope.launch {
            _drawingState.update { state ->
                state.copy(
                    title = if (append && state.strokes.isNotEmpty()) state.title else clean.replaceFirstChar { c -> c.uppercase() }.take(32),
                    strokes = baseStrokes,
                    redoStack = emptyList(),
                    layers = state.layers.map { if (it.id == activeLayer) it.copy(visible = true) else it },
                    isGenerating = true,
                    isAnimating = false,
                    activeAiCursorPos = null,
                    errorMessage = null,
                    statusText = "Planning structured strokes…",
                )
            }

            try {
                val apiKey = apiKeyVault.getApiKey(provider.id)
                val result = drawingGenerator.generateDrawing(
                    profile = provider,
                    apiKey = apiKey,
                    userPrompt = clean,
                    existingLabels = existingLabels,
                    append = append,
                )

                _drawingState.update {
                    it.copy(
                        title = result.title,
                        isGenerating = false,
                        isAnimating = true,
                        statusText = "Drawing ${result.strokes.size} strokes live…",
                    )
                }

                if (voiceConfig.value.autoSpeakReplies) {
                    _voiceUi.update { it.copy(phase = VoicePhase.SPEAKING, streamingReplyText = result.spokenReply) }
                    ttsManager.speakFullText(result.spokenReply)
                }

                val committed = baseStrokes.toMutableList()
                for (rawStroke in result.strokes) {
                    val stroke = rawStroke.copy(layerId = activeLayer)
                    val pts = stroke.points
                    if (pts.size < 2) continue
                    val progressive = mutableListOf(pts.first())
                    for (idx in 1 until pts.size) {
                        progressive.add(pts[idx])
                        val partialStroke = stroke.copy(
                            points = progressive.toList(),
                            filled = stroke.filled && idx == pts.lastIndex,
                            closed = stroke.closed && idx == pts.lastIndex,
                        )
                        _drawingState.update {
                            it.copy(
                                strokes = committed + partialStroke,
                                activeAiCursorPos = pts[idx],
                            )
                        }
                        delay(if (pts.size > 12) 24L else 38L)
                    }
                    committed.add(stroke)
                    _drawingState.update { it.copy(strokes = committed.toList()) }
                    delay(55L)
                }

                _drawingState.update {
                    it.copy(isAnimating = false, activeAiCursorPos = null, statusText = null)
                }
                showToast("Finished drawing ${result.title}")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI drawing timed out", e)
                _drawingState.update {
                    it.copy(
                        isGenerating = false,
                        isAnimating = false,
                        activeAiCursorPos = null,
                        statusText = null,
                        errorMessage = "Drawing timed out. Please try again.",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI drawing failed", e)
                _drawingState.update {
                    it.copy(
                        isGenerating = false,
                        isAnimating = false,
                        activeAiCursorPos = null,
                        statusText = null,
                        errorMessage = e.localizedMessage ?: "Could not generate drawing.",
                    )
                }
            }
        }
    }

    fun addUserStroke(stroke: DrawStroke) {
        _drawingState.update {
            it.copy(
                strokes = it.strokes + stroke,
                redoStack = emptyList(),
                errorMessage = null,
                statusText = null,
            )
        }
    }

    fun undoDrawingStroke() {
        activeDrawJob?.cancel()
        _drawingState.update { state ->
            if (state.strokes.isEmpty()) return@update state
            val removed = state.strokes.last()
            state.copy(
                strokes = state.strokes.dropLast(1),
                redoStack = state.redoStack + removed,
                isAnimating = false,
                activeAiCursorPos = null,
            )
        }
    }

    fun redoDrawingStroke() {
        activeDrawJob?.cancel()
        _drawingState.update { state ->
            if (state.redoStack.isEmpty()) return@update state
            val restored = state.redoStack.last()
            state.copy(
                strokes = state.strokes + restored,
                redoStack = state.redoStack.dropLast(1),
                isAnimating = false,
                activeAiCursorPos = null,
            )
        }
    }

    fun addDrawingLayer() {
        _drawingState.update { state ->
            val nextId = (state.layers.maxOfOrNull { it.id } ?: 0) + 1
            val newLayer = DrawingLayer(id = nextId, name = "Layer ${state.layers.size + 1}", visible = true)
            state.copy(layers = state.layers + newLayer, activeLayerId = nextId)
        }
    }

    fun selectDrawingLayer(layerId: Int) {
        _drawingState.update { it.copy(activeLayerId = layerId) }
    }

    fun toggleDrawingLayerVisibility(layerId: Int) {
        _drawingState.update { state ->
            val updated = state.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it }
            state.copy(layers = updated)
        }
    }

    fun requestExternalDrawAutomation() {
        val snapshot = _drawingState.value
        if (snapshot.strokes.isEmpty()) {
            showToast("Draw something on the canvas first.")
            return
        }
        if (!SkyDiveAccessibilityService.isConnected()) {
            showToast("Enable GPT SKYDIVE in Android Accessibility Settings first.")
            return
        }
        _pendingConfirmation.value = PendingConfirmation(
            title = "Replay in External App?",
            description = "After confirming, switch to your compatible drawing app within 3 seconds. GPT SKYDIVE will replay up to 28 touch strokes using Android Accessibility gestures.\n\nNote: Not all drawing apps accept automated gestures.",
            confirmLabel = "Start 3s Countdown",
            onConfirm = {
                _pendingConfirmation.value = null
                viewModelScope.launch {
                    val strokes = _drawingState.value.strokes.toList()
                    showToast("Switch to your drawing app now — starting in 3 seconds…")
                    delay(3_000L)
                    val ok = SkyDiveAccessibilityService.playStrokesOnForegroundApp(strokes) { idx, total ->
                        _drawingState.update { it.copy(statusText = "Replaying stroke $idx / $total externally…") }
                    }
                    _drawingState.update { it.copy(statusText = null) }
                    showToast(
                        if (ok) "Finished sending strokes to foreground app."
                        else "External gesture service disconnected or rejected strokes."
                    )
                }
            },
        )
    }

    fun clearDrawing() {
        activeDrawJob?.cancel()
        _drawingState.value = DrawingUiState()
    }

    fun shareCurrentDrawing() {
        val snapshot = _drawingState.value
        if (snapshot.strokes.isEmpty()) {
            showToast("Draw something first before sharing!")
            return
        }
        val visibleIds = snapshot.layers.filter { it.visible }.map { it.id }.toSet()
        val exportStrokes = snapshot.strokes.filter { it.layerId in visibleIds || snapshot.layers.none { l -> l.id == it.layerId } }
        viewModelScope.launch {
            val res = DrawingExporter.exportAndShare(
                context = getApplication(),
                strokes = exportStrokes.ifEmpty { snapshot.strokes },
                title = snapshot.title,
            )
            if (res.isFailure) {
                showToast("Could not export drawing.")
            }
        }
    }

    fun speakMessageAloud(text: String) {
        _voiceUi.update { it.copy(phase = VoicePhase.SPEAKING, isVoiceLoopActive = false, errorMessage = null) }
        ttsManager.speakFullText(text)
    }

    fun testVoice() {
        val persona = PersonaPresets.firstOrNull { it.id == voiceConfig.value.personaId }?.name ?: "Sky"
        speakMessageAloud("Hey there! I'm $persona from GPT SKYDIVE. Ask me anything, open an app, or draw live on canvas!")
    }

    fun startNewSession() {
        stopAllVoiceActivity()
        lastSearchResults = emptyList()
        _voiceUi.update {
            it.copy(
                activeSessionId = null,
                lastUserPrompt = "",
                streamingReplyText = "",
                liveUserText = "",
                errorMessage = null,
                phase = VoicePhase.IDLE,
                lastPipelineTrace = null,
            )
        }
        showToast("Started a fresh conversation")
    }

    fun resumeSession(sessionId: Long) {
        stopAllVoiceActivity()
        _voiceUi.update {
            it.copy(
                activeSessionId = sessionId,
                errorMessage = null,
                streamingReplyText = "",
                phase = VoicePhase.IDLE,
            )
        }
    }

    fun openHistoryDetail(sessionId: Long?) {
        _selectedHistorySessionId.value = sessionId
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            chatRepo.deleteSession(sessionId)
            if (_voiceUi.value.activeSessionId == sessionId) {
                _voiceUi.update { it.copy(activeSessionId = null, streamingReplyText = "", lastUserPrompt = "") }
            }
            if (_selectedHistorySessionId.value == sessionId) {
                _selectedHistorySessionId.value = null
            }
        }
    }

    fun requestClearAllChats() {
        _pendingConfirmation.value = PendingConfirmation(
            title = "Clear All Conversations?",
            description = "This permanently deletes all saved chat history on this device. Your saved memories will be kept.",
            confirmLabel = "Delete Chats",
            onConfirm = {
                _pendingConfirmation.value = null
                viewModelScope.launch {
                    chatRepo.deleteAllSessions()
                    _selectedHistorySessionId.value = null
                    _voiceUi.update { it.copy(activeSessionId = null, lastUserPrompt = "", streamingReplyText = "") }
                    showToast("Cleared conversation history")
                }
            },
        )
    }

    // --- Persistent Memory CRUD ---
    fun addMemory(content: String) = viewModelScope.launch {
        val clean = content.trim()
        if (clean.isEmpty()) return@launch
        memoryRepo.addMemory(clean)
        showToast("Saved to memory")
    }

    fun deleteMemory(id: Long) = viewModelScope.launch {
        memoryRepo.deleteMemory(id)
        showToast("Memory deleted")
    }

    fun requestClearAllMemories() {
        _pendingConfirmation.value = PendingConfirmation(
            title = "Clear All Saved Memories?",
            description = "This removes every persistent fact GPT SKYDIVE remembers about you.",
            confirmLabel = "Clear Memories",
            onConfirm = {
                _pendingConfirmation.value = null
                viewModelScope.launch {
                    memoryRepo.clearAll()
                    showToast("Cleared all saved memories")
                }
            },
        )
    }

    // --- Modular Skills ---
    fun toggleSkill(skillId: String, enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setSkillEnabled(skillId, enabled)
    }

    fun clearError() {
        _voiceUi.update { it.copy(errorMessage = null, phase = VoicePhase.IDLE) }
    }

    fun consumeToast() {
        _voiceUi.update { it.copy(statusToast = null) }
    }

    private fun showToast(message: String) {
        _voiceUi.update { it.copy(statusToast = message) }
    }

    // --- Cursor Customization ---
    fun setCursorStyle(style: CursorStyle) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(style = style) }
    }

    fun setCursorPalette(paletteId: String) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(paletteId = paletteId) }
    }

    fun setCursorSize(scale: Float) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(sizeScale = scale) }
    }

    fun setCursorGlow(glow: Float) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(glowIntensity = glow) }
    }

    fun setCursorSpeed(speed: Float) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(motionSpeed = speed) }
    }

    fun setCursorTrails(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(showTrails = enabled) }
    }

    fun setCursorGlobalOverlay(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateCursorConfig { it.copy(globalOverlayEnabled = enabled) }
    }

    // --- Voice, Mode & AI Model Settings ---
    fun setCommunicationMode(mode: CommunicationMode) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(communicationMode = mode) }
        if (mode == CommunicationMode.TEXT) {
            stopAllVoiceActivity()
        }
    }

    fun setLanguageTag(tag: String) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(languageTag = tag) }
    }

    fun setTemperature(temp: Float) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(temperature = temp.coerceIn(0f, 1.5f)) }
    }

    fun setMaxTokens(tokens: Int) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(maxOutputTokens = tokens.coerceIn(256, 4096)) }
    }

    fun setHandsFreeLoop(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(handsFreeLoop = enabled) }
        if (!enabled) {
            _voiceUi.update { it.copy(isVoiceLoopActive = false) }
        }
    }

    fun setAutoSpeakReplies(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(autoSpeakReplies = enabled) }
        if (!enabled) ttsManager.stop()
    }

    fun setSpeechRate(rate: Float) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(speechRate = rate) }
    }

    fun setVoicePitch(pitch: Float) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(pitch = pitch) }
    }

    fun setTtsVoice(voiceName: String) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(voiceName = voiceName) }
    }

    fun selectPersona(preset: PersonaPreset) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig {
            it.copy(personaId = preset.id, customSystemPrompt = preset.prompt)
        }
        showToast("Persona switched to ${preset.name}")
    }

    fun updateCustomSystemPrompt(prompt: String) = viewModelScope.launch {
        prefsRepo.updateVoiceConfig { it.copy(personaId = "custom", customSystemPrompt = prompt) }
    }

    // --- Provider & API Key Vault ---
    fun selectActiveProvider(providerId: String) = viewModelScope.launch {
        prefsRepo.setActiveProviderId(providerId)
        val p = apiKeyVault.getProfileOrBuiltIn(providerId)
        showToast("Active AI: ${p.label}")
    }

    fun saveProvider(
        existingId: String?,
        label: String,
        type: AiProviderType,
        baseUrl: String,
        model: String,
        apiKey: String,
        activateImmediately: Boolean = true,
        onResult: (Result<AiProviderProfile>) -> Unit,
    ) = viewModelScope.launch {
        val result = apiKeyVault.saveProvider(
            existingId = existingId,
            label = label,
            type = type,
            baseUrl = baseUrl,
            model = model,
            newApiKey = apiKey,
        )
        if (result.isSuccess && activateImmediately) {
            prefsRepo.setActiveProviderId(result.getOrThrow().id)
            showToast("${result.getOrThrow().label} saved securely")
        }
        onResult(result)
    }

    fun deleteProvider(providerId: String) = viewModelScope.launch {
        apiKeyVault.deleteProvider(providerId)
        if (activeProviderId.value == providerId) {
            prefsRepo.setActiveProviderId(BUILTIN_PROVIDER_ID)
        }
        showToast("Provider removed")
    }

    fun requestClearAllCredentials() {
        _pendingConfirmation.value = PendingConfirmation(
            title = "Clear All Stored API Keys?",
            description = "Every custom API key encrypted in Android Keystore will be permanently wiped. Built-in Gemini remains ready.",
            confirmLabel = "Clear All Keys",
            onConfirm = {
                _pendingConfirmation.value = null
                viewModelScope.launch {
                    apiKeyVault.clearAllCredentials()
                    prefsRepo.setActiveProviderId(BUILTIN_PROVIDER_ID)
                    showToast("Cleared all stored API keys")
                }
            },
        )
    }

    fun testProviderConnection(provider: AiProviderProfile, onDone: (ConnectionTestResult) -> Unit = {}) {
        viewModelScope.launch {
            _voiceUi.update { it.copy(testingProviderId = provider.id) }
            val apiKey = apiKeyVault.getApiKey(provider.id)
            val result = aiService.testConnection(provider, apiKey)
            apiKeyVault.updateTestStatus(provider.id, result.success, result.message)
            _voiceUi.update { it.copy(testingProviderId = null) }
            showToast(if (result.success) "${provider.label} connected!" else "Test failed")
            onDone(result)
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        activeDrawJob?.cancel()
        autoRelistenJob?.cancel()
        speechManager.destroy()
        ttsManager.shutdown()
    }
}
