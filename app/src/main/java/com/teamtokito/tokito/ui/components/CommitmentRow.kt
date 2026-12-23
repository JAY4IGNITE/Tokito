package com.teamtokito.tokito.ui.components

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.category
import com.teamtokito.tokito.ui.theme.urgency
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Where a commitment's text starts (past the completion circle); its separator starts here too. */
val CommitmentTextInset = 52.dp

private fun toast(context: Context, message: String) {
    com.teamtokito.tokito.ui.components.Messages.show(message)
}

/**
 * Hands the commitment to the clock app. ACTION_SET_ALARM is gated by the Clock app's own
 * SET_ALARM permission (declared in our manifest); if no clock resolves it we try a timer, then
 * say so.
 */
private fun launchReminder(context: Context, event: CapturedEvent) {
    val title = event.extractedWhat ?: T.s(R.string.cr_reminder)
    for (action in listOf(AlarmClock.ACTION_SET_ALARM, AlarmClock.ACTION_SET_TIMER)) {
        val intent = Intent(action).apply {
            putExtra(AlarmClock.EXTRA_MESSAGE, title)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
        } catch (e: SecurityException) {
            toast(context, T.s(R.string.cr_alarm_perm))
            return
        }
    }
    toast(context, T.s(R.string.cr_no_clock))
}

private fun addToCalendar(context: Context, event: CapturedEvent) {
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, event.extractedWhat)
        putExtra(CalendarContract.Events.DESCRIPTION, "From ${event.sourceApp}\n${event.rawText}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        toast(context, T.s(R.string.cr_no_cal))
    }
}

/** The three categories the AI may answer with, in the app's language; anything else is shown as it is. */
private fun categoryLabel(category: String): String = when (category.lowercase()) {
    "work" -> T.s(R.string.cat_work)
    "personal" -> T.s(R.string.cat_personal)
    "academic" -> T.s(R.string.cat_academic)
    else -> category
}

/**
 * One commitment Tokito found, as a list row in the style of Reminders: a completion circle, what
 * it is, and when / who / where it came from underneath. Tapping the row opens its actions in
 * place (reply, calendar, remind); tapping the circle completes it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommitmentRow(
    event: CapturedEvent,
    sourceName: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var expanded by remember { mutableStateOf(false) }
    var completing by remember { mutableStateOf(false) }
    var checkProgress by remember { mutableFloatStateOf(0f) }
    var reply by remember { mutableStateOf<String?>(null) }
    var drafting by remember { mutableStateOf(false) }

    // The circle fills first, then the row leaves: the outcome is seen before it disappears.
    LaunchedEffect(completing) {
        if (completing) {
            delay(420)
            onDone()
        }
    }

    val urgent = event.urgency.equals("high", ignoreCase = true)
    val meta = listOfNotNull(
        event.extractedWhen?.takeIf { it.isNotBlank() },
        event.extractedWho?.takeIf { it.isNotBlank() && it.lowercase() !in setOf("self", "me", "you") },
        sourceName.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    val rowInteraction = remember { MutableInteractionSource() }
    Column(modifier = modifier.fillMaxWidth().animateContentSize(Motion.standard())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = rowInteraction,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (expanded) T.s(R.string.cr_hide) else T.s(R.string.cr_show)
                ) { expanded = !expanded }
                .padding(end = Inset.textInset, top = Space.xs, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpringCheckBox(
                checked = completing,
                onCheckedChange = { next ->
                    if (next && !completing) {
                        completing = true
                    }
                },
                color = if (urgent) colors.danger else colors.textLow,
                fillColor = if (urgent) colors.danger else colors.accentFill,
                checkColor = colors.onAccent,
                boxSize = 24.dp,
                boxRadius = 8.dp,
                bounce = 0.2f,
                modifier = Modifier.width(CommitmentTextInset),
                progressOut = { checkProgress = it }
            )
            val held = checkProgress.coerceIn(0f, 1f)
            val wordAlpha = 1f - (1f - 0.42f) * held
            val strikeProgress = ((held - 0.12f) / (0.84f - 0.12f)).coerceIn(0f, 1f)
            Column(modifier = Modifier.weight(1f).padding(vertical = Space.s)) {
                Text(
                    event.extractedWhat ?: event.rawText.take(80),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textHigh.copy(alpha = wordAlpha),
                    maxLines = if (expanded) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        if (strikeProgress > 0.001f) {
                            val y = size.height * 0.50f
                            drawLine(
                                color = colors.textHigh.copy(alpha = wordAlpha),
                                start = Offset(0f, y),
                                end = Offset(size.width * strikeProgress, y),
                                strokeWidth = 1.6.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val cat = event.category
                    if (!cat.isNullOrBlank()) {
                        Text(categoryLabel(cat), style = MaterialTheme.typography.bodySmall, color = colors.category(cat))
                        if (meta.isNotEmpty()) Text(" · ", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                    }
                    if (meta.isNotEmpty()) {
                        Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.textMid, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (urgent) {
                Spacer(Modifier.width(Space.s))
                UrgentBadge()
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(Motion.standard()) + fadeIn(Motion.fade()),
            exit = shrinkVertically(Motion.standard()) + fadeOut(Motion.fade(140))
        ) {
            Column(modifier = Modifier.padding(start = CommitmentTextInset, end = Inset.textInset, bottom = Space.m)) {
                // Flowing action row prevents label truncation on narrow screens
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    SecondaryButton(
                        text = if (drafting) T.s(R.string.cr_drafting) else T.s(R.string.cr_reply),
                        icon = AppleSymbols.Reply,
                        enabled = !drafting,
                        onClick = {
                            drafting = true
                            scope.launch {
                                try {
                                    val engine = (context.applicationContext as TokitoApp).extractionEngine
                                    reply = engine?.generateSmartReply(event) ?: T.s(R.string.cr_gotit)
                                } catch (e: Exception) {
                                    toast(context, T.s(R.string.cr_nodraft))
                                } finally {
                                    drafting = false
                                }
                            }
                        }
                    )
                    SecondaryButton(
                        text = T.s(R.string.pm_cal),
                        icon = AppleSymbols.Calendar,
                        onClick = { addToCalendar(context, event) }
                    )
                    SecondaryButton(
                        text = T.s(R.string.cr_remind),
                        icon = AppleSymbols.Alarm,
                        onClick = { launchReminder(context, event) }
                    )
                }
                val draft = reply
                if (drafting || draft != null) {
                    Spacer(Modifier.height(Space.s))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(concentricRadius(Inset.corner, Space.xs)))
                            .background(colors.surfaceRaised)
                            .padding(Space.m)
                    ) {
                        if (drafting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                                modifier = Modifier.padding(vertical = Space.xs)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                                Text(
                                    T.s(R.string.cr_smart),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMid
                                )
                            }
                        } else if (draft != null) {
                            Text(T.s(R.string.cr_suggested), style = MaterialTheme.typography.labelMedium, color = colors.textMid)
                            Spacer(Modifier.height(Space.xs))
                            Text(draft, style = MaterialTheme.typography.bodyLarge, color = colors.textHigh)
                            Spacer(Modifier.height(Space.xs))
                            PrimaryButton(
                                text = T.s(R.string.c_send),
                                icon = AppleSymbols.Paperplane,
                                fill = false,
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, draft)
                                        type = "text/plain"
                                    }
                                    try {
                                        context.startActivity(Intent.createChooser(send, T.s(R.string.cr_send_reply)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    } catch (e: ActivityNotFoundException) {
                                        toast(context, T.s(R.string.cr_noapp))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
