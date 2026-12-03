package com.teamtokito.tokito.services

import android.content.Context
import java.util.Locale

/**
 * Curated Voice Models for Tokito.
 * Provides distinct conversational personas with custom acoustics, pitch, speed, and language locale
 * inspired by modern conversational AI systems (ChatGPT / Claude).
 */
data class VoiceModel(
    val id: String,
    val name: String,
    val persona: String,
    val description: String,
    val sampleText: String,
    val pitch: Float = 1.0f,
    val speed: Float = 1.0f,
    val locale: Locale = Locale.US,
    val preferredKeywords: List<String> = emptyList(),
    val isRecommended: Boolean = false
)

object VoiceManager {

    private const val PREFS = "tokito_voice_prefs"
    private const val KEY_ACTIVE_VOICE = "active_voice_id"

    val DEFAULT_VOICE_ID = "juniper"

    val voices: List<VoiceModel> = listOf(
        VoiceModel(
            id = "juniper",
            name = "Juniper",
            persona = "Warm & Natural",
            description = "Friendly, open, and articulate with an inviting tone.",
            sampleText = "Hello! I'm Juniper. I can help organize your day and manage your reminders.",
            pitch = 1.15f,
            speed = 1.04f,
            locale = Locale.US,
            preferredKeywords = listOf("female", "en-us-x-sfg", "en_us_female", "female_1"),
            isRecommended = true
        ),
        VoiceModel(
            id = "ember",
            name = "Ember",
            persona = "Calm & Grounded",
            description = "Confident, serene, and steady for focused productivity.",
            sampleText = "Hi, I'm Ember. Let's stay on top of your tasks and commitments today.",
            pitch = 0.82f,
            speed = 0.96f,
            locale = Locale.US,
            preferredKeywords = listOf("male", "en-us-x-tpd", "en_us_male", "male_1")
        ),
        VoiceModel(
            id = "breeze",
            name = "Breeze",
            persona = "Crisp & Energetic",
            description = "Dynamic, upbeat, and quick to keep momentum going.",
            sampleText = "Hey there! Breeze here, ready to assist whenever you need me.",
            pitch = 1.30f,
            speed = 1.12f,
            locale = Locale.US,
            preferredKeywords = listOf("female", "female_2", "crisp")
        ),
        VoiceModel(
            id = "cove",
            name = "Cove",
            persona = "Deep & Thoughtful",
            description = "Resonant, deliberate, and relaxing for calm focus.",
            sampleText = "Greetings. I'm Cove, your tranquil assistant for everything on your mind.",
            pitch = 0.68f,
            speed = 0.90f,
            locale = Locale.US,
            preferredKeywords = listOf("male", "male_2", "deep", "low")
        ),
        VoiceModel(
            id = "sky",
            name = "Sky",
            persona = "Gentle & Empathetic",
            description = "Soft-spoken, warm, and attentive.",
            sampleText = "Hi, I'm Sky. Take a breath, we'll get through your reminders together.",
            pitch = 1.22f,
            speed = 0.92f,
            locale = Locale.US,
            preferredKeywords = listOf("female", "female_3", "soft")
        ),
        VoiceModel(
            id = "sol",
            name = "Sol",
            persona = "Bright & Direct",
            description = "Clear, crisp, and direct conversation.",
            sampleText = "Hello! I'm Sol. What shall we tackle next?",
            pitch = 1.00f,
            speed = 1.05f,
            locale = Locale.US,
            preferredKeywords = listOf("neutral", "clear", "en_us")
        ),
        VoiceModel(
            id = "kavya",
            name = "Kavya",
            persona = "Indian English (Warm)",
            description = "Clear, natural Indian accent with melodious pacing.",
            sampleText = "Namaste! I'm Kavya, ready to manage your messages and schedules.",
            pitch = 1.16f,
            speed = 1.00f,
            locale = Locale.forLanguageTag("en-IN"),
            preferredKeywords = listOf("en-in", "en_in", "india", "female")
        ),
        VoiceModel(
            id = "aarav",
            name = "Aarav",
            persona = "Indian English (Balanced)",
            description = "Steady, articulate Indian accent for daily assistance.",
            sampleText = "Hello! I'm Aarav. Let me know what you need to get done today.",
            pitch = 0.80f,
            speed = 0.98f,
            locale = Locale.forLanguageTag("en-IN"),
            preferredKeywords = listOf("en-in", "en_in", "india", "male")
        )
    )

    fun getVoiceById(id: String): VoiceModel =
        voices.find { it.id.equals(id, ignoreCase = true) } ?: voices.first()

    fun getActiveVoice(context: Context): VoiceModel {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_ACTIVE_VOICE, DEFAULT_VOICE_ID) ?: DEFAULT_VOICE_ID
        return getVoiceById(id)
    }

    fun setActiveVoice(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_VOICE, id)
            .apply()
    }
}
