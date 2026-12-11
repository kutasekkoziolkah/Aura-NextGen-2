package com.example.gemini.ui.chat

import com.example.gemini.ui.components.ChatToast
import com.example.gemini.ui.components.ChatToastType
import com.example.gemini.ui.components.AppToastHelper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.gemini.data.preferences.AuthPreferences
import com.example.gemini.data.remote.AntigravityBridgeUiState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.collectAsState
import com.example.gemini.data.daemon.FileNode
import com.example.gemini.data.daemon.IdeApiClient
import com.example.gemini.data.daemon.ProjectItem
import com.example.gemini.data.daemon.TermuxDaemonManager
import com.example.gemini.domain.model.AiModel
import com.example.gemini.domain.model.ChatMessage
import com.example.gemini.domain.model.MessageRole
import com.example.gemini.domain.model.ToolType
import com.example.gemini.theme.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.gemini.ui.components.ActiveContextSummaryCard
import com.example.gemini.ui.components.AttachmentSelectorBottomSheet
import com.example.gemini.ui.components.ChatInputBar
import com.example.gemini.ui.components.ChatTelemetryDialog
import com.example.gemini.ui.components.LiveSummarizingCard
import com.example.gemini.ui.components.MessageBubble
import com.example.gemini.ui.components.RawPayloadDialog
import com.example.gemini.ui.components.TerminalInspectorDialog
import com.example.gemini.ui.components.LocalTerminalDialog
import com.example.gemini.ui.components.LocalTerminalContent
import com.example.gemini.ui.settings.LocalToolsInstallDialog
import com.example.gemini.data.local.LocalEnvironmentManager
import com.example.gemini.ui.drawer.ChatHistoryDrawer
import com.example.gemini.ui.models.ModelSelectorBottomSheet
import com.example.gemini.ui.models.ThinkingSelectorBottomSheet
import com.example.gemini.ui.settings.SettingsDialog
import com.example.gemini.ui.components.MarkdownBlock
import com.example.gemini.ui.components.MarkdownBlockView
import com.example.gemini.ui.components.parseMarkdownBlocks
import com.example.gemini.ui.components.UserMessageBubble
import com.example.gemini.ui.components.AssistantMessageFooter
import com.example.gemini.ui.components.ThinkingAccordion
import com.example.gemini.ui.components.ConnectionStatusBadge
import com.example.gemini.ui.components.FileLinkHandler
import com.example.gemini.ui.components.LocalFileLinkHandler
import com.example.gemini.ui.components.FileDetailsDialog
import com.example.gemini.ui.components.MarkdownDocViewerModal
import com.example.gemini.ui.components.SharedChatViewerModal
import com.example.gemini.ui.components.SharedChatLoadingDialog
import com.example.gemini.ui.components.ProjectPickerDialog
import com.example.gemini.ui.components.ToolCallExpansionCache
import com.example.gemini.ui.components.CodeBlockExpansionCache
import com.example.gemini.ui.bubble.FloatingChatActivity
import android.app.Activity
import com.example.gemini.ui.drawer.ArtifactsDrawerContent
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.interaction.MutableInteractionSource
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import com.example.gemini.ui.cloud.cloudProjectsSection

enum class ScrollDirection { UP, DOWN }



@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = viewModel(),
    isInFloatingWindow: Boolean = false,
    onOpenFullScreen: () -> Unit = {},
    onMinimizeWindow: () -> Unit = {},
    onNavigateToIde: () -> Unit = {},
    onNavigateToTerminal: () -> Unit = {},
    onNavigateToBrowser: () -> Unit = {},
    // null where that screen doesn't exist (the floating chat window): its header icon is then hidden
    onNavigateToNotes: (() -> Unit)? = null,
    onNavigateToFiles: (() -> Unit)? = null,
    isScreenVisible: Boolean = true
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var showArtifactsDrawer by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onAppForegrounded()
                    com.example.gemini.data.permissions.AuraPermissionGate.onActivityResumed(context)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val conversations by viewModel.conversations.collectAsState()
    val jarvisConversations by viewModel.jarvisConversations.collectAsState()
    val jarvisEnabled by com.example.gemini.data.jarvis.JarvisPreferences.enabled.state.collectAsState()
    val currentConv by viewModel.currentConversation.collectAsState()
    val newChatAgent by viewModel.newChatAgent.collectAsState()
    val isClaudeChat = currentConv?.agent == com.example.gemini.domain.model.AgentKind.CLAUDE
    val isOpenCodeChat = currentConv?.agent == com.example.gemini.domain.model.AgentKind.OPENCODE
    val isCodexChat = currentConv?.agent == com.example.gemini.domain.model.AgentKind.CODEX
    val isOctomindChat = currentConv?.agent == com.example.gemini.domain.model.AgentKind.OCTOMIND
    val isApiKeyChat = currentConv?.agent == com.example.gemini.domain.model.AgentKind.API_KEY
    /** The chat on screen is Antigravity's (its hub, bridge banners and sign-in apply). */
    val isAgyChat = !isClaudeChat && !isOpenCodeChat && !isCodexChat && !isOctomindChat && !isApiKeyChat
    val openCodeBackend = viewModel.openCodeBackend
    val openCodePending by openCodeBackend.pendingPermissions.collectAsState()
    val openCodeState by openCodeBackend.state.collectAsState()
    val openCodeStatus by openCodeBackend.status.collectAsState()
    val openCodeModelsError by openCodeBackend.modelsError.collectAsState()
    val openCodeConnected by openCodeBackend.connectedProviders.collectAsState()
    val openCodeModelCount = openCodeBackend.availableModels.collectAsState().value.size
    var openOpenCodeSettings by remember { mutableStateOf(false) }
    // the OpenCode page Settings opens on (Server & install for the Install button, Providers from the model picker)
    var openCodeSettingsPage by remember { mutableStateOf<com.example.gemini.ui.opencode.OpenCodeSettingsPage?>(null) }
    LaunchedEffect(Unit) {
        openCodeBackend.toasts.collect {
            com.example.gemini.ui.components.AppToastHelper.showToast(it, com.example.gemini.ui.components.ChatToastType.INFO)
        }
    }
    val codexBackend = viewModel.codexBackend
    val codexPending by codexBackend.pendingApprovals.collectAsState()
    val codexState by codexBackend.state.collectAsState()
    val octomindState by viewModel.octomindBackend.state.collectAsState()
    val codexStatus by codexBackend.status.collectAsState()
    val codexAccount by codexBackend.account.collectAsState()
    val codexModelsError by codexBackend.modelsError.collectAsState()
    val codexLimits by codexBackend.rateLimits.collectAsState()
    var openCodexSettings by remember { mutableStateOf(false) }
    // the Codex page Settings opens on (Server & install for the Install button, Account for Sign in, MCP for /mcp)
    var codexSettingsPage by remember { mutableStateOf<com.example.gemini.ui.codex.CodexSettingsPage?>(null) }
    var openOctomindSettings by remember { mutableStateOf(false) }
    val directApiBackend = viewModel.directApiBackend
    val directApiConfigured by directApiBackend.prefs.configuredProviderIds.collectAsState()
    val directApiProviders by directApiBackend.prefs.providers.collectAsState()
    val directApiModelCount = directApiBackend.availableModels.collectAsState().value.size
    var openApiKeySettings by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        codexBackend.toasts.collect {
            com.example.gemini.ui.components.AppToastHelper.showToast(it, com.example.gemini.ui.components.ChatToastType.INFO)
        }
    }
    // a fresh Jarvis text chat has the agent picker too; switching starts it again with that agent, still a Jarvis chat
    val jarvisManagers by com.example.gemini.data.jarvis.JarvisManagers.managers.collectAsState()
    val isJarvisTextChat = currentConv?.id?.let { it in jarvisManagers.keys } == true
    val isFreshNewChat = currentConv == null || currentConv?.title == "New Chat"
    val pickAgent: (com.example.gemini.domain.model.AgentKind) -> Unit = { agent ->
        val id = currentConv?.id
        if (isJarvisTextChat && id != null) com.example.gemini.data.jarvis.JarvisController.switchTextChatAgent(id, agent)
        else viewModel.setNewChatAgent(agent)
    }
    val claudeBackend = viewModel.claudeBackend
    val claudePending by claudeBackend.pendingPermissions.collectAsState()
    val claudeStatus by viewModel.claudeAccount.status.collectAsState()
    val claudeSlashCommands by claudeBackend.slashCommands.collectAsState()
    var showClaudeLogin by remember { mutableStateOf(false) }
    var claudeSettingsPage by remember { mutableStateOf<com.example.gemini.ui.claude.ClaudeSettingsPage?>(null) }
    var restoreCodeOnEdit by remember { mutableStateOf(false) }
    val claudeSettingsDeps = remember(viewModel) {
        com.example.gemini.ui.claude.ClaudeSettingsDeps(viewModel.claudeAccount, viewModel.claudeConfig, viewModel.claudeBackend, viewModel.claudePrefs)
    }
    LaunchedEffect(Unit) {
        viewModel.claudeAccount.messages.collect {
            com.example.gemini.ui.components.AppToastHelper.showToast(it, com.example.gemini.ui.components.ChatToastType.INFO)
        }
    }
    val messages by viewModel.messages.collectAsState()
    val artifacts by viewModel.artifacts.collectAsState()
    val selectedModelId by viewModel.selectedModelId.collectAsState()
    val availableModels by viewModel.availableModels.collectAsState()
    val enabledModels by viewModel.enabledModels.collectAsState()
    val enabledModelIds by viewModel.enabledModelIds.collectAsState()
    val isRefreshingModels by viewModel.isRefreshingModels.collectAsState()
    val quotas by viewModel.quotas.collectAsState()
    val userEmail by viewModel.userEmail.collectAsState()
    val projectId by viewModel.projectId.collectAsState()
    val tier by viewModel.tier.collectAsState()
    val summarizingModelName by viewModel.summarizingModelName.collectAsState()
    val pendingQueuedUserMessage by viewModel.pendingQueuedUserMessage.collectAsState()
    val contextWindowLimit by viewModel.contextWindowLimit.collectAsState()

    val summaryModelIdPref by viewModel.summaryModelIdPref.collectAsState()
    val sharedConversationPreview by viewModel.sharedConversationPreview.collectAsState()
    val isSharedConversationLoading by viewModel.isSharedConversationLoading.collectAsState()
    val incomingMarkdownPreview by viewModel.incomingMarkdownPreview.collectAsState()
    val isDevModeEnabled by viewModel.isDevModeEnabled.collectAsState()
    val chatFontScale by viewModel.chatFontScale.collectAsState(initial = 1.0f)
    val claudeCompacting by claudeBackend.isCompacting.collectAsState()
    val bridgeStatusMessage by viewModel.bridgeStatusMessage.collectAsState()
    val isServerOnline by viewModel.isServerOnline.collectAsState()
    val isReconnecting by viewModel.isReconnecting.collectAsState()
    val isBridgeOnline by viewModel.isBridgeOnline.collectAsState()
    val bridgeUiState by viewModel.bridgeUiState.collectAsState()
    val connectionState by viewModel.connectionState.collectAsState()
    val conversationError by viewModel.conversationError.collectAsState()
    val activeInstances by viewModel.activeInstances.collectAsState()
    val isActivelyRunning by viewModel.isCurrentChatActivelyRunning.collectAsState()
    val isBackgroundActive by viewModel.isCurrentChatBackgroundActive.collectAsState()
    val queuedMessages by viewModel.queuedMessages.collectAsState()
    val quotaSummary by viewModel.quotaSummary.collectAsState()
    val preferredModelName by viewModel.preferredModelName.collectAsState()
    val isLocalToolsEnabled by viewModel.isLocalToolsEnabled.collectAsState(initial = false)
    val isLocalToolsInstalled by viewModel.isLocalToolsInstalled.collectAsState(initial = false)
    val useSshTerminal by viewModel.useSshTerminal.collectAsState(initial = false)
    val sshHost by viewModel.termuxSshHost.collectAsState(initial = "127.0.0.1")
    val sshPort by viewModel.termuxSshPort.collectAsState(initial = 8022)
    val sshUser by viewModel.termuxSshUser.collectAsState(initial = "root")
    val sshPass by viewModel.termuxSshPass.collectAsState(initial = "root")
    val themeMode by viewModel.themeMode.collectAsState(initial = viewModel.authPreferences.getThemeModeSync())
    // the floating theme picker opened from the sidebar's palette button
    var showThemePanel by remember { mutableStateOf(false) }
    val agyHubUrl by viewModel.agyHubUrl.collectAsState(initial = AuthPreferences.currentHubUrl)
    val agyBridgeHttpUrl by viewModel.agyBridgeHttpUrl.collectAsState(initial = AuthPreferences.currentBridgeHttpUrl)
    val terminalFontSize by viewModel.terminalFontSize.collectAsState(initial = 14)
    val terminalCursorStyle by viewModel.terminalCursorStyle.collectAsState(initial = "BAR")
    val terminalBufferSize by viewModel.terminalBufferSize.collectAsState(initial = 20000)
    val terminalTheme by viewModel.terminalTheme.collectAsState(initial = "DEFAULT")
    val commandAutoExecutionPolicy by viewModel.commandAutoExecutionPolicy.collectAsState(initial = "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER")
    val commandSandboxEnabled by viewModel.commandSandboxEnabled.collectAsState(initial = false)
    val requireApprovalForFileEdits by viewModel.requireApprovalForFileEdits.collectAsState(initial = false)
    val defaultApprovalScope by viewModel.defaultApprovalScope.collectAsState(initial = "PERMISSION_SCOPE_ONCE")
    val globalSecuritySettings by viewModel.globalSecuritySettings.collectAsState()
    val globalSettingsError by viewModel.globalSettingsError.collectAsState()
    val isGlobalSettingsLoading by viewModel.isGlobalSettingsLoading.collectAsState()
    val projectsList by viewModel.projectsList.collectAsState()
    val isProjectsLoading by viewModel.isProjectsLoading.collectAsState()
    val groupChatsByWorkspace by viewModel.groupChatsByWorkspace.collectAsState()
    val showArchivedChats by viewModel.showArchivedChats.collectAsState()
    val floatingSwitcherOrientation by viewModel.floatingSwitcherOrientation.collectAsState()
    val floatingSwitcherItems by viewModel.floatingSwitcherItems.collectAsState()
    val chatHeaderItems by viewModel.chatHeaderItems.collectAsState()
    val floatingSwitcherAutoCollapseSec by viewModel.floatingSwitcherAutoCollapseSec.collectAsState()
    val isFloatingDiagnosticsEnabled by viewModel.isFloatingDiagnosticsEnabled.collectAsState()
    val isNetworkInspectorEnabled by viewModel.isNetworkInspectorEnabled.collectAsState()
    val isFloatingNetworkInspectorEnabled by viewModel.isFloatingNetworkInspectorEnabled.collectAsState()
    var showNetworkInspectorDialog by remember { mutableStateOf(false) }
    val isTranscribingAudio by viewModel.isTranscribingAudio.collectAsState()
    val pendingLoginUrl by viewModel.pendingLoginUrl.collectAsState()
    val agyLoginIssue by viewModel.agyLoginIssue.collectAsState()
    val hubStatus by viewModel.hubStatus.collectAsState()
    val systemConnectionState by viewModel.systemConnectionState.collectAsState()
    var auraHomeVoice by rememberSaveable { mutableStateOf(false) }
    var isBridgeBannerDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(bridgeUiState) {
        if (bridgeUiState is AntigravityBridgeUiState.Connected) {
            isBridgeBannerDismissed = false
        }
    }

    val requestCloseDrawer by com.example.gemini.data.live.ChatContextBridge.requestCloseDrawer.collectAsState()
    LaunchedEffect(requestCloseDrawer) {
        if (requestCloseDrawer) {
            if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open) {
                drawerState.close()
            }
            com.example.gemini.data.live.ChatContextBridge.requestCloseDrawer.value = false
        }
    }
    // The clean Aura UI is permanent across all conversations.
    val isAuraHome = !isInFloatingWindow
    val auraAutoSend by com.example.gemini.data.jarvis.JarvisPreferences.autoSend.state.collectAsState()
    val isNetworkConnected by viewModel.isNetworkConnectedState.collectAsState()
    val isAnyGenerationOrTaskActive by viewModel.isAnyGenerationOrTaskActive.collectAsState()
    val screenAwakeReasons by viewModel.screenAwakeReasons.collectAsState()
    var screenAwakeInfoOpen by remember { mutableStateOf(false) }

    val isAppDark = com.example.gemini.theme.isAppInDarkTheme()
    val view = androidx.compose.ui.platform.LocalView.current
    var showCustomizeScreen by rememberSaveable { mutableStateOf(false) }
    var showImagesGalleryScreen by rememberSaveable { mutableStateOf(false) }
    val isDrawerOpen = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open

    DisposableEffect(isAuraHome, isAppDark, showCustomizeScreen, showImagesGalleryScreen) {
        val window = (context as? Activity)?.window
        if (window != null && !view.isInEditMode) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = true
            insetsController.isAppearanceLightNavigationBars = true
        }
        onDispose {}
    }

    DisposableEffect(isAnyGenerationOrTaskActive) {
        val window = (context as? Activity)?.window
        if (isAnyGenerationOrTaskActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            viewModel.onDrawerOpened()
        }
    }

    var showModelSelector by remember { mutableStateOf(false) }
    var showThinkingSelector by remember { mutableStateOf(false) }
    var showTerminalInspector by remember { mutableStateOf(false) }
    var showLocalTerminalDialog by rememberSaveable { mutableStateOf(false) }
    var showLocalToolsInstallDialog by remember { mutableStateOf(false) }
    var showLocalServerOutputDialog by remember { mutableStateOf(false) }
    val serverStatus by com.example.gemini.data.local.LocalServerManager.status.collectAsState()
    val isLocalRunning = serverStatus is com.example.gemini.data.local.LocalServerStatus.Running
    val isLocalStarting = serverStatus is com.example.gemini.data.local.LocalServerStatus.Starting
    val isLocalStopped = serverStatus is com.example.gemini.data.local.LocalServerStatus.Stopped
    val isLocalError = serverStatus is com.example.gemini.data.local.LocalServerStatus.Error
    var showRawPayloadDialog by remember { mutableStateOf<String?>(null) }
    var showChatTelemetryDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    // an error card's "Reconnect in Settings" (an OpenCode account the provider rejected)
    LaunchedEffect(Unit) {
        com.example.gemini.ui.opencode.OpenCodeUiEvents.openProviders.collect {
            openCodeSettingsPage = com.example.gemini.ui.opencode.OpenCodeSettingsPage.PROVIDERS
            showSettingsDialog = true
        }
    }
    LaunchedEffect(Unit) {
        com.example.gemini.ui.apikey.DirectApiUiEvents.openSettings.collect {
            openApiKeySettings = true
            showSettingsDialog = true
        }
    }
    var showAttachmentSelector by remember { mutableStateOf(false) }
    var showAttachFromFiles by remember { mutableStateOf(false) }
    var showProjectPickerDialog by remember { mutableStateOf(false) }
    var showGitCloneDialog by remember { mutableStateOf(false) }
    var showWorkspaceFolderBrowserDialog by remember { mutableStateOf(false) }
    var showStopConfirmDialog by remember { mutableStateOf(false) }
    var isInitialGracePeriod by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val startedAt = System.currentTimeMillis()
        while (isInitialGracePeriod) {
            val elapsed = System.currentTimeMillis() - startedAt
            val serverBusy = com.example.gemini.data.local.LocalServerManager.status.value is com.example.gemini.data.local.LocalServerStatus.Starting ||
                com.example.gemini.data.local.LocalServerManager.status.value is com.example.gemini.data.local.LocalServerStatus.Stopping
            if (elapsed >= 12_000L || (!serverBusy && elapsed >= 6_000L && systemConnectionState.status != com.example.gemini.data.remote.SystemStatus.OFFLINE)) {
                isInitialGracePeriod = false
                break
            }
            kotlinx.coroutines.delay(400L)
        }
    }

    LaunchedEffect(showSettingsDialog) {
        if (showSettingsDialog) {
            viewModel.loadSecurityAndProjectSettings()
        }
    }

    // Jarvis (voice or its panel) asked to show a settings page
    var requestedSettingsSection by remember { mutableStateOf<com.example.gemini.ui.settings.SettingsSection?>(null) }
    val jarvisSettingsRequest by com.example.gemini.data.jarvis.JarvisController.settingsRequest.collectAsState()
    LaunchedEffect(jarvisSettingsRequest) {
        val name = jarvisSettingsRequest ?: return@LaunchedEffect
        requestedSettingsSection = runCatching { com.example.gemini.ui.settings.SettingsSection.valueOf(name) }.getOrNull()
        showSettingsDialog = true
        com.example.gemini.data.jarvis.JarvisController.consumeSettingsRequest()
    }

    // Antigravity cloud agents (Remote Agents): cloud projects, through the hub
    LaunchedEffect(Unit) { com.example.gemini.data.agent.agy.AgyCloud.init(context) }
    val cloudProjects by com.example.gemini.data.agent.agy.AgyCloud.projects.collectAsState()
    // off by default (Settings → Antigravity → Cloud agents): then nothing cloud is asked for or shown
    val cloudEnabled by com.example.gemini.data.agent.agy.AgyCloud.enabled.collectAsState()
    LaunchedEffect(systemConnectionState.canSend, cloudEnabled) {
        if (systemConnectionState.canSend && cloudEnabled) com.example.gemini.data.agent.agy.AgyCloud.refreshProjects()
    }
    var showCloudProjects by remember { mutableStateOf(false) }
    var showCloudCreate by remember { mutableStateOf(false) }
    var showCloudPreview by remember { mutableStateOf(false) }
    /** The in-app preview on screen: (cloud chat, port). */
    var cloudPreviewInApp by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var showCloudRunCommand by remember { mutableStateOf(false) }

    // Antigravity voice call (a live spoken call with the agent about the chat on screen)
    val voiceCall by com.example.gemini.data.voice.AgyVoiceCall.state.collectAsState()
    val agyPickedModel by viewModel.agyBackend.selectedModelId.collectAsState()
    val beginVoiceCall: () -> Unit = {
        val title = currentConv?.title?.takeIf { it.isNotBlank() && it != "New Chat" } ?: "Voice chat"
        com.example.gemini.data.voice.AgyVoiceCall.start(context, title) { viewModel.agyBackend.prepareVoiceCall() }
    }
    val voiceCallPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginVoiceCall()
        else com.example.gemini.ui.components.AppToastHelper.showToast(
            "Voice calls need microphone access.", com.example.gemini.ui.components.ChatToastType.ERROR
        )
    }
    val callWithMicPermission: () -> Unit = {
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) beginVoiceCall()
        else voiceCallPermission.launch(android.Manifest.permission.RECORD_AUDIO)
    }

    // before the first call: pick a voice (swipe through them and hear each one)
    var showVoicePicker by remember { mutableStateOf(false) }
    val onStartVoiceCall: () -> Unit = {
        com.example.gemini.data.voice.AgyVoicePreferences.init(context)
        when {
            voiceCall.active -> com.example.gemini.data.voice.AgyVoiceCall.setMinimized(false)
            !systemConnectionState.canSend -> com.example.gemini.ui.components.AppToastHelper.showToast(
                "Start the server to call Antigravity.", com.example.gemini.ui.components.ChatToastType.ERROR
            )
            // agy refuses voice calls for cloud chats (its /voice/ws answers 404 for them)
            currentConv?.cloudProjectId != null -> com.example.gemini.ui.components.AppToastHelper.showToast(
                com.example.gemini.data.voice.AgyVoiceCall.CLOUD_CHAT_NO_VOICE, com.example.gemini.ui.components.ChatToastType.INFO
            )
            !com.example.gemini.data.voice.AgyVoicePreferences.picked.value -> showVoicePicker = true
            else -> callWithMicPermission()
        }
    }
    if (showVoicePicker) {
        com.example.gemini.ui.voice.AgyVoicePickerDialog(
            initialVoice = com.example.gemini.data.voice.AgyVoicePreferences.voice.value,
            actionLabel = { "Call with $it" },
            onChoose = { name ->
                com.example.gemini.data.voice.AgyVoicePreferences.setVoice(name)
                com.example.gemini.data.voice.AgyVoicePreferences.setPicked()
                showVoicePicker = false
                callWithMicPermission()
            },
            onDismiss = { showVoicePicker = false }
        )
    }
    // the voice agent moved the call to another chat (it started a new one): show that chat
    LaunchedEffect(Unit) {
        com.example.gemini.data.voice.AgyVoiceCall.conversationMoved.collect { id -> viewModel.selectConversation(id) }
    }
    // the model picked for the chat changed during the call: the agent plans with it from now on
    LaunchedEffect(agyPickedModel, voiceCall.inCall) {
        if (voiceCall.inCall) com.example.gemini.data.voice.AgyVoiceCall.setPlanModel(viewModel.agyBackend.planModelNumber())
    }

    val auraJarvisMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            com.example.gemini.data.live.AuraLiveVoiceManager.handleActionTap(context)
        } else {
            com.example.gemini.ui.components.AppToastHelper.showToast(
                "Aura voice needs microphone access.", com.example.gemini.ui.components.ChatToastType.ERROR
            )
        }
    }
    val onActionTapAuraJarvis: () -> Unit = {
        val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            auraJarvisMicPermission.launch(android.Manifest.permission.RECORD_AUDIO)
        } else {
            com.example.gemini.data.live.AuraLiveVoiceManager.handleActionTap(context)
        }
    }
    val onActionDoubleTapAuraJarvis: () -> Unit = {
        com.example.gemini.data.live.AuraLiveVoiceManager.handleActionDoubleTap(context)
    }
    val startAuraJarvis = onActionTapAuraJarvis

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            val projectionManager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as? android.media.projection.MediaProjectionManager
            if (projectionManager != null) {
                try {
                    val projection = projectionManager.getMediaProjection(result.resultCode, result.data!!)
                    if (projection != null) {
                        val metrics = context.resources.displayMetrics
                        if (!com.example.gemini.data.live.AuraLiveVoiceManager.isLive()) {
                            com.example.gemini.data.live.AuraLiveVoiceManager.startSession(context)
                        }
                        val started = com.example.gemini.data.vision.ScreenCaptureManager.getInstance().startCapture(projection, metrics) { jpeg ->
                            com.example.gemini.data.live.AuraLiveVoiceManager.sendScreenFrame(jpeg)
                        }
                        if (started) {
                            Toast.makeText(context, "Screen sharing live. Jarvis is viewing your screen.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Could not start screen sharing", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Could not obtain screen projection", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Screen share error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    DisposableEffect(viewModel) {
        com.example.gemini.data.live.ChatContextBridge.attach(viewModel)
        com.example.gemini.data.live.AuraLiveVoiceManager.requestScreenShareCallback = {
            val pm = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as? android.media.projection.MediaProjectionManager
            pm?.let { screenCaptureLauncher.launch(it.createScreenCaptureIntent()) }
        }
        onDispose {
            com.example.gemini.data.live.AuraLiveVoiceManager.requestScreenShareCallback = null
        }
    }
    val pendingApprovals by viewModel.pendingApprovals.collectAsState()

    var currentToast by remember { mutableStateOf<ChatToast?>(null) }

    fun showToast(message: String, type: ChatToastType? = null) {
        val trimmed = message.trim()
        if (trimmed.isBlank()) return
        val resolvedType = type ?: run {
            val lower = trimmed.lowercase()
            when {
                lower.contains("success") || lower.contains("signed in") || lower.contains("logged in") ||
                lower.contains("saved") || lower.contains("switched") || lower.contains("copied") ||
                lower.contains("connected") || lower.contains("ready") -> ChatToastType.SUCCESS

                lower.contains("error") || lower.contains("fail") || lower.contains("cannot") ||
                lower.contains("can't") || lower.contains("invalid") || lower.contains("refused") ||
                lower.contains("timeout") || lower.contains("exception") || lower.contains("denied") -> ChatToastType.ERROR

                else -> ChatToastType.INFO
            }
        }
        currentToast = ChatToast(message = trimmed, type = resolvedType)
    }

    LaunchedEffect(currentToast) {
        if (currentToast != null) {
            delay(3500)
            currentToast = null
        }
    }

    val agyAuthInfo by viewModel.agyAuthInfo.collectAsState()
    val isAuthBusy by viewModel.isAuthBusy.collectAsState()
    val auraMemories by com.example.gemini.data.memory.AuraMemoryV2.memories.collectAsState()
    val voiceGreetingName = remember(auraMemories) {
        com.example.gemini.data.memory.AuraMemoryV2.getRememberedUserName()
    }
    LaunchedEffect(isBridgeOnline) {
        if (isBridgeOnline == true) {
            com.example.gemini.data.memory.AuraMemoryV2.syncNameFromBridgeAsync()
        }
    }

    // Per-agent health for the status dot, accounts, new-chat picker and empty chat (only enabled agents)
    val enabledAgents by viewModel.enabledAgents.collectAsState()
    val hasChosenAgents by viewModel.hasChosenAgents.collectAsState()
    val isApplyingAgents by viewModel.isApplyingAgents.collectAsState()
    val claudeStartup by claudeBackend.startupStatus.collectAsState()
    val claudeModelList by claudeBackend.availableModels.collectAsState()
    val claudeModelsError by claudeBackend.modelsError.collectAsState()
    val claudeModelsRefreshing by claudeBackend.isRefreshingModels.collectAsState()
    var showClaudeUsage by remember { mutableStateOf(false) }
    var showClaudeContext by remember { mutableStateOf(false) }
    val claudeState by viewModel.claudeAccount.state.collectAsState()
    // a chat on a custom provider's model needs no Claude login: it can send (and shows no sign-in prompt) signed out
    val claudeChatState = if (
        com.example.gemini.data.agent.claude.ClaudeChatBackend.providerOf(selectedModelId).isNotEmpty() &&
        (claudeState == com.example.gemini.data.agent.claude.ClaudeStatus.SIGNED_OUT || claudeState == com.example.gemini.data.agent.claude.ClaudeStatus.SIGNING_IN)
    ) com.example.gemini.data.agent.claude.ClaudeStatus.READY else claudeState
    val claudeStatusError by viewModel.claudeAccount.statusError.collectAsState()
    val openClaudeSetup = {
        claudeSettingsPage = com.example.gemini.ui.claude.ClaudeSettingsPage.ACCOUNT
        showSettingsDialog = true
    }
    val serverRestarting = serverStatus is com.example.gemini.data.local.LocalServerStatus.Starting ||
        serverStatus is com.example.gemini.data.local.LocalServerStatus.Stopping
    val restartLocalServer = {
        com.example.gemini.ui.components.AppToastHelper.showToast(if (AuthPreferences.currentRemoteMode) "Restarting the server over SSH…" else "Restarting the local server…", com.example.gemini.ui.components.ChatToastType.INFO)
        com.example.gemini.data.local.LocalServerManager.restartServer(context)
    }
    val recheckClaude = {
        com.example.gemini.ui.components.AppToastHelper.showToast("Checking Claude Code…", com.example.gemini.ui.components.ChatToastType.INFO)
        viewModel.claudeAccount.refreshStatus()
    }
    val isSwitchingAgyAccount by com.example.gemini.data.remote.AgyBridgeService.instance.isSwitchingAccount.collectAsState()
    val agyEntry = if (com.example.gemini.domain.model.AgentKind.AGY in enabledAgents) {
        com.example.gemini.ui.agents.agyStatusEntry(
            state = systemConnectionState,
            authInfo = agyAuthInfo,
            isAuthBusy = isAuthBusy,
            inStartupGrace = isInitialGracePeriod,
            serverRestarting = serverRestarting,
            onSignIn = { viewModel.loginToAgyHub(force = true) },
            onCheckAuth = { viewModel.checkAgyAuthStatus(userInitiated = true) },
            onRetry = {
                com.example.gemini.ui.components.AppToastHelper.showToast("Reconnecting to Antigravity…", com.example.gemini.ui.components.ChatToastType.INFO)
                viewModel.retryConnections()
            },
            onRestartServer = restartLocalServer,
            isSwitchingAccount = isSwitchingAgyAccount
        )
    } else null
    val claudeEntry = if (com.example.gemini.domain.model.AgentKind.CLAUDE in enabledAgents) {
        com.example.gemini.ui.agents.claudeStatusEntry(
            state = claudeState,
            status = claudeStatus,
            error = claudeStatusError,
            serverRestarting = serverRestarting,
            inStartupGrace = isInitialGracePeriod,
            onSignIn = { showClaudeLogin = true },
            onSetup = openClaudeSetup,
            onRestartServer = restartLocalServer,
            onRetry = recheckClaude
        )
    } else null
    val openCodeEntry = if (com.example.gemini.domain.model.AgentKind.OPENCODE in enabledAgents) {
        com.example.gemini.ui.agents.openCodeStatusEntry(
            state = openCodeState,
            status = openCodeStatus,
            serverRestarting = serverRestarting,
            inStartupGrace = isInitialGracePeriod,
            // installs right away; Settings → Aura Free shows the progress
            onSetup = {
                viewModel.openCodeBackend.startCliJob("install")
                openCodeSettingsPage = com.example.gemini.ui.opencode.OpenCodeSettingsPage.SERVER
                showSettingsDialog = true
            },
            onRestartServer = restartLocalServer,
            onRetry = { viewModel.openCodeBackend.retryConnections() }
        )
    } else null
    val codexEntry = if (com.example.gemini.domain.model.AgentKind.CODEX in enabledAgents) {
        com.example.gemini.ui.agents.codexStatusEntry(
            state = codexState,
            status = codexStatus,
            account = codexAccount,
            serverRestarting = serverRestarting,
            inStartupGrace = isInitialGracePeriod,
            // installs right away; Settings → Codex shows the progress
            onSetup = {
                codexBackend.startCliJob("install")
                codexSettingsPage = com.example.gemini.ui.codex.CodexSettingsPage.SERVER
                showSettingsDialog = true
            },
            // starts the sign-in; Settings → Codex shows the code or the browser link
            onSignIn = {
                codexBackend.startLogin(deviceCode = com.example.gemini.data.preferences.AuthPreferences.currentRemoteMode)
                codexSettingsPage = com.example.gemini.ui.codex.CodexSettingsPage.ACCOUNT
                showSettingsDialog = true
            },
            onRestartServer = restartLocalServer,
            onRetry = { codexBackend.retryConnections() }
        )
    } else null
    val apiKeyEntry = if (com.example.gemini.domain.model.AgentKind.API_KEY in enabledAgents) {
        com.example.gemini.ui.agents.apiKeyStatusEntry(
            configuredCount = directApiConfigured.size,
            modelCount = directApiModelCount,
            onConfigure = {
                openApiKeySettings = true
                showSettingsDialog = true
            }
        )
    } else null
    val octomindEntry = if (com.example.gemini.domain.model.AgentKind.OCTOMIND in enabledAgents) {
        com.example.gemini.ui.agents.octomindStatusEntry(
            state = octomindState,
            onSetup = { openOctomindSettings = true; showSettingsDialog = true }
        )
    } else null
    val agentEntries = listOfNotNull(agyEntry, claudeEntry, openCodeEntry, octomindEntry, apiKeyEntry)

    // Codex's "/" commands that open a screen of the app instead of going to Codex
    val handleCodexCommand: (com.example.gemini.data.agent.codex.CodexChatBackend.AppCommand) -> Unit = { cmd ->
        when (cmd) {
            com.example.gemini.data.agent.codex.CodexChatBackend.AppCommand.MODEL_PICKER -> showModelSelector = true
            com.example.gemini.data.agent.codex.CodexChatBackend.AppCommand.SETTINGS -> { openCodexSettings = true; showSettingsDialog = true }
            com.example.gemini.data.agent.codex.CodexChatBackend.AppCommand.MCP -> {
                codexSettingsPage = com.example.gemini.ui.codex.CodexSettingsPage.MCP
                showSettingsDialog = true
            }
            com.example.gemini.data.agent.codex.CodexChatBackend.AppCommand.NEW_CHAT -> viewModel.startNewChat(com.example.gemini.domain.model.AgentKind.CODEX)
        }
    }

    // Slash commands Claude's CLI only shows in a terminal: the app opens its own screen instead
    val handleClaudeCommand: (com.example.gemini.data.agent.claude.ClaudeAppCommand) -> Unit = { cmd ->
        when (cmd) {
            com.example.gemini.data.agent.claude.ClaudeAppCommand.Usage -> showClaudeUsage = true
            com.example.gemini.data.agent.claude.ClaudeAppCommand.Context -> showClaudeContext = true
            com.example.gemini.data.agent.claude.ClaudeAppCommand.ModelPicker -> showModelSelector = true
            com.example.gemini.data.agent.claude.ClaudeAppCommand.Mcp -> {
                claudeSettingsPage = com.example.gemini.ui.claude.ClaudeSettingsPage.MCP
                showSettingsDialog = true
            }
            com.example.gemini.data.agent.claude.ClaudeAppCommand.Settings -> {
                claudeSettingsPage = com.example.gemini.ui.claude.ClaudeSettingsPage.DEFAULTS
                showSettingsDialog = true
            }
            com.example.gemini.data.agent.claude.ClaudeAppCommand.NewChat -> viewModel.startNewChat(com.example.gemini.domain.model.AgentKind.CLAUDE)
            is com.example.gemini.data.agent.claude.ClaudeAppCommand.Done ->
                com.example.gemini.ui.components.AppToastHelper.showToast(cmd.message, com.example.gemini.ui.components.ChatToastType.SUCCESS)
        }
    }
    var showAccountsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.authFeedbackMessage.collect { msg ->
            val lower = msg.lowercase(java.util.Locale.ROOT)
            val toastType = when {
                lower.contains("not signed in") || lower.contains("error") || lower.contains("failed") ||
                    lower.contains("cannot") || lower.contains("unable") ->
                    com.example.gemini.ui.components.ChatToastType.ERROR
                lower.contains("signed in") || lower.contains("success") || lower.contains("logged out") ->
                    com.example.gemini.ui.components.ChatToastType.SUCCESS
                else -> com.example.gemini.ui.components.ChatToastType.INFO
            }
            showToast(msg, toastType)
        }
    }

    LaunchedEffect(Unit) {
        com.example.gemini.ui.components.AppToastHelper.toastFlow.collect { toast ->
            currentToast = toast
        }
    }

    val attachments by viewModel.attachments.collectAsState()
    val isUploadingAttachment by viewModel.isUploadingAttachment.collectAsState()
    val attachmentProgress by viewModel.attachmentProgress.collectAsState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addAttachmentsFromUris(uris, context)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addAttachmentsFromUris(uris, context)
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            pendingCameraUri?.let { uri ->
                viewModel.addAttachmentsFromUris(listOf(uri), context)
            }
        }
    }

    val launchCamera: () -> Unit = {
        try {
            val photoFile = java.io.File.createTempFile("camera_", ".jpg", context.cacheDir)
            val photoUri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = photoUri
            cameraLauncher.launch(photoUri)
        } catch (e: Exception) {
            android.util.Log.e("ChatScreen", "Failed to launch camera", e)
            Toast.makeText(context, "Could not open camera: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Camera permission is required to take photos", Toast.LENGTH_SHORT).show()
        }
    }
    var activeConversationKey by remember { mutableStateOf(currentConv?.id ?: "new") }
    // The keyboard edits this buffer directly (like a native EditText). Holding the text as a TextFieldValue here made
    // every key press round-trip through this screen; with long text that lagged and some keyboards (e.g. Samsung)
    // lost track of the word being typed, merging words ("I a" -> "Ia").
    val inputState = remember {
        viewModel.getDraft(currentConv?.id ?: "new").let { TextFieldState(it.text, it.selection) }
    }

    LaunchedEffect(currentConv?.id) {
        val newKey = currentConv?.id ?: "new"
        if (newKey != activeConversationKey) {
            viewModel.setDraft(activeConversationKey, TextFieldValue(inputState.text.toString(), inputState.selection))
            activeConversationKey = newKey
            val draft = viewModel.getDraft(newKey)
            inputState.edit {
                replace(0, length, draft.text)
                selection = draft.selection
            }
            ToolCallExpansionCache.setChat(newKey)
            CodeBlockExpansionCache.setChat(newKey)
        }
    }
    // Keep the open chat's draft in step with the input, after each frame rather than inside the key press
    LaunchedEffect(inputState) {
        snapshotFlow { activeConversationKey to TextFieldValue(inputState.text.toString(), inputState.selection) }
            .collect { (key, value) ->
                viewModel.setDraft(key, value)
                if (value.text.isNotEmpty()) viewModel.onUserStartedTyping()
            }
    }
    // The `/` and `@` popups depend only on the command / mention being typed, so ordinary typing doesn't redraw this screen
    val slashTrigger by remember {
        derivedStateOf {
            val text = inputState.text
            val index = text.lastIndexOf('/')
            val isCommand = index == 0 || (index > 0 && text[index - 1].isWhitespace())
            if (isCommand && !text.subSequence(index, text.length).contains(' ')) {
                SlashTrigger(index, text.subSequence(index + 1, text.length).toString(), text.subSequence(0, index).isBlank())
            } else null
        }
    }
    val mentionTrigger by remember {
        derivedStateOf {
            val text = inputState.text
            val index = text.lastIndexOf('@')
            if (index >= 0 && !text.subSequence(index + 1, text.length).contains(' ')) {
                MentionTrigger(index, text.subSequence(index + 1, text.length).toString())
            } else null
        }
    }
    var pendingMessageAction by remember { mutableStateOf<PendingMessageAction?>(null) }
    val thinkingPref by viewModel.thinkingPreference.collectAsState()
    val terminatedToolDialogState by viewModel.terminatedToolDialog.collectAsState()
    val isConversationsLoading by viewModel.isConversationsLoading.collectAsState()
    val hasReceivedInitialSync by viewModel.hasReceivedInitialSync.collectAsState()
    val isLoadingConversation by viewModel.isLoadingConversation.collectAsState()
    val mcpServers by viewModel.mcpServers.collectAsState()
    val isMcpLoading by viewModel.isMcpLoading.collectAsState()
    val isMcpRefreshing by viewModel.isMcpRefreshing.collectAsState()
    val refreshingMcpServer by viewModel.refreshingMcpServer.collectAsState()
    val mcpErrorMessage by viewModel.mcpErrorMessage.collectAsState()
    val mcpStatusMessage by viewModel.mcpStatusMessage.collectAsState()

    val availableCascadePlugins by viewModel.availableCascadePlugins.collectAsState()
    val isCascadePluginsLoading by viewModel.isCascadePluginsLoading.collectAsState()
    val installingCascadePluginId by viewModel.installingCascadePluginId.collectAsState()

    val allSkills by viewModel.allSkills.collectAsState()
    val isSkillsLoading by viewModel.isSkillsLoading.collectAsState()
    val skillsFilterScope by viewModel.skillsFilterScope.collectAsState()

    val installedPlugins by viewModel.installedPlugins.collectAsState()
    val isInstalledPluginsLoading by viewModel.isInstalledPluginsLoading.collectAsState()

    val googlePluginsCatalog by viewModel.googlePluginsCatalog.collectAsState()
    val isGooglePluginsLoading by viewModel.isGooglePluginsLoading.collectAsState()
    val installingGooglePluginId by viewModel.installingGooglePluginId.collectAsState()
    val deletingPluginId by viewModel.deletingPluginId.collectAsState()

    val pluginActionStatusMessage by viewModel.pluginActionStatusMessage.collectAsState()
    val pluginActionErrorMessage by viewModel.pluginActionErrorMessage.collectAsState()

    var allSlashCommands by remember { mutableStateOf(com.example.gemini.data.remote.SlashCommandsCache.getCachedSync()) }
    val codexSlashCommands by codexBackend.slashCommands.collectAsState()
    val effectiveSlashCommands = if (isClaudeChat) claudeSlashCommands else if (isCodexChat) codexSlashCommands else if (isOpenCodeChat || isApiKeyChat) emptyList() else allSlashCommands

    LaunchedEffect(agyHubUrl, systemConnectionState) {
        if (systemConnectionState.isHubOnline) {
            val fetched = com.example.gemini.data.remote.SlashCommandsCache.getCommands(agyHubUrl)
            if (fetched.isNotEmpty()) {
                allSlashCommands = fetched
            }
            val curId = currentConv?.id
            val isExisting = currentConv != null && currentConv?.title != "New Chat" && conversations.any { it.id == currentConv?.id }
            if (!curId.isNullOrBlank() && curId != "new" && isExisting && messages.isEmpty()) {
                viewModel.startPersistentStream(curId)
            }
        }
    }

    // Granular block-level feed item expansion from pre-warmed background cache (0ms UI thread work)
    // model ids → display names for the "Switched to …" dividers (Claude: resolved ids; Antigravity: enum names)
    val claudeModelInfos by claudeBackend.modelInfos.collectAsState()
    val modelNameOf: (String) -> String = remember(isClaudeChat, claudeModelInfos, availableModels) {
        { id ->
            if (isClaudeChat) {
                (claudeModelInfos.firstOrNull { it.resolvedModel == id && it.value != "default" } ?: claudeModelInfos.firstOrNull { it.value == id })
                    ?.displayName?.takeIf { it.isNotBlank() } ?: id.removePrefix("claude-")
            } else {
                availableModels.firstOrNull { it.id == id || it.key == id }?.displayName ?: id
            }
        }
    }
    val agyVoiceChats by com.example.gemini.data.voice.AgyVoiceChats.chats.collectAsState()
    LaunchedEffect(currentConv?.id, isAgyChat) {
        if (isAgyChat) currentConv?.id?.let { com.example.gemini.data.voice.AgyVoiceChats.refresh(it) }
    }
    val voiceCallItems = remember(agyVoiceChats, currentConv?.id, isAgyChat, voiceCall.active, voiceCall.conversationId, voiceCall.startedAtWall) {
        val id = currentConv?.id
        if (!isAgyChat || id == null) emptyList() else {
            val live = voiceCall.active && voiceCall.conversationId == id && voiceCall.startedAtWall > 0
            buildList {
                agyVoiceChats[id].orEmpty().forEach { r ->
                    val start = r.startedAtMs ?: return@forEach
                    // the call going on now is shown live, not from an unfinished saved copy
                    if (live && r.stoppedAtMs == null) return@forEach
                    add(ChatFeedItem.VoiceCall("${id}_$start", start, r.durationMs, live = false, record = r))
                }
                if (live) add(ChatFeedItem.VoiceCall("${id}_live", voiceCall.startedAtWall, null, live = true, record = null))
            }.sortedBy { it.startedAt }
        }
    }
    var openVoiceTranscript by remember { mutableStateOf<com.example.gemini.data.voice.VoiceChatRecord?>(null) }
    openVoiceTranscript?.let { rec ->
        com.example.gemini.ui.voice.AgyVoiceTranscriptSheet(rec) { openVoiceTranscript = null }
    }
    val closeChatOverlays: () -> Unit = {
        showSettingsDialog = false
        requestedSettingsSection = null
        showCustomizeScreen = false
        showImagesGalleryScreen = false
        showThemePanel = false
        showProjectPickerDialog = false
        showAccountsDialog = false
        showModelSelector = false
        showThinkingSelector = false
        showArtifactsDrawer = false
        openOpenCodeSettings = false
        openCodexSettings = false
        openOctomindSettings = false
        openApiKeySettings = false
        claudeSettingsPage = null
        showNetworkInspectorDialog = false
    }
    LaunchedEffect(auraHomeVoice) {
        com.example.gemini.data.live.ChatContextBridge.isVoiceLandingVisible = auraHomeVoice
    }
    val requestSwitchToChat by com.example.gemini.data.live.ChatContextBridge.requestSwitchToChatTab.collectAsState()
    LaunchedEffect(requestSwitchToChat) {
        if (requestSwitchToChat) {
            closeChatOverlays()
            auraHomeVoice = false
            val bridge = com.example.gemini.data.live.ChatContextBridge
            bridge.isVoiceLandingVisible = false
            val explicitId = bridge.explicitlySelectedChatId
            if (!bridge.isNewChatDraft && explicitId == null && currentConv?.title != "New Chat") {
                val activeId = bridge.activeVoiceConvId
                if (activeId != null && currentConv?.id != activeId) {
                    viewModel.selectConversation(activeId)
                }
            }
            bridge.requestSwitchToChatTab.value = false
        }
    }
    val internalNavCmd by com.example.gemini.data.live.ChatContextBridge.internalNavCommand.collectAsState()
    LaunchedEffect(internalNavCmd) {
        val cmd = internalNavCmd ?: return@LaunchedEffect
        val bridge = com.example.gemini.data.live.ChatContextBridge
        when (val target = cmd.target) {
            is com.example.gemini.data.live.AppNavigationRouter.NavTarget.Drawer -> {
                closeChatOverlays()
                auraHomeVoice = false
                if (target.open) {
                    if (target.tabFilter != null) {
                        bridge.requestedDrawerTab.value = target.tabFilter
                    }
                    drawerState.open()
                } else {
                    drawerState.close()
                }
            }
            is com.example.gemini.data.live.AppNavigationRouter.NavTarget.Settings -> {
                closeChatOverlays()
                auraHomeVoice = false
                if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open) {
                    drawerState.close()
                }
                val sec = runCatching {
                    com.example.gemini.ui.settings.SettingsSection.valueOf(target.sectionName)
                }.getOrNull() ?: com.example.gemini.ui.settings.SettingsSection.MAIN
                kotlinx.coroutines.yield()
                requestedSettingsSection = sec
                showSettingsDialog = true
            }
            is com.example.gemini.data.live.AppNavigationRouter.NavTarget.Modal -> {
                closeChatOverlays()
                if (drawerState.isOpen || drawerState.targetValue == DrawerValue.Open) {
                    drawerState.close()
                }
                when (target.modalKey) {
                    "IMAGES_GALLERY" -> {
                        auraHomeVoice = false
                        showImagesGalleryScreen = true
                    }
                    "CUSTOMIZE" -> {
                        auraHomeVoice = false
                        showCustomizeScreen = true
                    }
                    "PROJECT_PICKER" -> {
                        auraHomeVoice = false
                        showProjectPickerDialog = true
                    }
                    "THEMES_PANEL" -> {
                        // Permanent Light Porcelain theme is locked; theme switcher panel disabled
                        auraHomeVoice = false
                        showThemePanel = false
                    }
                    "ACCOUNTS" -> {
                        auraHomeVoice = false
                        showAccountsDialog = true
                    }
                    "MODEL_SELECTOR" -> {
                        auraHomeVoice = false
                        showModelSelector = true
                    }
                    "CLOSE_OVERLAYS" -> {
                        auraHomeVoice = false
                    }
                }
            }
            is com.example.gemini.data.live.AppNavigationRouter.NavTarget.ViewMode -> {
                closeChatOverlays()
                auraHomeVoice = false
                bridge.requestViewMode(target.mode)
            }
        }
        bridge.acknowledgeNavCommand(cmd.id)
    }
    val convKeyForSteps = currentConv?.id ?: "empty"
    var expandedStepGroups by remember(convKeyForSteps) { mutableStateOf(emptySet<String>()) }
    var feedMessages by remember(convKeyForSteps) { mutableStateOf(messages) }
    var lastFeedUpdateMs by remember(convKeyForSteps) { mutableStateOf(0L) }
    LaunchedEffect(messages, isActivelyRunning, convKeyForSteps) {
        val countChanged = feedMessages.size != messages.size
        val now = android.os.SystemClock.uptimeMillis()
        val elapsed = now - lastFeedUpdateMs
        if (!isActivelyRunning || countChanged || elapsed >= 90L) {
            feedMessages = messages
            lastFeedUpdateMs = now
        } else {
            kotlinx.coroutines.delay(90L - elapsed)
            feedMessages = messages
            lastFeedUpdateMs = android.os.SystemClock.uptimeMillis()
        }
    }
    val rawFeedItems = remember(feedMessages, selectedModelId, modelNameOf, voiceCallItems) {
        // the date and model dividers are always on
        ChatFeedCache.buildFeedItems(feedMessages, selectedModelId, dividers = true, modelName = modelNameOf, voiceCalls = voiceCallItems)
    }
    val feedItems = remember(rawFeedItems, expandedStepGroups, feedMessages) {
        StepGroups.apply(rawFeedItems, enabled = true, minSteps = 2, expandedKeys = expandedStepGroups, messages = feedMessages)
    }

    // Fresh LazyListState per conversation — restores saved position if returning, or initializes directly at bottom
    val convKey = currentConv?.id ?: "empty"
    val hasFeedItems = feedItems.isNotEmpty()
    val initialSavedPos = remember(convKey) { ConversationScrollCache.get(convKey) }
    val listState = remember(convKey, hasFeedItems) {
        val savedPos = ConversationScrollCache.get(convKey)
        if (savedPos != null) {
            LazyListState(
                firstVisibleItemIndex = savedPos.index.coerceIn(0, maxOf(0, feedItems.size)),
                firstVisibleItemScrollOffset = savedPos.offset
            )
        } else {
            val initialIdx = if (feedItems.isNotEmpty()) feedItems.size else 0
            LazyListState(firstVisibleItemIndex = initialIdx)
        }
    }

    // Determine whether user is scrolled near the bottom (within the last item)
    val isAtBottom by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            if (totalItems <= 1) true
            else {
                val lastVisibleItem = layoutInfo.visibleItemsInfo.lastOrNull()
                if (lastVisibleItem == null) false
                else {
                    lastVisibleItem.index >= totalItems - 2
                }
            }
        }
    }

    val isAtTop by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        }
    }

    var scrollDirection by remember { mutableStateOf(ScrollDirection.DOWN) }
    var showScrollButton by remember { mutableStateOf(false) }
    var shouldAutoScroll by remember(convKey) { mutableStateOf(initialSavedPos?.isNearBottom ?: true) }
    var isUserDragging by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val imeInsets = WindowInsets.imeAnimationTarget
    var isKeyboardAnimating by remember { mutableStateOf(false) }
    var composerOverlayHeightPx by remember { mutableIntStateOf(0) }

    val focusCoordinator = com.example.gemini.ui.components.LocalAppFocusCoordinator.current
    val chatInputFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }

    DisposableEffect(focusCoordinator) {
        focusCoordinator.registerScreen(
            mode = com.example.gemini.AppViewMode.CHAT,
            onRequestFocus = {
                try {
                    chatInputFocusRequester.requestFocus()
                } catch (_: Exception) {}
            },
            onClearFocus = {
                focusManager.clearFocus(force = true)
            }
        )
        onDispose {
            focusCoordinator.unregisterScreen(com.example.gemini.AppViewMode.CHAT)
        }
    }

    val emptyScrollState = rememberScrollState()

    // Track user drag interactions so programmatic scrolling never turns off shouldAutoScroll
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    isUserDragging = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    isUserDragging = false
                }
            }
        }
    }

    // Synchronized Chat & Keyboard movement:
    // When keyboard rises, scroll list / empty state up in lockstep with the rising input bar so messages and recent workspaces stay visible.
    // When keyboard hides, Compose & Android handle layout expansion natively.
    LaunchedEffect(imeInsets, density, listState, emptyScrollState) {
        var previousIme = imeInsets.getBottom(density)

        snapshotFlow { imeInsets.getBottom(density) }
            .collect { currentIme ->
                val delta = currentIme - previousIme
                if (delta > 0) {
                    isKeyboardAnimating = true
                    if (feedItems.isNotEmpty()) {
                        // Messages list: scroll up
                        listState.scrollBy(delta.toFloat())
                    } else {
                        // Empty state in new chat: scroll up so recent workspaces remain visible
                        emptyScrollState.scrollBy(delta.toFloat())
                    }
                }
                if (currentIme == 0) {
                    isKeyboardAnimating = false
                    if (feedItems.isEmpty()) {
                        emptyScrollState.scrollTo(0)
                    }
                }
                previousIme = currentIme
            }
    }

    // Keep last assistant message lines & Copy row visible when multi-line composer expands vertically
    LaunchedEffect(listState, density, hasFeedItems) {
        var previousComposerPx = composerOverlayHeightPx
        snapshotFlow { composerOverlayHeightPx }
            .collect { currentHeightPx ->
                val delta = currentHeightPx - previousComposerPx
                if (delta > 0 && previousComposerPx > 0 && hasFeedItems && isAtBottom) {
                    listState.scrollBy(delta.toFloat())
                }
                previousComposerPx = currentHeightPx
            }
    }

    // Decoupled asynchronous scroll observer - only user drags can change autoscroll state
    LaunchedEffect(listState) {
        var prevIdx = listState.firstVisibleItemIndex
        var prevOff = listState.firstVisibleItemScrollOffset

        snapshotFlow {
            Triple(listState.isScrollInProgress, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }.collect { (isScrolling, currentIndex, currentOffset) ->
            if (isScrolling && !isKeyboardAnimating) {
                showScrollButton = true
                val newDir = if (currentIndex < prevIdx || (currentIndex == prevIdx && currentOffset < prevOff)) {
                    ScrollDirection.UP
                } else if (currentIndex > prevIdx || (currentIndex == prevIdx && currentOffset > prevOff)) {
                    ScrollDirection.DOWN
                } else null

                if (newDir != null && newDir != scrollDirection) {
                    scrollDirection = newDir
                }
                // ONLY disable auto-scroll if the USER is actively dragging/swiping upwards
                if (isUserDragging && newDir == ScrollDirection.UP) {
                    shouldAutoScroll = false
                }
                prevIdx = currentIndex
                prevOff = currentOffset
            }
        }
    }

    // Re-enable auto-scroll whenever the user scrolls back to the bottom
    LaunchedEffect(isAtBottom) {
        if (isAtBottom) {
            shouldAutoScroll = true
        }
    }

    // Hide scroll button after scroll stops
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && showScrollButton) {
            delay(4000)
            showScrollButton = false
        }
    }

    DisposableEffect(convKey) {
        onDispose {
            if (convKey != "empty" && feedItems.isNotEmpty()) {
                ConversationScrollCache.save(convKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
            }
        }
    }



    var userSentMessageTrigger by remember { mutableStateOf(0) }

    val isDarkTheme = com.example.gemini.theme.isAppInDarkTheme()

    // Background prewarm to ensure zero UI-thread lag during scroll (recent window of 12 messages)
    LaunchedEffect(messages.size, isDarkTheme) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            ChatFeedCache.prewarm(messages, windowSize = 12, isDark = isDarkTheme)
        }
    }


    // Scroll to bottom when user explicitly sends a message (instant)
    LaunchedEffect(userSentMessageTrigger) {
        if (userSentMessageTrigger > 0 && feedItems.isNotEmpty()) {
            shouldAutoScroll = true
            try {
                listState.scrollToItem(maxOf(0, feedItems.size - 1))
            } catch (e: Exception) {
                Log.w("ChatScreen", "Scroll to bottom failed: ${e.message}")
            }
        }
    }

    // Smart auto-scroll during streaming & tool execution: follows live stream and tool calls smoothly without getting stuck
    val lastMsg = messages.lastOrNull()
    val lastToolCalls = lastMsg?.toolCalls.orEmpty()
    val hasActiveImageGen by remember(messages) {
        derivedStateOf {
            messages.any { msg ->
                msg.toolCalls.any { tc ->
                    (tc.toolType == ToolType.GENERATE_IMAGE || tc.name.contains("image", ignoreCase = true)) &&
                        tc.status == "RUNNING"
                }
            }
        }
    }
    val isRunningOrStreaming = isActivelyRunning || (lastMsg?.isStreaming == true) || hasActiveImageGen

    // The end of a turn is one step: the working row stays until the reply's footer (tokens, actions) exists, then
    // the two cross-fade in place while the end of the chat stays pinned (no animated scroll afterwards)
    val lastIsAssistantWithText = lastMsg?.role == com.example.gemini.domain.model.MessageRole.ASSISTANT && lastMsg.content.isNotEmpty()
    val footerShown = feedItems.lastOrNull() is ChatFeedItem.AssistantFooter
    var tailFinishing by remember(convKey) { mutableStateOf(false) }
    var wasRunning by remember(convKey) { mutableStateOf(isRunningOrStreaming) }
    LaunchedEffect(convKey, isRunningOrStreaming) {
        val finished = wasRunning && !isRunningOrStreaming
        wasRunning = isRunningOrStreaming
        if (!finished) {
            tailFinishing = false
            return@LaunchedEffect
        }
        tailFinishing = true
        delay(1_000) // safety: never hold the end longer than this
        tailFinishing = false
    }
    LaunchedEffect(tailFinishing, footerShown, lastIsAssistantWithText) {
        if (tailFinishing && (footerShown || !lastIsAssistantWithText)) {
            // keep pinning for the frames in which the footer is laid out and fades in
            delay(300)
            tailFinishing = false
        }
    }
    val holdingTail = tailFinishing && lastIsAssistantWithText && !footerShown

    // Auto-scroll follows streaming and new output smoothly only when user is near the bottom
    LaunchedEffect(feedItems.size, isRunningOrStreaming) {
        if (shouldAutoScroll && isAtBottom && !isUserDragging && feedItems.isNotEmpty()) {
            try {
                listState.scrollToItem(maxOf(0, feedItems.size - 1))
            } catch (_: Exception) {}
        }
    }

    // One unified loading indicator: suppress the bottom Thinking... row when a live streaming Thought row
    // or non-dev image-generation skeleton is already rendering in the feed.
    val waitingForUser = (isClaudeChat && claudePending.isNotEmpty()) || (isOpenCodeChat && openCodePending.isNotEmpty()) || (isCodexChat && codexPending.isNotEmpty()) ||
        lastToolCalls.any { it.status == "PENDING_APPROVAL" || it.status == "AWAITING_CHOICE" }
    val hasActiveStreamingThought = feedItems.any { item ->
        item is ChatFeedItem.AssistantBlock &&
            item.block is MarkdownBlock.AgentThought &&
            item.block.isStreaming
    }
    val hasActiveImageSkeleton = !isDevModeEnabled && hasActiveImageGen
    val showWorkingRow = (isRunningOrStreaming || holdingTail) &&
        !waitingForUser &&
        !footerShown &&
        !hasActiveStreamingThought &&
        !hasActiveImageSkeleton

    val currentModel = if (isClaudeChat) {
        claudeModelList.find { it.id == selectedModelId } ?: AiModel(
            id = selectedModelId.ifBlank { "default" },
            displayName = when {
                claudeModelsRefreshing -> "Loading models…"
                claudeModelsError != null -> "Models unavailable"
                else -> "Choose model"
            },
            family = com.example.gemini.domain.model.ModelFamily.CLAUDE
        )
    } else if (isOpenCodeChat) {
        enabledModels.find { it.id == selectedModelId } ?: AiModel(
            id = selectedModelId.ifBlank { "default" },
            displayName = when {
                isRefreshingModels -> "Loading models…"
                openCodeModelsError != null -> "No models"
                selectedModelId.isNotBlank() -> selectedModelId.substringAfter('/')
                else -> "Choose model"
            }
        )
    } else if (isCodexChat) {
        enabledModels.find { it.id == selectedModelId } ?: AiModel(
            id = selectedModelId.ifBlank { "default" },
            displayName = when {
                isRefreshingModels -> "Loading models…"
                codexModelsError != null -> "No models"
                selectedModelId.isNotBlank() -> selectedModelId
                else -> "Choose model"
            },
            family = com.example.gemini.domain.model.ModelFamily.OTHER
        )
    } else AiModel.findInList(enabledModels, selectedModelId, preferredModelName)
    val currentQuota = quotas.find { it.modelId == selectedModelId }

    val activeChatProject by TermuxDaemonManager.activeProject.collectAsState()
    val usedProjects by TermuxDaemonManager.projects.collectAsState()
    var showProjectDropdown by remember { mutableStateOf(false) }
    var chatProjectFiles by remember { mutableStateOf<List<com.example.gemini.data.daemon.FileNode>>(emptyList()) }

    LaunchedEffect(Unit) {
        TermuxDaemonManager.loadProjects(conversations)
    }

    LaunchedEffect(Unit) {
        TermuxDaemonManager.serverReconnectedEvent.collect {
            TermuxDaemonManager.loadProjects(conversations)
        }
    }

    LaunchedEffect(activeChatProject) {
        if (activeChatProject != null) {
            scope.launch {
                val tree = IdeApiClient.getFileTree(activeChatProject?.path)
                chatProjectFiles = flattenFileNodes(tree)
            }
        }
    }

    var activeMarkdownDoc by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeFileDetailsPath by remember { mutableStateOf<String?>(null) }

    val conversationBackStack = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver(
            save = { it.toList() },
            restore = { mutableStateListOf<String>().apply { addAll(it) } }
        )
    ) {
        mutableStateListOf<String>()
    }

    /** Opens a chat Jarvis points at (a task of its team) and keeps the way back to the Jarvis chat. */
    val openJarvisLinkedChat: (String) -> Unit = { targetId ->
        val currentId = currentConv?.id
        if (!currentId.isNullOrBlank() && !currentId.equals(targetId, ignoreCase = true)) {
            if (feedItems.isNotEmpty()) {
                ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
            }
            conversationBackStack.add(currentId)
        }
        viewModel.selectConversation(targetId)
    }
    val navigateBackConversation: () -> Unit = {
        while (conversationBackStack.isNotEmpty()) {
            val prevId = conversationBackStack.removeAt(conversationBackStack.lastIndex)
            // Jarvis chats are not in `conversations` (listed apart, under Jarvis) but are valid places to go back to
            if (conversations.isEmpty() || conversations.any { it.id.equals(prevId, ignoreCase = true) } ||
                jarvisConversations.any { it.id.equals(prevId, ignoreCase = true) } || prevId in jarvisManagers.keys) {
                val currentId = currentConv?.id
                if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                    ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                }
                viewModel.selectConversation(prevId)
                break
            }
        }
    }

    BackHandler(enabled = showArtifactsDrawer) {
        showArtifactsDrawer = false
    }

    BackHandler(enabled = conversationBackStack.isNotEmpty() && !drawerState.isOpen && drawerState.targetValue != DrawerValue.Open && !showArtifactsDrawer) {
        navigateBackConversation()
    }

    val currentUriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    // tapped paths that are not Markdown: text opens in the IDE, anything else (video, PDF, archive…) asks which app
    val fileLinkOpener = com.example.gemini.ui.files.rememberFileLinkOpener(
        onOpenedInIde = onNavigateToIde,
        onPreviewMarkdown = { mdPath ->
            scope.launch {
                val content = try {
                    val f = File(mdPath)
                    if (f.exists()) f.readText() else (IdeApiClient.readFile(mdPath) ?: "")
                } catch (e: Exception) {
                    IdeApiClient.readFile(mdPath) ?: ""
                }
                activeMarkdownDoc = mdPath to content
            }
        },
        onShowFolder = onNavigateToFiles?.let { showFiles ->
            { folder: String ->
                com.example.gemini.data.files.ExplorerNav.open("screen", folder)
                showFiles()
            }
        }
    )

    val fileLinkHandler = remember(scope, conversations, currentConv?.id, currentConv?.workspaceUri, listState, feedItems.size, isAtBottom) {
        FileLinkHandler(
            onOpenFile = { rawUrl ->
                try {
                    val decoded = try { java.net.URLDecoder.decode(rawUrl, "UTF-8") } catch (_: Exception) { rawUrl }
                    val rawPath = decoded.removePrefix("file://").substringBefore("#").trim()
                    val cleanPath = if (!rawPath.startsWith("/") && !rawPath.startsWith("~")) {
                        val projectRoot = currentConv?.workspaceUri?.removePrefix("file://")?.trimEnd('/')?.takeIf { it.isNotBlank() }
                            ?: com.example.gemini.data.daemon.TermuxDaemonManager.activeProject.value?.path?.removePrefix("file://")?.trimEnd('/')?.takeIf { it.isNotBlank() }
                        val rel = rawPath.removePrefix("./")
                        val candidate = projectRoot?.let { "$it/$rel" }
                        if (candidate != null && File(candidate).exists()) candidate else (candidate ?: rel)
                    } else rawPath
                    val isMd = cleanPath.endsWith(".md", ignoreCase = true) || cleanPath.endsWith(".markdown", ignoreCase = true)
                    if (isMd) {
                        scope.launch {
                            val content = try {
                                val f = File(cleanPath)
                                if (f.exists()) f.readText() else (IdeApiClient.readFile(cleanPath) ?: "")
                            } catch (e: Exception) {
                                IdeApiClient.readFile(cleanPath) ?: ""
                            }
                            activeMarkdownDoc = cleanPath to content
                        }
                    } else {
                        fileLinkOpener.open(cleanPath)
                    }
                } catch (e: Exception) {
                    Log.e("ChatScreen", "Error opening file link $rawUrl", e)
                }
            },
            onShowDetails = { rawUrl ->
                val decoded = try { java.net.URLDecoder.decode(rawUrl, "UTF-8") } catch (_: Exception) { rawUrl }
                val cleanPath = decoded.removePrefix("file://").substringBefore("#")
                activeFileDetailsPath = cleanPath
            },
            onOpenConversation = { convId ->
                val cleanId = convId.trim()
                val target = conversations.find { it.id.equals(cleanId, ignoreCase = true) }
                if (target != null) {
                    val currentId = currentConv?.id
                    if (!currentId.isNullOrBlank() && !currentId.equals(target.id, ignoreCase = true)) {
                        if (feedItems.isNotEmpty()) {
                            ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                        }
                        conversationBackStack.add(currentId)
                    }
                    viewModel.selectConversation(target.id)
                    if (drawerState.isOpen) {
                        scope.launch { drawerState.close() }
                    }
                } else {
                    android.widget.Toast.makeText(context, "This conversation doesn't exist", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    LaunchedEffect(fileLinkHandler) {
        com.example.gemini.ui.components.ActiveFileLinkHandlerHolder.current = fileLinkHandler
    }

    val safeUriHandler = remember(currentUriHandler, fileLinkHandler) {
        object : androidx.compose.ui.platform.UriHandler {
            override fun openUri(uri: String) {
                if (uri.startsWith("file://", ignoreCase = true) || uri.startsWith("/")) {
                    fileLinkHandler.onOpenFile(uri)
                } else if (uri.startsWith("conversation://", ignoreCase = true)) {
                    val convId = uri.removePrefix("conversation://").substringBefore("#").substringBefore("/").trim()
                    fileLinkHandler.onOpenConversation(convId)
                } else {
                    try {
                        currentUriHandler.openUri(uri)
                    } catch (e: Exception) {
                        Log.e("ChatScreen", "Failed to open external URI: $uri", e)
                    }
                }
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    CompositionLocalProvider(
        LocalFileLinkHandler provides fileLinkHandler,
        androidx.compose.ui.platform.LocalUriHandler provides safeUriHandler,
        com.example.gemini.ui.components.LocalSnackbarHostState provides snackbarHostState
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                scrimColor = Color(0x181C1917),
        drawerContent = {
            ChatHistoryDrawer(
                conversations = conversations,
                jarvisEnabled = jarvisEnabled,
                jarvisConversations = jarvisConversations,
                onNewJarvisChat = { agent ->
                    val currentId = currentConv?.id
                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                    }
                    conversationBackStack.clear()
                    val problem = com.example.gemini.data.jarvis.JarvisController.startTextChat(agent)
                    if (problem != null) android.widget.Toast.makeText(context, problem, android.widget.Toast.LENGTH_LONG).show()
                    else scope.launch { drawerState.close() }
                },
                enabledAgents = enabledAgents,
                currentConversationId = currentConv?.id,
                activeInstances = activeInstances,
                isLoading = isConversationsLoading,
                hasReceivedInitialSync = hasReceivedInitialSync,
                systemConnectionState = systemConnectionState,
                errorMessage = conversationError,
                isStreaming = isActivelyRunning,
                groupByWorkspace = groupChatsByWorkspace,
                showArchived = showArchivedChats,
                onToggleShowArchived = { viewModel.setShowArchivedChats(it) },
                onToggleGroupByWorkspace = { viewModel.setGroupChatsByWorkspace(it) },
                onRetry = { viewModel.retryConnections() },
                isOpen = drawerState.isOpen || drawerState.targetValue == DrawerValue.Open,
                onSelectConversation = { id ->
                    Log.d("CHAT_OPEN_DEBUG", "🎯 [ChatScreen] User selected conversation: id=$id")
                    keyboardController?.hide()
                    com.example.gemini.ui.browser.mcp.BrowserAgentIndicator.clearAll()
                    com.example.gemini.data.live.ChatContextBridge.isNewChatDraft = false
                    com.example.gemini.data.live.ChatContextBridge.explicitlySelectedChatId = null
                    focusManager.clearFocus(force = true)
                    val currentId = currentConv?.id
                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                    }
                    conversationBackStack.clear()
                    auraHomeVoice = false
                    viewModel.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onNewChat = {
                    com.example.gemini.ui.browser.mcp.BrowserAgentIndicator.clearAll()
                    com.example.gemini.data.live.ChatContextBridge.isNewChatDraft = true
                    com.example.gemini.data.live.ChatContextBridge.explicitlySelectedChatId = null
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                    val currentId = currentConv?.id
                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                    }
                    conversationBackStack.clear()
                    auraHomeVoice = false
                    viewModel.startNewChat()
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { id ->
                    ConversationScrollCache.clear(id)
                    conversationBackStack.removeAll { it.equals(id, ignoreCase = true) }
                    viewModel.deleteConversation(id)
                },
                onForkConversation = { id ->
                    conversationBackStack.clear()
                    viewModel.forkConversation(id)
                    scope.launch { drawerState.close() }
                },
                onTerminateInstance = { id ->
                    viewModel.terminateInstance(id)
                },
                onSearchQueryChange = { query ->
                    viewModel.searchConversations(query)
                },
                authInfo = agyAuthInfo,
                isAuthBusy = isAuthBusy,
                onLogin = {
                    viewModel.loginToAgyHub(force = true)
                },
                onLogout = {
                    viewModel.logoutFromAgyHub()
                },
                onCheckAuth = {
                    viewModel.checkAgyAuthStatus(userInitiated = true)
                },
                onCancelLogin = {
                    viewModel.cancelAgyLogin()
                },
                onOpenSettings = {
                    showSettingsDialog = true
                    scope.launch { drawerState.close() }
                },
                onOpenImages = {
                    scope.launch { drawerState.close() }
                    showImagesGalleryScreen = true
                },
                onOpenCustomize = {
                    scope.launch { drawerState.close() }
                    showCustomizeScreen = true
                },
                onOpenProjects = {
                    scope.launch { drawerState.close() }
                    showProjectPickerDialog = true
                },
                onOpenTasks = {
                    scope.launch { drawerState.close() }
                    requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.JARVIS_TASKS
                    showSettingsDialog = true
                },
                onOpenPlugins = {
                    scope.launch { drawerState.close() }
                    requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.MCP
                    showSettingsDialog = true
                },
                onOpenVoiceSettings = {
                    scope.launch { drawerState.close() }
                    requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.JARVIS
                    showSettingsDialog = true
                },
                onOpenThemes = null,
                agyEnabled =com.example.gemini.domain.model.AgentKind.AGY in enabledAgents,
                onOpenAccounts = { showAccountsDialog = true },
                accountsButton = {
                    com.example.gemini.ui.agents.AccountsButton(
                        agy = agyEntry,
                        claude = claudeEntry,
                        agyAuth = agyAuthInfo,
                        claudeStatus = claudeStatus,
                        onClick = { showAccountsDialog = true },
                        openCode = openCodeEntry,
                        codex = codexEntry,
                        codexEmail = codexAccount?.email,
                        directApi = apiKeyEntry
                    )
                },
                claudeActions = remember(viewModel) {
                    com.example.gemini.ui.drawer.ClaudeDrawerActions(
                        loadMessages = { id ->
                            if (viewModel.openCodeBackend.conversations.value.any { it.id == id }) viewModel.loadOpenCodeMessages(id)
                            else if (viewModel.codexBackend.conversations.value.any { it.id == id }) viewModel.loadCodexMessages(id)
                            else if (viewModel.directApiBackend.conversations.value.any { it.id == id }) viewModel.loadDirectApiMessages(id)
                            else viewModel.loadClaudeMessages(id)
                        },
                        rename = { id, title -> viewModel.renameConversation(id, title) },
                        archive = { id, archived -> viewModel.setConversationArchived(id, archived) },
                        restart = { id, onDone -> viewModel.claudeBackend.restartChat(id, onDone) }
                    )
                }
            )
        }
    ) {
        com.example.gemini.ui.agents.BridgeVersionDialog()
        if (pendingLoginUrl != null) {
            val targetUrl = pendingLoginUrl!!
            val remoteSignIn = AuthPreferences.currentRemoteMode
            var pastedCallback by remember(targetUrl) { mutableStateOf("") }
            var callbackStatus by remember(targetUrl) { mutableStateOf<String?>(null) }
            var callbackBusy by remember(targetUrl) { mutableStateOf(false) }
            LaunchedEffect(targetUrl) {
                if (!remoteSignIn) {
                    com.example.gemini.data.live.ChatContextBridge.openUrlInExternalChrome(context, targetUrl)
                }
            }
            AlertDialog(
                onDismissRequest = { viewModel.clearPendingLoginUrl() },
                title = {
                    Text(
                        text = "Sign In with Chrome",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Column {
                        Text(
                            text = "Antigravity requires Google authentication to access Gemini models.",
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (!remoteSignIn) {
                            Text(
                                text = "Do you want to open your browser to log in now?",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Text(
                                text = "1. Open the browser and sign in.\n" +
                                    "2. Your browser then shows an error page for localhost. That is expected: the sign-in " +
                                    "finishes on the server, not on this phone.\n" +
                                    "3. Copy that page's address from the address bar and paste it below.",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = pastedCallback,
                                onValueChange = { pastedCallback = it; callbackStatus = null },
                                label = { Text("Address starting with http://localhost") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            callbackStatus?.let {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = it,
                                    fontSize = 12.sp,
                                    color = if (it.startsWith("✓")) com.example.gemini.theme.AppColors.success else Color.Red
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (remoteSignIn) {
                            Button(
                                onClick = {
                                    callbackBusy = true
                                    callbackStatus = "Sending to the server…"
                                    viewModel.forwardLoginCallback(pastedCallback) { result ->
                                        callbackBusy = false
                                        result.fold(
                                            {
                                                callbackStatus = "✓ Sent. Finishing sign-in…"
                                                viewModel.clearPendingLoginUrl()
                                            },
                                            { callbackStatus = "✗ ${it.message}" }
                                        )
                                    }
                                },
                                enabled = pastedCallback.isNotBlank() && !callbackBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)
                            ) {
                                Text("Finish", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Button(
                            onClick = {
                                com.example.gemini.data.live.ChatContextBridge.openUrlInExternalChrome(context, targetUrl)
                                // a remote sign-in stays open for the paste step
                                if (!remoteSignIn) viewModel.clearPendingLoginUrl()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)
                        ) {
                            Text("Open Chrome", fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.clearPendingLoginUrl() }) {
                        Text("Cancel")
                    }
                }
            )
        }
        agyLoginIssue?.let { issue ->
            AlertDialog(
                onDismissRequest = { viewModel.clearAgyLoginIssue() },
                title = {
                    Text(
                        text = "Account Verification Required",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                },
                text = {
                    Text(
                        text = issue.message,
                        fontSize = 13.5.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(issue.verificationUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                android.util.Log.e("ChatScreen", "Failed to open browser: ${e.message}")
                            }
                            viewModel.clearAgyLoginIssue()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)
                    ) {
                        Text("Verify Account", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.clearAgyLoginIssue() }) {
                        Text("Cancel")
                    }
                }
            )
        }
        MaterialTheme(
            colorScheme = if (isAuraHome) androidx.compose.material3.lightColorScheme(
                primary = Color(0xFF151B2A),
                onPrimary = Color.White,
                secondary = Color(0xFF3478D4),
                background = Color(0xFFF8F8FA),
                onBackground = Color(0xFF171717),
                surface = Color.White,
                onSurface = Color(0xFF171B28),
                outline = Color(0xFFE1E1E5)
            ) else MaterialTheme.colorScheme,
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
        Scaffold(
            snackbarHost = {},
            topBar = {
                if (!isAuraHome) {
                    // The chat's title on the left, the agents' status dot with the project on the right. A thin line shows
                    // under the bar only once messages scroll beneath it.
                    val scrolledUnder by remember(listState) { derivedStateOf { listState.canScrollBackward } }
                    val topBarLineAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (scrolledUnder && messages.isNotEmpty()) 1f else 0f,
                        animationSpec = tween(180),
                        label = "top_bar_line"
                    )
                    val topBarLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    TopAppBar(
                    // shorter than Material's 64dp: one line of title and the small project pill need less
                    expandedHeight = 52.dp,
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        if (topBarLineAlpha > 0f) {
                            drawLine(
                                color = topBarLineColor.copy(alpha = topBarLineColor.alpha * topBarLineAlpha),
                                start = androidx.compose.ui.geometry.Offset(0f, size.height - 0.5f),
                                end = androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5f),
                                strokeWidth = 1f
                            )
                        }
                    },
                    title = {
                        if (isAuraHome) {
                            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                                com.example.gemini.ui.components.AuraModeToggle(
                                    currentMode = if (auraHomeVoice) "voice" else "chat",
                                    onModeSelected = { mode ->
                                        if (mode == "voice") {
                                            keyboardController?.hide()
                                            focusManager.clearFocus(force = true)
                                        } else {
                                            val bridge = com.example.gemini.data.live.ChatContextBridge
                                            if (!bridge.isNewChatDraft && bridge.explicitlySelectedChatId == null && currentConv?.title != "New Chat") {
                                                val activeId = bridge.activeVoiceConvId
                                                if (activeId != null && currentConv?.id != activeId) {
                                                    viewModel.selectConversation(activeId)
                                                }
                                            }
                                        }
                                        auraHomeVoice = (mode == "voice")
                                    }
                                )
                            }
                        } else {
                        val displayedChatTitle = remember(currentConv?.title, conversations, currentConv?.id) {
                            val fromList = conversations.firstOrNull { it.id == currentConv?.id }
                            val listTitle = fromList?.title?.takeIf {
                                it.isNotBlank() && it != "New Chat" && it != "Conversation"
                            }
                            val activeTitle = currentConv?.title?.takeIf {
                                it.isNotBlank() && it != "New Chat" && it != "Conversation"
                            }
                            listTitle ?: activeTitle ?: currentConv?.title?.takeIf { it.isNotBlank() } ?: "New Chat"
                        }

                        val isChatStarted = messages.isNotEmpty()
                        val displayedProjectName = remember(currentConv?.workspaceUri, isChatStarted, currentConv?.cloudProjectId, cloudProjects) {
                            val convUri = currentConv?.workspaceUri
                            if (currentConv?.isCloud == true) {
                                // an Antigravity cloud chat: its cloud project
                                "☁ " + (com.example.gemini.data.agent.agy.AgyCloud.projectName(currentConv?.cloudProjectId) ?: "Cloud")
                            } else if (!convUri.isNullOrBlank()) {
                                val clean = convUri.removePrefix("file://").trimEnd('/')
                                File(clean).name.ifBlank { "Workspace" }
                            } else {
                                if (isChatStarted) "Outside" else "Select Project"
                            }
                        }
                        val showStatusDot = isLocalToolsInstalled || AuthPreferences.currentRemoteMode ||
                            com.example.gemini.data.local.LocalEnvironmentManager.isInstalled(context) ||
                            systemConnectionState.status != com.example.gemini.data.remote.SystemStatus.OFFLINE
                        var statusMenuOpen by remember { mutableStateOf(false) }

                        // title on the left; "◐ project" and the new-chat button on the right. Title and project shorten
                        // with "…" and keep a gap between them and from the screen edge, so nothing runs into anything.
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // the real title fades in when the chat gets one (instead of jumping from "New Chat")
                            Crossfade(
                                targetState = displayedChatTitle,
                                animationSpec = tween(250),
                                label = "chat_title",
                                modifier = Modifier.weight(1f)
                            ) { chatTitle ->
                                Text(
                                    text = chatTitle,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Box {
                                // before the chat starts a tap picks the project; after, it shows the agents' status
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 150.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                        .clickable {
                                            if (!isChatStarted) showProjectPickerDialog = true
                                            else if (showStatusDot) statusMenuOpen = true
                                        }
                                        .padding(start = if (showStatusDot) 4.dp else 10.dp, end = if (isChatStarted) 10.dp else 4.dp, top = 3.dp, bottom = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (showStatusDot) {
                                        // upper half Antigravity, lower half Claude Code (one solid dot when they agree);
                                        // the dot itself always opens the agents' status, also before the chat starts
                                        // one slice per enabled agent (Antigravity, Claude Code, OpenCode)
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .clickable { statusMenuOpen = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            com.example.gemini.ui.agents.AgentStatusDot(
                                                colors = agentEntries.map { it.color },
                                                size = if (agentEntries.size > 2) 10.dp else 8.dp,
                                                pulsing = agentEntries.any { it.pending }
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }
                                    if (isAnyGenerationOrTaskActive) {
                                        // the screen is kept on (work is running): a sun, tap it to see why
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .clickable { screenAwakeInfoOpen = true },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LightMode,
                                                contentDescription = "Screen stays on",
                                                tint = com.example.gemini.theme.AppColors.warning,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            DropdownMenu(
                                                expanded = screenAwakeInfoOpen,
                                                onDismissRequest = { screenAwakeInfoOpen = false }
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .widthIn(min = 220.dp, max = 300.dp)
                                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.LightMode,
                                                            contentDescription = null,
                                                            tint = com.example.gemini.theme.AppColors.warning,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = "Screen stays on",
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "The screen won't turn off by itself while:",
                                                        fontSize = 12.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                                    )
                                                    screenAwakeReasons.forEach { reason ->
                                                        Text(
                                                            text = "• $reason",
                                                            fontSize = 12.5.sp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(top = 4.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    Text(
                                                        text = "It turns off normally again once this is done.",
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }
                                    Text(
                                        text = displayedProjectName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isChatStarted) 0.65f else 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!isChatStarted) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Choose project",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                                com.example.gemini.ui.agents.AgentStatusMenu(
                                    entries = agentEntries,
                                    expanded = statusMenuOpen,
                                    onDismiss = { statusMenuOpen = false },
                                    onOpenServerLogs = { showLocalServerOutputDialog = true },
                                    onRestartServer = { com.example.gemini.data.local.LocalServerManager.restartServer(context) }
                                )
                            }
                            // shortcut icons chosen in Settings > Appearance > Chat Header Icons (default: just New chat)
                            val headerShortcuts = chatHeaderItems.filter { id ->
                                when (id) {
                                    "newchat", "ide", "terminal", "browser" -> true
                                    "notes" -> onNavigateToNotes != null
                                    "files" -> onNavigateToFiles != null
                                    else -> false
                                }
                            }
                            if (headerShortcuts.isNotEmpty()) Spacer(modifier = Modifier.width(4.dp))
                            headerShortcuts.forEach { id ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            when (id) {
                                                "newchat" -> {
                                                    // same as the sidebar's New chat
                                                    val currentId = currentConv?.id
                                                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                                                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                                                    }
                                                    conversationBackStack.clear()
                                                    viewModel.startNewChat()
                                                }
                                                "ide" -> onNavigateToIde()
                                                "browser" -> onNavigateToBrowser()
                                                "notes" -> onNavigateToNotes?.invoke()
                                                "files" -> onNavigateToFiles?.invoke()
                                                "terminal" -> {
                                                    // like the floating switcher: needs SSH, server mode or the local Linux tools
                                                    val ready = useSshTerminal || AuthPreferences.currentRemoteMode ||
                                                        (isLocalToolsInstalled && isLocalToolsEnabled)
                                                    when {
                                                        ready -> onNavigateToTerminal()
                                                        isLocalToolsInstalled -> {
                                                            viewModel.setLocalToolsEnabled(true)
                                                            onNavigateToTerminal()
                                                        }
                                                        else -> showLocalToolsInstallDialog = true
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (id) {
                                            "ide" -> Icons.Outlined.Code
                                            "terminal" -> Icons.Outlined.Terminal
                                            "browser" -> Icons.Outlined.Language
                                            "notes" -> Icons.Outlined.EditNote
                                            "files" -> Icons.Outlined.FolderOpen
                                            else -> Icons.Outlined.AddComment
                                        },
                                        contentDescription = when (id) {
                                            "ide" -> "Open IDE"
                                            "terminal" -> "Open Terminal"
                                            "browser" -> "Open Browser"
                                            "notes" -> "Open Notes"
                                            "files" -> "Open Files"
                                            else -> "New chat"
                                        },
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        }
                    },
                    navigationIcon = {
                        if (isAuraHome) {
                            IconButton(
                                onClick = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    scope.launch { drawerState.open() }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                com.example.gemini.ui.components.StaggeredMenuIcon(tint = MaterialTheme.colorScheme.onSurface)
                            }
                        } else if (conversationBackStack.isNotEmpty()) {
                            IconButton(onClick = navigateBackConversation) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Open Drawer",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    },
                    actions = {
                        if (isAuraHome) {
                            IconButton(
                                onClick = {
                                    com.example.gemini.data.live.ChatContextBridge.isNewChatDraft = true
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    val currentId = currentConv?.id
                                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                                    }
                                    conversationBackStack.clear()
                                    viewModel.startNewChat()
                                    auraHomeVoice = false
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                com.example.gemini.ui.components.NewChatIcon(tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        // Browser, Terminal and the IDE are in the floating switcher (always on)
                        if (isInFloatingWindow) {
                            IconButton(onClick = onMinimizeWindow) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "Minimize to Bubble",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                )
                            }
                            IconButton(onClick = onOpenFullScreen) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = "Open Full Screen",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                            }
                        }
                        if (isDevModeEnabled && !isAuraHome) {
                            IconButton(onClick = { showChatTelemetryDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Analytics,
                                    contentDescription = "Chat Telemetry & Tokens",
                                    tint = ClaudeTerracotta
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                }
            },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isAuraHome) WindowInsets(0, 0, 0, 0) else WindowInsets.statusBars
        ) { paddingValues ->
            val pendingQuestion = remember(messages, isClaudeChat, isOpenCodeChat, isCodexChat) {
                com.example.gemini.ui.agents.findPendingQuestion(
                    currentConv?.agent ?: com.example.gemini.domain.model.AgentKind.AGY,
                    messages
                )
            }
            val chatFeedContent = @Composable { contentModifier: Modifier ->
                Box(
                    modifier = contentModifier
                ) {
                    val sysStatus = systemConnectionState.status
                    val isServerInitializing = sysStatus == com.example.gemini.data.remote.SystemStatus.STARTING || sysStatus == com.example.gemini.data.remote.SystemStatus.ACQUIRING_CSRF || (sysStatus == com.example.gemini.data.remote.SystemStatus.OFFLINE && isInitialGracePeriod)
                    val isServerStopped = sysStatus == com.example.gemini.data.remote.SystemStatus.OFFLINE && !isInitialGracePeriod
                    // Jarvis' chats are not in `conversations` (they are hidden and listed apart, under Jarvis), but they are
                    // existing chats too: while one loads, show the loading skeleton like for any other chat
                    val visibleMessages = remember(messages) {
                        messages.filter { it.content.isNotBlank() && it.role != MessageRole.SYSTEM }
                    }
                    val isExistingConversation = currentConv != null && currentConv?.title != "New Chat" &&
                        (conversations.any { it.id == currentConv?.id } || jarvisConversations.any { it.id == currentConv?.id })
                    val isExistingChat = visibleMessages.isEmpty() && isExistingConversation && isLoadingConversation
                    LaunchedEffect(currentConv?.id, isLoadingConversation, isExistingChat, visibleMessages.size, conversationError) {
                        Log.d("CHAT_OPEN_DEBUG", "🖥️ [ChatScreen Render] convId=${currentConv?.id}, title='${currentConv?.title}', isLoading=$isLoadingConversation, isExisting=$isExistingChat, msgCount=${messages.size}, visibleCount=${visibleMessages.size}, error=$conversationError, isServerStopped=$isServerStopped")
                    }

                    val isVoiceActive = isAuraHome && auraHomeVoice && isScreenVisible
                    val isVoicePaused = !isVoiceActive || drawerState.isOpen

                    if (isAuraHome) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val isVisible = auraHomeVoice
                                    alpha = if (isVisible) 1f else 0f
                                    translationX = if (isVisible) 0f else 20000f
                                }
                        ) {
                            com.example.gemini.ui.home.AuraVoiceWelcome(
                                userName = voiceGreetingName,
                                isPaused = isVoicePaused,
                                onActionTap = onActionTapAuraJarvis,
                                onActionDoubleTap = onActionDoubleTapAuraJarvis,
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .padding(top = 56.dp, bottom = 96.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isAuraHome) {
                                    Modifier.graphicsLayer {
                                        val isVisible = !auraHomeVoice
                                        alpha = if (isVisible) 1f else 0f
                                        translationX = if (isVisible) 0f else -20000f
                                    }
                                } else Modifier
                            )
                    ) {
                        if (!isAuraHome && auraHomeVoice) {
                            com.example.gemini.ui.home.AuraVoiceWelcome(
                                userName = voiceGreetingName,
                                isPaused = isVoicePaused,
                                onActionTap = onActionTapAuraJarvis,
                                onActionDoubleTap = onActionDoubleTapAuraJarvis
                            )
                        } else if (isExistingChat) {
                            com.example.gemini.ui.components.ConversationLoadingSkeleton()
                        } else if (!conversationError.isNullOrBlank() && visibleMessages.isEmpty() && (isExistingConversation || currentConv != null)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Unable to Load Chat",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                SelectionContainer {
                                    Text(
                                        text = conversationError ?: "Failed to load conversation messages.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(
                                    onClick = {
                                        val convId = currentConv?.id
                                        if (!convId.isNullOrBlank()) {
                                            viewModel.selectConversation(convId)
                                        } else {
                                            viewModel.retryConnections()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry", fontSize = 13.5.sp)
                                }
                            }
                        } else if (isAgyChat && isServerStopped && visibleMessages.isEmpty()) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                val minHeight = maxHeight
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(emptyScrollState)
                                        .heightIn(min = minHeight)
                                        .statusBarsPadding()
                                        .imePadding()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 24.dp)
                                        .padding(top = 56.dp, bottom = 92.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (isFreshNewChat) {
                                        com.example.gemini.ui.components.AgentPicker(
                                            selected = currentConv?.agent ?: newChatAgent,
                                            onSelect = pickAgent,
                                            modifier = Modifier.padding(bottom = 20.dp),
                                            agents = enabledAgents,
                                            statusColors = agentEntries.associate { it.agent to it.color }
                                        )
                                    }
                                    com.example.gemini.ui.components.ServerStoppedPromptCard()
                                }
                            }
                        } else if (isAgyChat && isServerInitializing && visibleMessages.isEmpty()) {
                            if (isFreshNewChat && enabledAgents.size > 1) {
                                // a new chat keeps its agent picker while Antigravity starts (Claude can be picked and used
                                // meanwhile); before, the whole view was replaced and the picker vanished until the hub was up
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    val minHeight = maxHeight
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .verticalScroll(emptyScrollState)
                                            .heightIn(min = minHeight)
                                            .padding(horizontal = 24.dp, vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        com.example.gemini.ui.components.AgentPicker(
                                            selected = currentConv?.agent ?: newChatAgent,
                                            onSelect = pickAgent,
                                            modifier = Modifier.padding(bottom = 20.dp),
                                            agents = enabledAgents,
                                            statusColors = agentEntries.associate { it.agent to it.color }
                                        )
                                        com.example.gemini.ui.components.EngineWarmingUpView()
                                    }
                                }
                            } else {
                                com.example.gemini.ui.components.EngineWarmingUpView()
                            }
                        } else if (visibleMessages.isEmpty()) {
                            val needsAgentSetup = (isClaudeChat && claudeChatState != com.example.gemini.data.agent.claude.ClaudeStatus.READY) ||
                                (isOpenCodeChat && openCodeState != com.example.gemini.data.agent.opencode.OpenCodeState.READY) ||
                                (isCodexChat && codexState != com.example.gemini.data.agent.codex.CodexState.READY) ||
                                (isApiKeyChat && directApiConfigured.isEmpty())
                            if (isAuraHome && !needsAgentSetup) {
                                com.example.gemini.ui.home.AuraChatWelcome(
                                    onPromptSelected = { prompt ->
                                        inputState.setTextAndPlaceCursorAtEnd(prompt)
                                    },
                                    agentHeader = null
                                )
                            } else {
                                BoxWithConstraints(
                                    modifier = Modifier.fillMaxSize()
                                ) {
                            val minHeight = maxHeight
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(emptyScrollState)
                                    .heightIn(min = minHeight)
                                    .statusBarsPadding()
                                    .imePadding()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 56.dp, bottom = 92.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (isFreshNewChat) {
                                    com.example.gemini.ui.components.AgentPicker(
                                        selected = currentConv?.agent ?: newChatAgent,
                                        onSelect = pickAgent,
                                        modifier = Modifier.padding(bottom = 20.dp),
                                        agents = enabledAgents,
                                        statusColors = agentEntries.associate { it.agent to it.color }
                                    )
                                }

                                if (!isNetworkConnected) {
                                    com.example.gemini.ui.components.NewChatOfflinePromptCard(
                                        modifier = Modifier.padding(bottom = 20.dp)
                                    )
                                }

                                if (isClaudeChat && claudeChatState != com.example.gemini.data.agent.claude.ClaudeStatus.READY) {
                                    com.example.gemini.ui.claude.ClaudeStatusPrompt(
                                        state = claudeChatState,
                                        error = claudeStatusError,
                                        onSignIn = { showClaudeLogin = true },
                                        onSetup = openClaudeSetup,
                                        onRestartServer = { com.example.gemini.data.local.LocalServerManager.restartServer(context) },
                                        onRetry = { viewModel.claudeAccount.refreshStatus() },
                                        onServerLogs = { showLocalServerOutputDialog = true },
                                        serverStarting = serverRestarting
                                    )
                                } else if (isOpenCodeChat && openCodeState != com.example.gemini.data.agent.opencode.OpenCodeState.READY) {
                                    com.example.gemini.ui.agents.AgentSetupPrompt(
                                        agent = com.example.gemini.domain.model.AgentKind.OPENCODE,
                                        title = when (openCodeState) {
                                            com.example.gemini.data.agent.opencode.OpenCodeState.CHECKING -> "Starting OpenCode…"
                                            com.example.gemini.data.agent.opencode.OpenCodeState.NOT_INSTALLED -> "OpenCode is not installed"
                                            else -> "OpenCode is unavailable"
                                        },
                                        message = if (openCodeState == com.example.gemini.data.agent.opencode.OpenCodeState.CHECKING)
                                            "Waiting for the server to come up. This takes a few seconds after the app opens."
                                        else openCodeEntry?.detail ?: openCodeState.label,
                                        statusColor = openCodeEntry?.color,
                                        actionLabel = openCodeEntry?.action?.label,
                                        onAction = { openCodeEntry?.action?.onClick?.invoke() },
                                        secondaryLabel = if (openCodeState == com.example.gemini.data.agent.opencode.OpenCodeState.CHECKING) null else "Server logs",
                                        onSecondary = { showLocalServerOutputDialog = true }
                                    )
                                } else if (isCodexChat && codexState != com.example.gemini.data.agent.codex.CodexState.READY) {
                                    com.example.gemini.ui.agents.AgentSetupPrompt(
                                        agent = com.example.gemini.domain.model.AgentKind.CODEX,
                                        title = when (codexState) {
                                            com.example.gemini.data.agent.codex.CodexState.CHECKING -> "Starting Codex…"
                                            com.example.gemini.data.agent.codex.CodexState.NOT_INSTALLED -> "Codex is not installed"
                                            com.example.gemini.data.agent.codex.CodexState.SIGNED_OUT -> "Sign in to Codex"
                                            else -> "Codex is unavailable"
                                        },
                                        message = if (codexState == com.example.gemini.data.agent.codex.CodexState.CHECKING)
                                            "Waiting for the server to come up. This takes a few seconds after the app opens."
                                        else codexEntry?.detail ?: codexState.label,
                                        statusColor = codexEntry?.color,
                                        actionLabel = codexEntry?.action?.label,
                                        onAction = { codexEntry?.action?.onClick?.invoke() },
                                        secondaryLabel = if (codexState == com.example.gemini.data.agent.codex.CodexState.CHECKING) null else "Server logs",
                                        onSecondary = { showLocalServerOutputDialog = true }
                                    )
                                } else if (isApiKeyChat && directApiConfigured.isEmpty()) {
                                    com.example.gemini.ui.agents.AgentSetupPrompt(
                                        agent = com.example.gemini.domain.model.AgentKind.API_KEY,
                                        title = "Add an API key",
                                        message = "Connect directly using your own OpenAI, SuperGrok (xAI), Anthropic, OpenRouter, Google Gemini, or custom API key.",
                                        statusColor = apiKeyEntry?.color,
                                        actionLabel = "Open API Key Settings",
                                        onAction = {
                                            openApiKeySettings = true
                                            showSettingsDialog = true
                                        }
                                    )
                                } else when (if (isClaudeChat || isOpenCodeChat || isCodexChat || isApiKeyChat) null else systemConnectionState.status) {
                                    com.example.gemini.data.remote.SystemStatus.CHECKING_AUTH -> {
                                        com.example.gemini.ui.components.NewChatCheckingAuthPromptCard()
                                    }
                                    com.example.gemini.data.remote.SystemStatus.UNAUTHENTICATED -> {
                                        if (isNetworkConnected) {
                                            com.example.gemini.ui.components.NewChatSignInPromptCard(
                                                onSignInClick = { viewModel.loginToAgyHub(force = true) },
                                                onTryOpenCodeFree = { viewModel.activateOpenCodeFreeQuickStart() }
                                            )
                                        }
                                    }
                                    else -> if (isJarvisTextChat) {
                                        com.example.gemini.ui.jarvis.JarvisChatWelcome { example ->
                                            inputState.setTextAndPlaceCursorAtEnd(example)
                                        }
                                    } else if (currentConv?.title?.startsWith("Voice Session", ignoreCase = true) == true ||
                                        currentConv?.id == com.example.gemini.data.live.ChatContextBridge.activeVoiceConvId ||
                                        com.example.gemini.data.live.VoiceSessionStore.hasSession(currentConv?.id ?: "")) {
                                        Icon(
                                            imageVector = Icons.Outlined.Mic,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = currentConv?.title ?: "Voice Session",
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = if (currentConv?.id == com.example.gemini.data.live.ChatContextBridge.activeVoiceConvId)
                                                "Voice session active — speak anytime, your conversation will appear here live."
                                            else
                                                "Voice session saved. Everything spoken in this session is preserved.",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(
                                            text = "How can I help you today?",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Ask a question, brainstorm ideas, or start coding",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                    } else {
                        val currentDensity = androidx.compose.ui.platform.LocalDensity.current
                        val customDensity = remember(currentDensity, chatFontScale) {
                            androidx.compose.ui.unit.Density(
                                density = currentDensity.density,
                                fontScale = currentDensity.fontScale * chatFontScale
                            )
                        }

                        val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        val imeBottomPadding = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
                        val dynamicComposerBottom = if (composerOverlayHeightPx > 0) {
                            with(currentDensity) { composerOverlayHeightPx.toDp() } + 12.dp
                        } else {
                            navBottomPadding + 132.dp
                        }

                        CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalDensity provides customDensity,
                            com.example.gemini.ui.components.LocalQuestionPanelActive provides true
                        ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                    contentPadding = if (isAuraHome) {
                                        PaddingValues(
                                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 58.dp,
                                            bottom = maxOf(navBottomPadding + 132.dp, dynamicComposerBottom) + imeBottomPadding
                                        )
                                    } else {
                                        PaddingValues(top = 12.dp, bottom = 56.dp)
                                    }
                                ) {
                                    items(
                                        items = feedItems,
                                        key = { it.key },
                                        contentType = { it.contentType }
                                    ) { feedItem ->
                                        when (feedItem) {
                                        is ChatFeedItem.Summary -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                if (feedItem.message.isStreaming) {
                                                    LiveSummarizingCard(
                                                        modelName = summarizingModelName,
                                                        pendingQueuedMessage = pendingQueuedUserMessage
                                                    )
                                                } else {
                                                    ActiveContextSummaryCard(
                                                        summaryText = feedItem.message.content,
                                                        onEditSummary = { viewModel.updateSummaryMessage(feedItem.message.id, it) },
                                                        onDeleteSummary = { viewModel.deleteSummaryMessage(feedItem.message.id) }
                                                    )
                                                }
                                            }
                                        }
                                        is ChatFeedItem.Divider -> Unit
                                        is ChatFeedItem.VoiceCall -> com.example.gemini.ui.voice.VoiceCallMarker(feedItem) {
                                            if (feedItem.live) com.example.gemini.data.voice.AgyVoiceCall.setMinimized(false)
                                            else openVoiceTranscript = feedItem.record
                                        }
                                        is ChatFeedItem.JarvisEvent -> com.example.gemini.ui.jarvis.JarvisEventCard(
                                            raw = feedItem.message.content,
                                            onOpenChat = openJarvisLinkedChat
                                        )
                                        is ChatFeedItem.StepGroup -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                            ) {
                                                StepGroupPill(
                                                    group = feedItem,
                                                    onToggle = {
                                                        val k = "steps_${feedItem.id}"
                                                        expandedStepGroups = if (k in expandedStepGroups) expandedStepGroups - k else expandedStepGroups + k
                                                    }
                                                )
                                            }
                                        }
                                        is ChatFeedItem.User -> {
                                            val willDeleteOutput = messages.lastOrNull()?.id != feedItem.message.id
                                            UserMessageBubble(
                                                message = feedItem.message,
                                                isLastUserMessage = true,
                                                isDevModeEnabled = isDevModeEnabled,
                                                onEdit = { targetMsg ->
                                                    if (willDeleteOutput) {
                                                        pendingMessageAction = PendingMessageAction(MessageActionType.EDIT, targetMsg)
                                                    } else {
                                                        viewModel.revertAndEditLastUserMessage(targetMsg) { restoredText ->
                                                            inputState.setTextAndPlaceCursorAtEnd(restoredText)
                                                        }
                                                    }
                                                },
                                                onViewRawPayload = { payloadJson ->
                                                    showRawPayloadDialog = payloadJson
                                                }
                                            )
                                        }
                                        is ChatFeedItem.AssistantThinking -> {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 2.dp)
                                            ) {
                                                ThinkingAccordion(
                                                    thoughtText = feedItem.thoughtText,
                                                    durationMs = feedItem.durationMs,
                                                    isStreaming = feedItem.isStreaming
                                                )
                                            }
                                        }
                                        is ChatFeedItem.AssistantBlock -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp)
                                            ) {
                                                val isTool = feedItem.block is MarkdownBlock.AgentTool
                                                MarkdownBlockView(
                                                    block = feedItem.block,
                                                    onApproveTool = if (isTool) { { toolCall -> viewModel.approveAndExecuteTerminalTool(toolCall, feedItem.messageId) } } else null,
                                                    onRejectTool = if (isTool) { { toolCall -> if (toolCall.toolType == ToolType.ASK_CHOICE) viewModel.cancelUserChoices(toolCall, feedItem.messageId) else viewModel.rejectTerminalTool(toolCall, feedItem.messageId) } } else null,
                                                    onTerminateTool = if (isTool) { { toolCall -> viewModel.terminateRunningTerminalTool(toolCall, feedItem.messageId) } } else null,
                                                    onSubmitChoices = if (isTool) { { toolCall, responses, summaryPayload -> viewModel.submitUserChoices(toolCall, feedItem.messageId, responses, summaryPayload) } } else null,
                                                    onSkipChoices = if (isTool) { { toolCall, responses -> viewModel.skipUserChoices(toolCall, feedItem.messageId, responses) } } else null
                                                )
                                            }
                                        }
                                        // with the working animation on, the working row below replaces these dots
                                        is ChatFeedItem.AssistantTyping -> Unit
                                        is ChatFeedItem.AssistantFooter -> {
                                            AssistantMessageFooter(
                                                message = feedItem.message,
                                                modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = null, fadeOutSpec = null),
                                                isDevModeEnabled = isDevModeEnabled,
                                                onRetry = { targetMsg ->
                                                    viewModel.retryMessage(targetMsg.id)
                                                    userSentMessageTrigger++
                                                },
                                                onViewRawPayload = { payloadJson ->
                                                    showRawPayloadDialog = payloadJson
                                                }
                                            )
                                        }
                                        is ChatFeedItem.StreamingMessage -> {
                                            MessageBubble(
                                                message = feedItem.message,
                                                modelId = selectedModelId,
                                                isDevModeEnabled = isDevModeEnabled,
                                                onApproveTool = { toolCall, msgId ->
                                                    viewModel.approveAndExecuteTerminalTool(toolCall, msgId)
                                                },
                                                onRejectTool = { toolCall, msgId ->
                                                    if (toolCall.toolType == ToolType.ASK_CHOICE) {
                                                        viewModel.cancelUserChoices(toolCall, msgId)
                                                    } else {
                                                        viewModel.rejectTerminalTool(toolCall, msgId)
                                                    }
                                                },
                                                onTerminateTool = { toolCall, msgId ->
                                                    viewModel.terminateRunningTerminalTool(toolCall, msgId)
                                                },
                                                onSubmitChoices = { toolCall, msgId, responses, summaryPayload ->
                                                    viewModel.submitUserChoices(toolCall, msgId, responses, summaryPayload)
                                                },
                                                onSkipChoices = { toolCall, msgId, responses ->
                                                    viewModel.skipUserChoices(toolCall, msgId, responses)
                                                },
                                                summarizingModelName = summarizingModelName,
                                                pendingQueuedUserMessage = pendingQueuedUserMessage,
                                                onShowArtifacts = { showArtifactsDrawer = true },
                                                artifactsCount = artifacts.size
                                            )
                                        }
                                        }
                                    }

                                    if (showWorkingRow) {
                                        item(key = "working_spinner", contentType = "working_spinner") {
                                            com.example.gemini.ui.components.AgentWorkingSpinner(
                                                color = if (isClaudeChat) com.example.gemini.ui.components.ClaudeAccent else if (isOpenCodeChat) com.example.gemini.ui.components.OpenCodeAccent else if (isCodexChat) com.example.gemini.ui.components.CodexAccent else com.example.gemini.ui.components.AgyAccent,
                                                compacting = isClaudeChat && claudeCompacting,
                                                // leaves in the frame the reply's footer arrives, which fades in in its place
                                                modifier = Modifier.animateItem(fadeInSpec = tween(180), placementSpec = null, fadeOutSpec = null)
                                            )
                                        }
                                    }
                                }
                        }
                    }
                }

                // Floating "Scroll to latest message" button scoped strictly inside active Chat LazyColumn
                val showScrollToBottom by remember(
                    listState,
                    isScreenVisible,
                    auraHomeVoice,
                    visibleMessages.size,
                    feedItems.size,
                    isDrawerOpen,
                    showCustomizeScreen,
                    showImagesGalleryScreen,
                    pendingQuestion
                ) {
                    derivedStateOf {
                        isScreenVisible &&
                            !auraHomeVoice &&
                            visibleMessages.isNotEmpty() &&
                            feedItems.isNotEmpty() &&
                            listState.canScrollForward &&
                            !isAtBottom &&
                            !isDrawerOpen &&
                            !showCustomizeScreen &&
                            !showImagesGalleryScreen &&
                            pendingQuestion == null
                    }
                }

                AnimatedVisibility(
                    visible = showScrollToBottom,
                    enter = fadeIn(animationSpec = tween(150)) + scaleIn(initialScale = 0.8f, animationSpec = tween(150)),
                    exit = fadeOut(animationSpec = tween(150)) + scaleOut(targetScale = 0.8f, animationSpec = tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = if (isAuraHome) {
                                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 92.dp
                            } else {
                                14.dp
                            }
                        )
                ) {
                    val isDark = isAppInDarkTheme()
                    Surface(
                        onClick = {
                            scope.launch {
                                try {
                                    if (feedItems.isNotEmpty()) {
                                        listState.animateScrollToItem(maxOf(0, feedItems.size - 1))
                                    }
                                } catch (e: Exception) {
                                    Log.w("ChatScreen", "Scroll to bottom failed: ${e.message}")
                                }
                            }
                        },
                        shape = CircleShape,
                        color = if (isDark) Color(0xFF2A2A2C) else Color.White,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF3A3A3C) else Color(0xFFE5E7EB)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Scroll to latest message",
                                tint = if (isDark) Color(0xFFD1D1D6) else Color(0xFF4A4A4E),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

            val slashMentionOverlays = @Composable {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Floating Slash Commands & Skills Autocomplete Suggestions
                    val slash = slashTrigger
                    val slashIndex = slash?.index ?: -1
                    val isSlashActive = slash != null
                    val slashQuery = slash?.query ?: ""

                    // `/plu:` browses custom Aura AI plugins and their skills; custom commands join the normal list
                    val customCommands by remember(isSlashActive) {
                        derivedStateOf {
                            if (isSlashActive) com.example.gemini.data.remote.CustomSlashCommands.commands.toList() else emptyList()
                        }
                    }
                    val installedPlugins by remember(isSlashActive) {
                        derivedStateOf {
                            if (isSlashActive) com.example.gemini.ui.browser.BrowserExtensionManager.instance.extensions.toList() else emptyList()
                        }
                    }
                    val slashSuggestions = remember(slashQuery, effectiveSlashCommands, isSlashActive, customCommands, installedPlugins) {
                        if (!isSlashActive) emptyList()
                        else if (slashQuery.startsWith("plu:", ignoreCase = true)) com.example.gemini.data.remote.PromptExpansion.pluginSuggestions(slashQuery.substring(4))
                        else {
                            (com.example.gemini.data.remote.PromptExpansion.baseSlashItems() + effectiveSlashCommands).filter { item ->
                                slashQuery.isBlank() ||
                                    item.name.contains(slashQuery, ignoreCase = true) ||
                                    item.command.removePrefix("/").contains(slashQuery, ignoreCase = true) ||
                                    item.description.contains(slashQuery, ignoreCase = true)
                            }
                        }
                    }

                    // a Claude command that needs no argument runs on tap (when nothing else is typed and no turn runs)
                    val slashRunsOnTap = remember(
                        isClaudeChat,
                        isCodexChat,
                        slash?.nothingBefore,
                        isActivelyRunning,
                        attachments.isEmpty()
                    ) {
                        { item: com.example.gemini.data.remote.SlashCommandItem ->
                            (isClaudeChat || (isCodexChat && item.type == "command")) &&
                                item.type != "app" &&
                                item.type != "plugin" &&
                                item.type != "custom" &&
                                item.argumentHint.isBlank() &&
                                (slash == null || slash.nothingBefore) &&
                                !isActivelyRunning &&
                                attachments.isEmpty()
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = slashSuggestions.isNotEmpty(),
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        SlashCommandOverlay(
                            items = slashSuggestions,
                            query = slashQuery,
                            runsOnTap = slashRunsOnTap,
                            onPick = { item ->
                                val before = inputState.text.substring(0, slashIndex)
                                val appCmd = if (isClaudeChat && item.type == "app") claudeBackend.appCommand(item.command) else null
                                val codexCmd = if (isCodexChat && item.type == "app") codexBackend.appCommand(item.command) else null
                                when {
                                    codexCmd != null -> {
                                        inputState.setTextAndPlaceCursorAtEnd(before)
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        handleCodexCommand(codexCmd)
                                    }
                                    appCmd != null -> {
                                        inputState.setTextAndPlaceCursorAtEnd(before)
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        handleClaudeCommand(appCmd)
                                    }
                                    slashRunsOnTap(item) -> {
                                        // e.g. /compact: Claude Code runs a command sent as a message
                                        viewModel.sendMessage(item.command)
                                        userSentMessageTrigger++
                                        viewModel.clearDraft(activeConversationKey)
                                        inputState.clearText()
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                    }
                                    else -> {
                                        // "/plu:" and "/plu:<plugin>:" keep the picker open for the next level
                                        val newText = if (item.command.endsWith(":")) "$before${item.command}" else "$before${item.command} "
                                        inputState.setTextAndPlaceCursorAtEnd(newText)
                                    }
                                }
                            }
                        )
                    }

                    // Floating File Autocomplete Suggestions when user types @
                    val mention = mentionTrigger
                    val atIndex = mention?.index ?: -1
                    val isAtMentioning = mention != null
                    val atQuery = mention?.query ?: ""

                    val roleSuggestions = remember(atQuery, isAtMentioning) {
                        if (!isAtMentioning) emptyList()
                        else com.example.gemini.data.remote.MultiAgentSwarmRoles.suggestions(atQuery)
                    }

                    val fileSuggestions = remember(atQuery, chatProjectFiles, isAtMentioning) {
                        if (!isAtMentioning || chatProjectFiles.isEmpty()) emptyList()
                        else {
                            chatProjectFiles.filter { file ->
                                !file.isDir && (atQuery.isBlank() || file.name.contains(atQuery, ignoreCase = true) || file.path.contains(atQuery, ignoreCase = true))
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = roleSuggestions.isNotEmpty() || fileSuggestions.isNotEmpty(),
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            shadowElevation = 8.dp,
                            tonalElevation = 6.dp
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .padding(vertical = 4.dp)
                            ) {
                                items(roleSuggestions, key = { role -> "role_${role.handle}" }) { role ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val newText = inputState.text.substring(0, atIndex) + "@${role.handle} "
                                                inputState.setTextAndPlaceCursorAtEnd(newText)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (role.handle == "swarm" || role.handle == "team") Icons.Outlined.AutoAwesome else Icons.Outlined.SmartToy,
                                            contentDescription = null,
                                            tint = com.example.gemini.ui.components.OpenCodeAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "@${role.handle}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${role.title} — ${role.subtitle}",
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                items(fileSuggestions, key = { file -> file.path }) { file ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                val newText = inputState.text.substring(0, atIndex) + "@${file.path} "
                                                inputState.setTextAndPlaceCursorAtEnd(newText)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = ClaudeTerracotta,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = file.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = file.path,
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val chatBottomSection = @Composable {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Dynamic Bridge / Project / Model Initialization Banner
                    AnimatedVisibility(
                    visible = isAgyChat && !bridgeStatusMessage.isNullOrBlank(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 3.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, ClaudeTerracotta.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = ClaudeTerracotta
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = bridgeStatusMessage ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Disconnection / Reconnecting Inline Banner (Compact, non-intrusive with Reconnect & Dismiss actions)
                val shouldShowBanner = isAgyChat && !auraHomeVoice && !isBridgeBannerDismissed &&
                    (bridgeUiState is AntigravityBridgeUiState.Error || isReconnecting)

                AnimatedVisibility(
                    visible = shouldShowBanner,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    val currentError = bridgeUiState as? AntigravityBridgeUiState.Error
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 3.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isReconnecting) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, if (isReconnecting) MaterialTheme.colorScheme.outline.copy(alpha = 0.2f) else MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                if (isReconnecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(MaterialTheme.colorScheme.error, CircleShape)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isReconnecting) "Connecting to Antigravity..." else (currentError?.reason ?: "Antigravity Disconnected"),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isReconnecting) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isReconnecting) {
                                    TextButton(
                                        onClick = {
                                            isBridgeBannerDismissed = false
                                            viewModel.retryConnections()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Reconnect",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                if (currentError?.canDismiss != false) {
                                    IconButton(
                                        onClick = { isBridgeBannerDismissed = true },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss",
                                            modifier = Modifier.size(14.dp),
                                            tint = if (isReconnecting) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Agent prompts docked above the input (both agents): permission requests, then questions
                val approvalItems = remember(pendingApprovals, claudePending, openCodePending, codexPending, isClaudeChat, isOpenCodeChat, isCodexChat) {
                    if (isCodexChat) {
                        com.example.gemini.ui.codex.codexApprovalItems(codexPending, codexBackend, messages)
                    } else if (isOpenCodeChat) {
                        com.example.gemini.ui.opencode.openCodeApprovalItems(openCodePending, openCodeBackend)
                    } else if (isClaudeChat) {
                        com.example.gemini.ui.claude.claudeApprovalItems(claudePending, claudeBackend)
                    } else {
                        com.example.gemini.ui.agents.agyApprovalItems(
                            pendingApprovals,
                            onApprove = { toolCall, msgId, scope -> viewModel.approveAndExecuteTerminalTool(toolCall, msgId, scope) },
                            onReject = { toolCall, msgId, reason -> viewModel.rejectTerminalTool(toolCall, msgId, reason) }
                        )
                    }
                }
                // keep the last requests on screen while the panel animates away
                val lastApprovalItems = remember { arrayOf(emptyList<com.example.gemini.ui.agents.ApprovalItem>()) }
                SideEffect { if (approvalItems.isNotEmpty()) lastApprovalItems[0] = approvalItems }
                AnimatedVisibility(
                    visible = approvalItems.isNotEmpty(),
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    com.example.gemini.ui.agents.AgentApprovalPanel(
                        items = approvalItems.ifEmpty { lastApprovalItems[0] },
                        onAllowAll = if (isCodexChat) {
                            { codexPending.forEach { codexBackend.approve(it.key) } }
                        } else if (isOpenCodeChat) {
                            { openCodePending.forEach { openCodeBackend.replyPermission(it.id, "once") } }
                        } else if (isClaudeChat) {
                            { claudePending.filter { it.toolName != "ExitPlanMode" }.forEach { claudeBackend.approveToolAlways(it.toolUseId, -1) } }
                        } else {
                            { viewModel.approveAllPendingTools(pendingApprovals) }
                        },
                        onDenyAll = if (isCodexChat) {
                            { codexPending.forEach { codexBackend.deny(it.key) } }
                        } else if (isOpenCodeChat) {
                            { openCodePending.forEach { openCodeBackend.replyPermission(it.id, "reject") } }
                        } else if (isClaudeChat) {
                            { claudePending.forEach { claudeBackend.rejectToolById(it.toolUseId, null) } }
                        } else {
                            { viewModel.rejectAllPendingTools(pendingApprovals) }
                        }
                    )
                }

                // Question panel is anchored cleanly at Alignment.BottomCenter of the screen container below.

                // Claude Code chat: status notice (the empty chat shows the full prompt instead) and chat controls
                if (isClaudeChat && !auraHomeVoice) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = claudeStartup != null,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        com.example.gemini.ui.claude.ClaudeStartupNotice(claudeStartup ?: "")
                    }
                    if (messages.isNotEmpty() && !serverRestarting) {
                        com.example.gemini.ui.claude.ClaudeStatusBanner(
                            state = claudeChatState,
                            onSignIn = { showClaudeLogin = true },
                            onSetup = openClaudeSetup,
                            onRestartServer = { com.example.gemini.data.local.LocalServerManager.restartServer(context) },
                            onRetry = { viewModel.claudeAccount.refreshStatus() }
                        )
                    }
                    com.example.gemini.ui.claude.ClaudeControlsStrip(claudeBackend, viewModel.claudePrefs)
                }
                if (isOpenCodeChat && !auraHomeVoice) {
                    com.example.gemini.ui.opencode.OpenCodeControlsStrip(
                        backend = openCodeBackend,
                        onSelectModel = { showModelSelector = true },
                        onOpenProviders = {
                            openCodeSettingsPage = com.example.gemini.ui.opencode.OpenCodeSettingsPage.PROVIDERS
                            showSettingsDialog = true
                        }
                    )
                }
                if (isCodexChat && !auraHomeVoice) {
                    com.example.gemini.ui.codex.CodexControlsStrip(
                        backend = codexBackend,
                        onSelectModel = { showModelSelector = true }
                    )
                }
                if (isApiKeyChat && !auraHomeVoice) {
                    com.example.gemini.ui.apikey.ApiKeyControlsStrip(
                        backend = directApiBackend,
                        onSelectModel = { showModelSelector = true },
                        onOpenSettings = {
                            openApiKeySettings = true
                            showSettingsDialog = true
                        }
                    )
                }

                // Jarvis chat: cute floating robot badge for mission & tasks dialog
                if (jarvisEnabled && !auraHomeVoice && currentConv != null && (isJarvisTextChat || jarvisConversations.any { it.id == currentConv?.id })) {
                    val jarvisToolsMissing = remember(messages) {
                        messages.lastOrNull { it.role == com.example.gemini.domain.model.MessageRole.ASSISTANT }?.content
                            ?.contains(com.example.gemini.data.jarvis.JarvisSkill.MCP_MISSING) == true
                    }
                    com.example.gemini.ui.jarvis.JarvisMissionFloatingBadge(
                        chatId = currentConv!!.id,
                        onOpenChat = openJarvisLinkedChat,
                        toolsMissing = jarvisToolsMissing,
                        modifier = Modifier.padding(start = 16.dp, bottom = 4.dp)
                    )
                }



                // an Antigravity cloud chat: its project, web preview, run a command, the chat on the web
                if (isAgyChat && !auraHomeVoice && currentConv?.isCloud == true) {
                    com.example.gemini.ui.cloud.CloudChatStrip(
                        projectName = cloudProjects.firstOrNull { it.id == currentConv?.cloudProjectId }?.name,
                        onProject = { showCloudProjects = true },
                        onPreview = {
                            if (messages.isEmpty()) com.example.gemini.ui.components.AppToastHelper.showToast(
                                "Send the cloud agent a message first: its VM starts with the chat.", com.example.gemini.ui.components.ChatToastType.INFO
                            ) else showCloudPreview = true
                        },
                        onRunCommand = { showCloudRunCommand = true }
                    )
                }


                // a minimized Antigravity voice call
                com.example.gemini.ui.voice.AgyVoiceCallPill(
                    agentWorking = isActivelyRunning && currentConv?.id == voiceCall.conversationId
                )

                val chatInputBarComposable = @Composable {
                    ChatInputBar(
                        isOnline = if (isCodexChat) codexState != com.example.gemini.data.agent.codex.CodexState.OFFLINE && codexState != com.example.gemini.data.agent.codex.CodexState.NOT_INSTALLED && codexState != com.example.gemini.data.agent.codex.CodexState.DISABLED && codexState != com.example.gemini.data.agent.codex.CodexState.OUTDATED
                            else if (isOpenCodeChat) !openCodeState.isBlocking else if (isClaudeChat) !claudeState.isBlocking else systemConnectionState.canSend,
                        isAuth = if (isCodexChat) codexState != com.example.gemini.data.agent.codex.CodexState.SIGNED_OUT else if (isOpenCodeChat) true else if (isClaudeChat) claudeChatState != com.example.gemini.data.agent.claude.ClaudeStatus.SIGNED_OUT && claudeChatState != com.example.gemini.data.agent.claude.ClaudeStatus.SIGNING_IN else systemConnectionState.isAuth,
                        offlineMessage = if (isCodexChat) when (codexState) {
                            com.example.gemini.data.agent.codex.CodexState.NOT_INSTALLED -> "Intelligent CLI is not installed yet. See Settings → Intelligent."
                            com.example.gemini.data.agent.codex.CodexState.DISABLED, com.example.gemini.data.agent.codex.CodexState.OUTDATED -> "Restart the server to use Intelligent."
                            else -> "The server is offline. Start it to send messages."
                        } else if (isOpenCodeChat) when (openCodeState) {
                            com.example.gemini.data.agent.opencode.OpenCodeState.NOT_INSTALLED -> "Aura Free is not installed yet. See Settings → Aura Free."
                            com.example.gemini.data.agent.opencode.OpenCodeState.DISABLED, com.example.gemini.data.agent.opencode.OpenCodeState.OUTDATED -> "Restart the server to use Aura Free."
                            else -> "The server is offline. Start it to send messages."
                        } else if (isClaudeChat) when (claudeState) {
                            com.example.gemini.data.agent.claude.ClaudeStatus.NOT_INSTALLED -> "Claude Code is not installed. Set it up in Settings."
                            com.example.gemini.data.agent.claude.ClaudeStatus.BRIDGE_OUTDATED -> "Restart the local server to use Claude Code."
                            else -> "The local server is offline. Start it to send messages."
                        } else "Server is offline. Start the server to send messages.",
                        selectedModel = currentModel,
                        quota = currentQuota,
                        thinkingPreference = thinkingPref,
                        textFieldState = inputState,
                        onOpenModelSelector = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            showModelSelector = true
                        },
                        onOpenThinkingSelector = {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            showThinkingSelector = true
                        },
                        isStreaming = isActivelyRunning || hasActiveImageGen,
                        isBackgroundActive = isBackgroundActive,
                        onSendMessage = { text ->
                            val appCmd = if (isClaudeChat && attachments.isEmpty()) claudeBackend.appCommand(text) else null
                            val codexCmd = if (isCodexChat && attachments.isEmpty()) codexBackend.appCommand(text) else null
                            if (codexCmd != null) {
                                handleCodexCommand(codexCmd)
                                viewModel.clearDraft(activeConversationKey)
                                inputState.clearText()
                                return@ChatInputBar
                            }
                            val unreadable = if (isClaudeChat) attachments.filter { a ->
                                a.isAudio || a.mimeType?.startsWith("audio/") == true || a.mimeType?.startsWith("video/") == true
                            } else emptyList()
                            if (unreadable.isNotEmpty()) {
                                // Claude models cannot read audio or video: say so instead of sending a file it would reject
                                com.example.gemini.ui.components.AppToastHelper.showToast(
                                    "Claude can't read audio or video files. Remove them, or tap the mic to dictate instead.",
                                    com.example.gemini.ui.components.ChatToastType.ERROR
                                )
                                return@ChatInputBar
                            }
                            if (appCmd != null) {
                                handleClaudeCommand(appCmd)
                            } else {
                                com.example.gemini.data.live.ChatContextBridge.isNewChatDraft = false
                                viewModel.sendMessage(text)
                                userSentMessageTrigger++
                            }
                            viewModel.clearDraft(activeConversationKey)
                            inputState.clearText()
                        },
                        onStopStreaming = {
                            if (isAuraHome) {
                                viewModel.stopStreaming()
                            } else {
                                showStopConfirmDialog = true
                            }
                        },
                        attachments = attachments,
                        isUploadingAttachment = isUploadingAttachment,
                        attachmentProgress = attachmentProgress,
                        onRemoveAttachment = { viewModel.removeAttachment(it) },
                        onAddAttachment = { viewModel.addAttachment(it) },
                        onAttachClick = { showAttachmentSelector = true },
                        onTranscribeAudioFile = { file, onDone, onError ->
                            viewModel.transcribeAudioFile(file, onDone, onError)
                        },
                        isTranscribingAudio = isTranscribingAudio,
                        speechManager = if (isClaudeChat) viewModel.claudeVoice else if (isCodexChat) viewModel.codexVoice else viewModel.speechManager,
                        // Claude and Codex cannot take audio: a voice note becomes text
                        voiceNotesAsText = isClaudeChat || isCodexChat,
                        voiceEnabled = !isOpenCodeChat,
                        cascadeId = activeConversationKey,
                        focusRequester = chatInputFocusRequester,
                        queuedMessages = queuedMessages,
                        onSendQueuedNow = { viewModel.sendQueuedNow(it) },
                        onDeleteQueued = { viewModel.deleteQueued(it) },
                        onStartVoiceCall = null,
                        onStartVoiceMode = {
                            keyboardController?.hide()
                            focusManager.clearFocus(force = true)
                            auraHomeVoice = true
                        },
                        voiceCallActive = voiceCall.active,
                        auraHomeStyle = isAuraHome
                    )
                }

                val showQuestionSheet = pendingQuestion != null && !auraHomeVoice
                if (isAuraHome) {
                    if (auraHomeVoice) {
                        com.example.gemini.ui.home.AuraVoiceActions(
                            autoSend = auraAutoSend,
                            onActionTap = onActionTapAuraJarvis,
                            onActionDoubleTap = onActionDoubleTapAuraJarvis,
                            onScreen = {
                                val scm = com.example.gemini.data.vision.ScreenCaptureManager.getInstance()
                                if (scm.isSharing.value) {
                                    scm.stopCapture()
                                    Toast.makeText(context, "Screen sharing stopped", Toast.LENGTH_SHORT).show()
                                } else {
                                    val projectionManager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as? android.media.projection.MediaProjectionManager
                                    if (projectionManager != null) {
                                        screenCaptureLauncher.launch(projectionManager.createScreenCaptureIntent())
                                    } else {
                                        Toast.makeText(context, "Screen sharing not supported on this device", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onToggleAuto = { com.example.gemini.data.jarvis.JarvisPreferences.autoSend.set(!auraAutoSend) }
                        )
                    } else if (!showQuestionSheet) {
                        chatInputBarComposable()
                    }
                } else if (!showQuestionSheet) {
                    chatInputBarComposable()
                }
            }
            }

            if (isAuraHome) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // LAYER 1: Full-Screen Scrollable Chat Feed
                    chatFeedContent(Modifier.fillMaxSize())

                    // LAYER 2: Floating Top Header Overlay
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.95f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.70f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .statusBarsPadding()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    scope.launch { drawerState.open() }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Open Drawer",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            com.example.gemini.ui.components.AuraModeToggle(
                                currentMode = if (auraHomeVoice) "voice" else "chat",
                                onModeSelected = { mode ->
                                    if (mode == "voice") {
                                        keyboardController?.hide()
                                        focusManager.clearFocus(force = true)
                                    } else {
                                        val bridge = com.example.gemini.data.live.ChatContextBridge
                                        if (!bridge.isNewChatDraft && bridge.explicitlySelectedChatId == null && currentConv?.title != "New Chat") {
                                            val activeId = bridge.activeVoiceConvId
                                            if (activeId != null && currentConv?.id != activeId) {
                                                viewModel.selectConversation(activeId)
                                            }
                                        }
                                    }
                                    auraHomeVoice = (mode == "voice")
                                }
                            )

                            Spacer(modifier = Modifier.weight(1f))

                            IconButton(
                                onClick = {
                                    com.example.gemini.data.live.ChatContextBridge.isNewChatDraft = true
                                    keyboardController?.hide()
                                    focusManager.clearFocus(force = true)
                                    val currentId = currentConv?.id
                                    if (!currentId.isNullOrBlank() && feedItems.isNotEmpty()) {
                                        ConversationScrollCache.save(currentId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, isAtBottom)
                                    }
                                    conversationBackStack.clear()
                                    viewModel.startNewChat()
                                    auraHomeVoice = false
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                com.example.gemini.ui.components.NewChatIcon(tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    // LAYER 3: Floating Bottom Input / Voice Control Overlay (+ `/` and `@` overlays above composer)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .then(
                                if (auraHomeVoice) Modifier else Modifier.windowInsetsPadding(WindowInsets.imeAnimationTarget)
                            )
                    ) {
                        if (!auraHomeVoice) {
                            slashMentionOverlays()
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (!auraHomeVoice) composerOverlayHeightPx = size.height
                                }
                        ) {
                            // Soft, semi-transparent gradient extending all the way to the bottom edge behind navigation bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = if (isAppDark) 0.35f else 0.40f),
                                                MaterialTheme.colorScheme.background.copy(alpha = if (isAppDark) 0.70f else 0.75f)
                                            )
                                        )
                                    )
                            )

                            // Floating bottom composer and buttons padded once above system navigation bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(bottom = if (auraHomeVoice) 0.dp else 6.dp)
                            ) {
                                chatBottomSection()
                            }
                        }
                    }

                    // LAYER 4: Bottom-Docked Question Sheet (keyboard-aware & scrollable, never floating mid-screen)
                    AnimatedVisibility(
                        visible = pendingQuestion != null && !auraHomeVoice,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        pendingQuestion?.let { q ->
                            com.example.gemini.ui.agents.AgentQuestionPanel(
                                question = q,
                                onSubmit = { responses, summary -> viewModel.submitUserChoices(q.toolCall, q.messageId, responses, summary) },
                                onSkip = { responses -> viewModel.skipUserChoices(q.toolCall, q.messageId, responses) },
                                onCancel = { viewModel.cancelUserChoices(q.toolCall, q.messageId) }
                            )
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .navigationBarsPadding()
                            .windowInsetsPadding(WindowInsets.imeAnimationTarget)
                    ) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            chatFeedContent(Modifier.fillMaxSize())
                            if (!auraHomeVoice) {
                                Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                                    slashMentionOverlays()
                                }
                            }
                        }
                        chatBottomSection()
                    }
                    AnimatedVisibility(
                        visible = pendingQuestion != null && !auraHomeVoice,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        pendingQuestion?.let { q ->
                            com.example.gemini.ui.agents.AgentQuestionPanel(
                                question = q,
                                onSubmit = { responses, summary -> viewModel.submitUserChoices(q.toolCall, q.messageId, responses, summary) },
                                onSkip = { responses -> viewModel.skipUserChoices(q.toolCall, q.messageId, responses) },
                                onCancel = { viewModel.cancelUserChoices(q.toolCall, q.messageId) }
                            )
                        }
                    }
                }
            }
        }
    }
    }

    // Antigravity cloud agents: projects and connections, preview, run a command
    if (showCloudProjects || showCloudCreate) {
        com.example.gemini.ui.cloud.CloudProjectsDialog(
            startWithCreate = showCloudCreate,
            onStartChatIn = { projectId ->
                showCloudProjects = false
                showCloudCreate = false
                com.example.gemini.data.agent.agy.AgyCloud.select(projectId)
                viewModel.startNewChat(com.example.gemini.domain.model.AgentKind.AGY)
                viewModel.agyBackend.setNewChatCloudProject(projectId)
            },
            onDismiss = { showCloudProjects = false; showCloudCreate = false }
        )
    }
    if (showCloudPreview && currentConv?.isCloud == true) {
        val previewConvId = currentConv!!.id
        val previewPorts = remember(messages) { com.example.gemini.ui.cloud.cloudPreviewPorts(messages) }
        // first: which port, and in the app or in the system browser
        com.example.gemini.ui.cloud.CloudPreviewChooser(
            suggestedPorts = previewPorts,
            onOpenInApp = { port -> showCloudPreview = false; cloudPreviewInApp = previewConvId to port },
            onOpenInBrowser = { port ->
                showCloudPreview = false
                runCatching {
                    // served on this phone through the hub, so the system browser can show the VM's page
                    val url = com.example.gemini.data.agent.agy.CloudPreviewServer.urlFor(previewConvId, port)
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                    com.example.gemini.ui.components.AppToastHelper.showToast("Couldn't open the browser: ${it.message}", com.example.gemini.ui.components.ChatToastType.ERROR)
                }
            },
            onDismiss = { showCloudPreview = false }
        )
    }
    cloudPreviewInApp?.let { (convId, port) ->
        val previewPorts = remember(messages) { com.example.gemini.ui.cloud.cloudPreviewPorts(messages) }
        com.example.gemini.ui.cloud.CloudPreviewDialog(
            conversationId = convId,
            suggestedPorts = previewPorts,
            initialPort = port,
            onDismiss = { cloudPreviewInApp = null }
        )
    }
    if (showCloudRunCommand) {
        com.example.gemini.ui.cloud.CloudRunCommandDialog(
            onRun = { cmd ->
                viewModel.sendMessage(com.example.gemini.ui.cloud.cloudRunCommandPrompt(cmd))
                userSentMessageTrigger++
            },
            onDismiss = { showCloudRunCommand = false }
        )
    }

    // the Antigravity voice call screen (Back minimizes it to the pill above the message box)
    com.example.gemini.ui.voice.AgyVoiceCallScreen(
        agentWorking = isActivelyRunning && currentConv?.id == voiceCall.conversationId,
        onOpenAgySettings = {
            requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.AGY_CLI
            showSettingsDialog = true
        }
    )

    // Model Selector Bottom Sheet (Active Model at Top & Expandable Categories)
    if (isClaudeChat) com.example.gemini.ui.claude.ClaudeProviderSwitchDialog(claudeBackend)
    if (showModelSelector && isClaudeChat) {
        com.example.gemini.ui.claude.ClaudeModelSheet(claudeBackend, viewModel.claudeAccount) { showModelSelector = false }
    } else if (showModelSelector && isCodexChat) {
        com.example.gemini.ui.codex.CodexModelSheet(
            codexBackend,
            onOpenSettings = { openCodexSettings = true; showSettingsDialog = true }
        ) { showModelSelector = false }
    } else if (showModelSelector && isOpenCodeChat) {
        com.example.gemini.ui.opencode.OpenCodeModelSheet(
            openCodeBackend,
            onOpenSettings = { openCodeSettingsPage = com.example.gemini.ui.opencode.OpenCodeSettingsPage.PROVIDERS; showSettingsDialog = true }
        ) { showModelSelector = false }
    } else if (showModelSelector && isApiKeyChat) {
        com.example.gemini.ui.apikey.ApiKeyModelSheet(
            directApiBackend,
            onOpenSettings = { openApiKeySettings = true; showSettingsDialog = true }
        ) { showModelSelector = false }
    } else if (showModelSelector) {
        ModelSelectorBottomSheet(
            selectedModelId = selectedModelId,
            availableModels = enabledModels,
            quotas = quotas,
            quotaSummary = quotaSummary,
            isRefreshing = isRefreshingModels,
            onRefresh = { viewModel.refreshQuotas(force = true, showToastFeedback = true) },
            onSelectModel = { modelId -> viewModel.selectModel(modelId) },
            onDismiss = { showModelSelector = false }
        )
    }

    // Thinking Selector Bottom Sheet
    if (showThinkingSelector) {
        ThinkingSelectorBottomSheet(
            currentPreference = thinkingPref,
            onPreferenceSelected = { pref -> viewModel.setThinkingPreference(pref) },
            onDismiss = { showThinkingSelector = false }
        )
    }

    // Settings Full-Screen Animated Overlay
    AnimatedVisibility(
        visible = showSettingsDialog,
        enter = slideInHorizontally(
            initialOffsetX = { it },
            animationSpec = tween(320, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(250)),
        exit = slideOutHorizontally(
            targetOffsetX = { it },
            animationSpec = tween(280, easing = FastOutLinearInEasing)
        ) + fadeOut(animationSpec = tween(200)),
        modifier = Modifier.fillMaxSize()
    ) {
        SettingsDialog(
            userEmail = userEmail,
            projectId = projectId,
            tier = tier,
            availableModels = availableModels,
            enabledModelIds = enabledModelIds,
            quotas = quotas,
            contextWindowLimit = contextWindowLimit,
            summaryModelId = summaryModelIdPref,
            isDevModeEnabled = isDevModeEnabled,
            chatFontScale = chatFontScale,
            themeMode = themeMode,
            agyHubUrl = agyHubUrl,
            agyBridgeHttpUrl = agyBridgeHttpUrl,
            isServerOnline = isServerOnline == true,
            isBridgeOnline = isBridgeOnline == true,
            useSshTerminal = useSshTerminal,
            sshHost = sshHost,
            sshPort = sshPort,
            sshUser = sshUser,
            sshPass = sshPass,
            terminalFontSize = terminalFontSize,
            terminalCursorStyle = terminalCursorStyle,
            terminalBufferSize = terminalBufferSize,
            terminalTheme = terminalTheme,
            isLocalToolsEnabled = isLocalToolsEnabled,
            isLocalToolsInstalled = isLocalToolsInstalled,
            onLogout = {
                viewModel.logout()
            },
            onToggleModelEnabled = { modelId, isEnabled ->
                viewModel.setModelEnabled(modelId, isEnabled)
            },
            onEnableAllModels = {
                viewModel.enableAllModels()
            },
            onRefreshQuotas = {
                viewModel.refreshQuotas(force = true, showToastFeedback = true)
            },
            onSetContextWindowLimit = { viewModel.setContextWindowLimit(it) },
            onSetSummaryModelId = { viewModel.setSummaryModelId(it) },
            onSetChatFontScale = { viewModel.setChatFontScale(it) },
            onSetThemeMode = { viewModel.setThemeMode(it) },
            onSaveServerUrls = { hub, bridge -> viewModel.saveServerUrls(hub, bridge) },
            onSaveTerminalPreferences = { size, cursor, buf, thm -> viewModel.saveTerminalPreferences(size, cursor, buf, thm) },
            onToggleDevMode = { viewModel.setDevModeEnabled(it) },
            onToggleUseSshTerminal = { viewModel.setUseSshTerminal(it) },
            onSaveSshSettings = { h, p, u, pass -> viewModel.saveSshSettings(h, p, u, pass) },
            onToggleLocalTools = { viewModel.setLocalToolsEnabled(it) },
            onInstallLocalTools = { showLocalToolsInstallDialog = true },
            onOpenLocalTerminal = onNavigateToTerminal,
            onResetLocalTools = {
                LocalEnvironmentManager.launchReset(context) {
                    viewModel.setLocalToolsEnabled(false)
                    scope.launch { viewModel.authPreferences.setLocalToolsInstalled(false) }
                }
            },
            mcpServers = mcpServers,
            isMcpLoading = isMcpLoading,
            isMcpRefreshing = isMcpRefreshing,
            refreshingMcpServer = refreshingMcpServer,
            mcpErrorMessage = mcpErrorMessage,
            mcpStatusMessage = mcpStatusMessage,
            onClearMcpStatus = { viewModel.clearMcpStatus() },
            onRefreshMcpServers = { viewModel.refreshMcpServers() },
            onRefreshMcpServer = { name -> viewModel.refreshMcpServers(name) },
            onToggleMcpServer = { name, enabled -> viewModel.toggleMcpServer(name, enabled) },
            onSaveMcpServer = { spec, rawJson -> viewModel.saveMcpServer(spec, rawJson) },
            onDeleteMcpServer = { name -> viewModel.deleteMcpServer(name) },
            availableCascadePlugins = availableCascadePlugins,
            isCascadePluginsLoading = isCascadePluginsLoading,
            installingCascadePluginId = installingCascadePluginId,
            onSearchCascadePlugins = { q -> viewModel.loadAvailableCascadePlugins(q) },
            onInstallCascadePlugin = { p -> viewModel.installCascadeMcpPlugin(p) },
            allSkills = allSkills,
            isSkillsLoading = isSkillsLoading,
            skillsFilterScope = skillsFilterScope,
            onSetSkillsFilterScope = { s -> viewModel.setSkillsFilterScope(s) },
            onRefreshSkills = { viewModel.loadAllSkills() },
            installedPlugins = installedPlugins,
            isInstalledPluginsLoading = isInstalledPluginsLoading,
            onRefreshInstalledPlugins = { viewModel.loadAllInstalledPlugins() },
            googlePluginsCatalog = googlePluginsCatalog,
            isGooglePluginsLoading = isGooglePluginsLoading,
            installingGooglePluginId = installingGooglePluginId,
            deletingPluginId = deletingPluginId,
            onRefreshGooglePlugins = { viewModel.loadGooglePluginsCatalog() },
            onInstallGooglePlugin = { id, name -> viewModel.installGooglePlugin(id, name) },
            onDeletePlugin = { id, name -> viewModel.deleteInstalledPlugin(id, name) },
            pluginActionStatusMessage = pluginActionStatusMessage,
            pluginActionErrorMessage = pluginActionErrorMessage,
            onClearPluginStatus = { viewModel.clearPluginActionStatus() },
            floatingSwitcherOrientation = floatingSwitcherOrientation,
            floatingSwitcherItems = floatingSwitcherItems,
            floatingSwitcherAutoCollapseSec = floatingSwitcherAutoCollapseSec,
            onSetFloatingSwitcherOrientation = { viewModel.setFloatingSwitcherOrientation(it) },
            onSetFloatingSwitcherItems = { viewModel.setFloatingSwitcherItems(it) },
            onSetFloatingSwitcherAutoCollapseSec = { viewModel.setFloatingSwitcherAutoCollapseSec(it) },
            onResetFloatingSwitcherPosition = { viewModel.resetFloatingSwitcherPosition() },
            chatHeaderItems = chatHeaderItems,
            onSetChatHeaderItems = { viewModel.setChatHeaderItems(it) },
            commandAutoExecutionPolicy = commandAutoExecutionPolicy,
            commandSandboxEnabled = commandSandboxEnabled,
            requireApprovalForFileEdits = requireApprovalForFileEdits,
            defaultApprovalScope = defaultApprovalScope,
            globalSecuritySettings = globalSecuritySettings,
            globalSettingsError = globalSettingsError,
            isGlobalSettingsLoading = isGlobalSettingsLoading,
            projectsList = projectsList,
            isProjectsLoading = isProjectsLoading,
            onSetGlobalArtifactReviewMode = { viewModel.updateGlobalArtifactReviewMode(it) },
            onSetGlobalSecurityPreset = { autoExec, fileAccess -> viewModel.updateGlobalSecurityPreset(autoExec, fileAccess) },
            onSetGlobalCustomTerminalPolicy = { viewModel.updateGlobalCustomTerminalPolicy(it) },
            onSetGlobalCustomFileAccessPolicy = { viewModel.updateGlobalCustomFileAccessPolicy(it) },
            onSetGlobalTerminalSandbox = { viewModel.updateGlobalTerminalSandbox(it) },
            onSetProjectInheritGlobal = { viewModel.setProjectInheritGlobal(it) },
            onSetProjectPreset = { proj, autoExec, fileAccess -> viewModel.updateProjectPreset(proj, autoExec, fileAccess) },
            onRefreshSecurityAndProjects = { viewModel.loadSecurityAndProjectSettings() },
            onSetCommandAutoExecutionPolicy = { viewModel.setCommandAutoExecutionPolicy(it) },
            onSetCommandSandboxEnabled = { viewModel.setCommandSandboxEnabled(it) },
            onSetRequireApprovalForFileEdits = { viewModel.setRequireApprovalForFileEdits(it) },
            onSetDefaultApprovalScope = { viewModel.setDefaultApprovalScope(it) },
            onAddPermissionRule = { action, pattern, decision -> viewModel.addGlobalPermissionGrant(action, pattern, decision) },
            onRemovePermissionRule = { rawRule -> viewModel.removeGlobalPermissionGrant(rawRule) },
            onChangePermissionRuleDecision = { rawRule, newDecision -> viewModel.changeGlobalPermissionGrantDecision(rawRule, newDecision) },
            groupChatsByWorkspace = groupChatsByWorkspace,
            onToggleGroupChatsByWorkspace = { viewModel.setGroupChatsByWorkspace(it) },
            isFloatingDiagnosticsEnabled = isFloatingDiagnosticsEnabled,
            onToggleFloatingDiagnostics = { viewModel.setFloatingDiagnosticsEnabled(it) },
            isNetworkInspectorEnabled = isNetworkInspectorEnabled,
            onToggleNetworkInspector = { viewModel.setNetworkInspectorEnabled(it) },
            isFloatingNetworkInspectorEnabled = isFloatingNetworkInspectorEnabled,
            onToggleFloatingNetworkInspector = { viewModel.setFloatingNetworkInspectorEnabled(it) },
            onOpenNetworkInspector = { showNetworkInspectorDialog = true },
            claude = claudeSettingsDeps,
            initialClaudePage = claudeSettingsPage,
            openCode = viewModel.openCodeBackend,
            initialOpenCodePage = openCodeSettingsPage,
            codex = viewModel.codexBackend,
            initialCodexPage = codexSettingsPage,
            directApi = viewModel.directApiBackend,
            initialSection = requestedSettingsSection
                ?: if (openOpenCodeSettings) com.example.gemini.ui.settings.SettingsSection.OPENCODE
                else if (openCodexSettings) com.example.gemini.ui.settings.SettingsSection.CODEX
                else if (openOctomindSettings) com.example.gemini.ui.settings.SettingsSection.OCTOMIND
                else if (openApiKeySettings) com.example.gemini.ui.settings.SettingsSection.API_KEY
                else null,
            enabledAgents = enabledAgents,
            isApplyingAgents = isApplyingAgents,
            onApplyAgents = { viewModel.applyAgents(it) },
            onOpenProject = { project ->
                TermuxDaemonManager.setActiveProject(project)
                viewModel.onProjectChanged(project.path)
            },
            agyStatus = agyEntry,
            agyAuth = agyAuthInfo,
            onDismiss = {
                showSettingsDialog = false
                claudeSettingsPage = null
                requestedSettingsSection = null
                openOpenCodeSettings = false
                openCodeSettingsPage = null
                openCodexSettings = false
                codexSettingsPage = null
                openApiKeySettings = false
            }
        )
    }

    if (showClaudeLogin) {
        com.example.gemini.ui.claude.ClaudeLoginDialog(viewModel.claudeAccount) { showClaudeLogin = false }
    }

    if (isApplyingAgents) {
        com.example.gemini.ui.agents.AgentsApplyingDialog()
    }
    if (showClaudeUsage) {
        com.example.gemini.ui.claude.ClaudeUsageDialog(viewModel.claudeAccount, claudeBackend) { showClaudeUsage = false }
    }
    if (showClaudeContext) {
        com.example.gemini.ui.claude.ClaudeContextDialog(claudeBackend) { showClaudeContext = false }
    }

    if (showAccountsDialog) {
        com.example.gemini.ui.agents.AccountsDialog(
            agy = agyEntry,
            claude = claudeEntry,
            agyAuth = agyAuthInfo,
            claudeStatus = claudeStatus,
            onAgySignOut = { viewModel.logoutFromAgyHub() },
            onAgyCancelSignIn = { viewModel.cancelAgyLogin() },
            onAgySignIn = { viewModel.loginToAgyHub(force = true) },
            onClaudeSignOut = { viewModel.claudeAccount.logout() },
            onClaudeSettings = {
                scope.launch { drawerState.close() }
                openClaudeSetup()
            },
            onDismiss = { showAccountsDialog = false },
            openCode = openCodeEntry,
            openCodeFacts = listOfNotNull(
                openCodeStatus?.version?.let { "Aura Free $it" },
                openCodeConnected.takeIf { it.isNotEmpty() }?.let { if (it.size <= 2) it.joinToString(", ") else "${it.size} providers" },
                openCodeModelCount.takeIf { it > 0 }?.let { "$it models" }
            ),
            onOpenCodeSettings = {
                scope.launch { drawerState.close() }
                openOpenCodeSettings = true
                showSettingsDialog = true
            },
            onOpenCodeProviders = {
                scope.launch { drawerState.close() }
                openCodeSettingsPage = com.example.gemini.ui.opencode.OpenCodeSettingsPage.PROVIDERS
                showSettingsDialog = true
            },
            codex = codexEntry,
            codexEmail = codexAccount?.email,
            codexFacts = listOfNotNull(
                codexAccount?.plan?.replaceFirstChar { it.uppercase() }?.let { "$it plan" },
                codexStatus?.version?.let { "Codex $it" },
                codexLimits?.primary?.let { "${it.usedPercent.toInt()}% of limit used" }
            ),
            onCodexSignOut = { viewModel.codexBackend.logout() },
            onCodexSettings = {
                scope.launch { drawerState.close() }
                openCodexSettings = true
                showSettingsDialog = true
            },
            directApi = apiKeyEntry,
            directApiFacts = listOfNotNull(
                directApiProviders.filter { it.id in directApiConfigured }.takeIf { it.isNotEmpty() }?.let { list ->
                    if (list.size <= 2) list.joinToString(", ") { it.name } else "${list.size} providers"
                },
                directApiModelCount.takeIf { it > 0 }?.let { "$it models" }
            ),
            onDirectApiSettings = {
                scope.launch { drawerState.close() }
                openApiKeySettings = true
                showSettingsDialog = true
            }
        )
    }



    val pendingPermissionRequest by com.example.gemini.data.permissions.AuraPermissionGate.pendingRequest.collectAsState()
    val runtimeGateLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        pendingPermissionRequest?.let { req ->
            com.example.gemini.data.permissions.AuraPermissionGate.onRuntimeResult(context, req, granted)
        }
    }
    pendingPermissionRequest?.let { req ->
        AlertDialog(
            onDismissRequest = { com.example.gemini.data.permissions.AuraPermissionGate.dismiss() },
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(text = req.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Text(
                    text = req.message,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val perm = req.type.manifestPermission
                        if (req.type.isRuntimePermission && perm != null) {
                            runtimeGateLauncher.launch(perm)
                        } else {
                            com.example.gemini.data.permissions.AuraPermissionGate.launchSettingsFor(context, req)
                        }
                    }
                ) {
                    Text(req.allowLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { com.example.gemini.data.permissions.AuraPermissionGate.dismiss() }) {
                    Text("Not Now")
                }
            }
        )
    }

    // Confirmation Dialog for Edit / Retry when deleting subsequent output
    pendingMessageAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingMessageAction = null },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = if (action.type == MessageActionType.EDIT) "Edit Message?" else "Regenerate Response?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column {
                    Text(
                        text = when {
                            isCodexChat && action.type == MessageActionType.EDIT ->
                                "This chat goes back to right before this message, so you can change it and send again. Everything after it is removed from the chat. Files Codex changed stay as they are."
                            (isClaudeChat || isOpenCodeChat) && action.type == MessageActionType.EDIT ->
                                "This chat goes back to right before this message, so you can change it and send again. Everything after it is removed from the chat."
                            isClaudeChat || isOpenCodeChat || isCodexChat ->
                                "This chat goes back to right before this reply and ${if (isOpenCodeChat) "OpenCode" else if (isCodexChat) "Codex" else "Claude"} answers the same message again. The current reply is removed from the chat."
                            action.type == MessageActionType.EDIT ->
                                "Editing this message will delete the subsequent response so you can edit and send a fresh query. Do you want to continue?"
                            else ->
                                "Retrying will delete the current response and regenerate a fresh answer. Do you want to continue?"
                        },
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                    if ((isClaudeChat || isOpenCodeChat) && action.type == MessageActionType.EDIT) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .clickable { restoreCodeOnEdit = !restoreCodeOnEdit }
                        ) {
                            androidx.compose.material3.Checkbox(checked = restoreCodeOnEdit, onCheckedChange = { restoreCodeOnEdit = it })
                            Text("Also restore files ${if (isOpenCodeChat) "OpenCode" else "Claude"} changed after this message", fontSize = 13.5.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = action.message
                        if ((isClaudeChat || isOpenCodeChat || isCodexChat) && action.type == MessageActionType.EDIT) {
                            viewModel.editClaudeMessage(target, restoreCodeOnEdit) { restoredText ->
                                inputState.setTextAndPlaceCursorAtEnd(restoredText)
                            }
                            restoreCodeOnEdit = false
                        } else if (action.type == MessageActionType.EDIT) {
                            viewModel.revertAndEditLastUserMessage(target) { restoredText ->
                                inputState.setTextAndPlaceCursorAtEnd(restoredText)
                            }
                        } else {
                            viewModel.retryMessage(target.id)
                            userSentMessageTrigger++
                        }
                        pendingMessageAction = null
                    }
                ) {
                    Text(
                        text = when {
                            (isClaudeChat || isOpenCodeChat || isCodexChat) && action.type == MessageActionType.EDIT -> "Edit"
                            action.type == MessageActionType.EDIT -> "Edit & Delete"
                            else -> "Regenerate"
                        },
                        color = ClaudeTerracotta,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMessageAction = null }) {
                    Text(text = "Cancel", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        )
    }

    // Confirmation Dialog before stopping active model generation
    if (showStopConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showStopConfirmDialog = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Cancel,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Stop Generation?",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.5.sp
                    )
                }
            },
            text = {
                Text(
                    text = "Do you want to stop the model from outputting? The current generation will be stopped immediately.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStopConfirmDialog = false
                        viewModel.stopStreaming()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Stop Output",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onError
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirmDialog = false }) {
                    Text(text = "Cancel", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        )
    }

    // Command Terminated Action Dialog (When user clicks Stop during command execution)
    terminatedToolDialogState?.let { (toolCall, msgId) ->
        var userFeedback by remember(toolCall.id) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { viewModel.dismissTerminatedToolDialog() },
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Cancel,
                        contentDescription = null,
                        tint = com.example.gemini.theme.AppColors.danger,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Command Terminated",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "You stopped the running command:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = com.example.gemini.theme.AppColors.terminalBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$ ${toolCall.command}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ClaudeTerracotta,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Explain why or give new instructions to AI (optional):",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = userFeedback,
                        onValueChange = { userFeedback = it },
                        placeholder = { Text("e.g. It was taking too long, please use grep or find a faster way...", fontSize = 12.5.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.proceedAfterTermination(toolCall, msgId, userFeedback)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(text = "Send to AI & Proceed", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissTerminatedToolDialog() }
                ) {
                    Text(text = "Stop Turn Here", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 12.5.sp)
                }
            }
        )
    }




    // Termux Terminal Inspector Dialog
    if (showTerminalInspector) {
        TerminalInspectorDialog(
            authPreferences = viewModel.authPreferences,
            onDismiss = { showTerminalInspector = false }
        )
    }



    // Fully Working Local Terminal (Termux Shell with close button above)
    if (showLocalTerminalDialog) {
        if (isInFloatingWindow) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(100f),
                color = MaterialTheme.colorScheme.background
            ) {
                LocalTerminalContent(
                    onClose = { showLocalTerminalDialog = false }
                )
            }
        } else {
            LocalTerminalDialog(
                onDismiss = { showLocalTerminalDialog = false }
            )
        }
    }

    // Local Server Output & Logs Dialog
    if (showLocalServerOutputDialog) {
        com.example.gemini.ui.components.LocalServerOutputDialog(
            onDismiss = { showLocalServerOutputDialog = false }
        )
    }

    // Local Tools Setup & Progress Dialog
    if (showLocalToolsInstallDialog) {
        LocalToolsInstallDialog(
            authPreferences = viewModel.authPreferences,
            onOpenTerminal = onNavigateToTerminal,
            onDismiss = { showLocalToolsInstallDialog = false }
        )
    }

    // Raw Request Payload Inspector Dialog (Developer Mode)
    if (showRawPayloadDialog != null) {
        RawPayloadDialog(
            payloadJson = showRawPayloadDialog!!,
            onDismiss = { showRawPayloadDialog = null }
        )
    }

    val pendingAuraAction by com.example.gemini.data.skills.AuraSkillInstaller.pendingConfirmation.collectAsState()
    pendingAuraAction?.let { req ->
        AlertDialog(
            onDismissRequest = {
                com.example.gemini.data.skills.AuraSkillInstaller.resolveConfirmation(req.id, false)
            },
            title = {
                Text(req.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(req.summary, fontSize = 13.5.sp)
                    if (req.targetPaths.isNotEmpty()) {
                        Text(
                            req.targetPaths.joinToString("\n"),
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (req.preview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ) {
                            Text(
                                req.preview,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 7,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        com.example.gemini.data.skills.AuraSkillInstaller.resolveConfirmation(req.id, true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)
                ) {
                    Text("Approve & Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        com.example.gemini.data.skills.AuraSkillInstaller.resolveConfirmation(req.id, false)
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Attachment Selector Bottom Sheet
    if (showAttachmentSelector) {
        AttachmentSelectorBottomSheet(
            selectedModelId = selectedModelId,
            availableModels = enabledModels,
            onSelectModel = { modelId -> viewModel.selectModel(modelId) },
            thinkingPreference = thinkingPref,
            onPreferenceSelected = { pref -> viewModel.setThinkingPreference(pref) },
            onPickCamera = {
                if (androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.CAMERA
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    launchCamera()
                } else {
                    cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
                }
            },
            onPickImage = { photoPickerLauncher.launch("image/*") },
            onPickFile = { filePickerLauncher.launch("*/*") },
            onPickFromFiles = { showAttachFromFiles = true },
            onDismiss = { showAttachmentSelector = false },
            agentKind = currentConv?.agent ?: newChatAgent,
            onSelectAgentTier = { targetAgent -> viewModel.switchAgentPreference(targetAgent) }
        )
    }

    // Files on the agent's machine, attached by path (nothing is copied)
    if (showAttachFromFiles) {
        com.example.gemini.ui.files.FileExplorerDialog(
            stateKey = "chat_attach",
            title = "Attach files",
            onPickFiles = { picked ->
                showAttachFromFiles = false
                viewModel.addExplorerFiles(picked)
            },
            pickFilesLabel = "Attach",
            showClipboard = false,
            onDismiss = { showAttachFromFiles = false }
        )
    }

    // Chat Telemetry & Tokens Dialog (Developer Mode)
    if (showChatTelemetryDialog) {
        ChatTelemetryDialog(
            conversation = currentConv,
            messages = messages,
            onDismiss = { showChatTelemetryDialog = false }
        )
    }

    // Markdown Document Fullscreen Viewer Modal (.md files)
    activeMarkdownDoc?.let { (docPath, docContent) ->
        MarkdownDocViewerModal(
            filePath = docPath,
            content = docContent,
            onDismiss = { activeMarkdownDoc = null },
            onOpenInIde = { path ->
                activeMarkdownDoc = null
                scope.launch {
                    val content = try { File(path).readText() } catch (e: Exception) { docContent }
                    TermuxDaemonManager.openOrSelectTab(path, File(path).name, content)
                    onNavigateToIde()
                }
            }
        )
    }

    // External / Shared Incoming Markdown Document Viewer
    incomingMarkdownPreview?.let { (docPath, docContent) ->
        MarkdownDocViewerModal(
            filePath = docPath,
            content = docContent,
            onDismiss = { viewModel.dismissIncomingMarkdownPreview() },
            onOpenInIde = { path ->
                viewModel.dismissIncomingMarkdownPreview()
                scope.launch {
                    val content = try { File(path).readText() } catch (e: Exception) { docContent }
                    TermuxDaemonManager.openOrSelectTab(path, File(path).name, content)
                    onNavigateToIde()
                }
            }
        )
    }

    // Shared Conversation Viewer Modal (.antigem / .jsonl shared chats)
    sharedConversationPreview?.let { previewData ->
        SharedChatViewerModal(
            data = previewData,
            onDismiss = { viewModel.dismissSharedConversation() }
        )
    }

    if (isSharedConversationLoading) {
        SharedChatLoadingDialog(
            onCancel = { viewModel.cancelSharedConversationLoading() }
        )
    }

    // "Open with" sheet, archive contents and progress for tapped file paths
    com.example.gemini.ui.files.FileLinkOpenerHost(fileLinkOpener)

    // File Details & Quick Action Dialog (Long press / metadata)
    activeFileDetailsPath?.let { path ->
        FileDetailsDialog(
            filePath = path,
            onDismiss = { activeFileDetailsPath = null },
            onOpenInIde = { filePath ->
                activeFileDetailsPath = null
                fileLinkOpener.open(filePath)
            },
            onOpenWith = { filePath ->
                activeFileDetailsPath = null
                fileLinkOpener.openWith(filePath)
            },
            onOpenMarkdownViewer = { filePath ->
                activeFileDetailsPath = null
                scope.launch {
                    val content = try { File(filePath).readText() } catch (e: Exception) { IdeApiClient.readFile(filePath) ?: "" }
                    activeMarkdownDoc = filePath to content
                }
            }
        )
    }

    if (showProjectPickerDialog) {
        val currentConvPath = currentConv?.workspaceUri?.removePrefix("file://")?.trimEnd('/') ?: ""
        val activeProj = if (currentConvPath.isNotBlank()) {
            usedProjects.find { it.path == currentConvPath } ?: ProjectItem(File(currentConvPath).name, currentConvPath)
        } else null

        val cloudSelectedId by com.example.gemini.data.agent.agy.AgyCloud.selectedProjectId.collectAsState()
        val cloudError by com.example.gemini.data.agent.agy.AgyCloud.error.collectAsState()
        val chatCloudId = if (isAgyChat) currentConv?.cloudProjectId ?: cloudSelectedId else null
        val cloudPickerSection: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = if (!isAgyChat || !cloudEnabled) null else fun androidx.compose.foundation.lazy.LazyListScope.() {
            cloudProjectsSection(
                projects = cloudProjects,
                selectedId = chatCloudId,
                error = cloudError,
                onSelect = { id ->
                    viewModel.agyBackend.setNewChatCloudProject(id)
                    showProjectPickerDialog = false
                },
                onCreate = { showProjectPickerDialog = false; showCloudCreate = true },
                onManage = { showProjectPickerDialog = false; showCloudProjects = true }
            )
        }
        ProjectPickerDialog(
            projects = usedProjects,
            activeProject = if (chatCloudId != null) null else activeProj,
            onSelectProject = { proj ->
                if (isAgyChat) viewModel.agyBackend.setNewChatCloudProject(null)
                TermuxDaemonManager.setActiveProject(proj)
                viewModel.onProjectChanged(proj?.path ?: "")
                showProjectPickerDialog = false
            },
            // Antigravity chats can also run in Google's cloud (Remote Agents) with a cloud project's repos
            cloudSection = cloudPickerSection,
            cloudSelected = chatCloudId != null,
            onBrowseFolder = {
                showProjectPickerDialog = false
                showWorkspaceFolderBrowserDialog = true
            },
            onCloneRepo = {
                showProjectPickerDialog = false
                showGitCloneDialog = true
            },
            onRefresh = {
                scope.launch {
                    TermuxDaemonManager.loadProjects(conversations)
                }
            },
            onDismiss = { showProjectPickerDialog = false }
        )
    }

    if (showGitCloneDialog) {
        com.example.gemini.ui.components.GitCloneDialog(
            onCloned = { clonedProj ->
                showGitCloneDialog = false
                TermuxDaemonManager.setActiveProject(clonedProj)
                viewModel.onProjectChanged(clonedProj.path)
            },
            onDismiss = { showGitCloneDialog = false }
        )
    }

    if (showWorkspaceFolderBrowserDialog) {
        com.example.gemini.ui.files.FileExplorerDialog(
            stateKey = "chat_workspace",
            title = "Choose the chat's project folder",
            confirmLabel = "Use this folder",
            onConfirmFolder = { folder ->
                showWorkspaceFolderBrowserDialog = false
                val selectedProj = ProjectItem(File(folder).name.ifBlank { folder }, folder)
                TermuxDaemonManager.setActiveProject(selectedProj)
                viewModel.onProjectChanged(selectedProj.path)
            },
            onOpenedInIde = {
                showWorkspaceFolderBrowserDialog = false
                onNavigateToIde()
            },
            onProjectCreated = { created ->
                showWorkspaceFolderBrowserDialog = false
                TermuxDaemonManager.setActiveProject(created)
                viewModel.onProjectChanged(created.path)
            },
            onDismiss = { showWorkspaceFolderBrowserDialog = false }
        )
    }

    // Right-side Artifacts Drawer Modal Overlay (Opened via topbar/message button, 0 gesture conflicts, standard LTR)
    AnimatedVisibility(
        visible = showArtifactsDrawer,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(200)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(90000f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { showArtifactsDrawer = false }
        ) {
            AnimatedVisibility(
                visible = showArtifactsDrawer,
                enter = slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                ),
                exit = slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(0.85f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Absorb clicks */ }
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 16.dp
                ) {
                    ArtifactsDrawerContent(
                        artifacts = artifacts,
                        onClose = { showArtifactsDrawer = false }
                    )
                }
            }
        }
    }

    // Bottom-Level Floating Toast Banner (Renders above all drawers, sidebar, dialogs, and scaffolds)
    AnimatedVisibility(
        visible = currentToast != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .zIndex(99999f)
    ) {
        currentToast?.let { toast ->
            ChatToastBanner(
                toast = toast,
                onDismiss = { currentToast = null },
                modifier = Modifier
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.imeAnimationTarget)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }

    // Bottom-Level SnackbarHost (Renders above all drawers, sidebar, dialogs, and scaffolds with Open button)
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.imeAnimationTarget)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .zIndex(99999f)
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(12.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = ClaudeTerracotta,
            actionContentColor = ClaudeTerracotta,
            dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // Network Inspector Dialog (DevTools from Settings)
    if (showNetworkInspectorDialog) {
        com.example.gemini.ui.components.NetworkInspectorDialog(
            onDismiss = { showNetworkInspectorDialog = false }
        )
    }

    // Floating theme picker is hidden (permanent Light Porcelain theme locked)

    if (showCustomizeScreen) {
        com.example.gemini.ui.customize.CustomizeScreen(
            onBack = { showCustomizeScreen = false },
            onOpenPersonality = {
                requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.JARVIS_PERSONALITY
                showSettingsDialog = true
            },
            onOpenMemory = {
                requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.JARVIS_CHAT
                claudeSettingsPage = com.example.gemini.ui.claude.ClaudeSettingsPage.MEMORY
                showSettingsDialog = true
            },
            onOpenPlugins = {
                showCustomizeScreen = false
                requestedSettingsSection = com.example.gemini.ui.settings.SettingsSection.MCP
                showSettingsDialog = true
            }
        )
    }

    if (showImagesGalleryScreen) {
        com.example.gemini.ui.gallery.ImagesGalleryScreen(
            messages = messages,
            onBack = { showImagesGalleryScreen = false }
        )
    }
    } // End of Box
    } // End of CompositionLocalProvider
} // End of fun ChatScreen

@Composable
fun ChatToastBanner(
    toast: ChatToast,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when (toast.type) {
        ChatToastType.SUCCESS -> com.example.gemini.theme.AppColors.successContainer
        ChatToastType.ERROR -> com.example.gemini.theme.AppColors.dangerContainer
        ChatToastType.INFO -> com.example.gemini.theme.AppColors.card
    }
    val borderColor = when (toast.type) {
        ChatToastType.SUCCESS -> com.example.gemini.theme.AppColors.success.copy(alpha = 0.7f)
        ChatToastType.ERROR -> com.example.gemini.theme.AppColors.danger.copy(alpha = 0.7f)
        ChatToastType.INFO -> ClaudeTerracotta.copy(alpha = 0.7f)
    }
    val iconColor = when (toast.type) {
        ChatToastType.SUCCESS -> com.example.gemini.theme.AppColors.success
        ChatToastType.ERROR -> com.example.gemini.theme.AppColors.danger
        ChatToastType.INFO -> ClaudeTerracotta
    }
    val icon = when (toast.type) {
        ChatToastType.SUCCESS -> Icons.Outlined.CheckCircle
        ChatToastType.ERROR -> Icons.Outlined.ErrorOutline
        ChatToastType.INFO -> Icons.Outlined.Info
    }
    val textColor = com.example.gemini.theme.AppColors.onBackground

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = toast.message,
                color = textColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = textColor.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

enum class MessageActionType { EDIT, RETRY }
data class PendingMessageAction(val type: MessageActionType, val message: ChatMessage)

/** A `/command` being typed (no space after it yet): where its `/` is, the text after it, and whether only blanks precede it. */
private data class SlashTrigger(val index: Int, val query: String, val nothingBefore: Boolean)

/** An `@file` mention being typed (no space after it yet): where its `@` is and the text after it. */
private data class MentionTrigger(val index: Int, val query: String)

private fun flattenFileNodes(nodes: List<com.example.gemini.data.daemon.FileNode>): List<com.example.gemini.data.daemon.FileNode> {
    val result = mutableListOf<com.example.gemini.data.daemon.FileNode>()
    for (node in nodes) {
        if (!node.isDir) {
            result.add(node)
        }
        if (node.children.isNotEmpty()) {
            result.addAll(flattenFileNodes(node.children))
        }
    }
    return result
}

