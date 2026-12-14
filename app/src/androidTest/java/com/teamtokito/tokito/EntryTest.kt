package com.teamtokito.tokito

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.teamtokito.tokito.ui.screens.AuthScreen
import com.teamtokito.tokito.ui.theme.TokitoTheme
import org.junit.Rule
import org.junit.Test

class EntryTest {
    @get:Rule val ui = createComposeRule()

    @Test fun onboardingCanBeSkippedWithoutGrantingAccess() {
        var completed = false
        ui.setContent {
            TokitoTheme {
                com.teamtokito.tokito.ui.screens.OnboardingStepperScreen(onFinished = { completed = true })
            }
        }
        ui.onNodeWithText("Skip").performClick()
        ui.runOnIdle { check(completed) }
    }

    @Test fun permissionChoicesRemainOptional() {
        var completed = false
        ui.setContent {
            TokitoTheme {
                com.teamtokito.tokito.ui.screens.PermissionsOnboardingScreen(onAllPermissionsGranted = { completed = true })
            }
        }
        ui.onNode(hasText("Continue with limited access") or hasText("Continue")).performClick()
        ui.runOnIdle { check(completed) }
    }

    @Test fun guestDoesNotAuthenticate() {
        var guest = false
        ui.setContent {
            TokitoTheme {
                AuthScreen(onAuthenticated = { error("Guest cannot authenticate") }, onSkip = { guest = true })
            }
        }
        ui.onNode(hasText("Continue on this phone") or hasText("Continue as guest"))
            .performScrollTo().performClick()
        ui.runOnIdle { check(guest) }
    }
}
