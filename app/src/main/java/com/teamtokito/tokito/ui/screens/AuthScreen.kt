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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.UserProfile
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.CodeSlots
import com.teamtokito.tokito.ui.components.CodeSlotsStatus
import com.teamtokito.tokito.ui.components.GoogleLogo
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Motion
import com.teamtokito.tokito.ui.components.PrimaryButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.TokitoLogo
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.components.TranslucentCard
import com.teamtokito.tokito.ui.components.pressScale
import com.teamtokito.tokito.ui.components.rememberHaptics
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AuthMode { SignIn, SignUp, ForgotPassword, OtpVerify }

private enum class OtpPurpose { VerifyEmail, ResetPassword }

/**
 * Full authentication flow: Sign In, Sign Up, Forgot Password, and OTP verification
 * using React Bits `<CodeSlots />`, plus "Continue with Google" featuring the Google logo.
 */
@Composable
fun AuthScreen(
    onAuthenticated: () -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    var mode by remember { mutableStateOf(AuthMode.SignIn) }
    var otpPurpose by remember { mutableStateOf(OtpPurpose.VerifyEmail) }

    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var otpCode by remember { mutableStateOf("") }
    var otpStatus by remember { mutableStateOf(CodeSlotsStatus.Idle) }
    var resendSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(mode, resendSeconds) {
        if (mode == AuthMode.OtpVerify && resendSeconds > 0) {
            delay(1000L)
            resendSeconds--
        }
    }

    fun isValidEmail(s: String): Boolean {
        val trimmed = s.trim()
        return trimmed.contains("@") && trimmed.contains(".") && trimmed.length >= 5
    }

    fun saveProfileIfProvided() {
        val name = fullName.trim()
        val mail = email.trim()
        if (name.isEmpty() && mail.isEmpty()) return
        scope.launch {
            val dao = AppDatabase.getDatabase(context).userProfileDao()
            val existing = dao.getUserProfileSync() ?: UserProfile()
            val parts = name.split(Regex("\\s+")).filter { it.isNotBlank() }
            dao.insertOrUpdateProfile(
                existing.copy(
                    id = 1,
                    firstName = existing.firstName.ifBlank { parts.firstOrNull().orEmpty() },
                    lastName = existing.lastName.ifBlank { parts.drop(1).joinToString(" ") },
                    email = existing.email.ifBlank { mail }
                )
            )
        }
    }

    val title = when (mode) {
        AuthMode.SignIn -> "Sign in"
        AuthMode.SignUp -> "Create account"
        AuthMode.ForgotPassword -> "Forgot password"
        AuthMode.OtpVerify -> "Enter code"
    }
    val subtitle = when (mode) {
        AuthMode.SignIn -> "Sign in to sync encrypted backups and restore across devices."
        AuthMode.SignUp -> "Create your Tokito account. Your data stays encrypted on this phone."
        AuthMode.ForgotPassword -> "Enter your email and we'll send a 6-digit verification code."
        AuthMode.OtpVerify -> if (otpPurpose == OtpPurpose.ResetPassword) {
            "Enter the 6-digit reset code sent to ${email.trim().ifBlank { "your email" }}."
        } else {
            "Enter the 6-digit verification code sent to ${email.trim().ifBlank { "your email" }}."
        }
    }

    LargeTitleScaffold(
        title = title,
        subtitle = { LargeTitleSubtitle(subtitle) },
        onBack = if (mode != AuthMode.SignIn) {
            {
                errorMsg = null
                otpStatus = CodeSlotsStatus.Idle
                otpCode = ""
                mode = when (mode) {
                    AuthMode.OtpVerify -> if (otpPurpose == OtpPurpose.ResetPassword) AuthMode.ForgotPassword else AuthMode.SignUp
                    else -> AuthMode.SignIn
                }
            }
        } else null,
        actions = {
            LinkButton(text = "Skip", onClick = onSkip)
        }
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
                    targetState = mode,
                    transitionSpec = { fadeIn(Motion.fade(200)) togetherWith fadeOut(Motion.fade(140)) },
                    label = "authMode"
                ) { currentMode ->
                    TranslucentCard(
                        modifier = Modifier
                            .widthIn(max = 460.dp)
                            .padding(horizontal = Space.gutter),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        when (currentMode) {
                            AuthMode.SignIn -> {
                                fun submitSignIn() {
                                    when {
                                        !isValidEmail(email) -> {
                                            haptics.reject()
                                            errorMsg = "Enter a valid email address."
                                        }
                                        password.length < 6 -> {
                                            haptics.reject()
                                            errorMsg = "Password must be at least 6 characters."
                                        }
                                        else -> {
                                            haptics.confirm()
                                            saveProfileIfProvided()
                                            onAuthenticated()
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                    TokitoTextField(
                                        value = email,
                                        onValueChange = { email = it; errorMsg = null },
                                        placeholder = "you@example.com",
                                        label = "Email",
                                        leadingIcon = AppleSymbols.Envelope,
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Next
                                    )
                                    TokitoTextField(
                                        value = password,
                                        onValueChange = { password = it; errorMsg = null },
                                        placeholder = "Password",
                                        label = "Password",
                                        leadingIcon = AppleSymbols.Lock,
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                        onImeAction = ::submitSignIn,
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailing = {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) { showPassword = !showPassword },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (showPassword) AppleSymbols.EyeSlash else AppleSymbols.Eye,
                                                    contentDescription = if (showPassword) "Hide password" else "Show password",
                                                    tint = colors.textMid,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        LinkButton(
                                            text = "Forgot password?",
                                            style = MaterialTheme.typography.bodyMedium,
                                            onClick = {
                                                errorMsg = null
                                                mode = AuthMode.ForgotPassword
                                            }
                                        )
                                    }
                                    if (errorMsg != null) {
                                        Text(
                                            text = errorMsg.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.danger
                                        )
                                    }
                                    PrimaryButton(
                                        text = "Sign in",
                                        onClick = ::submitSignIn
                                    )

                                AuthDivider()

                                GoogleContinueButton(
                                    onClick = {
                                        haptics.confirm()
                                        saveProfileIfProvided()
                                        onAuthenticated()
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Don't have an account?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMid
                                    )
                                    LinkButton(
                                        text = "Sign up",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        onClick = {
                                            errorMsg = null
                                            mode = AuthMode.SignUp
                                        }
                                    )
                                }
                            }
                        }

                        AuthMode.SignUp -> {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                TokitoTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it; errorMsg = null },
                                    placeholder = "Your name",
                                    label = "Full name",
                                    leadingIcon = AppleSymbols.Person,
                                    imeAction = ImeAction.Next
                                )
                                TokitoTextField(
                                    value = email,
                                    onValueChange = { email = it; errorMsg = null },
                                    placeholder = "you@example.com",
                                    label = "Email",
                                    leadingIcon = AppleSymbols.Envelope,
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                )
                                TokitoTextField(
                                    value = password,
                                    onValueChange = { password = it; errorMsg = null },
                                    placeholder = "At least 6 characters",
                                    label = "Password",
                                    leadingIcon = AppleSymbols.Lock,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailing = {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable(role = Role.Button) { showPassword = !showPassword },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (showPassword) AppleSymbols.EyeSlash else AppleSymbols.Eye,
                                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                                tint = colors.textMid,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                )
                                TokitoTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it; errorMsg = null },
                                    placeholder = "Confirm password",
                                    label = "Confirm password",
                                    leadingIcon = AppleSymbols.Lock,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
                                )
                                if (errorMsg != null) {
                                    Text(
                                        text = errorMsg.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger
                                    )
                                }
                                PrimaryButton(
                                    text = "Create account",
                                    onClick = {
                                        when {
                                            fullName.isBlank() -> {
                                                haptics.reject()
                                                errorMsg = "Please enter your name."
                                            }
                                            !isValidEmail(email) -> {
                                                haptics.reject()
                                                errorMsg = "Enter a valid email address."
                                            }
                                            password.length < 6 -> {
                                                haptics.reject()
                                                errorMsg = "Password must be at least 6 characters."
                                            }
                                            password != confirmPassword -> {
                                                haptics.reject()
                                                errorMsg = "Passwords do not match."
                                            }
                                            else -> {
                                                haptics.tick()
                                                errorMsg = null
                                                otpPurpose = OtpPurpose.VerifyEmail
                                                otpCode = ""
                                                otpStatus = CodeSlotsStatus.Idle
                                                resendSeconds = 30
                                                mode = AuthMode.OtpVerify
                                            }
                                        }
                                    }
                                )

                                AuthDivider()

                                GoogleContinueButton(
                                    onClick = {
                                        haptics.confirm()
                                        saveProfileIfProvided()
                                        onAuthenticated()
                                    }
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Already have an account?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textMid
                                    )
                                    LinkButton(
                                        text = "Sign in",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        onClick = {
                                            errorMsg = null
                                            mode = AuthMode.SignIn
                                        }
                                    )
                                }
                            }
                        }

                        AuthMode.ForgotPassword -> {
                            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                TokitoTextField(
                                    value = email,
                                    onValueChange = { email = it; errorMsg = null },
                                    placeholder = "you@example.com",
                                    label = "Account email",
                                    leadingIcon = AppleSymbols.Envelope,
                                    keyboardType = KeyboardType.Email
                                )
                                if (errorMsg != null) {
                                    Text(
                                        text = errorMsg.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger
                                    )
                                }
                                PrimaryButton(
                                    text = "Send reset code",
                                    onClick = {
                                        if (!isValidEmail(email)) {
                                            haptics.reject()
                                            errorMsg = "Enter a valid email address."
                                        } else {
                                            haptics.tick()
                                            errorMsg = null
                                            otpPurpose = OtpPurpose.ResetPassword
                                            otpCode = ""
                                            otpStatus = CodeSlotsStatus.Idle
                                            resendSeconds = 30
                                            mode = AuthMode.OtpVerify
                                        }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    LinkButton(
                                        text = "Back to sign in",
                                        onClick = {
                                            errorMsg = null
                                            mode = AuthMode.SignIn
                                        }
                                    )
                                }
                            }
                        }

                        AuthMode.OtpVerify -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Space.m)
                            ) {
                                Text(
                                    text = "6-digit verification code",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textHigh
                                )
                                CodeSlots(
                                    value = otpCode,
                                    onValueChange = {
                                        otpCode = it
                                        if (otpStatus == CodeSlotsStatus.Error) otpStatus = CodeSlotsStatus.Idle
                                        errorMsg = null
                                    },
                                    length = 6,
                                    slotSize = 40.dp,
                                    gap = 6.dp,
                                    status = otpStatus,
                                    autoFocus = true,
                                    onComplete = { code ->
                                        scope.launch {
                                            delay(260L)
                                            if (code == "000000") {
                                                otpStatus = CodeSlotsStatus.Error
                                                errorMsg = "Invalid code. Please try again."
                                            } else {
                                                otpStatus = CodeSlotsStatus.Success
                                                delay(750L)
                                                if (otpPurpose == OtpPurpose.ResetPassword) {
                                                    otpStatus = CodeSlotsStatus.Idle
                                                    otpCode = ""
                                                    password = ""
                                                    mode = AuthMode.SignIn
                                                } else {
                                                    saveProfileIfProvided()
                                                    onAuthenticated()
                                                }
                                            }
                                        }
                                    }
                                )
                                if (errorMsg != null) {
                                    Text(
                                        text = errorMsg.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.danger,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                PrimaryButton(
                                    text = if (otpPurpose == OtpPurpose.ResetPassword) "Verify & Reset" else "Verify Code",
                                    enabled = otpCode.length == 6 && otpStatus != CodeSlotsStatus.Success,
                                    onClick = {
                                        if (otpCode == "000000") {
                                            otpStatus = CodeSlotsStatus.Error
                                            errorMsg = "Invalid code. Please try again."
                                        } else {
                                            scope.launch {
                                                otpStatus = CodeSlotsStatus.Success
                                                delay(750L)
                                                if (otpPurpose == OtpPurpose.ResetPassword) {
                                                    otpStatus = CodeSlotsStatus.Idle
                                                    otpCode = ""
                                                    password = ""
                                                    mode = AuthMode.SignIn
                                                } else {
                                                    saveProfileIfProvided()
                                                    onAuthenticated()
                                                }
                                            }
                                        }
                                    }
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = if (resendSeconds > 0) "Resend code in ${resendSeconds}s" else "Didn't receive a code?",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMid
                                    )
                                    if (resendSeconds == 0) {
                                        LinkButton(
                                            text = "Resend",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            onClick = {
                                                haptics.tick()
                                                otpCode = ""
                                                otpStatus = CodeSlotsStatus.Idle
                                                errorMsg = null
                                                resendSeconds = 30
                                            }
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
private fun GoogleContinueButton(onClick: () -> Unit) {
    val colors = Tokito.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .pressScale(interaction, 0.97f)
            .clip(shape)
            .background(colors.surfaceRaised)
            .border(0.75.dp, colors.cardBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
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
