package com.teamtokito.tokito.ui.components

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.ui.theme.Tokito
import com.teamtokito.tokito.ui.theme.TokitoTheme
import com.teamtokito.tokito.ui.theme.rememberTokitoThemeController
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * A short message in Tokito's own style, in place of the system Toast: it matches the theme,
 * is announced to screen readers, and respects "Remove animations". Call from anywhere.
 */
object Messages {
    internal val events = MutableSharedFlow<String>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    fun show(text: String) {
        events.tryEmit(text)
    }
}

@Composable
fun MessageHost() {
    val colors = Tokito.colors
    val reduce = rememberReducedMotion()
    var current by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        Messages.events.collectLatest { text ->
            current = text
            delay(2800)
            current = null
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = current != null,
            enter = if (reduce) fadeIn(Motion.fade()) else fadeIn(Motion.fade()) + slideInVertically(Motion.standard()) { it / 2 },
            exit = if (reduce) fadeOut(Motion.fade()) else fadeOut(Motion.fade()) + slideOutVertically(Motion.standard()) { it / 2 }
        ) {
            Text(
                text = current.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textHigh,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = Space.gutter)
                    .padding(bottom = 96.dp) // clears the floating tab bar
                    .widthIn(max = 420.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(0.5.dp, colors.cardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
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
