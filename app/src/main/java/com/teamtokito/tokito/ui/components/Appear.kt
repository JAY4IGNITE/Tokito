package com.teamtokito.tokito.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Entrance for one element: fades in while rising 24 dp and settling from 96% scale. [index] staggers
 * siblings by 60 ms so a screen assembles top to bottom. With reduced motion it is a plain fade.
 */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 60L)
        shown = true
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (reduced) Motion.fade(Motion.Standard) else Motion.gentle(),
        label = "appear"
    )
    return graphicsLayer {
        alpha = progress.coerceIn(0f, 1f)
        if (!reduced) {
            translationY = (1f - progress) * 24.dp.toPx()
            val s = 0.96f + 0.04f * progress
            scaleX = s
            scaleY = s
        }
    }
}
