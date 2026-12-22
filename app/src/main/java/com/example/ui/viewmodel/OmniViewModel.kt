package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ChatEntity
import com.example.data.local.DataStoreManager
import com.example.data.local.LocalModelEntity
import com.example.data.local.MessageEntity
import com.example.data.local.OmniDatabase
import com.example.data.model.ActionStatus
import com.example.data.model.ActionType
import com.example.data.model.AiCompany
import com.example.data.model.AiConfig
import com.example.data.model.AiProvider
import com.example.data.model.DeviceAction
import com.example.data.model.DeviceActionSerializer
import com.example.data.remote.AiService
import com.example.device.DeviceCommander
import com.example.device.SpeechManager
import com.example.device.TtsManager
import com.example.localai.ContextMemoryEngine
import com.example.localai.DeviceHardwareInfo
import com.example.localai.HfCatalogCategory
import com.example.localai.HfGgufFile
import com.example.localai.HfModelSummary
import com.example.localai.HuggingFaceRepository
import com.example.localai.LocalLlmLoadState
import com.example.localai.LocalLlmManager
import com.example.localai.LocalSpeedProfile
import com.example.localai.MemorySearchEngine
import com.example.localai.ModelDownloadProgress
import com.example.localai.ModelLibrarySource
import com.example.localai.OmniSandboxEngine
import com.example.localai.PackedContextResult
import com.example.localai.SandboxFileItem
import com.example.service.OmniAccessibilityService
import com.example.service.OmniOverlayService
import com.example.service.ScreenCaptureService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.example.localai.ModelLinks
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed class TestConnectionState {
    object Idle : TestConnectionState()
    object Loading : TestConnectionState()
    data class Success(val message: String) : TestConnectionState()
    data class Error(val error: String) : TestConnectionState()
}

open class OmniViewModel @JvmOverloads constructor(application: Application, private val panel: Boolean = false) : AndroidViewModel(application) {

    private val db = OmniDatabase.getDatabase(application)
    private val chatDao = db.chatDao()
    private val localModelDao = db.localModelDao()
    private val dataStore = DataStoreManager(application)
    private val aiService = AiService()
    private val hfRepository = HuggingFaceRepository()
    val deviceCommander = DeviceCommander(application)
    val speechManager = SpeechManager(application)
    val ttsManager = TtsManager(application)

    val chats: StateFlow<List<ChatEntity>> = chatDao.getAllChats().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val localModels: StateFlow<List<LocalModelEntity>> = localModelDao.getAllModels().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val aiConfig: StateFlow<AiConfig> = dataStore.aiConfigFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AiConfig()
    )

    val localLlmLoadState: StateFlow<LocalLlmLoadState> = LocalLlmManager.loadState
    val isLocalGenerating: StateFlow<Boolean> = LocalLlmManager.isGenerating

    val isScreenSharing: StateFlow<Boolean> = ScreenCaptureService.isSharing
    val isAccessibilityEnabled: StateFlow<Boolean> = OmniAccessibilityService.isEnabled

    private val _contextStatusLabel = MutableStateFlow("")
    val contextStatusLabel: StateFlow<String> = _contextStatusLabel.asStateFlow()

    private val _agentStatusLabel = MutableStateFlow("")
    val agentStatusLabel: StateFlow<String> = _agentStatusLabel.asStateFlow()

    private val _sandboxFiles = MutableStateFlow<List<SandboxFileItem>>(emptyList())
    val sandboxFiles: StateFlow<List<SandboxFileItem>> = _sandboxFiles.asStateFlow()

    private val _sandboxLastOutput = MutableStateFlow("")
    val sandboxLastOutput: StateFlow<String> = _sandboxLastOutput.asStateFlow()

    private val _sandboxIsRunning = MutableStateFlow(false)
    val sandboxIsRunning: StateFlow<Boolean> = _sandboxIsRunning.asStateFlow()

    private val _streamingAssistantText = MutableStateFlow("")
    val streamingAssistantText: StateFlow<String> = _streamingAssistantText.asStateFlow()

    fun expandedSearch(query: String) {
        _selectedLibrarySource.value = ModelLibrarySource.HUGGING_FACE
        _selectedLibraryCompany.value = AiCompany.ALL
        searchHuggingFace(query, 500)
    }

    private var catalogJob: Job? = null
    private val _hfSearchResults = MutableStateFlow<List<HfModelSummary>>(hfRepository.popularMobileRepos)
    val hfSearchResults: StateFlow<List<HfModelSummary>> = _hfSearchResults.asStateFlow()

    private val _hfCategory = MutableStateFlow(HfCatalogCategory.ALL)
    val hfCategory: StateFlow<HfCatalogCategory> = _hfCategory.asStateFlow()

    private val _selectedLibrarySource = MutableStateFlow(ModelLibrarySource.ALL)
    val selectedLibrarySource: StateFlow<ModelLibrarySource> = _selectedLibrarySource.asStateFlow()

    private val _selectedLibraryCompany = MutableStateFlow(AiCompany.ALL)
    val selectedLibraryCompany: StateFlow<AiCompany> = _selectedLibraryCompany.asStateFlow()

    private val _hfRepoFiles = MutableStateFlow<List<HfGgufFile>>(emptyList())
    val hfRepoFiles: StateFlow<List<HfGgufFile>> = _hfRepoFiles.asStateFlow()

    private val _hfSelectedRepo = MutableStateFlow<String?>(null)
    val hfSelectedRepo: StateFlow<String?> = _hfSelectedRepo.asStateFlow()

    private val _isHfLoading = MutableStateFlow(false)
    val isHfLoading: StateFlow<Boolean> = _isHfLoading.asStateFlow()

    private val _hfError = MutableStateFlow<String?>(null)
    val hfError: StateFlow<String?> = _hfError.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, ModelDownloadProgress>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, ModelDownloadProgress>> = _activeDownloads.asStateFlow()

    private val downloadJobs = mutableMapOf<String, Job>()
    private var chatMessagesJob: Job? = null
    private var activeGenerationJob: Job? = null

    private val _activeChatId = MutableStateFlow<Long?>(null)
    val activeChatId: StateFlow<Long?> = _activeChatId.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageEntity>>(emptyList())
    val messages: StateFlow<List<MessageEntity>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _testConnectionState = MutableStateFlow<TestConnectionState>(TestConnectionState.Idle)
    val testConnectionState: StateFlow<TestConnectionState> = _testConnectionState.asStateFlow()

    private val _fetchedModels = MutableStateFlow<List<String>>(emptyList())
    val fetchedModels: StateFlow<List<String>> = _fetchedModels.asStateFlow()

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    private val _fetchModelsError = MutableStateFlow<String?>(null)
    val fetchModelsError: StateFlow<String?> = _fetchModelsError.asStateFlow()

    // Overlay assistant specific state
    private val _overlayRecognizedText = MutableStateFlow("")
    val overlayRecognizedText: StateFlow<String> = _overlayRecognizedText.asStateFlow()

    private val _overlayAction = MutableStateFlow<DeviceAction?>(null)
    val overlayAction: StateFlow<DeviceAction?> = _overlayAction.asStateFlow()

    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    init {
        refreshAccessibilityState()
        refreshSandboxFiles()

        // A new panel starts with a separate conversation.
        if (!panel) viewModelScope.launch {
            chats.collect { chatList ->
                if (_activeChatId.value == null && chatList.isNotEmpty()) {
                    selectChat(chatList.first().id)
                }
            }
        }

        // Pre-warm active local GGUF model in background when local mode + Keep-Alive is enabled
        viewModelScope.launch {
            val cfg = dataStore.aiConfigFlow.firstOrNull()
            if (cfg != null &&
                cfg.provider == AiProvider.LOCAL_ON_DEVICE &&
                cfg.keepLocalModelInMemory &&
                cfg.activeLocalModelId.isNotBlank() &&
                !LocalLlmManager.isModelLoaded(cfg.activeLocalModelId)
            ) {
                val model = localModelDao.getModelById(cfg.activeLocalModelId)
                if (model != null) {
                    LocalLlmManager.loadModel(getApplication(), model)
                }
            }
        }

        // Voice completion listener
        speechManager.onSpeechComplete = { text ->
            if (text.isNotBlank()) {
                sendUserMessage(text)
            }
        }
    }

    fun refreshAccessibilityState(): Boolean {
        return OmniAccessibilityService.isServiceActive(getApplication())
    }

    fun startScreenSharing(resultCode: Int, data: Intent) {
        ScreenCaptureService.start(getApplication(), resultCode, data)
    }

    fun stopScreenSharing() {
        ScreenCaptureService.stop(getApplication())
    }

    fun openAccessibilitySettings() {
        deviceCommander.openAccessibilitySettings()
    }

    fun openExisting(id: Long) {
        viewModelScope.launch { if (chatDao.getChatById(id) != null) selectChat(id) }
    }

    fun selectChat(chatId: Long) {
        _messages.value = emptyList()
        _activeChatId.value = chatId
        _contextStatusLabel.value = ""
        chatMessagesJob?.cancel()
        chatMessagesJob = viewModelScope.launch {
            chatDao.getMessagesForChat(chatId).collect { msgList ->
                _messages.value = msgList
            }
        }
    }

    fun createNewChat(initialTitle: String = "Новый диалог") {
        viewModelScope.launch {
            val newId = chatDao.insertChat(
                ChatEntity(
                    title = initialTitle,
                    timestamp = System.currentTimeMillis()
                )
            )
            selectChat(newId)
        }
    }

    fun deleteChat(chat: ChatEntity) {
        viewModelScope.launch {
            chatDao.deleteMessagesForChat(chat.id)
            chatDao.deleteChat(chat)
            if (_activeChatId.value == chat.id) {
                val remaining = chats.value.filter { it.id != chat.id }
                if (remaining.isNotEmpty()) {
                    selectChat(remaining.first().id)
                } else {
                    createNewChat("Новый диалог")
                }
            }
        }
    }

    private fun buildContextStatusLabel(packed: PackedContextResult): String {
        return if (packed.compressedMessagesCount > 0) {
            "Память: ${packed.compressedMessagesCount} сжато • ${packed.activeRecentCount} активн. (~${packed.estimatedTokensUsed}/${packed.contextLimitTokens} ток.)"
        } else if (packed.activeRecentCount > 0) {
            "Контекст: ${packed.activeRecentCount} сообщ. (~${packed.estimatedTokensUsed}/${packed.contextLimitTokens} ток.)"
        } else {
            ""
        }
    }

    private fun buildAgentObservationPrompt(
        step: Int,
        maxSteps: Int,
        stepActions: List<DeviceAction>,
        liveUi: String
    ): String {
        val actionsLog = if (stepActions.isEmpty()) {
            "(действий не выполнено)"
        } else {
            stepActions.joinToString("\n") { act ->
                val isSandbox = act.type == ActionType.SANDBOX_SH ||
                    act.type == ActionType.SANDBOX_JS ||
                    act.type == ActionType.SANDBOX_FILE
                val extra = if (isSandbox && act.detail.isNotBlank()) {
                    "\n  Вывод:\n${act.detail.take(800)}"
                } else ""
                "- ${act.title}: ${act.statusText}$extra"
            }
        }
        return buildString {
            append("[АВТО-НАБЛЮДЕНИЕ ШАГ $step/$maxSteps]\n")
            append("Выполненные действия:\n").append(actionsLog).append("\n\n")
            if (liveUi.isNotBlank()) {
                append("Актуальное содержимое экрана:\n").append(com.example.hub.Outside.quote(liveUi)).append("\n\n")
            }
            append("Оцени результат. Если цель пользователя достигнута — дай краткий итоговый ответ БЕЗ тега [[AGENT_NEXT]]. Если нужен ещё один шаг (нажатие, ввод текста, скрипт/файл в песочнице) — выдай команды и добавь [[AGENT_NEXT]].")
        }
    }

    fun sendUserMessage(
        text: String,
        attachmentUri: String = "",
        attachmentType: String = "",
        external: String = "",
        noActions: Boolean = false
    ) {
        val trimmed = if (external.isBlank()) text.trim() else text.trim() + "\n" + com.example.hub.Outside.quote(external)
        if (trimmed.isBlank() && attachmentUri.isBlank()) return
        if (_isGenerating.value || activeGenerationJob?.isActive == true) return

        val displayPrompt = trimmed.ifBlank {
            if (attachmentType == "image") "Прикрепленное фото" else "Прикрепленный файл"
        }

        activeGenerationJob = viewModelScope.launch {
            var currentChatId = _activeChatId.value
            if (currentChatId == null) {
                currentChatId = chatDao.insertChat(
                    ChatEntity(
                        title = displayPrompt.take(25),
                        timestamp = System.currentTimeMillis()
                    )
                )
                selectChat(currentChatId)
            }

            chatDao.insertMessage(
                MessageEntity(
                    chatId = currentChatId,
                    role = "user",
                    content = trimmed,
                    timestamp = System.currentTimeMillis(),
                    attachmentUri = attachmentUri,
                    attachmentType = attachmentType
                )
            )

            val currentChat = chatDao.getChatById(currentChatId)
            if (currentChat != null && (currentChat.title == "Новый диалог" || currentChat.title.isBlank())) {
                chatDao.updateChat(currentChat.copy(title = displayPrompt.take(25)))
            }

            _isGenerating.value = true
            _agentStatusLabel.value = ""

            try {
                val stored = dataStore.aiConfigFlow.first()
                val config = stored.copy(
                    pluginDeviceControl = stored.pluginDeviceControl && external.isBlank() && !noActions,
                    shareScreen = stored.shareScreen && !panel,
                    shareMemory = stored.shareMemory && !panel
                )
                if (trimmed.startsWith("сценарий ", true) && !config.pluginDeviceControl) {
                    _toastEvent.emit("Сценарий не запущен. Включите управление и уберите вложения.")
                    return@launch
                }
                // Read image base64 if attached
                if (attachmentType == "image" && attachmentUri.isNotBlank() && aiConfig.value.provider == AiProvider.LOCAL_ON_DEVICE) {
                    _toastEvent.emit("Локальный режим поддерживает текст. Для фото выберите модель с Vision.")
                    return@launch
                }
                val imageBase64: String? = if (attachmentType == "image" && attachmentUri.isNotBlank()) {
                    try {
                        val cr = getApplication<Application>().contentResolver
                        val inputStream = cr.openInputStream(Uri.parse(attachmentUri))
                        val bytes = inputStream?.readBytes()
                        inputStream?.close()
                        if (bytes != null) android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP) else null
                    } catch (e: Exception) {
                        android.util.Log.w("OmniViewModel", "Could not read attachment image", e)
                        null
                    }
                } else null

                // 1. Direct Multi-Task Device & UI Command Execution (1 to 10+ tasks in a single prompt)
                if (imageBase64 == null && config.pluginDeviceControl) {
                    val multiCommandResult = deviceCommander.tryExecuteMultiCommands(trimmed)
                    if (multiCommandResult != null) {
                        val (executedList, speechReply) = multiCommandResult
                        val first = executedList.firstOrNull()
                        chatDao.insertMessage(
                            MessageEntity(
                                chatId = currentChatId,
                                role = "assistant",
                                content = speechReply,
                                timestamp = System.currentTimeMillis(),
                                hasAction = executedList.isNotEmpty(),
                                actionType = first?.type?.name ?: "",
                                actionTitle = first?.title ?: "",
                                actionStatusText = first?.statusText ?: "",
                                actionSuccess = executedList.any { it.status == ActionStatus.SUCCESS },
                                actionIconKey = first?.iconKey ?: "",
                                actionDetail = first?.detail ?: "",
                                actionsJson = DeviceActionSerializer.toJson(executedList)
                            )
                        )

                        _overlayAction.value = executedList.lastOrNull()
                        _overlayRecognizedText.value = trimmed

                        if (aiConfig.value.voiceFeedbackEnabled && speechReply.isNotBlank()) {
                            ttsManager.speak(speechReply)
                        }
                        return@launch
                    }
                }

                val hwInfo = withContext(Dispatchers.Default) { LocalLlmManager.getDeviceHardwareInfo(getApplication()) }
                val preResolvedLocal = if (config.provider == AiProvider.LOCAL_ON_DEVICE) {
                    config.activeLocalModelId.takeIf { it.isNotBlank() }?.let { localModelDao.getModelById(it) }
                        ?: LocalLlmManager.getLoadedModel()
                        ?: localModels.value.firstOrNull()
                } else null
                val weakLocalMode = config.provider == AiProvider.LOCAL_ON_DEVICE &&
                    preResolvedLocal != null &&
                    (preResolvedLocal.speedProfile == LocalSpeedProfile.LOW_END_FAST.name || hwInfo.isWeakPhone)
                val fastLocalMode = config.provider == AiProvider.LOCAL_ON_DEVICE &&
                    preResolvedLocal != null &&
                    preResolvedLocal.speedProfile != LocalSpeedProfile.QUALITY.name
                val isToolOrScreenQuery = aiService.looksLikeToolOrScreenQuery(trimmed)
                val needHeavyContext = config.shareMemory || config.provider != AiProvider.LOCAL_ON_DEVICE ||
                    !fastLocalMode ||
                    isToolOrScreenQuery

                // Live Screen Awareness + Cross-Chat & Sandbox RAG Memory
                // Skip screen JPEG encoding on local text GGUF models to eliminate GC/CPU load
                val effectiveImageBase64: String? = imageBase64 ?: if (
                    config.provider != AiProvider.LOCAL_ON_DEVICE &&
                    config.shareScreen && config.pluginVision &&
                    ScreenCaptureService.isSharing.value
                ) {
                    withContext(Dispatchers.Default) {
                        ScreenCaptureService.captureLatestBase64()
                    }
                } else null

                val screenUiSnippet: String = if (needHeavyContext && config.shareScreen && OmniAccessibilityService.isServiceActive(getApplication())) {
                    OmniAccessibilityService.readLiveScreenText(if (fastLocalMode) 18 else 55)
                } else ""

                val ragMemorySnippet: String = if (needHeavyContext && config.shareMemory) {
                    withContext(Dispatchers.IO) {
                        val allRecentMsgs = chatDao.getRecentMessagesForSearch(if (fastLocalMode) 50 else 220)
                        val sandboxList = OmniSandboxEngine.listFiles(getApplication())
                        MemorySearchEngine.searchRelevantMemories(
                            query = trimmed,
                            allChatMessages = allRecentMsgs,
                            currentChatId = currentChatId,
                            sandboxFiles = sandboxList,
                            sandboxSnippetProvider = { fname ->
                                OmniSandboxEngine.readFile(getApplication(), fname).output
                            }
                        )
                    }
                } else ""

                val localScreenHint = if (
                    config.provider == AiProvider.LOCAL_ON_DEVICE &&
                    screenUiSnippet.isBlank() &&
                    (trimmed.contains("экран", ignoreCase = true) || trimmed.contains("видишь", ignoreCase = true))
                ) {
                    "[Справка: локальная текстовая модель читает текст экрана только через службу Спец. возможностей (Accessibility), а трансляция экрана работает с облачными Vision-моделями. Кратко объясни это пользователю без тегов ACTION.]"
                } else ""

                val combinedContextSnippet = listOfNotNull(
                    screenUiSnippet.takeIf { it.isNotBlank() }?.let { com.example.hub.Outside.quote(it) },
                    ragMemorySnippet.takeIf { it.isNotBlank() }?.let { com.example.hub.Outside.quote(it) }
                ).joinToString("\n\n")

                val latestChatState = chatDao.getChatById(currentChatId)
                val maxAgentSteps = if (config.pluginDeviceControl) 6 else 1

                // 2. Local On-Device GGUF via Direct Omni Core + Anti-Amnesia + KV Prefix Cache
                if (config.provider == AiProvider.LOCAL_ON_DEVICE) {
                    val targetModel = preResolvedLocal

                    if (targetModel == null) {
                        val notice = "Локальная GGUF-модель ещё не добавлена. Откройте боковое меню → «Локальные ИИ (GGUF)», выберите файл .gguf с телефона или скачайте модель из библиотек (Hugging Face, Ollama, ModelScope, GitHub) и нажмите «Запустить в RAM»."
                        chatDao.insertMessage(
                            MessageEntity(
                                chatId = currentChatId,
                                role = "assistant",
                                content = notice,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        return@launch
                    }

                    // Keep system prompt strictly static in fastLocalMode so llama.cpp KV-cache prefix hits 100%
                    val localBasePrompt = if (fastLocalMode || !isToolOrScreenQuery) {
                        "Ты — Omni, быстрый ИИ-помощник на русском языке. Отвечай кратко, точно и без повторений."
                    } else {
                        aiService.buildDeviceControlPrompt(
                            config = config,
                            compactForLocal = true,
                            ultraCompact = false
                        )
                    }
                    val effectiveCtxLimit = when {
                        weakLocalMode -> targetModel.contextSize.coerceIn(512, 1024)
                        fastLocalMode -> targetModel.contextSize.coerceIn(512, 1536)
                        else -> targetModel.contextSize
                    }
                    val packed = withContext(Dispatchers.Default) { ContextMemoryEngine.packContext(
                        chat = latestChatState,
                        allMessages = _messages.value,
                        currentUserMessage = trimmed,
                        baseSystemPrompt = localBasePrompt,
                        contextLimitTokens = effectiveCtxLimit,
                        reserveOutputTokens = (if (weakLocalMode) 192 else if (fastLocalMode) 256 else targetModel.maxTokens).coerceAtMost(effectiveCtxLimit / 3),
                        screenContextSnippet = if (fastLocalMode) "" else combinedContextSnippet
                    ) }
                    if (packed.updatedMemorySummary != null) {
                        chatDao.updateChatMemory(
                            chatId = currentChatId,
                            memorySummary = packed.updatedMemorySummary,
                            upToMsgId = packed.updatedSummarizedUpToMsgId
                        )
                    }
                    _contextStatusLabel.value = buildContextStatusLabel(packed)

                    val modelLower = targetModel.name.lowercase()
                    val isQwenThinkModel = modelLower.contains("qwen3") || modelLower.contains("qwen4")
                    val wantsDeepThink = trimmed.contains("подумай", ignoreCase = true) ||
                        trimmed.contains("рассуждай", ignoreCase = true) ||
                        trimmed.contains("подробно", ignoreCase = true) ||
                        trimmed.contains("think", ignoreCase = true)
                    val suppressThinkToken = isQwenThinkModel &&
                        (fastLocalMode || targetModel.speedProfile == LocalSpeedProfile.TURBO.name) &&
                        !wantsDeepThink
                    val localStepsLimit = if (!config.pluginDeviceControl) 1 else if (fastLocalMode) 2 else maxAgentSteps

                    val initialTurnPrompt = if (fastLocalMode) {
                        buildString {
                            if (config.pluginDeviceControl && isToolOrScreenQuery && localScreenHint.isBlank()) {
                                append("[Инструменты: [[ACTION:FLASHLIGHT_ON/OFF]] [[ACTION:OPEN_APP:Имя]] [[ACTION:ALARM:HH:MM]] [[ACTION:TIMER:сек]] [[ACTION:VOLUME:0-100]] [[ACTION:BATTERY]] [[ACTION:SETTINGS]] [[ACTION:SEARCH:запрос]] [[ACTION:TAP_TEXT:текст]] [[ACTION:TYPE_TEXT:текст]] [[ACTION:SCROLL:DOWN/UP]] [[ACTION:SANDBOX_SH:ls]] [[ACTION:SANDBOX_JS:code]]]\n")
                            }
                            if (localScreenHint.isNotBlank()) {
                                append(localScreenHint).append('\n')
                            } else if (combinedContextSnippet.isNotBlank()) {
                                append(combinedContextSnippet.take(700)).append("\n\n")
                            }
                            append(trimmed)
                        }
                    } else {
                        trimmed
                    }

                    val allExecutedActions = mutableListOf<DeviceAction>()
                    val stepReplies = mutableListOf<String>()
                    val stepTurnHistory = mutableListOf<Pair<String, String>>()
                    var currentTurnPrompt = initialTurnPrompt
                    var lastRawFailure: String? = null

                    for (step in 1..localStepsLimit) {
                        if (!coroutineContext.isActive) break
                        if (step > 1) {
                            _agentStatusLabel.value = "Авто-агент: шаг $step/$localStepsLimit..."
                        }

                        val promptForInference = if (suppressThinkToken && step == 1 && !currentTurnPrompt.endsWith("/no_think")) {
                            "$currentTurnPrompt /no_think"
                        } else {
                            currentTurnPrompt
                        }

                        _streamingAssistantText.value = ""
                        _agentStatusLabel.value = if (LocalLlmManager.isModelLoaded(targetModel.id)) "Обработка запроса…" else "Загрузка модели…"
                        val started = android.os.SystemClock.elapsedRealtime()
                        var firstToken = false
                        val localResult = LocalLlmManager.generateReply(
                            context = getApplication(),
                            userMessage = promptForInference,
                            history = packed.historyPairs + stepTurnHistory,
                            systemPrompt = packed.enrichedSystemPrompt,
                            modelOverride = targetModel,
                            onPartialText = { partial ->
                                if (!firstToken && partial.isNotBlank()) {
                                    firstToken = true
                                    _agentStatusLabel.value = "Первый текст за " + (android.os.SystemClock.elapsedRealtime() - started) + " мс"
                                }
                                _streamingAssistantText.value = partial
                            }
                        )
                        _streamingAssistantText.value = ""

                        val gen = localResult.getOrNull()
                        if (gen == null) {
                            lastRawFailure = localResult.exceptionOrNull()?.localizedMessage ?: "ошибка генерации"
                            break
                        }

                        localModelDao.updateLastTps(targetModel.id, gen.tokensPerSecond)
                        if (aiConfig.value.provider == AiProvider.LOCAL_ON_DEVICE &&
                            aiConfig.value.activeLocalModelId.isBlank()) dataStore.selectLocal(targetModel, true)

                        val parsed = aiService.extractAgentActionsFromAiReply(gen.text)
                        val executedActions = if (parsed.actions.isNotEmpty() && config.pluginDeviceControl) {
                            deviceCommander.executeActionSequence(parsed.actions)
                        } else emptyList()

                        if (executedActions.any {
                                it.type == ActionType.SANDBOX_SH ||
                                    it.type == ActionType.SANDBOX_JS ||
                                    it.type == ActionType.SANDBOX_FILE
                            }
                        ) {
                            refreshSandboxFiles()
                        }

                        if (executedActions.isNotEmpty()) {
                            allExecutedActions.addAll(executedActions)
                            _overlayAction.value = executedActions.last()
                        }
                        if (parsed.cleanText.isNotBlank()) {
                            stepReplies.add(parsed.cleanText)
                        }

                        val hasSandboxReadOrExec = executedActions.any {
                            it.type == ActionType.SANDBOX_SH ||
                                it.type == ActionType.SANDBOX_JS ||
                                it.type == ActionType.SANDBOX_FILE
                        }
                        val wantsContinue = if (fastLocalMode) {
                            parsed.needsAgentContinuation && parsed.actions.isNotEmpty()
                        } else {
                            parsed.needsAgentContinuation || (hasSandboxReadOrExec && parsed.cleanText.length < 40)
                        }
                        val shouldContinue = coroutineContext.isActive &&
                            step < localStepsLimit &&
                            wantsContinue

                        if (!shouldContinue) break

                        stepTurnHistory.add("user" to currentTurnPrompt)
                        stepTurnHistory.add("assistant" to gen.text)

                        val touchedUi = executedActions.any {
                            it.type == ActionType.OPEN_APP ||
                                it.type == ActionType.SETTINGS ||
                                it.type == ActionType.UI_TAP ||
                                it.type == ActionType.UI_TYPE ||
                                it.type == ActionType.UI_SCROLL ||
                                it.type == ActionType.UI_NAV
                        }
                        if (touchedUi) delay(850L)

                        val liveUi = if (config.shareScreen && OmniAccessibilityService.isServiceActive(getApplication())) {
                            OmniAccessibilityService.readLiveScreenText(if (fastLocalMode) 18 else 55)
                        } else ""
                        currentTurnPrompt = buildAgentObservationPrompt(step, localStepsLimit, executedActions, liveUi)
                    }

                    if (lastRawFailure != null && stepReplies.isEmpty() && allExecutedActions.isEmpty()) {
                        chatDao.insertMessage(
                            MessageEntity(
                                chatId = currentChatId,
                                role = "assistant",
                                content = "Ошибка локального движка (${targetModel.name}): $lastRawFailure",
                                timestamp = System.currentTimeMillis()
                            )
                        )
                    } else {
                        val batteryAction = allExecutedActions.firstOrNull { it.type == ActionType.BATTERY }
                        val combinedReply = stepReplies.distinct().joinToString("\n\n").ifBlank { "Готово." }
                        val finalText = buildString {
                            append(combinedReply)
                            if (batteryAction != null && !combinedReply.contains("%")) {
                                append(" (${batteryAction.statusText})")
                            }
                        }
                        val first = allExecutedActions.firstOrNull()
                        chatDao.insertMessage(
                            MessageEntity(
                                chatId = currentChatId,
                                role = "assistant",
                                content = finalText,
                                timestamp = System.currentTimeMillis(),
                                hasAction = allExecutedActions.isNotEmpty(),
                                actionType = first?.type?.name ?: "",
                                actionTitle = first?.title ?: "",
                                actionStatusText = first?.statusText ?: "",
                                actionSuccess = allExecutedActions.any { it.status == ActionStatus.SUCCESS },
                                actionIconKey = first?.iconKey ?: "",
                                actionDetail = first?.detail ?: "",
                                actionsJson = DeviceActionSerializer.toJson(allExecutedActions)
                            )
                        )
                        if (config.voiceFeedbackEnabled && finalText.isNotBlank()) {
                            ttsManager.speak(finalText)
                        }
                    }
                    return@launch
                }

                // 3. Cloud AI provider with Anti-Amnesia Context Compression, RAG & Autonomous Screen Agent Loop
                val allowsNoKey = config.provider == AiProvider.OLLAMA ||
                    config.provider == AiProvider.LM_STUDIO ||
                    config.provider == AiProvider.CUSTOM
                if (config.apiKey.isBlank() && !allowsNoKey) {
                    val fallbackNotice = "Откройте «Подключение ИИ» и войдите через OpenRouter, укажите API-ключ или запустите локальную модель GGUF.\n\nКоманды управления телефоном (фонарик, YouTube, будильник, таймер, громкость, камера и пакеты из 10+ задач) работают сразу без ключа."
                    chatDao.insertMessage(
                        MessageEntity(
                            chatId = currentChatId,
                            role = "assistant",
                            content = fallbackNotice,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    if (config.voiceFeedbackEnabled) {
                        ttsManager.speak("Выберите способ подключения ИИ в настройках.")
                    }
                    return@launch
                }

                val cloudBasePrompt = aiService.buildDeviceControlPrompt(config, compactForLocal = false)
                val packedCloud = ContextMemoryEngine.packContext(
                    chat = latestChatState,
                    allMessages = _messages.value,
                    currentUserMessage = trimmed,
                    baseSystemPrompt = cloudBasePrompt,
                    contextLimitTokens = 12000,
                    reserveOutputTokens = 1200,
                    screenContextSnippet = combinedContextSnippet
                )
                if (packedCloud.updatedMemorySummary != null) {
                    chatDao.updateChatMemory(
                        chatId = currentChatId,
                        memorySummary = packedCloud.updatedMemorySummary,
                        upToMsgId = packedCloud.updatedSummarizedUpToMsgId
                    )
                }
                _contextStatusLabel.value = buildContextStatusLabel(packedCloud)

                val allExecutedActions = mutableListOf<DeviceAction>()
                val stepReplies = mutableListOf<String>()
                val stepTurnHistory = mutableListOf<Pair<String, String>>()
                var currentTurnPrompt = trimmed
                var currentTurnImage = effectiveImageBase64
                var cloudError: Throwable? = null

                for (step in 1..maxAgentSteps) {
                    if (!coroutineContext.isActive) break
                    if (step > 1) {
                        _agentStatusLabel.value = "Авто-агент: шаг $step/$maxAgentSteps (проверка экрана и вывод)..."
                    }

                    val result = aiService.sendMessage(
                        userMessage = currentTurnPrompt,
                        history = packedCloud.historyPairs + stepTurnHistory,
                        config = config,
                        imageBase64 = currentTurnImage,
                        systemPromptOverride = packedCloud.enrichedSystemPrompt
                    )

                    val aiResponse = result.getOrNull()
                    if (aiResponse == null) {
                        cloudError = result.exceptionOrNull()
                        break
                    }

                    val executedActions = if (aiResponse.parsedActions.isNotEmpty() && config.pluginDeviceControl) {
                        deviceCommander.executeActionSequence(aiResponse.parsedActions)
                    } else emptyList()

                    if (executedActions.any {
                            it.type == ActionType.SANDBOX_SH ||
                                it.type == ActionType.SANDBOX_JS ||
                                it.type == ActionType.SANDBOX_FILE
                        }
                    ) {
                        refreshSandboxFiles()
                    }

                    if (executedActions.isNotEmpty()) {
                        allExecutedActions.addAll(executedActions)
                        _overlayAction.value = executedActions.last()
                    }
                    if (aiResponse.replyText.isNotBlank()) {
                        stepReplies.add(aiResponse.replyText)
                    }

                    val hasSandboxReadOrExec = executedActions.any {
                        it.type == ActionType.SANDBOX_SH ||
                            it.type == ActionType.SANDBOX_JS ||
                            it.type == ActionType.SANDBOX_FILE
                    }
                    val shouldContinue = coroutineContext.isActive &&
                        step < maxAgentSteps &&
                        (aiResponse.needsAgentContinuation || (hasSandboxReadOrExec && aiResponse.replyText.length < 40))

                    if (!shouldContinue) break

                    stepTurnHistory.add("user" to currentTurnPrompt)
                    stepTurnHistory.add("assistant" to aiResponse.replyText)

                    val touchedUi = executedActions.any {
                        it.type == ActionType.OPEN_APP ||
                            it.type == ActionType.SETTINGS ||
                            it.type == ActionType.UI_TAP ||
                            it.type == ActionType.UI_TYPE ||
                            it.type == ActionType.UI_SCROLL ||
                            it.type == ActionType.UI_NAV
                    }
                    if (touchedUi) delay(850L)

                    val liveUi = if (config.shareScreen && OmniAccessibilityService.isServiceActive(getApplication())) {
                        OmniAccessibilityService.readLiveScreenText(55)
                    } else ""
                    currentTurnImage = if (config.shareScreen && config.pluginVision && ScreenCaptureService.isSharing.value) {
                        withContext(Dispatchers.Default) { ScreenCaptureService.captureLatestBase64() }
                    } else null
                    currentTurnPrompt = buildAgentObservationPrompt(step, maxAgentSteps, executedActions, liveUi)
                }

                if (cloudError != null && stepReplies.isEmpty() && allExecutedActions.isEmpty()) {
                    val errorMsg = cloudError.localizedMessage ?: "Ошибка связи с сервером"
                    val fallbackReply = com.example.data.remote.BuiltinAssistantEngine.generateReply(trimmed)
                    val combinedText = "$fallbackReply\n\n*(Внимание: ключ ${config.provider.displayName} вернул ошибку: $errorMsg. Проверьте правильность ключа в Настройках)*"

                    chatDao.insertMessage(
                        MessageEntity(
                            chatId = currentChatId,
                            role = "assistant",
                            content = combinedText,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    if (config.voiceFeedbackEnabled) {
                        ttsManager.speak(fallbackReply)
                    }
                } else {
                    val batteryAction = allExecutedActions.firstOrNull { it.type == ActionType.BATTERY }
                    val combinedReply = stepReplies.distinct().joinToString("\n\n").ifBlank { "Готово." }
                    val replyText = buildString {
                        append(combinedReply)
                        if (batteryAction != null && !combinedReply.contains("%")) {
                            append(" (${batteryAction.statusText})")
                        }
                    }
                    val first = allExecutedActions.firstOrNull()
                    chatDao.insertMessage(
                        MessageEntity(
                            chatId = currentChatId,
                            role = "assistant",
                            content = replyText,
                            timestamp = System.currentTimeMillis(),
                            hasAction = allExecutedActions.isNotEmpty(),
                            actionType = first?.type?.name ?: "",
                            actionTitle = first?.title ?: "",
                            actionStatusText = first?.statusText ?: "",
                            actionSuccess = allExecutedActions.any { it.status == ActionStatus.SUCCESS },
                            actionIconKey = first?.iconKey ?: "",
                            actionDetail = first?.detail ?: "",
                            actionsJson = DeviceActionSerializer.toJson(allExecutedActions)
                        )
                    )

                    if (config.voiceFeedbackEnabled && replyText.isNotBlank()) {
                        ttsManager.speak(replyText)
                    }
                }
            } catch (e: com.example.device.ActionDeclined) {
                _toastEvent.emit(e.reason)
            } catch (_: CancellationException) {
                // User cancelled generation / autonomous loop
            } finally {
                if (activeGenerationJob == coroutineContext[Job] || activeGenerationJob == null) {
                _isGenerating.value = false
                _agentStatusLabel.value = ""
                _streamingAssistantText.value = ""
                }
            }
        }
    }

    private suspend fun storeConnection(provider: AiProvider, key: String, url: String, model: String, prompt: String? = null): Boolean {
        return try {
            dataStore.saveConnection(provider, key, url, model, prompt)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val message = "Не удалось безопасно сохранить настройки. Проверьте хранилище ключей устройства."
            _testConnectionState.value = TestConnectionState.Error(message)
            _toastEvent.emit(message)
            false
        }
    }

    fun testAndSaveSettings(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String,
        model: String,
        systemPrompt: String
    ) {
        val cleanKey = com.example.data.util.ApiKeyUtils.cleanApiKey(apiKey)
        viewModelScope.launch {
            _testConnectionState.value = TestConnectionState.Loading
            val testConfig = AiConfig(
                provider = provider,
                apiKey = cleanKey,
                customBaseUrl = customBaseUrl.trim(),
                model = model.trim(),
                systemPrompt = systemPrompt
            )

            val result = aiService.testConnection(testConfig)
            result.onSuccess { msg ->
                if (!storeConnection(provider, cleanKey, customBaseUrl, model, systemPrompt)) return@launch

                _testConnectionState.value = TestConnectionState.Success(msg)
                _toastEvent.emit("Настройки успешно проверены и сохранены!")
            }.onFailure { err ->
                _testConnectionState.value = TestConnectionState.Error(err.localizedMessage ?: "Ошибка подключения")
            }
        }
    }

    fun saveDirectWithoutTest(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String,
        model: String,
        systemPrompt: String
    ) {
        val cleanKey = com.example.data.util.ApiKeyUtils.cleanApiKey(apiKey)
        viewModelScope.launch {
            if (!storeConnection(provider, cleanKey, customBaseUrl, model, systemPrompt)) return@launch
            _testConnectionState.value = TestConnectionState.Success("Настройки сохранены на устройстве!")
            _toastEvent.emit("Сохранено!")
        }
    }

    fun saveDirectSettings(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String,
        model: String
    ) {
        viewModelScope.launch {
            if (!storeConnection(provider, apiKey.trim(), customBaseUrl, model)) return@launch
            _toastEvent.emit("Сохранено")
        }
    }

    fun setModel(model: String) {
        viewModelScope.launch {
            dataStore.saveModel(model)
        }
    }

    fun setProvider(provider: AiProvider) {
        viewModelScope.launch {
            dataStore.saveProvider(provider)
        }
    }

    fun selectProviderAndModel(provider: AiProvider, model: String) {
        viewModelScope.launch {
            dataStore.saveProvider(provider)
            dataStore.saveModel(model)
            if (provider.defaultBaseUrl.isNotBlank() &&
                provider != AiProvider.CUSTOM &&
                provider != AiProvider.OLLAMA &&
                provider != AiProvider.LM_STUDIO
            ) {
                dataStore.saveCustomBaseUrl(provider.defaultBaseUrl)
            }
            clearFetchedModels()
        }
    }

    fun setThemeMode(themeMode: com.example.data.model.AppThemeMode) {
        viewModelScope.launch {
            dataStore.saveThemeMode(themeMode)
        }
    }

    fun toggleVoiceFeedback(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.saveVoiceFeedback(enabled)
        }
    }

    fun toggleFloatingOverlay(enabled: Boolean) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            try {
                if (enabled) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                        _toastEvent.emit("Разрешите отображение поверх других приложений в настройках")
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            val alt = Intent(Settings.ACTION_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(alt)
                        }
                        dataStore.saveFloatingOverlay(false)
                        return@launch
                    }
                    OmniOverlayService.start(context)
                    dataStore.saveFloatingOverlay(true)
                } else {
                    OmniOverlayService.stop(context)
                    dataStore.saveFloatingOverlay(false)
                }
            } catch (e: Exception) {
                android.util.Log.e("OmniViewModel", "Error toggling overlay", e)
                _toastEvent.emit("Не удалось переключить виджет: ${e.localizedMessage}")
            }
        }
    }

    fun toggleScreenContext(enabled: Boolean) {
        if (!enabled) { stopGeneration(); stopScreenSharing() }
        viewModelScope.launch { dataStore.saveScreenContext(enabled) }
    }

    fun toggleMemoryContext(enabled: Boolean) {
        if (!enabled) stopGeneration()
        viewModelScope.launch { dataStore.saveMemoryContext(enabled) }
    }

    fun togglePluginDeviceControl(enabled: Boolean) {
        if (!enabled) stopGeneration()
        viewModelScope.launch { dataStore.savePluginDeviceControl(enabled) }
    }

    fun togglePluginWebSearch(enabled: Boolean) {
        viewModelScope.launch { dataStore.savePluginWebSearch(enabled) }
    }

    fun togglePluginFileAnalysis(enabled: Boolean) {
        viewModelScope.launch { dataStore.savePluginFileAnalysis(enabled) }
    }

    fun togglePluginVision(enabled: Boolean) {
        viewModelScope.launch { dataStore.savePluginVision(enabled) }
    }

    fun speakText(text: String) {
        ttsManager.speak(text)
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    private val _loginStatus = MutableStateFlow("")
    val loginStatus = _loginStatus.asStateFlow()
    private var loginJob: Job? = null
    fun login() {
        if (loginJob?.isActive == true) return
        loginJob = viewModelScope.launch {
            _loginStatus.value = "Ожидаю входа в браузере…"
            try {
                com.example.hub.RouterLogin.start(getApplication())
                _loginStatus.value = ""
                clearFetchedModels()
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { _loginStatus.value = "Вход не завершён. Проверьте браузер и сеть, затем повторите." }
        }
    }
    fun cancelLogin() { loginJob?.cancel(); _loginStatus.value = "" }
    fun activateAccount() { viewModelScope.launch { dataStore.useAccount(); clearFetchedModels() } }
    fun logout() {
        cancelLogin()
        if (aiConfig.value.usingAccount) stopGeneration()
        viewModelScope.launch { dataStore.forgetAccount(); clearFetchedModels() }
    }

    fun resetTestState() {
        _testConnectionState.value = TestConnectionState.Idle
    }

    fun fetchAvailableModels(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String
    ) {
        val cleanKey = com.example.data.util.ApiKeyUtils.cleanApiKey(apiKey)
        viewModelScope.launch {
            _isFetchingModels.value = true
            _fetchModelsError.value = null
            val config = AiConfig(
                provider = provider,
                apiKey = cleanKey,
                customBaseUrl = customBaseUrl.trim()
            )
            val useLogin = aiConfig.value.usingAccount && provider == AiProvider.OPEN_ROUTER && cleanKey.isBlank()
            val result = aiService.fetchAvailableModels(if (useLogin) aiConfig.value else config)
            result.onSuccess { list ->
                if (list.isEmpty()) {
                    _fetchModelsError.value = "Сервер не вернул доступных моделей для этого ключа."
                } else {
                    _fetchedModels.value = list
                }
            }.onFailure { err ->
                _fetchModelsError.value = err.localizedMessage ?: "Не удалось загрузить модели"
            }
            _isFetchingModels.value = false
        }
    }

    fun clearFetchedModels() {
        _fetchedModels.value = emptyList()
        _fetchModelsError.value = null
    }

    // =========================================================================
    // PocketPal-style Local GGUF Model Management, Multi-Library & Turbo Kernel
    // =========================================================================

    fun getDeviceHardwareInfo(): DeviceHardwareInfo = LocalLlmManager.getDeviceHardwareInfo(getApplication())

    fun isBatteryOptimizationIgnored(): Boolean = LocalLlmManager.isBatteryOptimizationIgnored(getApplication())

    fun importLocalModelFromUri(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val cr = app.contentResolver
            try {
                cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
                // Some providers don't support persistable permissions; still try reading directly
            }

            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "local_model.gguf"
            var fileSize = 0L
            withContext(Dispatchers.IO) {
                cr.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0) {
                            fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            val isValid = withContext(Dispatchers.IO) {
                LocalLlmManager.isValidGgufHeader(app, uri)
            }

            if (!isValid || !ModelLinks.standalone(displayName)) {
                _toastEvent.emit("Нужен целый GGUF с правильным заголовком. Части и mmproj не подходят.")
                return@launch
            }

            val hw = LocalLlmManager.getDeviceHardwareInfo(app)
            val model = LocalModelEntity(
                id = "file_${UUID.randomUUID()}",
                name = displayName.removeSuffix(".gguf").removeSuffix(".GGUF"),
                sourceType = "FILE",
                uriOrPath = uri.toString(),
                fileSizeBytes = fileSize,
                quantization = hfRepository.detectQuantization(displayName),
                contextSize = if (hw.isWeakPhone) 1024 else 2048,
                threads = hw.optimalThreads,
                maxTokens = if (hw.isWeakPhone) 256 else 512,
                useMlock = false,
                keepAliveInBackground = true,
                speedProfile = if (hw.isWeakPhone) LocalSpeedProfile.LOW_END_FAST.name else LocalSpeedProfile.TURBO.name
            )
            localModelDao.upsertModel(model)
            val modeLabel = if (hw.isWeakPhone) "Слабый телефон" else "Турбо"
            _toastEvent.emit("Модель «${model.name}» добавлена ($modeLabel: ${hw.optimalThreads} потоков)!")
        }
    }

    private fun filterReposLocally(
        items: List<HfModelSummary>,
        source: ModelLibrarySource,
        company: AiCompany,
        category: HfCatalogCategory
    ): List<HfModelSummary> {
        return items.filter { repo ->
            val matchSource = source == ModelLibrarySource.ALL || repo.source == source
            val matchCompany = company == AiCompany.ALL || repo.company == company
            val matchCategory = category == HfCatalogCategory.ALL ||
                category == HfCatalogCategory.TRENDING_API ||
                repo.categories.contains(category)
            matchSource && matchCompany && matchCategory
        }
    }

    fun selectLibrarySource(source: ModelLibrarySource, currentQuery: String = "") {
        _selectedLibrarySource.value = source
        if (currentQuery.isNotBlank()) {
            searchHuggingFace(currentQuery)
        } else {
            selectHuggingFaceCategory(_hfCategory.value)
        }
    }

    fun selectLibraryCompany(company: AiCompany, currentQuery: String = "") {
        _selectedLibraryCompany.value = company
        if (currentQuery.isNotBlank()) {
            searchHuggingFace(currentQuery)
        } else {
            selectHuggingFaceCategory(_hfCategory.value)
        }
    }

    fun selectHuggingFaceCategory(category: HfCatalogCategory) {
        _hfCategory.value = category
        val source = _selectedLibrarySource.value
        val company = _selectedLibraryCompany.value
        catalogJob?.cancel()
        _isHfLoading.value = false
        catalogJob = viewModelScope.launch {
            if (category == HfCatalogCategory.TRENDING_API) {
                _isHfLoading.value = true
                _hfError.value = null
                val companyQuery = if (company != AiCompany.ALL) company.shortLabel else ""
                val res = hfRepository.searchModels(query = companyQuery, source = source, limit = 60)
                res.onSuccess { list ->
                    val filtered = if (company == AiCompany.ALL) list else list.filter { it.company == company }
                    _hfSearchResults.value = filtered.ifEmpty {
                        filterReposLocally(hfRepository.popularMobileRepos, source, company, HfCatalogCategory.ALL)
                    }
                }.onFailure { err ->
                    _hfError.value = err.localizedMessage
                }
                _isHfLoading.value = false
            } else {
                _hfError.value = null
                _hfSearchResults.value = filterReposLocally(hfRepository.popularMobileRepos, source, company, category)
            }
        }
    }

    fun findOtherBuilds() {
        val query = _hfSelectedRepo.value.orEmpty().substringAfterLast('/').substringAfter(':')
            .removeSuffix("-GGUF").removeSuffix("-gguf")
        clearHfRepoFiles()
        _selectedLibraryCompany.value = AiCompany.ALL
        _selectedLibrarySource.value = ModelLibrarySource.HUGGING_FACE
        searchHuggingFace(query)
    }

    fun searchHuggingFace(query: String, limit: Int = 100) {
        ModelLinks.repo(query)?.let { loadHfRepoFiles(it); return }
        if (query.startsWith("https://") && query.substringBefore('?').endsWith(".gguf", true)) {
            downloadDirectUrlModel(query)
            return
        }
        catalogJob?.cancel()
        val source = _selectedLibrarySource.value
        val company = _selectedLibraryCompany.value
        catalogJob = viewModelScope.launch {
            if (query.isBlank()) {
                selectHuggingFaceCategory(_hfCategory.value)
                return@launch
            }
            _isHfLoading.value = true
            _hfError.value = null
            val res = hfRepository.searchModels(query = query, source = source, limit = limit.coerceIn(1, 500))
            res.onSuccess { list ->
                val filtered = if (company == AiCompany.ALL) list else list.filter { it.company == company }
                _hfSearchResults.value = filtered
                if (filtered.isEmpty()) {
                    _hfError.value = "В выбранной библиотеке (${source.label}) не найдено GGUF-моделей по запросу «$query»."
                }
            }.onFailure { err ->
                _hfError.value = err.localizedMessage
            }
            _isHfLoading.value = false
        }
    }

    fun loadHfRepoFiles(repoId: String) {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            _hfSelectedRepo.value = repoId
            _hfRepoFiles.value = emptyList()
            _isHfLoading.value = true
            _hfError.value = null
            val res = hfRepository.fetchRepoGgufFiles(repoId)
            res.onSuccess { files ->
                _hfRepoFiles.value = files.filter { ModelLinks.standalone(it.fileName) }.distinctBy { it.downloadUrl }
                if (_hfRepoFiles.value.isEmpty()) {
                    _hfError.value = "В репозитории $repoId нет одиночных GGUF. Составные модели и проекторы не поддерживаются."
                }
            }.onFailure { err ->
                _hfError.value = err.localizedMessage
                if (repoId == "Qwen/Qwen2.5-0.5B-Instruct-GGUF") {
                    val name = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
                    _hfRepoFiles.value = listOf(HfGgufFile(repoId, name, 0L, "Q4_K_M · ≈491 МБ",
                        "https://huggingface.co/$repoId/resolve/main/$name?download=true"))
                }
            }
            _isHfLoading.value = false
        }
    }

    fun clearHfRepoFiles() {
        catalogJob?.cancel()
        _isHfLoading.value = false
        _hfSelectedRepo.value = null
        _hfRepoFiles.value = emptyList()
        _hfError.value = null
    }

    fun downloadHfModel(file: HfGgufFile) {
        startModelDownload(
            url = file.downloadUrl,
            fileName = file.fileName,
            displayName = file.fileName.removeSuffix(".gguf").removeSuffix(".GGUF"),
            expectedSize = file.sizeBytes,
            quantization = file.quantization,
            repoId = file.repoId
        )
    }

    fun downloadDirectUrlModel(url: String, customName: String = "") {
        val cleanUrl = ModelLinks.normalize(url)
        if (!cleanUrl.startsWith("https://")) {
            viewModelScope.launch { _toastEvent.emit("Укажите корректную ссылку https:// на файл .gguf") }
            return
        }
        val inferredFile = cleanUrl.substringBefore("?").substringAfterLast('/').ifBlank {
            "custom_model_${System.currentTimeMillis()}.gguf"
        }
        val display = customName.trim().ifBlank { inferredFile.removeSuffix(".gguf").removeSuffix(".GGUF") }
        startModelDownload(
            url = cleanUrl,
            fileName = if (inferredFile.endsWith(".gguf", true)) inferredFile else "$inferredFile.gguf",
            displayName = display,
            expectedSize = 0L,
            quantization = hfRepository.detectQuantization(inferredFile),
            repoId = ""
        )
    }

    private fun startModelDownload(
        url: String,
        fileName: String,
        displayName: String,
        expectedSize: Long,
        quantization: String,
        repoId: String
    ) {
        if (downloadJobs.containsKey(url)) return
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
          try {
            _activeDownloads.update { it + (
                url to ModelDownloadProgress(url, fileName, 0L, expectedSize, 0f)
            ) }
            val result = hfRepository.downloadGgufToInternal(
                context = getApplication(),
                downloadUrl = url,
                fileName = fileName,
                expectedBytes = expectedSize
            ) { progress ->
                if (isActive) _activeDownloads.update { it + (url to progress) }
            }


            result.onSuccess { savedFile ->
                val hw = LocalLlmManager.getDeviceHardwareInfo(getApplication())
                val entity = LocalModelEntity(
                    id = "dl_${savedFile.name}",
                    name = displayName,
                    sourceType = "DOWNLOADED",
                    uriOrPath = savedFile.absolutePath,
                    fileSizeBytes = savedFile.length(),
                    quantization = quantization,
                    huggingFaceRepo = repoId,
                    downloadUrl = url,
                    contextSize = if (hw.isWeakPhone) 1024 else 2048,
                    threads = hw.optimalThreads,
                    maxTokens = if (hw.isWeakPhone) 256 else 512,
                    useMlock = false,
                    keepAliveInBackground = true,
                    speedProfile = if (hw.isWeakPhone) LocalSpeedProfile.LOW_END_FAST.name else LocalSpeedProfile.TURBO.name
                )
                localModelDao.upsertModel(entity)
                _toastEvent.emit("Скачано: ${entity.name}")
            }.onFailure { err ->
                if (_hfSelectedRepo.value == repoId) _hfError.value = err.localizedMessage
                _toastEvent.emit(err.localizedMessage ?: "Ошибка скачивания модели")
            }
          } finally {
            if (downloadJobs[url] === coroutineContext[Job]) {
                downloadJobs.remove(url)
                _activeDownloads.update { it - url }
            }
          }
        }
        downloadJobs[url] = job
        job.start()
    }

    fun cancelDownload(url: String) {
        downloadJobs[url]?.cancel()
        downloadJobs.remove(url)
        _activeDownloads.update { it - url }
    }

    fun setSpeedProfile(model: LocalModelEntity, profile: LocalSpeedProfile) {
        val updated = model.copy(speedProfile = profile.name)
        updateLocalModel(updated)
    }

    fun optimizeModelsForWeakPhone() {
        viewModelScope.launch {
            val hw = LocalLlmManager.getDeviceHardwareInfo(getApplication())
            val models = localModels.value
            if (models.isEmpty()) {
                _toastEvent.emit("Режим слабого телефона активен: ${hw.optimalThreads} потоков, n_ctx 1024")
                return@launch
            }
            val loadedId = LocalLlmManager.getLoadedModel()?.id
            var loadedUpdated: LocalModelEntity? = null
            models.forEach { m ->
                val opt = m.copy(
                    speedProfile = LocalSpeedProfile.LOW_END_FAST.name,
                    contextSize = 1024,
                    maxTokens = 192,
                    temperature = 0.50f,
                    threads = hw.optimalThreads,
                    useMlock = false
                )
                localModelDao.upsertModel(opt)
                if (opt.id == loadedId) {
                    loadedUpdated = opt
                }
            }
            if (loadedUpdated != null) {
                LocalLlmManager.loadModel(getApplication(), loadedUpdated!!, forceReload = true)
            }
            _toastEvent.emit("Ускорено для слабого телефона: ${hw.optimalThreads} потоков, n_ctx 1024, быстрый промпт")
        }
    }

    fun updateLocalModel(model: LocalModelEntity) {
        viewModelScope.launch {
            localModelDao.upsertModel(model)
            if (LocalLlmManager.isModelLoaded(model.id)) {
                LocalLlmManager.loadModel(getApplication(), model, forceReload = true)
            }
            _toastEvent.emit("Параметры модели «${model.name}» обновлены")
        }
    }

    fun deleteLocalModel(model: LocalModelEntity) {
        viewModelScope.launch {
            if (LocalLlmManager.isModelLoaded(model.id)) {
                LocalLlmManager.unloadModel(getApplication())
            }
            if (model.sourceType == "DOWNLOADED") {
                withContext(Dispatchers.IO) {
                    try {
                        File(model.uriOrPath).delete()
                    } catch (_: Exception) {}
                }
            }
            localModelDao.deleteModel(model)
            if (aiConfig.value.activeLocalModelId == model.id) {
                dataStore.saveActiveLocalModelId("")
            }
            _toastEvent.emit("Модель удалена")
        }
    }

    fun openLoadedModelChat(onReady: () -> Unit) {
        val model = LocalLlmManager.getLoadedModel() ?: return
        viewModelScope.launch {
            dataStore.selectLocal(model, true)
            aiConfig.first { it.provider == AiProvider.LOCAL_ON_DEVICE && it.activeLocalModelId == model.id }
            onReady()
        }
    }

    fun loadLocalModelInMemory(model: LocalModelEntity, activateProvider: Boolean = true) {
        viewModelScope.launch {
            val res = LocalLlmManager.loadModel(getApplication(), model)
            res.onSuccess {
                dataStore.selectLocal(model, activateProvider)
                _toastEvent.emit("Модель «${model.name}» запущена и удерживается в памяти!")
            }.onFailure { err ->
                _toastEvent.emit(err.localizedMessage ?: "Не удалось загрузить модель")
            }
        }
    }

    fun unloadLocalModel() {
        stopGeneration()
        viewModelScope.launch {
            dataStore.saveKeepLocalModelInMemory(false)
            LocalLlmManager.unloadModel(getApplication())
            _toastEvent.emit("Локальная модель выгружена из RAM")
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _agentStatusLabel.value = ""
        _streamingAssistantText.value = ""
        viewModelScope.launch {
            LocalLlmManager.stopGeneration()
        }
    }

    fun stopLocalGeneration() {
        stopGeneration()
    }

    // =========================================================================
    // Isolated On-Device Sandbox (Files, Shell & JavaScript)
    // =========================================================================

    fun getSandboxPath(): String = OmniSandboxEngine.getSandboxDir(getApplication()).absolutePath

    fun refreshSandboxFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            _sandboxFiles.value = OmniSandboxEngine.listFiles(getApplication())
        }
    }

    fun runSandboxShell(command: String) {
        if (command.isBlank()) return
        viewModelScope.launch {
            _sandboxIsRunning.value = true
            val res = OmniSandboxEngine.runShellCommand(getApplication(), command)
            _sandboxLastOutput.value = "$ $command\n${res.output}\n[exit ${res.exitCode}]"
            _sandboxIsRunning.value = false
            refreshSandboxFiles()
        }
    }

    fun runSandboxJs(code: String) {
        if (code.isBlank()) return
        viewModelScope.launch {
            _sandboxIsRunning.value = true
            val res = OmniSandboxEngine.runJavaScript(getApplication(), code)
            _sandboxLastOutput.value = "// JavaScript\n${res.output}"
            _sandboxIsRunning.value = false
        }
    }

    fun writeSandboxFile(name: String, content: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                OmniSandboxEngine.writeFile(getApplication(), name, content)
            }
            _sandboxLastOutput.value = res.output
            refreshSandboxFiles()
            _toastEvent.emit(res.output)
        }
    }

    suspend fun readSandboxFileText(name: String): String = withContext(Dispatchers.IO) {
        OmniSandboxEngine.readFile(getApplication(), name).output
    }

    fun deleteSandboxFile(name: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                OmniSandboxEngine.deleteFile(getApplication(), name)
            }
            refreshSandboxFiles()
            _toastEvent.emit(if (ok) "Файл «$name» удалён" else "Не удалось удалить файл")
        }
    }

    fun clearSandboxFiles() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val files = OmniSandboxEngine.listFiles(getApplication())
                files.forEach { OmniSandboxEngine.deleteFile(getApplication(), it.name) }
            }
            refreshSandboxFiles()
            _sandboxLastOutput.value = "Песочница очищена."
            _toastEvent.emit("Файлы песочницы очищены")
        }
    }

    fun benchmarkLocalModel() {
        viewModelScope.launch {
            val loaded = LocalLlmManager.getLoadedModel()
            if (loaded == null) {
                _toastEvent.emit("Сначала запустите локальную модель в память")
                return@launch
            }
            _toastEvent.emit("Запуск теста скорости (tok/s)...")
            val res = LocalLlmManager.runQuickBenchmark(getApplication())
            res.onSuccess { tps ->
                localModelDao.updateLastTps(loaded.id, tps)
                _toastEvent.emit(String.format("Скорость «%s»: %.1f ток/с", loaded.name, tps))
            }.onFailure { err ->
                _toastEvent.emit(err.localizedMessage ?: "Ошибка бенчмарка")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechManager.destroy()
        ttsManager.shutdown()
        // Notice: LocalLlmManager is intentionally NOT released in ViewModel.onCleared()
        // so the loaded local AI stays warm in RAM across screen rotations and app switches!
    }
}
