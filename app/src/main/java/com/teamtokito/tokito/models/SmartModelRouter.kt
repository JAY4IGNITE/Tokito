package com.teamtokito.tokito.models

import android.content.Context

/**
 * Categorised intent use cases that determine which on-device AI model
 * should be dynamically loaded and routed to.
 */
enum class ModelUseCase(val displayName: String, val badge: String) {
    DEVICE_ACTION("Instant Device Automation", "Laya Engine · <1ms"),
    VISION_OCR("Vision & Document Intelligence", "Mirage VLM · Vision"),
    VOICE_STT("Speech & Voice Processing", "Whistle STT · Audio"),
    CODE_MATH("Engineering & Logic", "Code LLM · Synthesizer"),
    REASONING_KNOWLEDGE("General Reasoning & Chat", "On-Device LLM · Reasoning")
}

data class RoutingDecision(
    val useCase: ModelUseCase,
    val targetModel: ModelItem,
    val wasSwitched: Boolean,
    val reason: String
)

/**
 * Intelligent on-device AI Model Router.
 *
 * Inspects incoming user queries (from Voice or Chat), detects intent, and automatically
 * routes or hot-swaps to the optimal on-device model:
 *
 * - Vision / Document OCR / KYC / Legal Notices -> Cactus Mirage VLM (~22 MB)
 * - Device Controls, Shortcuts, Reminders, Quick Actions -> Laya Decision Engine / Rule-based (<1ms, 0 RAM)
 * - Speech & Audio Processing -> Cactus Whistle STT (16.9 MB)
 * - Code & Math / Open Reasoning / Knowledge Q&A -> Gemma 2B / LFM 230M / Installed LLM
 */
object SmartModelRouter {
    private const val TAG = "SmartModelRouter"

    /**
     * Classifies a natural language query into a specific use case.
     */
    fun classifyUseCase(query: String): ModelUseCase {
        val lower = query.trim().lowercase()

        // 1. Vision, Document Intake, OCR, Fake Legal Notice Inspection
        if (containsAny(lower,
                "scan", "ocr", "document", "aadhaar", "pan card", "id card", "passport",
                "image", "photo", "picture", "camera", "screenshot", "warrant",
                "court notice", "fake notice", "legal notice", "inspect this",
                "read text on screen", "see this", "verify document"
            )
        ) {
            return ModelUseCase.VISION_OCR
        }

        // 2. Fast Device Actions & System Automations (<1ms, 0 RAM)
        if (containsAny(lower,
                "open ", "launch ", "start ", "go to ",
                "flashlight", "torch", "reminder", "remind me", "timer", "alarm",
                "scroll down", "scroll up", "scroll back", "tap ", "click on",
                "press back", "go back", "go home", "unlock",
                "what time", "what date", "today's date", "current time",
                "battery", "volume", "wifi", "bluetooth",
                "who are you", "what can you do", "help", "features", "tell me a joke", "joke",
                "hello", "hi ", "hey tokito"
            )
        ) {
            return ModelUseCase.DEVICE_ACTION
        }

        // 3. Coding & Engineering Logic
        if (containsAny(lower,
                "write a code", "write code", "python", "kotlin", "javascript", "c++", "rust",
                "function", "algorithm", "debug", "compile error", "regex", "sql query",
                "calculate", "derivative", "integral", "matrix", "equation"
            )
        ) {
            return ModelUseCase.CODE_MATH
        }

        // 4. Voice / STT tasks
        if (containsAny(lower, "transcribe", "listen to audio", "voice note", "speech to text")) {
            return ModelUseCase.VOICE_STT
        }

        // 5. Default: Open-ended Reasoning & Chat
        return ModelUseCase.REASONING_KNOWLEDGE
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it) }
    }

    /**
     * Selects the best installed or built-in model for the given use case.
     */
    fun resolveOptimalModel(context: Context, useCase: ModelUseCase): ModelItem {
        return when (useCase) {
            ModelUseCase.DEVICE_ACTION -> {
                // Rule-based or Laya Decision Engine for zero RAM, <1ms execution
                ModelCatalog.getModelById(ModelCatalog.ID_LAYA)
                    ?: ModelCatalog.getModelById(ModelCatalog.ID_RULE_BASED)
                    ?: ModelCatalog.models.first { it.isRuleBased }
            }
            ModelUseCase.VISION_OCR -> {
                if (ModelCatalog.isInstalled(context, ModelCatalog.ID_MIRAGE_VLM)) {
                    ModelCatalog.getModelById(ModelCatalog.ID_MIRAGE_VLM)!!
                } else {
                    getFallbackModel(context)
                }
            }
            ModelUseCase.VOICE_STT -> {
                if (ModelCatalog.isInstalled(context, ModelCatalog.ID_WHISTLE_STT)) {
                    ModelCatalog.getModelById(ModelCatalog.ID_WHISTLE_STT)!!
                } else {
                    getFallbackModel(context)
                }
            }
            ModelUseCase.CODE_MATH, ModelUseCase.REASONING_KNOWLEDGE -> {
                val installedLlm = ModelCatalog.models.firstOrNull {
                    ModelCatalog.isLlmModel(it) && ModelCatalog.isInstalled(context, it.id)
                }
                installedLlm ?: (ModelCatalog.getModelById(ModelCatalog.ID_LAYA)
                    ?: ModelCatalog.getModelById(ModelCatalog.ID_RULE_BASED)
                    ?: ModelCatalog.models.first { it.isRuleBased })
            }
        }
    }

    private fun getFallbackModel(context: Context): ModelItem {
        val activeId = ModelCatalog.getActiveModelId(context)
        return ModelCatalog.getModelById(activeId)
            ?: ModelCatalog.getModelById(ModelCatalog.ID_LAYA)
            ?: ModelCatalog.getModelById(ModelCatalog.ID_RULE_BASED)
            ?: ModelCatalog.models.first { it.isRuleBased }
    }

    /**
     * Resolves the optimal [ModelUseCase] and target [ModelItem] for [query] without mutating
     * the user's persisted active model selection.
     */
    fun route(context: Context, query: String): RoutingDecision {
        val useCase = classifyUseCase(query)
        val optimalModel = resolveOptimalModel(context, useCase)
        return RoutingDecision(
            useCase = useCase,
            targetModel = optimalModel,
            wasSwitched = false,
            reason = "Routed to ${optimalModel.name} (${useCase.badge})"
        )
    }
}
