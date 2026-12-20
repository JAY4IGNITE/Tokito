package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.UserProfile
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.TokitoLogo
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.appear
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.components.rememberReducedMotion
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private const val STEP_COUNT = 4

/**
 * First-run setup in four pages. Pages slide in the direction you are travelling, each page's
 * elements rise in one after another, and the progress dots stretch to mark where you are.
 */
@Composable
fun OnboardingStepperScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val reduced = rememberReducedMotion()

    var step by rememberSaveable { mutableIntStateOf(0) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var watchDeadlines by rememberSaveable { mutableStateOf(true) }
    var guardLinks by rememberSaveable { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    fun finish() {
        if (saving) return
        saving = true
        saveError = null
        scope.launch {
            try {
                val trimmed = displayName.trim()
                if (trimmed.isNotBlank()) {
                    val dao = AppDatabase.getDatabase(context).userProfileDao()
                    val existing = dao.getUserProfileSync() ?: UserProfile()
                    if (existing.firstName.isBlank()) dao.insertOrUpdateProfile(existing.copy(id = 1, firstName = trimmed))
                }
                context.getSharedPreferences("tokito_prefs", 0).edit()
                    .putBoolean("watch_deadlines", watchDeadlines)
                    .putBoolean("check_notification_links", guardLinks).apply()
                haptics.confirm()
                onFinished()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                saveError = T.s(R.string.ob_save_err)
            } finally {
                saving = false
            }
        }
    }

    fun go(to: Int) {
        saveError = null
        step = to.coerceIn(0, STEP_COUNT - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Back on the left once there is somewhere to go back to, Skip on the right.
            Row(
                modifier = Modifier.fillMaxWidth().height(Space.touch + Space.s).padding(horizontal = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(Modifier.size(width = 80.dp, height = Space.touch), contentAlignment = Alignment.CenterStart) {
                    if (step > 0) LinkButton(text = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_back), enabled = !saving, onClick = { go(step - 1) })
                }
                LinkButton(text = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_skip), enabled = !saving, color = colors.textMid, onClick = onFinished)
            }

            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    if (reduced) {
                        fadeIn(Motion.fade(Motion.Standard)) togetherWith fadeOut(Motion.fade(Motion.Fast))
                    } else {
                        (slideInHorizontally(Motion.standard<IntOffset>()) { it / 5 * dir } + fadeIn(Motion.fade(Motion.Standard, delayMs = 60))) togetherWith
                            (slideOutHorizontally(Motion.standard<IntOffset>()) { -it / 5 * dir } + fadeOut(Motion.fade(Motion.Fast)))
                    }.using(SizeTransform(clip = false))
                },
                label = "onboardingPage"
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    when (page) {
                        0 -> {
                            TokitoLogo(colors = colors, modifier = Modifier.size(96.dp).appear(0))
                            PageText(
                                androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_welcome_t),
                                androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_welcome_d),
                                index = 1
                            )
                        }
                        1 -> {
                            Hero(AppleSymbols.Shield)
                            PageText(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_watch_t), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_watch_d), index = 1)
                            Spacer(Modifier.height(Space.xxl))
                            Column(
                                modifier = Modifier.appear(2).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(Space.s)
                            ) {
                                ToggleCard(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_commit_t), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_commit_d), watchDeadlines) { watchDeadlines = it; haptics.tick() }
                                ToggleCard(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_links_t), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_links_d), guardLinks) { guardLinks = it; haptics.tick() }
                            }
                        }
                        2 -> {
                            Hero(AppleSymbols.Person)
                            PageText(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_name_t), androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_name_d), index = 1)
                            Spacer(Modifier.height(Space.xxl))
                            Box(Modifier.appear(2)) {
                                TokitoTextField(
                                    value = displayName,
                                    onValueChange = { displayName = it },
                                    placeholder = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_name_ph),
                                    label = androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_name_label),
                                    imeAction = ImeAction.Done,
                                    onImeAction = { go(3) }
                                )
                            }
                        }
                        else -> {
                            Hero(AppleSymbols.CheckCircle)
                            PageText(
                                if (displayName.isNotBlank()) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_set_name, displayName.trim()) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_set),
                                androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_set_d),
                                index = 1
                            )
                            Spacer(Modifier.height(Space.xxl))
                            Column(
                                modifier = Modifier.appear(2).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(Space.s)
                            ) {
                                SummaryRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_sum_commit), if (watchDeadlines) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_paused))
                                SummaryRow(androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_sum_links), if (guardLinks) androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on) else androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_paused))
                            }
                        }
                    }
                }
            }

            saveError?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.danger,
                    modifier = Modifier.padding(horizontal = Space.xxl, vertical = Space.s).semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            Row(
                modifier = Modifier.padding(vertical = Space.xl),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(STEP_COUNT) { i ->
                    val width by animateDpAsState(if (i == step) 24.dp else 8.dp, Motion.snappy(), label = "dotWidth")
                    val color by animateColorAsState(if (i == step) colors.accent else colors.separator, Motion.fade(Motion.Standard), label = "dotColor")
                    Box(Modifier.size(width = width, height = 8.dp).clip(CircleShape).background(color))
                }
            }

            Box(Modifier.fillMaxWidth().padding(horizontal = Space.xxl).padding(bottom = Space.xl)) {
                PrimaryButton(
                    text = when {
                        saving -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_saving)
                        step == STEP_COUNT - 1 -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.ob_get_started)
                        else -> androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_continue)
                    },
                    enabled = !saving,
                    onClick = { if (step == STEP_COUNT - 1) finish() else go(step + 1) }
                )
            }
        }
    }
}

@Composable
private fun Hero(icon: ImageVector) {
    val colors = Tokito.colors
    Box(
        modifier = Modifier.appear(0).size(96.dp).clip(CircleShape).background(colors.accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun PageText(title: String, body: String, index: Int) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier.padding(top = Space.xxl).appear(index),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s)
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.textHigh, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = colors.textMid, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ToggleCard(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.cardRadius))
            .background(colors.cardTranslucent)
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = Space.m)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textMid)
        }
        SquishSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    val colors = Tokito.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Space.field)
            .clip(RoundedCornerShape(Space.fieldRadius))
            .background(colors.cardTranslucent)
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = if (value == androidx.compose.ui.res.stringResource(com.teamtokito.tokito.R.string.c_on)) colors.success else colors.textMid)
    }
}
