package com.teamtokito.tokito.ui.components

import androidx.compose.ui.graphics.Color
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.BrandTerracottaBright
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * A short message in Tokito's own style, in place of the system Toast: it matches the theme,
 * is announced to screen readers, and respects "Remove animations". Call from anywhere.
 */
object Messages {
    internal class Message(val text: String, val action: Pair<String, () -> Unit>?)
    internal val events = MutableSharedFlow<Message>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** [action] is a button beside the text, such as Undo; a message with one stays up longer. */
    fun show(text: String, action: Pair<String, () -> Unit>? = null) {
        events.tryEmit(Message(text, action))
    }
}

@Composable
fun MessageHost() {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    // Kept while the message leaves, so it doesn't go blank on the way out.
    var current by remember { mutableStateOf<Messages.Message?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        Messages.events.collectLatest { message ->
            current = message
            visible = true
            delay(if (message.action != null) 5000 else 2800)
            visible = false
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = if (reduce) fadeIn(Motion.fade()) else fadeIn(Motion.fade()) + slideInVertically(Motion.standard()) { it / 2 },
            exit = if (reduce) fadeOut(Motion.fade()) else fadeOut(Motion.fade()) + slideOutVertically(Motion.standard()) { it / 2 }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = Space.gutter)
                    .padding(bottom = 96.dp) // clears the floating tab bar
                    .widthIn(max = 420.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .background(colors.textHigh)
                    .heightIn(min = Space.touch)
                    .padding(horizontal = Space.l)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(
                    text = current?.text.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.background,
                    modifier = Modifier.weight(1f, fill = false).padding(vertical = Space.m)
                )
                current?.action?.let { (label, run) ->
                    Spacer(Modifier.width(Space.l))
                    LinkButton(
                        text = label,
                        color = if (colors.isDark) Color(0xFFA04310) else BrandTerracottaBright,
                        style = MaterialTheme.typography.labelLarge,
                        onClick = { visible = false; run() }
                    )
                }
            }
        }
    }
}

/** Puts [MessageHost] over whatever the activity shows; touches fall through to the screen below. */
fun installMessageHost(activity: ComponentActivity) = activity.attachMessageHost()

private fun ComponentActivity.attachMessageHost() {
    addContentView(
        ComposeView(this).apply {
            setContent {
                TokitoTheme(config = rememberTokitoThemeController(this@attachMessageHost).config) { MessageHost() }
            }
        },
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    )
}
