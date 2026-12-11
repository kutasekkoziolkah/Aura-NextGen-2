package com.example.gemini.data.agent

import android.content.Context
import com.example.gemini.domain.model.AgentKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which agents the app runs. Antigravity is on and Claude Code off until the user picks on first launch; at least
 * one always stays on. The bridge is started with the matching flags (see [bridgeFlags]).
 */
class AgentPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(read(prefs))
    val enabled: StateFlow<Set<AgentKind>> = _enabled.asStateFlow()

    private val _hasChosen = MutableStateFlow(prefs.getBoolean(KEY_CHOSEN, false))
    /** The first-launch agent choice was made. */
    val hasChosen: StateFlow<Boolean> = _hasChosen.asStateFlow()

    /**
     * Saves the agent selection (ignored when empty).
     * When [SHOW_LEGACY_AGENTS] is false, any previously saved legacy [AgentKind.CLAUDE] entry
     * stays untouched unless explicitly passed.
     */
    fun setEnabled(agents: Set<AgentKind>, preserveLegacyClaudeIfSaved: Boolean = false) {
        if (agents.isEmpty()) return
        val next = buildSet {
            addAll(agents)
            if (preserveLegacyClaudeIfSaved && prefs.contains(key(AgentKind.CLAUDE)) && prefs.getBoolean(key(AgentKind.CLAUDE), false)) {
                add(AgentKind.CLAUDE)
            }
        }
        prefs.edit().apply {
            AgentKind.entries.forEach { agent ->
                if (agent == AgentKind.CLAUDE && preserveLegacyClaudeIfSaved && prefs.contains(key(AgentKind.CLAUDE))) {
                    // leave existing saved legacy selection untouched
                } else {
                    putBoolean(key(agent), agent in next)
                }
            }
            putBoolean(KEY_CHOSEN, true)
        }.apply()
        _enabled.value = next
        _hasChosen.value = true
    }

    /** Restores explicit draft selections during onboarding if already chosen or stored. */
    fun readSavedSelectionOrEmpty(): Set<AgentKind> {
        if (!prefs.getBoolean(KEY_CHOSEN, false)) return emptySet()
        return AgentKind.entries.filter { prefs.getBoolean(key(it), false) }.toSet()
    }

    companion object {
        private const val PREFS = "agent_prefs"
        private const val KEY_CHOSEN = "agents_chosen"

        private fun key(agent: AgentKind) = "enabled_" + agent.name.lowercase()

        private fun default(agent: AgentKind) = agent == AgentKind.AGY || agent == AgentKind.API_KEY

        private fun read(prefs: android.content.SharedPreferences): Set<AgentKind> =
            AgentKind.entries.filter { prefs.getBoolean(key(it), default(it)) }.toSet().ifEmpty { setOf(AgentKind.AGY) }

        /** The first-launch agent choice was made, read synchronously (the server does not start before it). */
        fun hasChosenSync(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CHOSEN, false)

        /** Enabled agents, read synchronously (bridge launch). */
        fun enabledSync(context: Context): Set<AgentKind> =
            read(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))

        /** Bridge flags that keep unused heavy background servers from running at launch.
         * Claude's HTTP manager is lazy (spawns no background process until queried), so leaving
         * `--no-claude` off prevents "Restart needed" deadlocks if opened later. */
        fun bridgeFlags(context: Context): String {
            val enabled = enabledSync(context)
            return buildString {
                if (AgentKind.AGY !in enabled) append(" --no-hub")
                if (AgentKind.OPENCODE !in enabled) append(" --no-opencode")
                if (AgentKind.CODEX !in enabled) append(" --no-codex")
                // No --no-octomind: its endpoints are cheap (no process until a turn runs), and Settings → Agents →
                // Octomind must be able to check status and install the binary before the user enables the agent.
            }
        }
    }
}
