package com.teamtokito.tokito.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The language the user picked for the app; "system" follows the phone. Applied by wrapping each activity's base context. */
object AppLanguage {
    data class Option(val code: String, val nativeName: String)

    val options = listOf(
        Option("system", ""),
        Option("en", "English"),
        Option("hi", "हिन्दी"),
        Option("te", "తెలుగు")
    )

    private const val PREFS = "tokito_prefs"
    private const val KEY = "app_language"

    fun current(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "system") ?: "system"

    /** Saves the choice and rebuilds the screen so every string reloads. */
    fun set(activity: Activity, code: String) {
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, code).apply()
        cached = null
        activity.recreate()
    }

    /** The voice language: Telugu or Hindi when the app (or, on "system", the phone) uses them; null keeps the chosen voice's own. */
    fun ttsLocale(context: Context): Locale? {
        val code = current(context).let { if (it == "system") Locale.getDefault().language else it }
        return when (code) { "hi" -> Locale("hi", "IN"); "te" -> Locale("te", "IN"); else -> null }
    }

    @Volatile private var app: Context? = null
    @Volatile private var cached: Pair<String, Context>? = null

    /** What the phone itself is set to, remembered before this object ever changes the default. */
    private val systemLocale: Locale = Locale.getDefault()

    fun init(context: Context) { app = context.applicationContext ?: context }

    /** The application context in the chosen language, for [T]. */
    fun localized(): Context {
        val a = app ?: error("AppLanguage.init was not called")
        val code = current(a)
        cached?.takeIf { it.first == code }?.let { return it.second }
        return wrap(a).also { cached = code to it }
    }

    fun wrap(base: Context): Context {
        if (app == null) init(base)
        val code = current(base)
        if (code == "system") { Locale.setDefault(systemLocale); return base }
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return base.createConfigurationContext(config)
    }
}
