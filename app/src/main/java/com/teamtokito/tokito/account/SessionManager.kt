package com.teamtokito.tokito.account

import android.content.Context
import androidx.credentials.*
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.teamtokito.tokito.BuildConfig
import kotlinx.coroutines.tasks.await

object SessionManager {
    var auth: FirebaseAuth? = null
        private set
    val verified get() = auth?.currentUser?.isEmailVerified == true
    val googleEnabled get() = auth != null && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    fun initialize(context: Context) {
        if (listOf(BuildConfig.FIREBASE_APP_ID, BuildConfig.FIREBASE_API_KEY, BuildConfig.FIREBASE_PROJECT_ID)
                .any { it.isBlank() }) return
        val options = FirebaseOptions.Builder()
            .setApplicationId(BuildConfig.FIREBASE_APP_ID)
            .setApiKey(BuildConfig.FIREBASE_API_KEY)
            .setProjectId(BuildConfig.FIREBASE_PROJECT_ID).build()
        val app = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(context, options)
        auth = FirebaseAuth.getInstance(app)
        Backend.idTokenProvider = {
            val user = auth?.currentUser
            if (user?.isEmailVerified == true) user.getIdToken(false).await().token else null
        }
    }

    suspend fun google(context: Context) {
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = CredentialManager.create(context).getCredential(context, request)
        val token = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        requireNotNull(auth).signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }
}
