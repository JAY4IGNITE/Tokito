package com.teamtokito.tokito.email

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Receives `com.teamtokito.tokito:/oauth2redirect` from the browser after Google or Microsoft
 * sign-in and hands the code to [EmailOAuthManager], which finishes the exchange on its own
 * scope, so this screen can close at once.
 */
class EmailOAuthRedirectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent?.data?.let { EmailOAuthManager.onRedirect(applicationContext, it) }
        finish()
    }
}
