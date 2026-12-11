package com.example.gemini.ui.onboarding

import androidx.compose.ui.graphics.Color
import com.example.gemini.domain.model.AgentKind
import com.example.gemini.ui.agents.PickAgentsSpec
import com.example.gemini.ui.components.label
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PickAgentsAndOnboardingTest {

    @Test
    fun `pick agents spec uses fixed light colors and hides legacy agents`() {
        assertFalse(PickAgentsSpec.SHOW_LEGACY_AGENTS)
        assertEquals(Color(0xFFF5F5FA), PickAgentsSpec.ScreenColor)
        assertEquals(Color(0xFFFFFFFF), PickAgentsSpec.CardColor)
        assertEquals(Color(0xFFFFFFFF), PickAgentsSpec.ContinueButtonColor)
        assertEquals(Color(0xFF111111), PickAgentsSpec.InkColor)
        assertEquals(Color(0xFF1A1A1A), PickAgentsSpec.TextPrimaryColor)
        assertEquals(Color(0xFF666666), PickAgentsSpec.TextSecondaryColor)
        assertEquals(Color(0xFF8A8A8A), PickAgentsSpec.TextMutedColor)
    }

    @Test
    fun `agent labels map cleanly without exposing old brand names`() {
        assertEquals("Expert", AgentKind.AGY.label())
        assertEquals("Intelligent", AgentKind.CODEX.label())
        assertEquals("Aura Free", AgentKind.OPENCODE.label())
        assertEquals("Octomind", AgentKind.OCTOMIND.label())
        assertEquals("API key", AgentKind.API_KEY.label())
    }
}
