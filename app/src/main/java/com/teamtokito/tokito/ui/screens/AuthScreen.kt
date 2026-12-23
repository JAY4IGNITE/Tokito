package com.teamtokito.tokito.ui.screens

import com.teamtokito.tokito.R
import com.teamtokito.tokito.ui.T
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.account.SessionManager
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.GoogleLogo
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoLogo
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.appear
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.theme.Tokito
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
fun AuthScreen(
    onAuthenticated: (Boolean) -> Unit,
    onSkip: () -> Unit,
    bannerMessage: String? = null,
    link: Uri? = null,
    onLinkConsumed: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    vm: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val configured = SessionManager.isConfigured
    val mode = vm.mode
    val busy = vm.busy
    val notice = vm.notice.ifEmpty { bannerMessage.orEmpty() }
    val failed = vm.failed || (vm.notice.isEmpty() && !bannerMessage.isNullOrBlank())

    LaunchedEffect(link) {
        if (link != null) vm.handleLink(link, onAuthenticated, onLinkConsumed)
    }

    val submit = { vm.submit(context, false, onAuthenticated) }
    val guest = {
        SessionManager.signOut()
        vm.reset()
        onSkip()
    }

    val goBack = if (!busy && configured && mode != AuthMode.Login) ({ vm.switchMode(AuthMode.Login) }) else onBack
    androidx.activity.compose.BackHandler(enabled = goBack != null) { goBack?.invoke() }
    LargeTitleScaffold(
        title = if (!configured) T.s(R.string.auth_welcome) else mode.title,
        modifier = Modifier.imePadding(),
        subtitle = {
            LargeTitleSubtitle(
                when {
                    !configured -> T.s(R.string.auth_sub_local)
                    mode == AuthMode.Login -> T.s(R.string.auth_sub_login)
                    mode == AuthMode.Register -> T.s(R.string.auth_sub_reg)
                    mode == AuthMode.Reset -> T.s(R.string.auth_sub_reset)
                    else -> T.s(R.string.auth_sub_new)
                }
            )
        },
        onBack = goBack
    ) {
        item(key = "auth-logo") {
            Box(Modifier.fillMaxWidth().padding(top = Space.s, bottom = Space.xs), contentAlignment = Alignment.Center) {
                TokitoLogo(colors = colors, modifier = Modifier.size(72.dp).appear(0))
            }
        }

        item(key = "auth-form") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                AnimatedContent(
                    targetState = if (!configured) null else mode to vm.resetSent,
                    transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(140)) },
                    label = "authMode"
                ) { state ->
                    Column(
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .fillMaxWidth()
                            .padding(horizontal = Space.gutter, vertical = Space.l)
                            .appear(1),
                        verticalArrangement = Arrangement.spacedBy(Space.xxl)
                    ) {
                        when {
                            state == null -> {
                                // No Supabase keys in this build: accounts can't work, so local use is the only way in.
                                var unavailable by remember { androidx.compose.runtime.mutableStateOf(false) }
                                Column(verticalArrangement = Arrangement.spacedBy(Space.l)) {
                                    PrimaryButton(text = T.s(R.string.auth_guest), onClick = guest)
                                    AuthDivider()
                                    GoogleContinueButton(onClick = { unavailable = true })
                                    if (unavailable) {
                                        Text(
                                            T.s(R.string.auth_no_accounts),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Tokito.colors.danger,
                                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                        )
                                    }
                                }
                            }

                            state.first == AuthMode.Reset && state.second -> ResetSent(
                                email = vm.email.trim(),
                                busy = busy,
                                onResend = submit,
                                onBack = { vm.switchMode(AuthMode.Login) }
                            )

                            else -> {
                                val current = state.first
                                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                    if (current != AuthMode.NewPassword) {
                                        TokitoTextField(
                                            value = vm.email,
                                            onValueChange = { vm.email = it },
                                            placeholder = T.s(R.string.auth_email_ph),
                                            label = T.s(R.string.auth_email),
                                            leadingIcon = AppleSymbols.Envelope,
                                            keyboardType = KeyboardType.Email,
                                            imeAction = if (current == AuthMode.Reset) ImeAction.Done else ImeAction.Next,
                                            onImeAction = {
                                                if (current == AuthMode.Reset && !busy && vm.email.isNotBlank()) submit()
                                            }
                                        )
                                    }
                                    if (current != AuthMode.Reset) {
                                        PasswordField(vm, label = if (current == AuthMode.NewPassword) T.s(R.string.auth_newpw) else T.s(R.string.auth_pw)) {
                                            if (!busy && vm.password.isNotEmpty() && (current == AuthMode.NewPassword || vm.email.isNotBlank())) submit()
                                        }
                                    }
                                    if (current == AuthMode.Login) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            LinkButton(
                                                text = T.s(R.string.auth_forgot),
                                                enabled = !busy,
                                                style = MaterialTheme.typography.bodyMedium,
                                                onClick = { vm.switchMode(AuthMode.Reset) }
                                            )
                                        }
                                    }
                                    if (current == AuthMode.Register || current == AuthMode.NewPassword) {
                                        Text(
                                            text = T.s(R.string.auth_rule, SessionManager.MIN_PASSWORD),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMid
                                        )
                                    }
                                    if (notice.isNotEmpty()) {
                                        Text(
                                            text = notice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (failed) colors.danger else colors.textMid,
                                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    PrimaryButton(
                                        text = when {
                                            vm.lockSeconds > 0 && current == AuthMode.Login -> T.s(R.string.auth_retry, vm.lockSeconds)
                                            current == AuthMode.Reset -> T.s(R.string.auth_send_reset)
                                            current == AuthMode.NewPassword -> T.s(R.string.auth_save_pw)
                                            else -> current.title
                                        },
                                        enabled = !busy && vm.lockSeconds == 0 &&
                                            (current == AuthMode.NewPassword || vm.email.isNotBlank()) &&
                                            (current == AuthMode.Reset || vm.password.isNotEmpty()),
                                        onClick = submit
                                    )
                                    if (current == AuthMode.Login || current == AuthMode.Register) {
                                        run {
                                            AuthDivider()
                                            GoogleContinueButton(enabled = !busy, onClick = { vm.submit(context, true, onAuthenticated) })
                                        }
                                    }
                                }

                                if (current == AuthMode.Login || current == AuthMode.Register) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        LinkButton(
                                            text = if (current == AuthMode.Login) T.s(R.string.auth_create) else T.s(R.string.auth_have),
                                            enabled = !busy,
                                            onClick = { vm.switchMode(if (current == AuthMode.Login) AuthMode.Register else AuthMode.Login) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordField(vm: AuthViewModel, label: String, onDone: () -> Unit) {
    val colors = Tokito.colors
    TokitoTextField(
        value = vm.password,
        onValueChange = { vm.password = it },
        placeholder = T.s(R.string.auth_pw),
        label = label,
        leadingIcon = AppleSymbols.Lock,
        keyboardType = KeyboardType.Password,
        imeAction = ImeAction.Done,
        onImeAction = onDone,
        visualTransformation = if (vm.passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailing = {
            Box(
                modifier = Modifier
                    .size(Space.touch)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { vm.passwordVisible = !vm.passwordVisible },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (vm.passwordVisible) AppleSymbols.EyeSlash else AppleSymbols.Eye,
                    contentDescription = if (vm.passwordVisible) T.s(R.string.auth_hide_pw) else T.s(R.string.auth_show_pw),
                    tint = colors.textMid,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    )
}

@Composable
private fun ResetSent(email: String, busy: Boolean, onResend: () -> Unit, onBack: () -> Unit) {
    val colors = Tokito.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.m)
    ) {
        Icon(AppleSymbols.Envelope, contentDescription = null, tint = colors.accent, modifier = Modifier.size(40.dp))
        Text(T.s(R.string.auth_check_mail), style = MaterialTheme.typography.titleLarge, color = colors.textHigh)
        Text(
            text = T.s(R.string.auth_sent, email),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMid,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        Spacer(Modifier.size(Space.xs))
        PrimaryButton(text = T.s(R.string.auth_back), onClick = onBack)
        LinkButton(text = T.s(R.string.auth_resend), enabled = !busy, onClick = onResend)
    }
}

@Composable
private fun AuthDivider() {
    val colors = Tokito.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.5.dp, color = colors.separator)
        Text(T.s(R.string.auth_or), style = MaterialTheme.typography.labelMedium, color = colors.textMid)
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.5.dp, color = colors.separator)
    }
}

/**
 * Google's button: Google logo, T.s(R.string.auth_google), neutral surface. Same capsule shape and
 * height as the primary button so the two read as a pair; the logo is never recoloured.
 */
@Composable
private fun GoogleContinueButton(enabled: Boolean = true, onClick: () -> Unit) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val container = if (colors.isDark) Color(0xFF131314) else Color.White
    val outline = if (colors.isDark) Color(0xFF8E918F) else Color(0xFF747775)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Space.field)
            .pressScale(interaction, 0.97f)
            .clip(CircleShape)
            .background(container)
            .border(0.75.dp, outline.copy(alpha = 0.6f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = Space.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        GoogleLogo(modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(Space.m))
        Text(
            text = T.s(R.string.auth_google),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = if (colors.isDark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F),
            maxLines = 1
        )
    }
}
