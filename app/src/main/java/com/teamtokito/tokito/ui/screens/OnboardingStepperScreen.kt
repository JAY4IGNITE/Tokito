package com.teamtokito.tokito.ui.screens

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.entities.UserProfile
import com.teamtokito.tokito.ui.components.AppleSymbols
import com.teamtokito.tokito.ui.components.FaceExpression
import com.teamtokito.tokito.ui.components.LargeTitleScaffold
import com.teamtokito.tokito.ui.components.LargeTitleSubtitle
import com.teamtokito.tokito.ui.components.LinkButton
import com.teamtokito.tokito.ui.components.Space
import com.teamtokito.tokito.ui.components.SquishSwitch
import com.teamtokito.tokito.ui.components.Stepper
import com.teamtokito.tokito.ui.components.StepperIndicator
import com.teamtokito.tokito.ui.components.StepperStep
import com.teamtokito.tokito.ui.components.TokitoFace
import com.teamtokito.tokito.ui.components.TokitoTextField
import com.teamtokito.tokito.ui.theme.Tokito
import kotlinx.coroutines.launch

/**
 * Multi-step onboarding screen powered by React Bits `<Stepper />`.
 */
@Composable
fun OnboardingStepperScreen(
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val colors = Tokito.colors
    val scope = rememberCoroutineScope()

    var currentStep by remember { mutableIntStateOf(1) }
    var displayName by remember { mutableStateOf("") }
    var watchDeadlines by remember { mutableStateOf(true) }
    var guardLinks by remember { mutableStateOf(true) }

    val steps = listOf(
        StepperStep(
            title = "Welcome",
            icon = AppleSymbols.Sparkles
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.m)
            ) {
                TokitoFace(
                    expression = FaceExpression(eyeOpen = 1f, lookX = 0f, squint = 0.4f),
                    colors = colors,
                    modifier = Modifier.size(72.dp)
                )
                Text(
                    text = "Welcome aboard",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textHigh
                )
                Text(
                    text = "Tokito catches deadlines from your notifications, screens suspicious links, and runs AI models directly on your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid,
                    textAlign = TextAlign.Center
                )
            }
        },
        StepperStep(
            title = "Focus",
            icon = AppleSymbols.Shield
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Space.m)
            ) {
                Text(
                    text = "Choose what Tokito watches",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textHigh
                )
                Text(
                    text = "You can change these preferences anytime in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Space.s)) {
                        Text("Catch commitments", style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                        Text("Surface urgent tasks on Today", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                    }
                    SquishSwitch(checked = watchDeadlines, onCheckedChange = { watchDeadlines = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = Space.s)) {
                        Text("Guard tapped links", style = MaterialTheme.typography.titleMedium, color = colors.textHigh)
                        Text("Check URLs before they open", style = MaterialTheme.typography.bodySmall, color = colors.textMid)
                    }
                    SquishSwitch(checked = guardLinks, onCheckedChange = { guardLinks = it })
                }
            }
        },
        StepperStep(
            title = "Profile",
            icon = AppleSymbols.Person
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Space.m)
            ) {
                Text(
                    text = "What should we call you?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textHigh
                )
                Text(
                    text = "Used locally for greetings and form autofill.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid
                )
                TokitoTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    placeholder = "Your name",
                    label = "First name",
                    imeAction = ImeAction.Done,
                    onImeAction = { currentStep = 4 }
                )
            }
        },
        StepperStep(
            title = "Review",
            icon = AppleSymbols.CheckCircle
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Space.s)
            ) {
                Text(
                    text = "Looking good",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textHigh
                )
                Text(
                    text = buildString {
                        if (displayName.isNotBlank()) append("Hi ${displayName.trim()}! ")
                        append("Complete setup to grant permissions and arm your on-device AI.")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMid
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = "• Commitments: ${if (watchDeadlines) "Enabled" else "Paused"}\n• Link Guard: ${if (guardLinks) "Enabled" else "Paused"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMid
                )
            }
        }
    )

    LargeTitleScaffold(
        title = "Get started",
        subtitle = { LargeTitleSubtitle("Set up Tokito in a few quick steps.") },
        actions = {
            LinkButton(text = "Skip", onClick = onFinished)
        }
    ) {
        item(key = "onboarding-stepper") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Stepper(
                    steps = steps,
                    step = currentStep,
                    onStepChange = { currentStep = it },
                    onFinalStepCompleted = {
                        val trimmed = displayName.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                val dao = AppDatabase.getDatabase(context).userProfileDao()
                                val existing = dao.getUserProfileSync() ?: UserProfile()
                                if (existing.firstName.isBlank()) {
                                    dao.insertOrUpdateProfile(existing.copy(id = 1, firstName = trimmed))
                                }
                            }
                        }
                        onFinished()
                    },
                    indicator = StepperIndicator.Numbers,
                    backButtonText = "Back",
                    nextButtonText = "Continue",
                    completeButtonText = "Complete",
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .padding(horizontal = Space.gutter, vertical = Space.s)
                )
            }
        }
    }
}
