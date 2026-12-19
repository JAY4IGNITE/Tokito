package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.teamtokito.tokito.security.AppLock
import com.teamtokito.tokito.security.SecureScreen
import com.teamtokito.tokito.security.findActivity
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch

/**
 * Apple-style Security Lock Screen:
 * Calm, confident, native presentation with standard Apple security glyphs.
 */
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    SecureScreen()
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val activity = context.findActivity() as? FragmentActivity

    suspend fun unlock() {
        val a = activity ?: return
        if (!AppLock.isAvailable(a)) {
            a.startActivity(android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
            return
        }
        if (AppLock.authenticate(a, T.s(R.string.lk_unlock_t), T.s(R.string.lk_unlock_s)) == AppLock.Outcome.Unlocked) onUnlocked()
    }
    LaunchedEffect(Unit) { if (activity != null && AppLock.isAvailable(activity)) unlock() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            // Swallow touches so nothing underneath can be reached.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .semantics { }
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Native Apple-style lock icon well
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colors.cardTranslucent)
                .border(0.75.dp, colors.cardBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppleSymbols.Lock,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(Space.l))
        Text(
            text = T.s(R.string.lk_locked),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textHigh,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = T.s(R.string.lk_with),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMid,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(Space.xl))
        PrimaryButton(
            text = if (activity != null && AppLock.isAvailable(activity)) T.s(R.string.lk_unlock) else T.s(R.string.lk_setup),
            fill = false,
            onClick = { scope.launch { unlock() } }
        )
    }
}
