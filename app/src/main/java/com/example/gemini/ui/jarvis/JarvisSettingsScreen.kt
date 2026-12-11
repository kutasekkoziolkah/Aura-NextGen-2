package com.example.gemini.ui.jarvis

import com.example.gemini.ui.components.bouncyVerticalScroll
import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gemini.data.automation.WhatsAppAutoReplyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gemini.data.agent.claude.ClaudeMcpAddRequest
import com.example.gemini.data.jarvis.JarvisController
import com.example.gemini.data.jarvis.JarvisPreferences
import com.example.gemini.data.jarvis.JarvisSkill
import com.example.gemini.data.jarvis.JarvisVoice
import com.example.gemini.data.remote.AndroidLocalBridgeServer
import com.example.gemini.domain.model.AgentKind
import com.example.gemini.domain.model.McpServerSpec
import kotlinx.coroutines.launch

private val JarvisCyan = Color(0xFF22D3EE)

/** The sections of Settings → Jarvis: each opens on its own page (Settings → Jarvis → section). */
enum class JarvisSettingsPage { AGENT, PERSONALITY, SETUP, WAKE, LISTEN, VOICE, TASKS, APPROVALS, SCREEN, CHAT, LIVE_API, MEMORY, AUTHORIZATIONS, CONTACTS, WHATSAPP_AUTO_REPLY }

/**
 * Settings → Jarvis: one row per section ([JarvisSettingsPage]); a section opens on its own
 * page ([JarvisSettingsSectionPage]), so this page stays light and opens at once.
 */
@Composable
fun JarvisSettingsScreen(cardBg: Color, cardBorder: BorderStroke, onOpen: (JarvisSettingsPage) -> Unit) {
    val P = JarvisPreferences
    val hotword by P.hotword.state.collectAsState()
    val liveApiKey by P.liveApiKey.state.collectAsState()
    val allMemories by com.example.gemini.data.memory.AuraMemoryV2.memories.collectAsState()
    val waAutoEnabled by P.waAutoReplyEnabled.state.collectAsState()
    val waDirectSaved by P.waDirectSavedContacts.state.collectAsState()
    val c = com.example.gemini.theme.AppColors
    val I = androidx.compose.material.icons.Icons.Outlined
    fun row(page: JarvisSettingsPage, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, title: String, value: String? = null) =
        com.example.gemini.ui.settings.SettingsRowItem(icon, tint, title, value) { onOpen(page) }

    Column(
        Modifier.fillMaxSize().bouncyVerticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        listOf(
            listOf(
                row(JarvisSettingsPage.LIVE_API, I.Key, c.accentTeal, "Gemini Live API", if (liveApiKey.isNotBlank()) "Configured • Ready" else "Enter API Key"),
                row(JarvisSettingsPage.MEMORY, I.Psychology, c.accentIndigo, "Memory, Rules & Content Studio", "${allMemories.size} facts"),
                row(JarvisSettingsPage.AUTHORIZATIONS, I.Security, c.danger, "System Authorizations", "13 System Capabilities"),
                row(JarvisSettingsPage.CONTACTS, I.Contacts, c.accentTeal, "Contacts & Quick Dial", "WhatsApp & Call Nicknames"),
                row(
                    JarvisSettingsPage.WHATSAPP_AUTO_REPLY,
                    I.MarkChatUnread,
                    c.accentTeal,
                    "WhatsApp Auto-Reply",
                    when {
                        !waAutoEnabled -> "Off"
                        waDirectSaved -> "Direct • Saved Contacts"
                        else -> "Smart Confirm Mode"
                    }
                ),
                row(JarvisSettingsPage.SETUP, I.Checklist, c.success, "Setup for Aura Voice"),
                row(JarvisSettingsPage.WAKE, I.Hearing, c.accentTeal, "Waking Aura", if (hotword == "phrase") "Wake phrase" else "Button"),
                row(JarvisSettingsPage.PERSONALITY, I.Face, c.accentPink, "Personality & you"),
                row(JarvisSettingsPage.SCREEN, I.Visibility, c.info, "Screen & look")
            )
        ).forEach { com.example.gemini.ui.settings.SettingsRowGroup(it, cardBg) }
    }
}

/** One section of Settings → Jarvis on its own page (the page title is in the settings top bar). */
@Composable
fun JarvisSettingsSectionPage(page: JarvisSettingsPage, cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val P = JarvisPreferences
    val enabled by P.enabled.state.collectAsState()
    val agentName by P.agent.state.collectAsState()
    // null until the user picks the agent Jarvis talks to
    val agent: AgentKind? = agentName.takeIf { it.isNotBlank() }?.let { runCatching { AgentKind.valueOf(it) }.getOrNull() }
    val agentTitle = when (agent) {
        AgentKind.CLAUDE -> "Claude Code"
        AgentKind.AGY -> "Antigravity"
        AgentKind.OPENCODE -> "OpenCode"
        AgentKind.CODEX -> "Codex"
        AgentKind.OCTOMIND -> "Octomind"
        AgentKind.API_KEY -> "API Key"
        null -> "the agent"
    }

    Column(
        Modifier.fillMaxSize().bouncyVerticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (page == JarvisSettingsPage.WHATSAPP_AUTO_REPLY) {
            WhatsAppAutoReplySettingsContent(cardBg = cardBg, cardBorder = cardBorder)
            Spacer(Modifier.height(24.dp))
            return@Column
        }
        if (!JarvisController.isAttached) {
            Text("Jarvis is starting…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            return@Column
        }
        val vm = JarvisController.vm
        when (page) {
            JarvisSettingsPage.AGENT -> {
                JCard(cardBg, cardBorder, "") {
                    val enabledAgents by vm.enabledAgents.collectAsState()
                    JChips(
                        listOf(
                            AgentKind.CLAUDE.name to "Claude Code",
                            AgentKind.AGY.name to "Antigravity",
                            AgentKind.OPENCODE.name to "OpenCode",
                            AgentKind.CODEX.name to "Codex",
                            AgentKind.OCTOMIND.name to "Octomind",
                            AgentKind.API_KEY.name to "API Key"
                        ),
                        agentName
                    ) { P.agent.set(it); P.modelId.set("") }
                    if (agent == null) {
                        Text("Pick the agent Jarvis talks to. Nothing is selected yet, so Jarvis can't answer.", fontSize = 12.5.sp, color = Color(0xFFF59E0B))
                    } else if (agent !in enabledAgents) {
                        Text("$agentTitle is turned off in Settings → Agents: turn it on, or pick another agent here.", fontSize = 12.5.sp, color = Color(0xFFF59E0B))
                    }
                    val models by (when (agent) {
                        AgentKind.CLAUDE -> vm.claudeBackend.availableModels
                        AgentKind.OPENCODE -> vm.openCodeBackend.availableModels
                        AgentKind.CODEX -> vm.codexBackend.availableModels
                        AgentKind.OCTOMIND -> vm.octomindBackend.availableModels
                        AgentKind.API_KEY -> vm.directApiBackend.availableModels
                        else -> vm.agyBackend.enabledModels
                    }).collectAsState()
                    val modelId by P.modelId.state.collectAsState()
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { menu = true }) {
                            val label = models.firstOrNull { it.id == modelId }?.let { it.displayName.ifBlank { it.id } } ?: "Default model"
                            Text("Model: $label")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Default model") }, onClick = { P.modelId.set(""); menu = false })
                            models.forEach { m ->
                                DropdownMenuItem(text = { Text(m.displayName.ifBlank { m.id }) }, onClick = { P.modelId.set(m.id); menu = false })
                            }
                        }
                    }
                    JHint("Jarvis talks to a normal hidden chat of this agent (find it under Jarvis in the chat list). A fast model feels best for voice; " +
                        "big jobs run as tasks in their own chats.")
                }
            }
            JarvisSettingsPage.PERSONALITY -> {
                JCard(cardBg, cardBorder, "") {
                    val persona by P.persona.state.collectAsState()
                    Text("Jarvis speaks as", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("" to "Not set", "female" to "Female", "male" to "Male", "neutral" to "Neutral"), persona) { P.persona.set(it) }
                    JHint("The grammatical gender Jarvis uses for itself. It matters in languages like Hindi (“main kar rahi hoon” / “main kar raha hoon”). " +
                        "Pick a matching voice under Voice output.")
                    val about by P.aboutUser.state.collectAsState()
                    OutlinedTextField(
                        value = about, onValueChange = { P.aboutUser.set(it.take(2000)) },
                        label = { Text("About you and extra instructions") },
                        placeholder = { Text("e.g. Call me Santosh. Reply in Hinglish. I mostly work on the Aura AI project.", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8
                    )
                    JHint("Sent with the first message of every new Jarvis chat. When you change it (or the persona), the open chat is told with your next message. " +
                        "Jarvis' own memory note (Settings → Jarvis → Jarvis chat) is separate: Jarvis edits that one itself.")
                    Spacer(Modifier.height(10.dp))
                    val customVoicePrompt by P.customVoicePrompt.state.collectAsState()
                    OutlinedTextField(
                        value = customVoicePrompt,
                        onValueChange = { P.customVoicePrompt.set(it.take(6000)) },
                        label = { Text("Voice Agent Custom System Prompt (optional)") },
                        placeholder = { Text("Paste custom Android operator & conversation rules here — condensed cleanly for live audio.", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 10
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            P.customVoicePrompt.set(com.example.gemini.data.prompt.AuraVoicePromptProfile.USER_FULL_VOICE_SPEC_TEMPLATE)
                        }) { Text("Load Full Operator Spec", fontSize = 12.sp) }
                        if (customVoicePrompt.isNotBlank()) {
                            TextButton(onClick = { P.customVoicePrompt.set("") }) { Text("Reset Built-in", fontSize = 12.sp) }
                        }
                    }
                    JHint("Automatically merged into real-time Voice sessions along with IntentRegistry, learned app hints, and Risk-Policy safety gates.")
                }
            }
            JarvisSettingsPage.SETUP -> {
                if (!enabled) {
                    JHint("Turn on Jarvis first (Settings → Jarvis).")
                } else {
                    if (agent == null) {
                        JHint("Pick the agent Jarvis talks to first (Settings → Jarvis → Agent).")
                    } else JCard(cardBg, cardBorder, "Setup for Aura Voice") {
                        val deviceId = remember(context) {
                            runCatching { android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "" }.getOrDefault("")
                        }
                        val headers = if (deviceId.isNotBlank()) mapOf("X-Device-Id" to deviceId) else emptyMap()
                        val url = "http://127.0.0.1:${AndroidLocalBridgeServer.DEFAULT_PORT}/jarvis"
                        val name = AndroidLocalBridgeServer.JARVIS_MCP_NAME
                        val mcpProblem by JarvisController.mcpProblem.collectAsState()
                        if (mcpProblem) {
                            Text(
                                "Jarvis reported that its app tools are missing in $agentTitle. Add the Jarvis MCP server below (then start a fresh Jarvis chat).",
                                fontSize = 12.5.sp, color = Color(0xFFF59E0B)
                            )
                        }

                        // 1. the MCP server (API Key mode runs in-app without external MCP servers)
                        if (agent == AgentKind.API_KEY) {
                            JStep(
                                "1. Built-in tool bridge",
                                "API Key chats run directly against your LLM provider with built-in local tool routing.",
                                true,
                                "Ready"
                            ) {
                                Toast.makeText(context, "API Key mode uses built-in Aura tools automatically.", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            val claudeServers by vm.claudeConfig.mcpServers.collectAsState()
                            val agyServers by vm.mcpServers.collectAsState()
                            // OpenCode keeps the servers the app adds in the bridge's OpenCode config
                            var openCodeServers by remember { mutableStateOf<Set<String>>(emptySet()) }
                            val reloadOpenCodeMcp: () -> Unit = { scope.launch { vm.openCodeBackend.client.mcpServers().onSuccess { openCodeServers = it } } }
                            // Codex keeps them in its own config.toml
                            var codexServers by remember { mutableStateOf<Set<String>>(emptySet()) }
                            val reloadCodexMcp: () -> Unit = { scope.launch { vm.codexBackend.mcpServerNames().onSuccess { codexServers = it } } }
                            LaunchedEffect(agent) {
                                when (agent) {
                                    AgentKind.CLAUDE -> vm.claudeConfig.loadMcp(null)
                                    AgentKind.OPENCODE -> reloadOpenCodeMcp()
                                    AgentKind.CODEX -> reloadCodexMcp()
                                    AgentKind.AGY -> vm.loadMcpServers()
                                    AgentKind.OCTOMIND -> Unit
                                    AgentKind.API_KEY -> Unit
                                }
                            }
                            val mcpState = when (agent) {
                                AgentKind.CLAUDE -> claudeServers.firstOrNull { it.name == name }?.status
                                AgentKind.AGY -> agyServers.firstOrNull { it.name == name }?.status
                                AgentKind.OPENCODE, AgentKind.CODEX, AgentKind.OCTOMIND, AgentKind.API_KEY -> null
                            }
                            val mcpAdded = when (agent) {
                                AgentKind.CLAUDE -> claudeServers.any { it.name == name }
                                AgentKind.OPENCODE -> name in openCodeServers
                                AgentKind.CODEX -> name in codexServers
                                AgentKind.AGY -> agyServers.any { it.name == name }
                                AgentKind.OCTOMIND, AgentKind.API_KEY -> true
                            }
                            JStep(
                                "1. Add the Jarvis MCP server",
                                if (mcpAdded) "Added" + (mcpState?.let { " · $it" } ?: "") else "Required: these are the tools Jarvis controls the app with.",
                                mcpAdded, if (mcpAdded) "Refresh" else "Add"
                            ) {
                                when (agent) {
                                    AgentKind.CODEX -> {
                                        if (mcpAdded) reloadCodexMcp()
                                        else scope.launch {
                                            vm.codexBackend.addRemoteMcp(name, url, headers)
                                                .onSuccess { reloadCodexMcp(); Toast.makeText(context, "Added to Codex", Toast.LENGTH_SHORT).show() }
                                                .onFailure { Toast.makeText(context, it.message ?: "Could not add it", Toast.LENGTH_LONG).show() }
                                        }
                                    }
                                    AgentKind.OPENCODE -> {
                                        if (mcpAdded) reloadOpenCodeMcp()
                                        else scope.launch {
                                            vm.openCodeBackend.client.addRemoteMcp(name, url, headers)
                                                .onSuccess { reloadOpenCodeMcp(); Toast.makeText(context, "Added to OpenCode", Toast.LENGTH_SHORT).show() }
                                                .onFailure { Toast.makeText(context, it.message ?: "Could not add it", Toast.LENGTH_LONG).show() }
                                        }
                                    }
                                    AgentKind.CLAUDE -> {
                                        if (mcpAdded) vm.claudeConfig.loadMcp(null)
                                        else vm.claudeConfig.addMcp(ClaudeMcpAddRequest(name = name, transport = "http", url = url, headers = headers), null)
                                    }
                                    AgentKind.AGY -> {
                                        if (mcpAdded) vm.loadMcpServers()
                                        else vm.saveMcpServer(McpServerSpec(serverName = name, serverUrl = url, headers = headers))
                                    }
                                    AgentKind.OCTOMIND, AgentKind.API_KEY -> Unit
                                }
                            }
                        }

                        // 2. never ask about Jarvis' own tools (Claude)
                        if (agent == AgentKind.CLAUDE) {
                            val settings by vm.claudeConfig.settings.collectAsState()
                            LaunchedEffect(Unit) { vm.claudeConfig.loadSettings() }
                            val allowed = settings != null && vm.claudeConfig.rules("allow").contains("mcp__$name")
                            JStep(
                                "2. Let Jarvis' tools run without asking",
                                if (allowed) "Allowed" else "Otherwise every spoken answer would need an approval.",
                                allowed, "Allow"
                            ) { vm.claudeConfig.addRule("allow", "mcp__$name") }
                        }

                        // 3. the microphone
                        var hasMic by remember { mutableStateOf(JarvisController.hasMic()) }
                        val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
                        JStep(
                            "${if (agent == AgentKind.CLAUDE) "3" else "2"}. Allow the microphone",
                            if (hasMic) "Allowed" else "Needed to hear you.",
                            hasMic, "Allow"
                        ) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }

                        // 4. the optional skill (for CLI agents with filesystem skill directories)
                        if (agent != AgentKind.API_KEY) {
                            var skillInstalled by remember(agent) { mutableStateOf<Boolean?>(null) }
                            LaunchedEffect(agent) { skillInstalled = runCatching { JarvisSkill.isInstalled(agent) }.getOrDefault(false) }
                            JStep(
                                "Optional: install the Jarvis skill",
                                when (skillInstalled) { true -> "Installed"; false -> "Not needed: the guide goes with the first message."; null -> "Checking…" },
                                skillInstalled == true, if (skillInstalled == true) "Reinstall" else "Install"
                            ) {
                                scope.launch {
                                    JarvisSkill.install(agent)
                                        .onSuccess { skillInstalled = true; Toast.makeText(context, "Installed $it", Toast.LENGTH_SHORT).show() }
                                        .onFailure { Toast.makeText(context, it.message ?: "Install failed", Toast.LENGTH_LONG).show() }
                                }
                            }
                        }
                        JHint("The first message of every Jarvis chat carries the whole guide and the list of its tools with their parameters, so the " +
                            "model acts at once instead of searching. If the Jarvis MCP server is missing, Jarvis says so and this card shows a warning.")
                    }
                }
            }
            JarvisSettingsPage.WAKE -> {
                JCard(cardBg, cardBorder, "") {
                    val hotword by P.hotword.state.collectAsState()
                    Text("Trigger", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("push" to "Button / tile / headset", "phrase" to "Wake phrase too"), hotword) { P.hotword.set(it) }
                    if (hotword == "phrase") {
                        val phrase by P.wakePhrase.state.collectAsState()
                        JField("Wake phrase(s), comma separated", phrase) { P.wakePhrase.set(it.lowercase()) }
                        val voskWake by P.voskWakeWordEnabled.state.collectAsState()
                        JSwitch(
                            "Offline Vosk Owner Wake Standby",
                            "Uses bundled offline Vosk + 128-d Owner Voice Match so only your voice activates Aura.",
                            voskWake
                        ) { P.voskWakeWordEnabled.set(it) }
                        val match by P.wakeMatch.state.collectAsState()
                        JChips(listOf("phrase" to "Whole phrase", "name" to "The name alone"), match) { P.wakeMatch.set(it) }
                        JHint("“Hey Aura, open my project” or “Hey Jarvis” starts right away. Train your voice in Settings -> Voice & Mic for owner-only wakeup.")
                    }
                    val hands by P.handsFree.state.collectAsState()
                    JSwitch(
                        "Hands-free mode",
                        "Keeps Jarvis' microphone service running so the wake phrase and the headset button work with the screen off or another app open. " +
                            "A notification shows its state with Talk / Send / Stop.",
                        hands, enabledSwitch = enabled
                    ) { JarvisController.setHandsFree(it) }
                    val headset by P.headsetButton.state.collectAsState()
                    JSwitch("Headset button", "With hands-free on: one press talks (or sends), two presses stop. Works while no music app holds the button.", headset) { P.headsetButton.set(it) }
                    JHint("Quick Settings tile: pull down the notification shade, edit the tiles and add “Jarvis” to talk from anywhere with one tap.")
                }
            }
            JarvisSettingsPage.LISTEN -> {
                JCard(cardBg, cardBorder, "") {
                    JHint("You can always send with the Send button on the card, the headset button or the notification's Send.")
                    val auto by P.autoSend.state.collectAsState()
                    JSwitch(
                        "Send automatically when I pause",
                        "Off: nothing is sent while you take a break to think. Say a send phrase or tap Send when you're done.",
                        auto
                    ) { P.autoSend.set(it) }
                    if (auto) {
                        val mode by P.sendMode.state.collectAsState()
                        JChips(listOf("smart" to "Smart pause", "pause" to "Fixed pause"), if (mode == "pause") "pause" else "smart") { P.sendMode.set(it) }
                        JHint(if (mode == "pause") "Sent after a fixed pause. A bar on the card fills while it counts down; tap Wait to keep talking."
                        else "Jarvis waits longer when you sound unfinished (“…and”, “…the”) and less for short answers. Tap Wait to keep talking.")
                    }
                    val silence by P.silenceMs.state.collectAsState()
                    JSlider("Pause before sending", silence.toFloat(), 600f..4000f, "%.1f s".format(silence / 1000f)) { P.silenceMs.set(it.toInt()) }
                    val answers by P.answerSend.state.collectAsState()
                    Text("Answers to Jarvis' questions", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("same" to "Like everything else", "auto" to "Send on pause"), answers) { P.answerSend.set(it) }
                    JHint(if (answers == "auto") "When Jarvis just asked you something, your answer is sent after the pause above, even with auto send off."
                    else "Answers are sent exactly like everything else. The send mode is fixed when the microphone opens and never changes while you talk.")

                    // send phrases
                    val sendOn by P.sendPhrasesOn.state.collectAsState()
                    val sendRaw by P.sendPhrases.state.collectAsState()
                    val cancelOn by P.cancelPhrasesOn.state.collectAsState()
                    val cancelRaw by P.cancelPhrases.state.collectAsState()
                    val sendList = remember(sendRaw) { com.example.gemini.data.jarvis.JarvisPhrases.parse(sendRaw) }
                    val cancelList = remember(cancelRaw) { com.example.gemini.data.jarvis.JarvisPhrases.parse(cancelRaw) }
                    JSwitch("Send with a phrase", "End with one of these and it is sent at once (the phrase itself is not sent).", sendOn) { P.sendPhrasesOn.set(it) }
                    if (sendOn) {
                        FoldedPhrases("Send phrases", sendList.size) {
                            PhraseEditor(sendList, cancelList, "cancel", com.example.gemini.data.jarvis.JarvisPhrases.SUGGESTED_SEND) {
                                P.sendPhrases.set(com.example.gemini.data.jarvis.JarvisPhrases.format(it))
                            }
                        }
                    }
                    JSwitch("Cancel with a phrase", "End with one of these and nothing is sent.", cancelOn) { P.cancelPhrasesOn.set(it) }
                    if (cancelOn) {
                        FoldedPhrases("Cancel phrases", cancelList.size) {
                            PhraseEditor(cancelList, sendList, "send", com.example.gemini.data.jarvis.JarvisPhrases.SUGGESTED_CANCEL) {
                                P.cancelPhrases.set(com.example.gemini.data.jarvis.JarvisPhrases.format(it))
                            }
                        }
                    }
                    if (sendOn || cancelOn) {
                        JHint("A phrase only counts at the very end. “…and send it”, “…to send it”, “can you do it” and “don't send it” stay part of your " +
                            "message. Short or everyday phrases (“send”, “over”, “do it”) only count when you say them on their own after a short pause. " +
                            "When a phrase keeps firing by mistake, remove it or add a longer sentence instead (e.g. “jarvis send it now”).")
                    }
                    val listenAfter by P.listenAfter.state.collectAsState()
                    Text("After Jarvis speaks, listen for your reply", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("auto" to "When it expects an answer", "always" to "Always", "never" to "Never"), listenAfter) { P.listenAfter.set(it) }
                    JHint(when (listenAfter) {
                        "always" -> "The microphone opens after every answer while you are talking to Jarvis."
                        "never" -> "The microphone only opens when you tap or wake Jarvis (and when it asks you something it needs right away)."
                        else -> "Jarvis decides: after “Done, want me to run it?” the microphone opens; after “Saved the file.” it does not. Questions always open it."
                    })
                    if (listenAfter != "never") {
                        val follow by P.followUpSeconds.state.collectAsState()
                        JSlider("Wait for a reply", follow.toFloat(), 3f..20f, "$follow s") { P.followUpSeconds.set(it.toInt()) }
                        JHint("If you say nothing at all in this time, the microphone closes with a soft tone.")
                    }
                    val maxListen by P.maxListenSeconds.state.collectAsState()
                    JSlider("Longest single message", maxListen.toFloat(), 20f..240f, "$maxListen s") { P.maxListenSeconds.set(it.toInt()) }
                    val side by P.sideTalk.state.collectAsState()
                    Text("Talking to other people nearby", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("off" to "Off", "smart" to "Smart", "strict" to "Strict"), side) { P.sideTalk.set(it) }
                    JHint(when (side) {
                        "off" -> "Everything heard is for Jarvis."
                        "strict" -> "During follow-up listening Jarvis only reacts when you say its name (or answer its question)."
                        else -> "During follow-up listening Jarvis ignores what was clearly said to someone else, and filler like “um”."
                    })
                    val busyB by P.busyBehavior.state.collectAsState()
                    Text("Speaking while Jarvis is still working", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("queue" to "Wait for it", "interrupt" to "Always interrupt", "smart" to "My interrupt phrases"), busyB) { P.busyBehavior.set(it) }
                    if (busyB == "smart") JHint("Only a message that starts with one of your interrupt phrases (Voice shortcuts below) stops Jarvis' work; anything else waits.")
                    val earcons by P.earcons.state.collectAsState()
                    JSwitch("Tones when the microphone opens and closes", null, earcons) { P.earcons.set(it) }
                    val stt by P.sttEngine.state.collectAsState()
                    Text("Speech recognition", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("auto" to "Same as agent", "claude" to "Claude", "agy" to "Antigravity", "android" to "This device"), stt) { P.sttEngine.set(it) }
                    JHint("“This device” uses Android's recognizer and needs no sign-in. If the agent's dictation fails, Jarvis switches to the device for the rest of the session.")
                    val lang by P.sttLanguage.state.collectAsState()
                    JField("Language (e.g. en, hi, es)", lang) { P.sttLanguage.set(it) }
                }
                JCard(cardBg, cardBorder, "Microphone Sensitivity") {
                    com.example.gemini.ui.components.MicSensitivityControls()
                }
                JCard(cardBg, cardBorder, "Voice shortcuts") {
                    JHint("Your own phrases that act at once, without asking the model, when you say them on their own (optionally with “Jarvis” or “please”). " +
                        "There are none until you add them, so a plain “okay” or “stop” in a conversation always goes to Jarvis like anything else.")
                    val J = com.example.gemini.data.jarvis.JarvisPhrases
                    listOf(
                        Triple("Stop everything", P.cmdStop, "stop"),
                        Triple("End the conversation", P.cmdBye, "bye"),
                        Triple("Repeat the last answer", P.cmdRepeat, "repeat"),
                        Triple("Speak slower", P.cmdSlower, "slower"),
                        Triple("Speak faster", P.cmdFaster, "faster"),
                        Triple("Quiet mode on", P.cmdQuietOn, "quiet_on"),
                        Triple("Quiet mode off", P.cmdQuietOff, "quiet_off"),
                        Triple("Start a new session", P.cmdNewSession, "new_session"),
                        Triple("Interrupt Jarvis' work (starts a message)", P.interruptPhrases, "interrupt")
                    ).forEach { (title, pref, id) ->
                        val raw by pref.state.collectAsState()
                        val list = remember(raw) { J.parse(raw) }
                        FoldedPhrases(title, list.size) {
                            PhraseEditor(list, emptyList(), "other", J.SUGGESTED_SHORTCUTS[id].orEmpty()) { pref.set(J.format(it)) }
                        }
                    }
                }
            }
            JarvisSettingsPage.VOICE -> {
                JCard(cardBg, cardBorder, "") {
                    val quiet by P.quietMode.state.collectAsState()
                    JSwitch("Quiet mode", "Jarvis shows its answers on the card instead of saying them (meetings, night). Also in quick settings (tune icon).", quiet) { P.quietMode.set(it) }
                    val engine by P.ttsEngine.state.collectAsState()
                    JChips(
                        listOf(
                            "deepgram" to "Deepgram Aura",
                            "gemini" to "Google Gemini",
                            "android" to "This device",
                            "google_cloud" to "Google Cloud",
                            "openai" to "OpenAI-compatible"
                        ),
                        engine
                    ) { P.ttsEngine.set(it) }
                    val voice by P.ttsVoice.state.collectAsState()
                    val language by P.ttsLanguage.state.collectAsState()
                    if (engine == "android") {
                        var voices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
                        var menu by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { voices = runCatching { JarvisVoice.deviceVoices() }.getOrDefault(emptyList()) }
                        Box {
                            OutlinedButton(onClick = { menu = true }) { Text("Voice: " + (voices.firstOrNull { it.first == voice }?.second ?: "System default")) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("System default") }, onClick = { P.ttsVoice.set(""); menu = false })
                                voices.take(80).forEach { (id, label) ->
                                    DropdownMenuItem(text = { Text(label, fontSize = 13.sp) }, onClick = { P.ttsVoice.set(id); menu = false })
                                }
                            }
                        }
                        JField("Language (optional, e.g. en-US)", language) { P.ttsLanguage.set(it) }
                    } else if (engine == "deepgram") {
                        val dgKey by P.deepgramApiKey.state.collectAsState()
                        JField("Deepgram API key", dgKey, secret = true) { P.deepgramApiKey.set(it) }
                        JHint("Ultra-fast human studio voice powered by Deepgram Aura (\$200 free trial active).")
                        Text("Voice", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        JChips(
                            listOf(
                                "aura-asteria-en" to "Asteria (Warm Female)",
                                "aura-luna-en" to "Luna (Bright Female)",
                                "aura-orion-en" to "Orion (Approachable Male)",
                                "aura-arcas-en" to "Arcas (Deep Male)",
                                "aura-athena-en" to "Athena (Calm Female)",
                                "aura-helios-en" to "Helios (Warm Male)"
                            ),
                            voice.ifBlank { "aura-asteria-en" }
                        ) { P.ttsVoice.set(it) }
                    } else if (engine == "gemini") {
                        val key by P.ttsApiKey.state.collectAsState()
                        val liveKey by P.liveApiKey.state.collectAsState()
                        val effectiveKey = key.ifBlank { liveKey }
                        JField("Gemini API key (AI Studio)", effectiveKey, secret = true) {
                            P.ttsApiKey.set(it)
                            P.liveApiKey.set(it)
                        }
                        JHint("Uses Google AI Studio Gemini Live API (gemini-3.8-live / 3.1-flash) with your free key (AIzaSy...).")

                        Spacer(Modifier.height(6.dp))
                        Text("Live / Voice Model", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        val selectedModel by P.liveModel.state.collectAsState()

                        var detectedModels by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
                        var isDetecting by remember { mutableStateOf(false) }
                        var detectStatus by remember { mutableStateOf<String?>(null) }

                        val baseModels = listOf(
                            "models/gemini-3.8-live" to "Gemini 3.8 Live",
                            "models/gemini-3.1-flash-live-preview" to "Gemini 3.1 Flash",
                            "models/gemini-3.1-flash-agent" to "Gemini 3.1 Flash Agent"
                        )
                        val availableModels = (baseModels + detectedModels).distinctBy { it.first }

                        JChips(
                            availableModels,
                            selectedModel.ifBlank { "models/gemini-3.8-live" }
                        ) {
                            P.liveModel.set(it)
                            P.ttsModel.set(it)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val k = effectiveKey.trim()
                                    if (k.isBlank()) {
                                        detectStatus = "Enter an API key first"
                                        return@OutlinedButton
                                    }
                                    isDetecting = true
                                    detectStatus = "Querying API..."
                                    scope.launch {
                                        val list = JarvisVoice.detectGeminiModels(k)
                                        if (list.isNotEmpty()) {
                                            detectedModels = list
                                            detectStatus = "Found ${list.size} active models"
                                        } else {
                                            detectStatus = "Check key or network"
                                        }
                                        isDetecting = false
                                    }
                                },
                                enabled = !isDetecting
                            ) {
                                Text(if (isDetecting) "Detecting..." else "Auto-Detect Models", fontSize = 12.sp)
                            }
                            detectStatus?.let {
                                Text(
                                    it,
                                    fontSize = 11.sp,
                                    color = if (it.startsWith("Found")) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Voice", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        JChips(
                            listOf(
                                "Charon" to "Charon (Male)",
                                "Orus" to "Orus (Male)",
                                "Fenrir" to "Fenrir (Male)",
                                "Puck" to "Puck",
                                "Aoede" to "Aoede (Female)",
                                "Kore" to "Kore (Female)",
                                "Leda" to "Leda (Female)"
                            ),
                            voice.ifBlank { "Charon" }
                        ) { chosen ->
                            if (chosen !in com.example.gemini.data.live.GeminiConstants.DEEP_MALE_VOICES) {
                                P.permanentMaleVoice.set(false)
                            }
                            P.ttsVoice.set(chosen)
                            P.liveVoice.set(chosen)
                        }
                    } else {
                        val key by P.ttsApiKey.state.collectAsState()
                        JField("API key", key, secret = true) { P.ttsApiKey.set(it) }
                        if (engine == "google_cloud") {
                            JField("Voice name (e.g. en-US-Neural2-F)", voice) { P.ttsVoice.set(it) }
                            JField("Language code (e.g. en-US)", language) { P.ttsLanguage.set(it) }
                            JHint("Note: If using a Google AI Studio key (AIzaSy...), Aura AI automatically routes to Gemini Speech to prevent HTTP 401 errors.")
                        } else {
                            val base by P.ttsBaseUrl.state.collectAsState()
                            val model by P.ttsModel.state.collectAsState()
                            JField("Base URL (default https://api.openai.com/v1)", base) { P.ttsBaseUrl.set(it) }
                            JField("Model (default tts-1)", model) { P.ttsModel.set(it) }
                            JField("Voice (default alloy)", voice) { P.ttsVoice.set(it) }
                        }
                        JHint("If the online voice fails, Jarvis falls back to this device's voice.")
                    }
                    val rate by P.ttsRate.state.collectAsState()
                    JSlider("Speed", rate, 0.5f..2f, "%.1fx".format(rate)) { P.ttsRate.set(it) }
                    val pitch by P.ttsPitch.state.collectAsState()
                    JSlider("Pitch", pitch, 0.5f..2f, "%.1f".format(pitch)) { P.ttsPitch.set(it) }
                    val err by JarvisVoice.lastError.collectAsState()
                    err?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(onClick = { scope.launch { JarvisVoice.speak("Hello, I'm Aura. This is how I sound.", wait = false) } }) { Text("Test voice") }
                    val progress by P.speakProgress.state.collectAsState()
                    JSwitch("Speak progress updates", "Jarvis says a short line while a long step runs.", progress) { P.speakProgress.set(it) }
                    JHint("You can also say “speak slower”, “faster” or “repeat that”: Jarvis handles those at once, without asking the model.")
                }
            }
            JarvisSettingsPage.TASKS -> {
                JCard(cardBg, cardBorder, "") {
                    JHint("Say “build the release and tell me when it's done”: Jarvis starts a task in its own chat and watches it. You can ask how it is going, " +
                        "redirect it (“also run the tests”), stop it, or answer its questions by voice. Tasks are listed in the Jarvis panel.")
                    val routing by P.eventRouting.state.collectAsState()
                    Text("When a task finishes, fails or gets stuck", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("model" to "Jarvis decides", "speak" to "Just tell me"), routing) { P.eventRouting.set(it) }
                    JHint(if (routing == "model") "Jarvis reads the result, tells you the gist and follows up (asks you, passes answers on). Uses a model turn per event."
                    else "Jarvis just announces it (“Release build is done”), without a model turn.")
                    val taskAppr by P.taskApprovals.state.collectAsState()
                    Text("Approvals inside tasks", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("policy" to "Use my approval rules", "jarvis" to "Jarvis decides"), taskAppr) { P.taskApprovals.set(it) }
                    JHint(if (taskAppr == "jarvis") "Jarvis approves what clearly serves the task's goal and asks you about anything risky or unclear (needs “Jarvis decides” above)."
                    else "Approvals follow “Approvals by voice” below: approved automatically or read out to you.")
                    val stall by P.stallMinutes.state.collectAsState()
                    Text("Report a task with no progress after", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("0" to "Never", "5" to "5 min", "10" to "10 min", "20" to "20 min", "45" to "45 min"), stall.toString()) { P.stallMinutes.set(it.toInt()) }
                    val done by P.announceDone.state.collectAsState()
                    JSwitch("Say when any other chat finishes", "“<chat title> is done. Please check it.” for chats that are not Jarvis tasks.", done) { P.announceDone.set(it) }
                    if (done) {
                        val off by P.announceOffscreenOnly.state.collectAsState()
                        JSwitch("Not for the chat I'm looking at", null, off) { P.announceOffscreenOnly.set(it) }
                    }
                    val sum by P.announceSummary.state.collectAsState()
                    JSwitch("Also read the start of the reply", "For announcements without a model turn.", sum) { P.announceSummary.set(it) }
                    val low by P.announceUsageLow.state.collectAsState()
                    JSwitch("Warn when the 5-hour usage is almost gone", "Once per window, at about 15% left (Claude Code).", low) { P.announceUsageLow.set(it) }
                }
                JCard(cardBg, cardBorder, "Command center") {
                    JHint("Open the Jarvis tab in the chat list and tap “New Jarvis chat” to type to Jarvis like in any chat. Give it a big job: it writes a " +
                        "mission (goal, done-when, steps), creates teams of agents (e.g. builders and reviewers), hands out tasks in parallel, checks what comes " +
                        "back and keeps going. The strip above the input shows the mission, the teams' tasks and the switches below.")
                    val speakDefault by P.managerSpeakDefault.state.collectAsState()
                    JSwitch("Read replies out loud in new Jarvis chats", "Each chat has its own Voice switch on its strip; this is the default for new ones.", speakDefault) {
                        P.managerSpeakDefault.set(it)
                    }
                    val guard by P.waitGuard.state.collectAsState()
                    Text("When Jarvis sleeps or polls while waiting for its tasks", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("interrupt" to "Stop it, hand it the news", "remind" to "Only remind it", "off" to "Leave it"), guard) { P.waitGuard.set(it) }
                    JHint(when (guard) {
                        "interrupt" -> "A turn that waits (sleep, wait loops, wake-up timers) is stopped once news is waiting, or after 12 seconds while its tasks run; the news goes in at once."
                        "remind" -> "The next message tells it not to wait; the news still waits until its turn ends."
                        else -> "No guard: news waits until Jarvis ends its turn by itself."
                    })
                    val batch by P.eventBatchMs.state.collectAsState()
                    Text("Collect news before sending it", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("0" to "At once", "2000" to "2 s", "5000" to "5 s", "15000" to "15 s"), batch.toString()) { P.eventBatchMs.set(it.toInt()) }
                    JHint("Whatever comes in meanwhile, and everything that finished while Jarvis was busy, goes to it together in one message.")
                    val nudges by P.autopilotMaxNudges.state.collectAsState()
                    Text("Autopilot gives up after", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("2" to "2 nudges", "4" to "4 nudges", "8" to "8 nudges", "15" to "15 nudges"), nudges.toString()) { P.autopilotMaxNudges.set(it.toInt()) }
                    JHint("With autopilot on, Jarvis is nudged to continue whenever it stops while the mission is unfinished and nothing runs. Nudges in a row without progress pause it.")
                    JHint("Whether Jarvis chats also show in All: Settings → Jarvis, “Jarvis chats in the chat list”.")
                    JHint("Several Jarvis chats can work at the same time. Each one runs and hears about only its own tasks; they never steer each other's work.")
                }
            }
            JarvisSettingsPage.APPROVALS -> {
                JCard(cardBg, cardBorder, "") {
                    val policy by P.permissionPolicy.state.collectAsState()
                    var confirmAll by remember { mutableStateOf(false) }
                    JChips(
                        listOf("ask_each" to "Ask me each time", "auto_readonly" to "Auto: read-only", "auto_except_risky" to "Auto: except risky", "auto_all" to "Auto: everything"),
                        policy
                    ) { if (it == "auto_all") confirmAll = true else P.permissionPolicy.set(it) }
                    JHint(
                        when (policy) {
                            "auto_readonly" -> "Reading files and searching is approved; anything else is read out and needs a yes."
                            "auto_except_risky" -> "Everything is approved except risky actions (deleting, pushing, installing from the web), which are read out first."
                            "auto_all" -> "Nothing is asked. Use only if you fully trust what the agents do."
                            else -> "Jarvis reads each request out (“It wants to run the command…”) and waits for your yes or no."
                        } + " Jarvis' own tools never need approval. The chat on screen is only handled while hands-free mode is on (tasks always are)."
                    )
                    if (confirmAll) {
                        AlertDialog(
                            onDismissRequest = { confirmAll = false },
                            title = { Text("Approve everything automatically?") },
                            text = { Text("Agents will run commands, edit files and delete things without asking, including by mistake. Only choose this if you accept that.") },
                            confirmButton = { TextButton(onClick = { P.permissionPolicy.set("auto_all"); confirmAll = false }) { Text("Yes, approve everything") } },
                            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } }
                        )
                    }
                    val allow by P.allowSettingChanges.state.collectAsState()
                    JSwitch(
                        "Let Jarvis change app settings",
                        "Theme, chat font size, floating bubble and switcher, new-chat agent. Jarvis' own voice and listening options can always be changed by voice; " +
                            "approval and security settings never.",
                        allow
                    ) { P.allowSettingChanges.set(it) }
                }
            }
            JarvisSettingsPage.SCREEN -> {
                JCard(cardBg, cardBorder, "") {
                    val screenOn by P.keepScreenOn.state.collectAsState()
                    Text("Keep the screen on", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("always" to "While Jarvis is on", "active" to "While it's active", "off" to "Never"), screenOn) { P.keepScreenOn.set(it) }
                    JHint("“While it's active”: while Jarvis listens, works or speaks, or a task runs. Running chats of both agents keep the screen on anyway.")
                    val floatingEnabled by P.floatingOrbEnabled.state.collectAsState()
                    JSwitch("Show floating draggable bubble", "Display the draggable bubble overlay across the screen. Turn off to keep the UI clean and use the in-app Voice screen instead.", floatingEnabled) { P.floatingOrbEnabled.set(it) }
                    val size by P.orbSize.state.collectAsState()
                    Text("Orb while idle", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("tiny" to "Tiny", "small" to "Small", "normal" to "Normal", "hidden" to "Hidden"), size) { P.orbSize.set(it) }
                    JHint("Drag the orb anywhere: it rests on the nearest edge. “Hidden” shows it only while Jarvis is active (use the tile, headset or wake phrase).")
                    val style by P.orbStyle.state.collectAsState()
                    JChips(listOf("floating" to "Floating card", "fullscreen" to "Full screen"), style) { P.orbStyle.set(it) }
                    val haptics by P.haptics.state.collectAsState()
                    JSwitch("Vibrate when listening starts", null, haptics) { P.haptics.set(it) }
                    val activity by P.showActivity.state.collectAsState()
                    JSwitch("Show what Jarvis is doing", "A slim status line (“Checking the build…”) while it works.", activity) { P.showActivity.set(it) }
                    val transcript by P.showTranscript.state.collectAsState()
                    JSwitch("Show what Jarvis heard and said", null, transcript) { P.showTranscript.set(it) }
                }
            }
            JarvisSettingsPage.CHAT -> {
                JCard(cardBg, cardBorder, "") {
                    val ctx by P.contextInPrompt.state.collectAsState()
                    JSwitch("Send live context with every message", "Screen, project, chat on screen, tasks, approvals and timers, so Jarvis rarely has to look them up.", ctx) { P.contextInPrompt.set(it) }
                    val idle by P.rotateIdleMinutes.state.collectAsState()
                    Text("Start a fresh chat after idle time", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("0" to "Never", "5" to "5 min", "15" to "15 min", "30" to "30 min", "60" to "1 h", "180" to "3 h"), idle.toString()) { P.rotateIdleMinutes.set(it.toInt()) }
                    val maxMsgs by P.rotateMaxMessages.state.collectAsState()
                    Text("Start a fresh chat after this many messages", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(listOf("0" to "Never", "10" to "10", "20" to "20", "40" to "40", "80" to "80"), maxMsgs.toString()) { P.rotateMaxMessages.set(it.toInt()) }
                    JHint("Both are off by default so Jarvis never forgets mid-task. A chat is only replaced when you speak the next message, never while it is working. " +
                        "You can always say “start again” or “new session”.")
                    val carry by P.carryOver.state.collectAsState()
                    JSwitch("Carry the conversation over", "A new chat starts with the Jarvis memory note and the last lines of the old conversation.", carry) { P.carryOver.set(it) }
                    val count by P.currentChatMessages.state.collectAsState()
                    Text("Current chat: $count message${if (count == 1) "" else "s"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    OutlinedButton(onClick = { JarvisController.newSession(carry = carry); Toast.makeText(context, "The next message starts a new Jarvis chat", Toast.LENGTH_SHORT).show() }) {
                        Text("Start a fresh chat now")
                    }
                    val memory by P.memory.state.collectAsState()
                    OutlinedTextField(
                        value = memory, onValueChange = { P.memory.set(it.take(4000)) },
                        label = { Text("Jarvis memory (Jarvis can edit this too)") },
                        modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8
                    )
                }
            }
            JarvisSettingsPage.LIVE_API -> {
                JCard(cardBg, cardBorder, "Google Gemini Live API") {
                    val apiKey by P.liveApiKey.state.collectAsState()
                    val model by P.liveModel.state.collectAsState()
                    val voice by P.liveVoice.state.collectAsState()
                    val permanentMale by P.permanentMaleVoice.state.collectAsState()

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (apiKey.isNotBlank()) Color(0xFF22C55E) else Color(0xFFEF4444))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (apiKey.isNotBlank()) "API KEY CONFIGURED • READY" else "NO API KEY • ENTER BELOW",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (apiKey.isNotBlank()) Color(0xFF22C55E) else Color(0xFFEF4444)
                        )
                    }

                    JField("Gemini API Key", apiKey, secret = true) { P.liveApiKey.set(it.trim()) }
                    JHint("Enter your Gemini API key from Google AI Studio (aistudio.google.com). Free keys work seamlessly with Gemini 3.8 Live.")

                    Spacer(Modifier.height(8.dp))
                    Text("Live Model", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(
                        listOf(
                            "models/gemini-3.8-live" to "Gemini 3.8 Live",
                            "models/gemini-3.1-flash-live-preview" to "Gemini 3.1 Flash"
                        ),
                        model
                    ) { P.liveModel.set(it) }

                    Spacer(Modifier.height(8.dp))
                    Text("Voice", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    JChips(
                        listOf(
                            "Charon" to "Charon (Male)",
                            "Orus" to "Orus (Male)",
                            "Fenrir" to "Fenrir (Male)",
                            "Puck" to "Puck",
                            "Aoede" to "Aoede (Female)",
                            "Kore" to "Kore (Female)",
                            "Leda" to "Leda (Female)"
                        ),
                        voice.ifBlank { "Charon" }
                    ) { chosen ->
                        if (chosen !in com.example.gemini.data.live.GeminiConstants.DEEP_MALE_VOICES) {
                            P.permanentMaleVoice.set(false)
                        }
                        P.liveVoice.set(chosen)
                        P.ttsVoice.set(chosen)
                    }
                    Spacer(Modifier.height(6.dp))
                    JSwitch(
                        "Permanent Male Voice Lock",
                        "Always keep a deep male voice (Charon/Orus/Fenrir) and masculine Hindi grammar.",
                        permanentMale
                    ) { enabled ->
                        P.permanentMaleVoice.set(enabled)
                        if (enabled) {
                            val male = com.example.gemini.data.live.GeminiConstants.resolveLiveVoice(voice, enforcePermanentMale = true)
                            P.liveVoice.set(male)
                            P.ttsVoice.set(male)
                            P.persona.set("male")
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    com.example.gemini.ui.components.MicSensitivityControls()
                }
            }
            JarvisSettingsPage.MEMORY -> {
                JCard(cardBg, cardBorder, "Persistent Memory") {
                    val memoryList by com.example.gemini.data.memory.AuraMemoryV2.memories.collectAsState()
                    val memoryEnabled by com.example.gemini.data.memory.AuraMemoryV2.enabled.collectAsState()
                    var newFact by remember { mutableStateOf("") }

                    Text(
                        "Aura automatically remembers your preferences, project stack, routines, and personal facts across all chats and app restarts.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic memory", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                if (memoryEnabled) "Learning from voice and text chats" else "Paused — no new facts are saved or injected",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        Switch(
                            checked = memoryEnabled,
                            onCheckedChange = { com.example.gemini.data.memory.AuraMemoryV2.setEnabled(it) }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newFact,
                            onValueChange = { newFact = it },
                            label = { Text("Add custom fact or preference", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (newFact.isNotBlank()) {
                                    com.example.gemini.data.memory.AuraMemoryV2.rememberFact(newFact)
                                    newFact = ""
                                }
                            },
                            enabled = newFact.isNotBlank()
                        ) {
                            Text("Add")
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Remembered Facts (${memoryList.size})", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        if (memoryList.isNotEmpty()) {
                            TextButton(onClick = { com.example.gemini.data.memory.AuraMemoryV2.clearAll() }) {
                                Text("Clear All", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    if (memoryList.isEmpty()) {
                        Text(
                            "No memories stored yet. Tell Jarvis 'Remember that I like...' or add one above.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        )
                    } else {
                        memoryList.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.category,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(item.text, fontSize = 13.sp)
                                }
                                IconButton(
                                    onClick = { com.example.gemini.data.memory.AuraMemoryV2.deleteMemory(item.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // ECC-powered Learned Mistakes & Instincts (auto-populated from failures & user corrections)
                JCard(cardBg, cardBorder, "Learned Rules & Mistake Guard (ECC)") {
                    com.example.gemini.data.agent.AgentHabitAndMistakeStore.init(context.applicationContext)
                    val mistakeRules by com.example.gemini.data.agent.AgentHabitAndMistakeStore.rules.collectAsState()
                    var customRuleText by remember { mutableStateOf("") }

                    Text(
                        "Aura automatically notes past failures & corrections ('bhejo mat', 'screen dekho pehle') so mistakes are never repeated.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customRuleText,
                            onValueChange = { customRuleText = it },
                            label = { Text("Add avoid rule manually", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                if (customRuleText.isNotBlank()) {
                                    com.example.gemini.data.agent.AgentHabitAndMistakeStore.recordMistake(
                                        context = "global",
                                        mistakePattern = "Manual rule",
                                        avoidRule = customRuleText.trim(),
                                        source = "manual"
                                    )
                                    customRuleText = ""
                                }
                            },
                            enabled = customRuleText.isNotBlank()
                        ) { Text("Save") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Guard Rules (${mistakeRules.size})", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        if (mistakeRules.isNotEmpty()) {
                            TextButton(onClick = { com.example.gemini.data.agent.AgentHabitAndMistakeStore.clearAll() }) {
                                Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    if (mistakeRules.isEmpty()) {
                        JHint("No mistake guards saved yet.")
                    } else {
                        mistakeRules.take(10).forEach { r ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Text("[${r.contextKey}] • ${r.source} (${r.hits}x)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = JarvisCyan)
                                Text(r.avoidRule, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // YouTube Automation Agent Manual & Voice-Shared Studio
                JCard(cardBg, cardBorder, "Content & Today Trend Studio") {
                    val studioArtifacts by com.example.gemini.data.content.ContentStudioEngine.recentArtifacts.collectAsState()
                    var studioInput by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }

                    JHint("Manual or Voice-triggered: scan real-time TODAY trends (no stale 30-day fallback) or generate approval-gated YouTube + 3 Shorts packs from any topic/URL.")
                    OutlinedTextField(
                        value = studioInput,
                        onValueChange = { studioInput = it },
                        label = { Text("Topic, niche, or GitHub/web URL", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                busy = true
                                scope.launch {
                                    val res = com.example.gemini.data.content.ContentStudioEngine.researchTodayTrends(
                                        topicOrNiche = studioInput.ifBlank { "tech AI India trending today" }
                                    )
                                    busy = false
                                    Toast.makeText(context, res.optString("message", "Done").take(140), Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !busy
                        ) { Text("Today Trends", fontSize = 12.sp) }

                        OutlinedButton(
                            onClick = {
                                if (studioInput.isBlank()) {
                                    Toast.makeText(context, "Enter topic or URL first", Toast.LENGTH_SHORT).show()
                                } else {
                                    busy = true
                                    scope.launch {
                                        val res = com.example.gemini.data.content.ContentStudioEngine.generateContentPlan(
                                            topicOrUrl = studioInput.trim()
                                        )
                                        busy = false
                                        Toast.makeText(context, res.optString("message", "Generated").take(140), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !busy
                        ) { Text("Shorts Script Pack", fontSize = 12.sp) }
                    }
                    studioArtifacts.take(6).forEach { art ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("${art.kind} • ${art.approvalStatus}", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = JarvisCyan)
                            Text(art.title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(art.summary, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            if (art.approvalStatus == "pending_approval") {
                                TextButton(onClick = { com.example.gemini.data.content.ContentStudioEngine.approveArtifact(art.id) }) {
                                    Text("Approve Pack", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
            JarvisSettingsPage.AUTHORIZATIONS -> {
                com.example.gemini.ui.permissions.SystemAuthorizationsScreen(onBack = {})
            }
            JarvisSettingsPage.CONTACTS -> {
                com.example.gemini.ui.contacts.ContactsScreen(onBack = {})
            }
            JarvisSettingsPage.WHATSAPP_AUTO_REPLY -> {
                WhatsAppAutoReplySettingsContent(cardBg = cardBg, cardBorder = cardBorder)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun WhatsAppAutoReplySettingsContent(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val P = JarvisPreferences
    val enabled by P.waAutoReplyEnabled.state.collectAsState()
    val directSaved by P.waDirectSavedContacts.state.collectAsState()
    val aiDraft by P.waAutoReplyAiDraft.state.collectAsState()
    val template by P.waAutoReplyTemplate.state.collectAsState()
    val pending by WhatsAppAutoReplyManager.pendingReplies.collectAsState()
    val logs by WhatsAppAutoReplyManager.replyLogs.collectAsState()
    val listenerConnected by WhatsAppAutoReplyManager.listenerConnected.collectAsState()

    var hasNotifAccess by remember { mutableStateOf(WhatsAppAutoReplyManager.isNotificationListenerEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifAccess = WhatsAppAutoReplyManager.isNotificationListenerEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    JCard(cardBg, cardBorder, "Notification Reader Permission") {
        val statusColor = if (hasNotifAccess) Color(0xFF22C55E) else Color(0xFFEF4444)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(statusColor)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    hasNotifAccess && listenerConnected -> "Notification Reader Active • Connected"
                    hasNotifAccess -> "Notification Reader Allowed • Binding"
                    else -> "Permission Required • Turn On Aura Notification Reader"
                },
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusColor
            )
        }
        JHint("Aura uses Android Notification Listener + RemoteInput to read incoming WhatsApp messages and reply seamlessly without opening WhatsApp.")
        OutlinedButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }.onFailure {
                    Toast.makeText(context, "Open Settings -> Notification access -> Enable Aura", Toast.LENGTH_LONG).show()
                }
            }
        ) {
            Text(if (hasNotifAccess) "Notification Access Settings" else "Grant Notification Access", fontSize = 12.sp)
        }
    }

    JCard(cardBg, cardBorder, "Auto-Reply Mode & Safety") {
        JSwitch(
            title = "Enable WhatsApp Auto-Reply",
            subtitle = "Monitors WhatsApp & WhatsApp Business notifications cleanly in background.",
            checked = enabled
        ) { P.waAutoReplyEnabled.set(it) }

        JSwitch(
            title = "Direct Auto-Reply for Saved Contacts",
            subtitle = "OFF (Default): Smart Confirm Mode asks before sending. ON: Replies immediately to verified saved 1:1 contacts with 120s cooldown. Groups & OTP/payment messages ALWAYS confirm first.",
            checked = directSaved,
            enabledSwitch = enabled
        ) { P.waDirectSavedContacts.set(it) }

        JSwitch(
            title = "AI Contextual Reply Drafts",
            subtitle = "Generates short, natural Hinglish/English replies via Gemini Flash (offline template fallback if unavailable).",
            checked = aiDraft,
            enabledSwitch = enabled
        ) { P.waAutoReplyAiDraft.set(it) }

        JField("Default Fallback Reply Template", template) {
            P.waAutoReplyTemplate.set(it.take(220))
        }
        JHint("VIP Per-Contact Control: You can also allow individual saved contacts inside Settings -> Contacts & Quick Dial.")
    }

    JCard(cardBg, cardBorder, "Smart Confirm Queue (${pending.size})") {
        if (pending.isEmpty()) {
            JHint("No pending WhatsApp messages awaiting confirmation right now.")
        } else {
            pending.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val header = if (item.message.isGroupChat && !item.message.groupName.isNullOrBlank()) {
                            "${item.message.cleanSenderName} (${item.message.groupName})"
                        } else {
                            item.message.cleanSenderName
                        }
                        Text(header, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (item.isSensitive) {
                            Text("SENSITIVE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                        }
                    }
                    Text("Incoming: ${item.message.messageText}", fontSize = 12.5.sp)
                    Text(
                        "Suggested: ${item.suggestedDraft}",
                        fontSize = 12.sp,
                        color = JarvisCyan
                    )
                    JHint(item.decisionReason)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        WhatsAppAutoReplyManager.confirmAndSendReply(
                                            context = context,
                                            senderOrId = item.message.id,
                                            customMessage = item.suggestedDraft
                                        )
                                    }
                                    val msg = if (res.success) "Sent via ${res.method}" else (res.errorMessage ?: "Send failed")
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Send Suggested", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                WhatsAppAutoReplyManager.dismissPending(context, item.message.id)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Dismiss", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    JCard(cardBg, cardBorder, "Recent Reply Log (${logs.size})") {
        if (logs.isEmpty()) {
            JHint("No automated WhatsApp replies sent yet in this session.")
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { WhatsAppAutoReplyManager.clearLogs() }) {
                    Text("Clear Log", fontSize = 12.sp)
                }
            }
            logs.take(15).forEach { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("${entry.senderName} • ${entry.mode} • ${entry.status}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("In: ${entry.incomingText}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    Text("Reply: ${entry.replyText}", fontSize = 11.5.sp, color = JarvisCyan)
                }
            }
        }
    }
}

/**
 * A phrase list folded to one line ("Send phrases · 19   Edit"): its chips and field only exist while it is open, so
 * the listening page opens at once.
 */
@Composable
private fun FoldedPhrases(title: String, count: Int, editor: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { open = !open }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$title · $count", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), modifier = Modifier.weight(1f))
        Text(if (open) "Done" else "Edit", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
    if (open) editor()
}


// ---------------------------------------------------------------------------- small building blocks

/**
 * Editable list of phrases (one chip each, tap × to remove), a box to add a word or a whole sentence, and reset.
 * [other] is the opposite list (send ↔ cancel): the same phrase cannot be in both.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhraseEditor(phrases: List<String>, other: List<String>, otherName: String, defaults: List<String>, onChange: (List<String>) -> Unit) {
    val J = com.example.gemini.data.jarvis.JarvisPhrases
    var input by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    fun add() {
        val p = J.normalize(input)
        if (p.isBlank()) return
        note = when {
            p in phrases -> "“$p” is already in the list."
            p in other -> "“$p” is already a $otherName phrase. Remove it there first."
            else -> {
                onChange(phrases + p)
                input = ""
                if (J.isRisky(p)) "Added. “$p” is short or common, so it only counts when said on its own after a short pause." else null
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // light chips (a rounded outline with the phrase and ×; tap removes it): the lists hold ~20 phrases each, and
        // as Material InputChips they made opening Jarvis' settings stall for about half a second
        val chipShape = RoundedCornerShape(8.dp)
        val chipBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        val xColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        phrases.forEach { p ->
            Row(
                Modifier
                    .heightIn(min = 32.dp)
                    .clip(chipShape)
                    .border(1.dp, chipBorder, chipShape)
                    .clickable { onChange(phrases - p) }
                    .padding(start = 12.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(p, fontSize = 12.sp)
                Spacer(Modifier.width(6.dp))
                Text("×", fontSize = 14.sp, color = xColor)
            }
        }
        if (phrases.isEmpty()) Text("No phrases yet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = input, onValueChange = { input = it; note = null },
            label = { Text("Add a word or a whole sentence", fontSize = 12.sp) }, singleLine = true,
            modifier = Modifier.weight(1f),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() })
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = { add() }, enabled = input.isNotBlank()) { Text("Add", fontSize = 12.sp) }
    }
    note?.let { Text(it, fontSize = 12.sp, color = Color(0xFFF59E0B)) }
    // nothing is active until added: suggestions are offered, never applied by themselves
    val missing = defaults.map { J.normalize(it) }.filter { it !in phrases && it !in other }
    Row {
        if (missing.isNotEmpty()) TextButton(onClick = { onChange(phrases + missing); note = null }) { Text("Add suggestions (${missing.size})", fontSize = 12.sp) }
        if (phrases.isNotEmpty()) TextButton(onClick = { onChange(emptyList()); note = null }) { Text("Remove all", fontSize = 12.sp) }
    }
}

@Composable
private fun JCard(bg: Color, border: BorderStroke, title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = border
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title.isNotBlank()) Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = JarvisCyan)
            content()
        }
    }
}

@Composable
private fun JSwitch(title: String, subtitle: String?, checked: Boolean, enabledSwitch: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabledSwitch)
    }
}

@Composable
private fun JChips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label, fontSize = 12.sp) })
        }
    }
}

@Composable
private fun JField(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label, fontSize = 12.sp) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None
    )
}

@Composable
private fun JSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(shown, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun JHint(text: String) {
    Text(text, fontSize = 11.5.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
}

@Composable
private fun JStep(title: String, subtitle: String, done: Boolean, button: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 12.sp, color = if (done) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Spacer(Modifier.width(8.dp))
        if (done && button == "Allow") Text("✓", color = Color(0xFF22C55E), fontSize = 18.sp)
        else OutlinedButton(onClick = onClick) { Text(button, fontSize = 12.sp) }
    }
}
