package com.teamtokito.tokito.email

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * Receives `com.teamtokito.tokito://oauth2redirect` from Chrome Custom Tabs / browser after
 * Google or Microsoft OAuth2 PKCE login and hands the code back to [EmailOAuthManager].
 */
class EmailOAuthRedirectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        lifecycleScope.launch {
            if (uri != null) {
                EmailOAuthManager.handleRedirectUri(applicationContext, uri)
            }
            finish()
        }
    }
}
