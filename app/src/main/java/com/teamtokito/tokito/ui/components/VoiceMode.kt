package com.teamtokito.tokito.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.R
import com.teamtokito.tokito.automation.AssistantIntentDispatcher
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.ui.T
import com.teamtokito.tokito.ui.theme.GlassComponent
import com.teamtokito.tokito.ui.theme.LocalThemeConfig
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.voice.VoiceGender
import com.teamtokito.tokito.voice.VoiceLang
import com.teamtokito.tokito.voice.VoicePhase
import com.teamtokito.tokito.voice.VoiceSession

/** The glassmorphic voice orb button (also integrated inside [com.teamtokito.tokito.ui.TokitoTabBar]). */
@Composable
fun VoiceOrbButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Tokito.colors
    val haptics = rememberHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val label = T.s(R.string.vm_orb_cd)
    Box(
        modifier = modifier
            .size(58.dp)
            .pressScale(interaction, 0.93f)
            .clip(CircleShape)
            .background(colors.glassFallback)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { haptics.press(); onClick() }
            .semantics {
                role = Role.Button
                contentDescription = label
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.accentWash),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(AppleSymbols.Mic, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
        }
    }
}

/** Full-screen Voice mode: talk, the assistant answers out loud, then it listens again until you close it. */
@Composable
fun VoiceModeOverlay(
    dispatcher: AssistantIntentDispatcher,
    data: () -> Pair<List<CapturedEvent>, List<Memory>>,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val session = remember { VoiceSession(context, scope, dispatcher, data) }
    DisposableEffect(Unit) { onDispose { session.close() } }
    LaunchedEffect(Unit) { session.listen() }

    val pulse by animateFloatAsState(
        if (session.phase == VoicePhase.Listening) 1f + session.level * 0.55f else if (session.phase == VoicePhase.Speaking) 1.18f else 1f,
        tween(140), label = "orbPulse"
    )
    val phaseText = when (session.phase) {
        VoicePhase.Listening -> T.s(R.string.vm_listening)
        VoicePhase.Thinking -> T.s(R.string.vm_thinking)
        VoicePhase.Speaking -> T.s(R.string.vm_speaking)
        VoicePhase.Idle -> T.s(R.string.vm_tap)
    }

    val overlayGlass = LocalThemeConfig.current.glass.isEnabledFor(GlassComponent.OVERLAY)
    val overlayContent: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.ambientPrimary.copy(alpha = if (overlayGlass) 0.28f else 0.16f),
                        0.45f to colors.background.copy(alpha = if (overlayGlass) 0.52f else 1f),
                        1f to colors.background.copy(alpha = if (overlayGlass) 0.86f else 1f)
                    )
                )
                .safeDrawingPadding()
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = Space.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = Space.s), horizontalArrangement = Arrangement.End) {
                    LinkButton(text = T.s(R.string.c_done), onClick = onClose)
                }
                Spacer(Modifier.height(Space.xl))
                Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2, size.height / 2)
                        val base = size.minDimension / 4.2f
                        for (i in 3 downTo 1) drawCircle(colors.accent.copy(alpha = 0.10f * (4 - i)), radius = base * (1f + 0.34f * i * pulse), center = c)
                        drawCircle(Brush.radialGradient(listOf(colors.accentText, colors.accent), center = c, radius = base * pulse), radius = base * pulse, center = c)
                    }
                }
                Spacer(Modifier.height(Space.l))
                Text(phaseText, style = MaterialTheme.typography.titleLarge, color = colors.textHigh, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                session.note?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.warning, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.xs))
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = Space.m)) {
                    if (session.heard.isNotBlank()) Text(session.heard, style = MaterialTheme.typography.titleMedium, color = colors.textMid, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    if (session.reply.isNotBlank()) {
                        Spacer(Modifier.height(Space.m))
                        Text(session.reply, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    for (l in VoiceLang.entries) {
                        val on = session.voice.lang == l
                        Text(
                            l.code.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) colors.onAccent else colors.textHigh,
                            modifier = Modifier.clip(CircleShape).background(if (on) colors.accentFill else colors.cardTranslucent)
                                .clickable(role = Role.RadioButton) { session.setLang(l) }
                                .padding(horizontal = Space.l, vertical = Space.s)
                        )
                    }
                }
                Spacer(Modifier.height(Space.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    for (g in VoiceGender.entries) {
                        val on = session.voice.gender == g
                        Text(
                            T.s(if (g == VoiceGender.Female) R.string.vm_female else R.string.vm_male),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) colors.onAccent else colors.textHigh,
                            modifier = Modifier.clip(CircleShape).background(if (on) colors.accentFill else colors.cardTranslucent)
                                .clickable(role = Role.RadioButton) { session.setGender(g) }
                                .padding(horizontal = Space.l, vertical = Space.s)
                        )
                    }
                }
                Spacer(Modifier.height(Space.m))
                Box(Modifier.padding(bottom = Space.xl)) {
                    if (session.phase == VoicePhase.Idle) PrimaryButton(text = T.s(R.string.vm_talk), onClick = { session.listen() })
                    else SecondaryButton(text = T.s(R.string.vm_stop), onClick = { session.interrupt() })
                }
            }
        }
    }
    if (overlayGlass) {
        GlassSurface(
            modifier = Modifier.fillMaxSize(),
            overlay = true,
            depth = GlassDepth.Thick,
            component = GlassComponent.OVERLAY,
            content = overlayContent
        )
    } else {
        Box(Modifier.fillMaxSize().background(colors.background), content = overlayContent)
    }
}
