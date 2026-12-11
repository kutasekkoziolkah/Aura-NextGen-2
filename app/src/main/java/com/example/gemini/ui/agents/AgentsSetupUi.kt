package com.example.gemini.ui.agents

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gemini.R
import com.example.gemini.domain.model.AgentKind
import com.example.gemini.ui.components.AuraBackdrop
import com.example.gemini.ui.components.accent
import com.example.gemini.ui.components.bouncyVerticalScroll

/**
 * Single source of truth for constants, fixed colors, animations, and legacy gating
 * on the final "Pick your agents" onboarding screen & Settings -> Agents.
 */
object PickAgentsSpec {
    const val SHOW_LEGACY_AGENTS: Boolean = false

    val ScreenColor = Color(0xFFF5F5FA)
    val CardColor = Color(0xFFFFFFFF)
    val ContinueButtonColor = Color(0xFFFFFFFF)
    val InkColor = Color(0xFF111111)
    val OnInkColor = Color(0xFFFFFFFF)
    val TextPrimaryColor = Color(0xFF1A1A1A)
    val TextSecondaryColor = Color(0xFF666666)
    val TextMutedColor = Color(0xFF8A8A8A)
    val BorderColor = Color(0xFF000000).copy(alpha = 0.10f)
    val BorderStrongColor = Color(0xFF000000).copy(alpha = 0.28f)

    val MaxContentWidth: Dp = 460.dp
    val MinHorizontalPadding: Dp = 20.dp
    const val HORIZONTAL_PADDING_FRACTION: Float = 0.055f

    val TopInsetPadding: Dp = 12.dp
    val GridGap: Dp = 14.dp
    val ShadowClearance: Dp = 10.dp
    val CardCornerRadius: Dp = 20.dp
    val CardBorderWidth: Dp = 1.5.dp
    val CardSelectedLift: Dp = (-2).dp

    val CheckIndicatorSize: Dp = 22.dp
    val CheckIconSize: Dp = 13.dp
    val CheckBorderWidth: Dp = 1.5.dp

    val ContinueHeight: Dp = 54.dp
    val ContinueRadius: Dp = 27.dp
    val ContinueTopGap: Dp = 24.dp
    val ContinueBottomExtra: Dp = 12.dp

    val CardShadowUnselected: Dp = 6.dp
    val CardShadowSelected: Dp = 12.dp
    val ContinueShadowDisabled: Dp = 4.dp
    val ContinueShadowEnabled: Dp = 8.dp

    const val TITLE_MAX_SP: Float = 32f
    const val TITLE_MIN_SP: Float = 24f

    const val CHECK_ANIM_MS: Int = 180
    const val CARD_ANIM_MS: Int = 220
    const val BUTTON_ANIM_MS: Int = 200
    const val CARD_PRESS_SCALE: Float = 0.98f
}

private data class AgentCardOption(
    val agent: AgentKind,
    val nameRes: Int,
    val descRes: Int,
    val icon: ImageVector
)

private val VISIBLE_AGENT_OPTIONS = listOf(
    AgentCardOption(
        agent = AgentKind.AGY,
        nameRes = R.string.pick_agent_expert_name,
        descRes = R.string.pick_agent_expert_desc,
        icon = Icons.Outlined.RocketLaunch
    ),
    AgentCardOption(
        agent = AgentKind.CODEX,
        nameRes = R.string.pick_agent_intelligent_name,
        descRes = R.string.pick_agent_intelligent_desc,
        icon = Icons.Outlined.Psychology
    ),
    AgentCardOption(
        agent = AgentKind.OPENCODE,
        nameRes = R.string.pick_agent_free_name,
        descRes = R.string.pick_agent_free_desc,
        icon = Icons.Outlined.Code
    ),
    AgentCardOption(
        agent = AgentKind.OCTOMIND,
        nameRes = R.string.pick_agent_octomind_name,
        descRes = R.string.pick_agent_octomind_desc,
        icon = Icons.Outlined.Code
    ),
    AgentCardOption(
        agent = AgentKind.API_KEY,
        nameRes = R.string.pick_agent_apikey_name,
        descRes = R.string.pick_agent_apikey_desc,
        icon = Icons.Outlined.Key
    )
)

private val LEGACY_AGENT_OPTIONS = listOf(
    AgentCardOption(
        agent = AgentKind.CLAUDE,
        nameRes = R.string.pick_agent_expert_name,
        descRes = R.string.pick_agent_expert_desc,
        icon = Icons.Outlined.Code
    )
)

/**
 * Shared agent selector used by Settings -> Agents with the same clean names and descriptions.
 */
@Composable
fun AgentSelector(
    selected: Set<AgentKind>,
    onSelect: (Set<AgentKind>) -> Unit,
    modifier: Modifier = Modifier,
    allowEmpty: Boolean = false
) {
    val options = if (PickAgentsSpec.SHOW_LEGACY_AGENTS) {
        VISIBLE_AGENT_OPTIONS + LEGACY_AGENT_OPTIONS
    } else {
        VISIBLE_AGENT_OPTIONS
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEach { option ->
            val title = stringResource(option.nameRes)
            val desc = stringResource(option.descRes)
            val isOn = option.agent in selected
            val accent = option.agent.accent()
            Surface(
                onClick = {
                    val next = if (isOn) selected - option.agent else selected + option.agent
                    if (allowEmpty || next.isNotEmpty()) onSelect(next)
                },
                shape = RoundedCornerShape(16.dp),
                color = if (isOn) accent.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    if (isOn) 1.5.dp else 1.dp,
                    if (isOn) accent.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    AgentMark(option.agent, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            desc,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                1.5.dp,
                                if (isOn) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                RoundedCornerShape(6.dp)
                            )
                            .background(if (isOn) accent else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isOn) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val visibleCount = options.count { it.agent in selected }
        if (visibleCount > 1) {
            Text(
                "With several agents on, pick the agent for each new chat on the empty chat screen.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

/**
 * Final onboarding screen ("Pick your agents"):
 * Edge-to-edge layout on fixed light palette (#F5F5FA, opaque #FFFFFF cards/button, #111111 ink),
 * 2x2 agent grid with pure black shadows, AuraBackdrop, and zero steps after it.
 */
@Composable
fun PickAgentsScreen(
    initialSelection: Set<AgentKind> = emptySet(),
    showBackdrop: Boolean = true,
    onContinue: (Set<AgentKind>) -> Unit
) {
    val visibleSet = remember { VISIBLE_AGENT_OPTIONS.map { it.agent }.toSet() }
    var selectedNames by rememberSaveable {
        mutableStateOf(initialSelection.filter { it in visibleSet }.map { it.name }.toSet())
    }
    val selected = remember(selectedNames) {
        selectedNames.mapNotNull { runCatching { AgentKind.valueOf(it) }.getOrNull() }.toSet()
    }

    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(if (showBackdrop) Modifier.background(PickAgentsSpec.ScreenColor) else Modifier)
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val isCompact = screenWidth < 340.dp || screenHeight < 640.dp

        val horizPad = maxOf(
            PickAgentsSpec.MinHorizontalPadding,
            screenWidth * PickAgentsSpec.HORIZONTAL_PADDING_FRACTION
        )
        val topGap = maxOf(statusTop, safeInsets.calculateTopPadding()) +
            if (isCompact) 9.dp else PickAgentsSpec.TopInsetPadding
        val bottomPad = maxOf(navBottom, safeInsets.calculateBottomPadding()) + PickAgentsSpec.ContinueBottomExtra
        val titleBottomGap = if (isCompact) 9.dp else 12.dp
        val gridTopGap = if (isCompact) 24.dp else 32.dp
        val buttonTopGap = if (isCompact) 18.dp else PickAgentsSpec.ContinueTopGap

        if (showBackdrop) {
            AuraBackdrop(
                isDark = false,
                colorful = true
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = safeInsets.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                        .let { maxOf(it, 0.dp) },
                    end = safeInsets.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr)
                        .let { maxOf(it, 0.dp) }
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered max 460dp column for phones, tablets, and landscape
            Column(
                modifier = Modifier
                    .widthIn(max = PickAgentsSpec.MaxContentWidth)
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizPad)
                ) {
                    Spacer(Modifier.height(topGap))

                    Text(
                        text = stringResource(R.string.pick_agents_eyebrow),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.SansSerif,
                        color = PickAgentsSpec.TextSecondaryColor
                    )

                    Spacer(Modifier.height(if (isCompact) 4.dp else 6.dp))

                    AutoShrinkTitleText(
                        text = stringResource(R.string.pick_agents_title),
                        maxSp = PickAgentsSpec.TITLE_MAX_SP,
                        minSp = PickAgentsSpec.TITLE_MIN_SP,
                        color = PickAgentsSpec.TextPrimaryColor
                    )

                    Spacer(Modifier.height(titleBottomGap))

                    Text(
                        text = stringResource(R.string.pick_agents_subtitle),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.SansSerif,
                        lineHeight = 21.sp,
                        color = PickAgentsSpec.TextSecondaryColor
                    )

                    Spacer(Modifier.height(gridTopGap - PickAgentsSpec.ShadowClearance))

                    // 10dp shadow clearance around the 2x2 grid so elevated black shadows never clip
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = PickAgentsSpec.ShadowClearance)
                    ) {
                        val cardMinHeight = ((maxWidth - PickAgentsSpec.GridGap) / 2f).coerceAtLeast(110.dp)
                        val rows = VISIBLE_AGENT_OPTIONS.chunked(2)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(PickAgentsSpec.GridGap),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rows.forEach { rowOptions ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Max),
                                    horizontalArrangement = Arrangement.spacedBy(PickAgentsSpec.GridGap)
                                ) {
                                    rowOptions.forEach { option ->
                                        val isSelected = option.agent in selected
                                        PickAgentCard(
                                            option = option,
                                            isSelected = isSelected,
                                            isCompact = isCompact,
                                            minHeight = cardMinHeight,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            onToggle = {
                                                val next = if (isSelected) {
                                                    selectedNames - option.agent.name
                                                } else {
                                                    selectedNames + option.agent.name
                                                }
                                                selectedNames = next
                                            }
                                        )
                                    }
                                    if (rowOptions.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                // Pinned bottom opaque Continue button (never translucent, never filled black)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizPad)
                ) {
                    Spacer(Modifier.height(buttonTopGap))
                    PickAgentsContinueButton(
                        enabled = selected.isNotEmpty(),
                        onClick = { if (selected.isNotEmpty()) onContinue(selected) }
                    )
                    Spacer(Modifier.height(bottomPad))
                }
            }
        }
    }
}

@Composable
private fun AutoShrinkTitleText(
    text: String,
    maxSp: Float,
    minSp: Float,
    color: Color
) {
    var fontSizeSp by remember(text, maxSp) { mutableFloatStateOf(maxSp) }
    Text(
        text = text,
        fontSize = fontSizeSp.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.SansSerif,
        lineHeight = (fontSizeSp * 1.15f).sp,
        maxLines = 1,
        color = color,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSizeSp > minSp) {
                fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(minSp)
            }
        }
    )
}

@Composable
private fun PickAgentCard(
    option: AgentCardOption,
    isSelected: Boolean,
    isCompact: Boolean,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val name = stringResource(option.nameRes)
    val desc = stringResource(option.descRes)
    val selectedStateLabel = stringResource(
        if (isSelected) R.string.pick_agents_state_selected else R.string.pick_agents_state_unselected
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val borderColor by animateColorAsState(
        targetValue = if (isSelected) PickAgentsSpec.InkColor else PickAgentsSpec.BorderColor,
        animationSpec = tween(PickAgentsSpec.CARD_ANIM_MS),
        label = "cardBorderColor"
    )
    val shadowElevation by animateDpAsState(
        targetValue = if (isSelected) PickAgentsSpec.CardShadowSelected else PickAgentsSpec.CardShadowUnselected,
        animationSpec = tween(PickAgentsSpec.CARD_ANIM_MS),
        label = "cardShadowElevation"
    )
    val density = LocalDensity.current
    val liftPx by animateFloatAsState(
        targetValue = if (isSelected) with(density) { PickAgentsSpec.CardSelectedLift.toPx() } else 0f,
        animationSpec = tween(PickAgentsSpec.CARD_ANIM_MS),
        label = "cardLift"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) PickAgentsSpec.CARD_PRESS_SCALE else 1f,
        animationSpec = tween(120),
        label = "cardPressScale"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.6f,
        animationSpec = tween(PickAgentsSpec.CHECK_ANIM_MS),
        label = "checkScale"
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(PickAgentsSpec.CHECK_ANIM_MS),
        label = "checkAlpha"
    )

    val shape = RoundedCornerShape(PickAgentsSpec.CardCornerRadius)
    val iconSize = if (isCompact) 28.dp else 32.dp
    val cardPadding = if (isCompact) 14.dp else 16.dp
    val descSize = if (isCompact) 12.sp else 12.5.sp
    val descLineHeight = if (isCompact) 16.sp else 17.sp

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .graphicsLayer {
                translationY = liftPx
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(shape)
            .background(PickAgentsSpec.CardColor)
            .border(PickAgentsSpec.CardBorderWidth, borderColor, shape)
            .semantics(mergeDescendants = true) {
                role = Role.Checkbox
                stateDescription = selectedStateLabel
                contentDescription = "$name, $desc, $selectedStateLabel"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .padding(cardPadding)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = PickAgentsSpec.TextPrimaryColor,
                    modifier = Modifier.size(iconSize)
                )

                // Check circle: transparent with 1.5dp borderStrong when unselected; solid #111111 + check when selected
                Box(
                    modifier = Modifier
                        .size(PickAgentsSpec.CheckIndicatorSize)
                        .clip(CircleShape)
                        .then(
                            if (isSelected) {
                                Modifier
                            } else {
                                Modifier.border(
                                    PickAgentsSpec.CheckBorderWidth,
                                    PickAgentsSpec.BorderStrongColor,
                                    CircleShape
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (checkAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = checkAlpha
                                    scaleX = checkScale
                                    scaleY = checkScale
                                }
                                .clip(CircleShape)
                                .background(PickAgentsSpec.InkColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = PickAgentsSpec.OnInkColor,
                                modifier = Modifier.size(PickAgentsSpec.CheckIconSize)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (isCompact) 11.dp else 14.dp))

            Text(
                text = name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif,
                color = PickAgentsSpec.TextPrimaryColor
            )

            Spacer(Modifier.height(3.dp))

            Text(
                text = desc,
                fontSize = descSize,
                fontWeight = FontWeight.Normal,
                fontFamily = FontFamily.SansSerif,
                lineHeight = descLineHeight,
                color = PickAgentsSpec.TextSecondaryColor
            )

            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PickAgentsContinueButton(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val labelText = stringResource(
        if (enabled) R.string.pick_agents_continue_enabled else R.string.pick_agents_continue_disabled
    )
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val labelColor by animateColorAsState(
        targetValue = if (enabled) PickAgentsSpec.InkColor else PickAgentsSpec.TextMutedColor,
        animationSpec = tween(PickAgentsSpec.BUTTON_ANIM_MS),
        label = "continueLabelColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (enabled) PickAgentsSpec.InkColor else PickAgentsSpec.BorderColor,
        animationSpec = tween(PickAgentsSpec.BUTTON_ANIM_MS),
        label = "continueBorderColor"
    )
    val shadowElevation by animateDpAsState(
        targetValue = if (enabled) PickAgentsSpec.ContinueShadowEnabled else PickAgentsSpec.ContinueShadowDisabled,
        animationSpec = tween(PickAgentsSpec.BUTTON_ANIM_MS),
        label = "continueShadowElevation"
    )
    val density = LocalDensity.current
    val pressOffsetPx by animateFloatAsState(
        targetValue = if (enabled && isPressed) with(density) { 1.dp.toPx() } else 0f,
        animationSpec = tween(90),
        label = "continuePressOffset"
    )

    val shape = RoundedCornerShape(PickAgentsSpec.ContinueRadius)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(PickAgentsSpec.ContinueHeight)
            .graphicsLayer { translationY = pressOffsetPx }
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(shape)
            .background(PickAgentsSpec.ContinueButtonColor)
            .border(PickAgentsSpec.CardBorderWidth, borderColor, shape)
            .semantics {
                role = Role.Button
                contentDescription = labelText
                if (!enabled) disabled()
            }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = labelText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif,
            color = labelColor,
            maxLines = 1
        )
    }
}

/** Settings → Agents: change the selection; applying stops the local server and restarts the app with the new agents. */
@Composable
fun AgentsSettingsPage(
    enabled: Set<AgentKind>,
    isApplying: Boolean,
    onApply: (Set<AgentKind>) -> Unit,
    modifier: Modifier = Modifier,
    onOpenGlobalContext: (() -> Unit)? = null,
    onOpenAgentMemory: (() -> Unit)? = null
) {
    var selected by remember(enabled) {
        mutableStateOf(
            if (PickAgentsSpec.SHOW_LEGACY_AGENTS) enabled else (enabled - AgentKind.CLAUDE)
        )
    }
    var confirm by remember { mutableStateOf(false) }
    val baselineForDiff = if (PickAgentsSpec.SHOW_LEGACY_AGENTS) enabled else (enabled - AgentKind.CLAUDE)

    Column(modifier.fillMaxSize().bouncyVerticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Agents you turn off do not run at all: the local server starts without them and their settings and chats are hidden (chats stay on disk).",
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(14.dp))
        AgentSelector(selected, { selected = it })
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { confirm = true },
            enabled = selected != baselineForDiff && selected.isNotEmpty() && !isApplying,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isApplying) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(10.dp))
                Text("Restarting…")
            } else {
                Text(if (selected == baselineForDiff) "No changes" else "Apply and restart app", fontWeight = FontWeight.SemiBold)
            }
        }
        if (onOpenGlobalContext != null) {
            Spacer(Modifier.height(24.dp))
            com.example.gemini.ui.settings.GlobalContextEntryRow(onClick = onOpenGlobalContext)
        }
        if (onOpenAgentMemory != null) {
            Spacer(Modifier.height(12.dp))
            com.example.gemini.ui.settings.AgentMemoryEntryRow(onClick = onOpenAgentMemory)
        }
        Spacer(Modifier.height(12.dp))
        val vibrateOnDone by com.example.gemini.data.agent.ChatCompletionMonitor.vibrate.collectAsState()
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Vibrate when a chat finishes", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "One light buzz when a chat stops running (its dot in the chat list goes away).",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = vibrateOnDone, onCheckedChange = { com.example.gemini.data.agent.ChatCompletionMonitor.setVibrate(it) })
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Restart to apply?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "The local server stops and the app restarts with the new agents, so nothing of a turned-off agent keeps running. " +
                        "Replies in progress stop, and a chat of a turned-off agent is closed.",
                    fontSize = 13.5.sp
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    onApply(selected)
                }) { Text("Restart app") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

/** Shown while the server stops before the app restarts for a new agent selection. */
@Composable
fun AgentsApplyingDialog() {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Applying agents", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text("Stopping the local server, then restarting the app…", fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
}
