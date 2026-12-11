package com.example.gemini.data.agent.octomind

import android.app.Application
import android.content.Context
import com.example.gemini.data.agent.AgentChatBackend
import com.example.gemini.data.agent.ChatSessionStore
import com.example.gemini.domain.model.AgentKind
import com.example.gemini.domain.model.AiModel
import com.example.gemini.domain.model.ChatMessage
import com.example.gemini.domain.model.Conversation
import com.example.gemini.domain.model.MessageRole
import com.example.gemini.domain.model.TokenUsage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
private data class OctomindSnapshot(
    val conversations: List<Conversation> = emptyList(),
    val messages: Map<String, List<ChatMessage>> = emptyMap()
)

/** Whether Octomind can be used, shown by the settings card and the chat screen. */
enum class OctomindState(val label: String) {
    CHECKING("Checking…"),
    READY("Ready"),
    NOT_INSTALLED("Not installed"),
    DISABLED("Turned off on the server"),
    OFFLINE("Server offline"),
    ERROR("Error");

    val isBlocking get() = this == NOT_INSTALLED || this == DISABLED || this == OFFLINE
}

/**
 * Octomind chat backend. One turn is one `octomind run --name <session> --format jsonl` process on the bridge; this
 * class streams its events into the shared chat UI and keeps the app-side copy of conversations and messages in
 * SharedPreferences (the agent keeps its own sessions by name on the server).
 */
class OctomindChatBackend(
    private val application: Application,
    private val backendScope: CoroutineScope,
    private val store: ChatSessionStore,
    val prefs: OctomindPreferences,
    val client: OctomindBridgeClient = OctomindBridgeClient()
) : AgentChatBackend {

    override val kind = AgentKind.OCTOMIND

    private val chatsPrefs = application.applicationContext.getSharedPreferences("octomind_chats", Context.MODE_PRIVATE)

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()
    override val currentConversation: StateFlow<Conversation?> = store.currentConversation.asStateFlow()
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()
    private val _conversationError = MutableStateFlow<String?>(null)
    override val conversationError: StateFlow<String?> = _conversationError.asStateFlow()
    private val _isStreaming = MutableStateFlow(false)
    override val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()
    private val _isLoadingConversation = MutableStateFlow(false)
    override val isLoadingConversation: StateFlow<Boolean> = _isLoadingConversation.asStateFlow()

    val isCurrentChatActivelyRunning: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private val _state = MutableStateFlow(OctomindState.CHECKING)
    val state: StateFlow<OctomindState> = _state.asStateFlow()
    private val _status = MutableStateFlow<OctomindStatus?>(null)
    val status: StateFlow<OctomindStatus?> = _status.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AiModel>>(emptyList())
    val availableModels: StateFlow<List<AiModel>> = _availableModels.asStateFlow()
    private val _selectedModelId = MutableStateFlow(prefs.model.value)
    val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

    private val _cliJob = MutableStateFlow<OctomindCliJob?>(null)
    val cliJob: StateFlow<OctomindCliJob?> = _cliJob.asStateFlow()

    private val messagesByChat = HashMap<String, List<ChatMessage>>()
    private var turnJob: Job? = null
    private var newChatWorkspace: String = ""
    @Volatile private var streamChatId: String? = null

    init {
        load()
    }

    // ---------------------------------------------------------------- lifecycle

    /** Checks the bridge and loads the model list. */
    fun start() {
        backendScope.launch {
            refreshStatus()
            refreshModels()
        }
    }

    fun stop() {
        turnJob?.cancel()
        turnJob = null
        _isStreaming.value = false
        detach()
        _conversationError.value = null
    }

    /** Leaves the chat on screen when another agent's chat opens. */
    fun detach() {
        streamChatId = null
        _isStreaming.value = false
        _isLoadingConversation.value = false
        _messages.value = emptyList()
        store.messages.value = emptyList()
        store.currentConversation.value = null
    }

    override fun retryConnections() {
        backendScope.launch {
            refreshStatus()
            refreshModels()
        }
    }

    override fun onAppForegrounded() {
        backendScope.launch { refreshStatus() }
    }

    /** Bridge asked: installed, version, error, and whether the app can install it. */
    suspend fun refreshStatus() {
        client.status()
            .onSuccess { st ->
                _status.value = st
                _state.value = when {
                    st.installed -> OctomindState.READY
                    st.installable -> OctomindState.NOT_INSTALLED
                    else -> OctomindState.ERROR
                }
                if (st.installed && _availableModels.value.isEmpty()) refreshModels()
            }
            .onFailure { e ->
                _state.value = if (e is OctomindUnavailableException && e.disabled) OctomindState.DISABLED else OctomindState.OFFLINE
                _status.value = OctomindStatus(error = e.message)
            }
    }

    suspend fun refreshModels() {
        client.models()
            .onSuccess { list ->
                _availableModels.value = list.filter { it.id.isNotBlank() }.map { AiModel(id = it.id, displayName = it.display_name.ifBlank { it.id }) }
            }
            .onFailure { _availableModels.value = emptyList() }
    }

    /** Fire-and-forget refresh for the chat's model pill. */
    fun refreshModelsAsync() {
        backendScope.launch { refreshModels() }
    }

    fun selectModel(id: String) {
        val model = id.trim()
        _selectedModelId.value = model
        prefs.setModel(model)
        store.currentConversation.value?.let { conv ->
            upsert(conv.copy(modelId = model, updatedAt = System.currentTimeMillis()))
        }
    }

    /** Starts installing ("install") or updating ("update") Octomind on the server. */
    fun startCliJob(action: String) {
        backendScope.launch {
            client.startCliJob(action)
                .onSuccess { _cliJob.value = it }
                .onFailure { _cliJob.value = OctomindCliJob(kind = action, running = false, exit_code = 1, log = it.message.orEmpty()) }
        }
    }

    suspend fun refreshCliJob() {
        client.cliJob().onSuccess { job ->
            if (job != null) {
                _cliJob.value = job
                if (!job.running && (job.exit_code ?: 1) == 0) refreshStatus()
            }
        }
    }

    // ---------------------------------------------------------------- chats

    override fun startNewChat() {
        val conv = Conversation(
            agent = AgentKind.OCTOMIND,
            modelId = _selectedModelId.value,
            workspaceUri = newChatWorkspace
        )
        newChatWorkspace = ""
        upsert(conv)
        attach(conv, emptyList())
    }

    /** Keeps the workspace chosen in the IDE for the next new chat. */
    fun setWorkspaceOfNewChat(path: String) {
        newChatWorkspace = path
    }

    override fun selectConversation(id: String) {
        val conv = _conversations.value.firstOrNull { it.id == id } ?: return
        _isLoadingConversation.value = true
        attach(conv, messagesByChat[id].orEmpty())
        _isLoadingConversation.value = false
    }

    private fun attach(conv: Conversation, messages: List<ChatMessage>) {
        _conversationError.value = null
        store.currentConversation.value = conv
        _messages.value = messages
        store.messages.value = messages
    }

    private fun upsert(conv: Conversation) {
        val next = (_conversations.value.filterNot { it.id == conv.id } + conv).sortedByDescending { it.updatedAt }
        _conversations.value = next
        persist(next)
    }

    override fun sendMessage(content: String) {
        val conv = store.currentConversation.value
        if (conv == null) {
            startNewChat()
        }
        val current = store.currentConversation.value ?: return
        if (turnJob?.isActive == true) return
        _conversationError.value = null

        val userMsg = ChatMessage(conversationId = current.id, role = MessageRole.USER, content = content)
        val assistant = ChatMessage(
            conversationId = current.id,
            role = MessageRole.ASSISTANT,
            content = "",
            isStreaming = true,
            modelId = current.modelId.ifBlank { _selectedModelId.value }
        )
        val history = messagesByChat[current.id].orEmpty() + userMsg + assistant
        messagesByChat[current.id] = history
        _messages.value = history
        store.messages.value = history
        upsert(current.copy(updatedAt = System.currentTimeMillis(), isRunning = true))

        val chatId = current.id
        val session = current.sessionId
        val model = current.modelId.ifBlank { _selectedModelId.value }
        val workspace = current.workspaceUri.removePrefix("file://")
        streamChatId = chatId
        _isStreaming.value = true

        turnJob = backendScope.launch(Dispatchers.IO) {
            var text = StringBuilder()
            var usage: TokenUsage? = null
            var failed: String? = null
            try {
                client.chat(session, content, model, workspace).collect { ev ->
                    if (!isActive) return@collect
                    when (ev.type) {
                        "assistant" -> {
                            if (ev.content.isNotBlank()) {
                                if (text.isNotEmpty() && !text.endsWith("\n")) text.append('\n')
                                text.append(ev.content)
                                replaceAssistant(chatId, text.toString(), isStreaming = true, null)
                            }
                        }
                        "cost" -> usage = TokenUsage(
                            promptTokens = ev.inputTokens ?: 0,
                            outputTokens = ev.outputTokens ?: 0,
                            totalTokens = (ev.inputTokens ?: 0) + (ev.outputTokens ?: 0),
                            costUsd = ev.costUsd,
                            model = model.ifBlank { null }
                        )
                        "error" -> failed = ev.error ?: "Octomind failed"
                        "done" -> if (ev.exitCode != null && ev.exitCode != 0 && failed == null) {
                            failed = ev.error ?: "Octomind exited with code ${ev.exitCode}"
                        }
                    }
                }
            } catch (e: Exception) {
                failed = e.message ?: "Could not reach Octomind"
            } finally {
                finishTurn(chatId, text.toString(), usage, failed)
            }
        }
    }

    /** Applies the streamed text to the assistant message of [chatId] without touching other chats. */
    private fun replaceAssistant(chatId: String, text: String, isStreaming: Boolean, usage: TokenUsage?) {
        if (streamChatId != chatId) return
        val updated = messagesByChat[chatId].orEmpty().map { msg ->
            if (msg.role == MessageRole.ASSISTANT && msg.isStreaming || (msg.role == MessageRole.ASSISTANT && usage != null && msg.content.isEmpty())) {
                msg.copy(content = text, isStreaming = isStreaming, tokenUsage = usage ?: msg.tokenUsage)
            } else msg
        }
        messagesByChat[chatId] = updated
        _messages.value = updated
        store.messages.value = updated
    }

    private fun finishTurn(chatId: String, text: String, usage: TokenUsage?, failed: String?) {
        if (failed != null) {
            _conversationError.value = failed
            val updated = messagesByChat[chatId].orEmpty().filterNot { it.role == MessageRole.ASSISTANT && it.content.isBlank() }
            messagesByChat[chatId] = updated
            _messages.value = updated
            store.messages.value = updated
        } else {
            replaceAssistant(chatId, text, isStreaming = false, usage = usage)
        }
        _isStreaming.value = false
        streamChatId = null
        _conversations.value.firstOrNull { it.id == chatId }?.let { conv ->
            upsert(conv.copy(updatedAt = System.currentTimeMillis(), isRunning = false))
        }
        persist()
    }

    override fun stopStreaming() {
        turnJob?.cancel()
        turnJob = null
        streamChatId?.let { id ->
            backendScope.launch { runCatching { client.stop(_conversations.value.firstOrNull { it.id == id }?.sessionId.orEmpty()) } }
        }
        _isStreaming.value = false
        _conversations.value.firstOrNull { it.id == streamChatId }?.let { upsert(it.copy(isRunning = false)) }
    }

    override fun deleteConversation(id: String) {
        turnJob?.takeIf { streamChatId == id }?.cancel()
        messagesByChat.remove(id)
        val next = _conversations.value.filterNot { it.id == id }
        _conversations.value = next
        persist(next)
        if (store.currentConversation.value?.id == id) detach()
    }

    override fun forkConversation(id: String) {
        val src = _conversations.value.firstOrNull { it.id == id } ?: return
        val fork = src.copy(id = java.util.UUID.randomUUID().toString(), sessionId = java.util.UUID.randomUUID().toString(),
            title = src.title, createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis(), isRunning = false)
        messagesByChat[fork.id] = messagesByChat[id].orEmpty().map { it.copy(conversationId = fork.id) }
        upsert(fork)
        attach(fork, messagesByChat[fork.id].orEmpty())
    }

    fun renameConversation(id: String, title: String) {
        _conversations.value.firstOrNull { it.id == id }?.let { upsert(it.copy(title = title, updatedAt = System.currentTimeMillis())) }
    }

    fun setArchived(id: String, archived: Boolean) {
        _conversations.value.firstOrNull { it.id == id }?.let { upsert(it.copy(archived = archived)) }
    }

    /** Messages of a chat the screen is not showing (sidebar export, memory sync). */
    suspend fun loadMessages(conversationId: String): List<ChatMessage> = messagesByChat[conversationId].orEmpty()

    /** True while a turn of the chat on screen is running. */
    suspend fun waitForIdle() {
        while (_isStreaming.value) {
            kotlinx.coroutines.delay(100)
        }
    }

    // ---------------------------------------------------------------- storage

    private fun load() {
        val raw = chatsPrefs.getString(KEY_CHATS, "").orEmpty()
        if (raw.isBlank()) return
        runCatching { OctomindJson.decodeFromString<OctomindSnapshot>(raw) }
            .onSuccess { snap ->
                _conversations.value = snap.conversations
                messagesByChat.putAll(snap.messages)
            }
    }

    private fun persist(convs: List<Conversation> = _conversations.value) {
        runCatching {
            chatsPrefs.edit().putString(KEY_CHATS, OctomindJson.encodeToString(OctomindSnapshot(convs, messagesByChat))).apply()
        }
    }

    companion object {
        private const val KEY_CHATS = "chats"
    }
}
