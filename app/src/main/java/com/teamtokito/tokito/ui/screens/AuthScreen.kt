package com.teamtokito.tokito.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.account.SessionManager
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.GoogleLogo
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoLogo
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.theme.Tokito

@Composable
fun AuthScreen(
    onAuthenticated: (Boolean) -> Unit,
    onSkip: () -> Unit,
    bannerMessage: String? = null,
    vm: AuthViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val configured = SessionManager.isConfigured
    val mode = vm.mode
    val busy = vm.busy
    val notice = vm.notice.ifEmpty { bannerMessage.orEmpty() }
    val failed = vm.failed || (vm.notice.isEmpty() && !bannerMessage.isNullOrBlank())

    LargeTitleScaffold(
        title = if (!configured) "Welcome to Tokito" else mode.title,
        modifier = Modifier.imePadding(),
        onBack = if (!busy && mode != AuthMode.Login) ({ vm.switchMode(AuthMode.Login) }) else null
    ) {
        item(key = "auth-logo") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Space.s, bottom = Space.m),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TokitoLogo(
                    colors = colors,
                    modifier = Modifier.size(64.dp)
                )
            }
        }

        item(key = "auth-card") {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = if (!configured) null else mode,
                    transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(140)) },
                    label = "authMode"
                ) { currentMode ->
                    TranslucentCard(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .padding(horizontal = Space.gutter),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                            Text(
                                text = if (!configured) {
                                    "Your assistant runs on this phone. Cloud accounts are unavailable in this build."
                                } else {
                                    "Use a verified account for encrypted backups. Local data stays on this phone when you sign out."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textMid
                            )

                            if (currentMode != null) {
                                TokitoTextField(
                                    value = vm.email,
                                    onValueChange = { vm.email = it },
                                    placeholder = "you@example.com",
                                    label = "Email",
                                    leadingIcon = AppleSymbols.Envelope,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = if (currentMode == AuthMode.Reset) ImeAction.Done else ImeAction.Next,
                                    onImeAction = if (currentMode == AuthMode.Reset && !busy && vm.email.isNotBlank()) {
                                        { vm.submit(context, false, onAuthenticated) }
                                    } else {
                                        {}
                                    }
                                )

                                if (currentMode != AuthMode.Reset) {
                                    TokitoTextField(
                                        value = vm.password,
                                        onValueChange = { vm.password = it },
                                        placeholder = if (currentMode == AuthMode.Register) "At least 6 characters" else "Password",
                                        label = "Password",
                                        leadingIcon = AppleSymbols.Lock,
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                        onImeAction = {
                                            if (!busy && vm.email.isNotBlank() && vm.password.isNotEmpty()) {
                                                vm.submit(context, false, onAuthenticated)
                                            }
                                        },
                                        visualTransformation = if (vm.passwordVisible) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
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
                                                    contentDescription = if (vm.passwordVisible) "Hide password" else "Show password",
                                                    tint = colors.textMid,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    )
                                }

                                if (notice.isNotEmpty()) {
                                    Text(
                                        text = notice,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (failed) colors.danger else colors.textHigh,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                    )
                                }

                                if (busy) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                }

                                PrimaryButton(
                                    text = if (currentMode == AuthMode.Reset) "Send reset link" else currentMode.title,
                                    enabled = !busy && vm.email.isNotBlank() && (currentMode == AuthMode.Reset || vm.password.isNotEmpty()),
                                    onClick = { vm.submit(context, false, onAuthenticated) }
                                )

                                if (currentMode == AuthMode.Login) {
                                    if (SessionManager.googleEnabled) {
                                        AuthDivider()
                                        GoogleContinueButton(
                                            enabled = !busy,
                                            onClick = { vm.submit(context, true, onAuthenticated) }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        LinkButton(
                                            text = "Forgot password?",
                                            enabled = !busy,
                                            onClick = { vm.switchMode(AuthMode.Reset) }
                                        )
                                        LinkButton(
                                            text = "Create account",
                                            enabled = !busy,
                                            onClick = { vm.switchMode(AuthMode.Register) }
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        LinkButton(
                                            text = "Back to sign in",
                                            enabled = !busy,
                                            onClick = { vm.switchMode(AuthMode.Login) }
                                        )
                                    }
                                }
                            }

                            val guest = {
                                SessionManager.signOut()
                                vm.reset()
                                onSkip()
                            }
                            if (!SessionManager.isConfigured) {
                                PrimaryButton(text = "Continue on this phone", onClick = guest)
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    LinkButton(
                                        text = "Continue as guest",
                                        enabled = !busy,
                                        onClick = guest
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

@Composable
private fun AuthDivider() {
    val colors = Tokito.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.5.dp, color = colors.separator)
        Text("or", style = MaterialTheme.typography.labelMedium, color = colors.textMid)
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 0.5.dp, color = colors.separator)
    }
}

@Composable
private fun GoogleContinueButton(
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pressScale(interaction, 0.97f)
            .clip(shape)
            .background(colors.surfaceRaised)
            .border(0.75.dp, colors.cardBorder, shape)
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
        Spacer(Modifier.size(Space.s))
        Text(
            text = "Continue with Google",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textHigh,
            maxLines = 1
        )
    }
}
