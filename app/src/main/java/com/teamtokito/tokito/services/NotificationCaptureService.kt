package com.teamtokito.tokito.services

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.NotificationEntity
import com.teamtokito.tokito.db.entities.Task
import com.teamtokito.tokito.security.LinkChecker
import com.teamtokito.tokito.security.LinkGuardNotifier
import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.security.ThreatVectorClassifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The notification listener that feeds Tokito.
 * Flow: SEE → PREPROCESS → CLASSIFY → EXTRACT → SCORE → DEDUP → STORE → ACT
 */
class NotificationCaptureService : NotificationListenerService() {

    // SupervisorJob: an exception while processing one notification must not cancel the
    // scope and silently stop all future captures (previous behaviour with a plain Job).
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Serialises the duplicate check + insert: messaging apps post the same notification
    // twice within milliseconds, and two coroutines could both pass findDuplicate().
    private val dedupMutex = Mutex()

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val notification = sbn?.notification ?: return
        val packageName = sbn.packageName

        // IGNORE ONGOING AND SYSTEM NOTIFICATIONS
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        ) {
            return
        }
        if (packageName == "android" || packageName.startsWith("com.android.")) {
            return
        }
        // Never process our own notifications (reminders would feed back into capture)
        if (packageName == applicationContext.packageName) {
            return
        }

        val extras = notification.extras
        // getCharSequence: WhatsApp/Telegram post Spannable titles, for which getString() returns null.
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        // Prefer BIG_TEXT: EXTRA_TEXT is often truncated for long messages
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
        if (text.isNullOrBlank()) return
        val contentIntent = notification.contentIntent

        serviceScope.launch {
            try {
                processNotification(packageName, title, text, contentIntent)
            } catch (t: Throwable) {
                Log.e(TAG, "Capture failed for $packageName: ${t.message}", t)
            }
        }
    }

    private suspend fun processNotification(
        packageName: String,
        title: String,
        text: String,
        contentIntent: PendingIntent?
    ) {
        val app = application as TokitoApp

        // STEP 1 + 2 + 3: hash, atomic duplicate check, store raw notification
        val hash = DeduplicationEngine.generateHash(packageName, text)
        val cutoff = DeduplicationEngine.getDeduplicationCutoff()
        val notifId: Long = dedupMutex.withLock {
            val duplicate = app.database.notificationDao().findDuplicate(hash, cutoff)
            if (duplicate != null) {
                -1L
            } else {
                app.database.notificationDao().insertNotification(
                    NotificationEntity(
                        packageName = packageName,
                        postTime = System.currentTimeMillis(),
                        rawTitle = title,
                        rawText = text,
                        processed = false,
                        hash = hash
                    )
                )
            }
        }
        if (notifId < 0) {
            Log.d(TAG, "DEDUP: Skipping duplicate notification: ${text.take(80)}")
            return
        }
        Log.d(TAG, "Stored raw notification #$notifId from $packageName")

        // STEP 3.5: LinkGuard — scan any URLs in the message, warn on danger
        try {
            for (url in LinkScanner.extractUrls(text)) {
                // On-device check, plus Google Safe Browsing when online.
                val verdict = LinkChecker.check(applicationContext, url)
                if (verdict.level == LinkScanner.RiskLevel.DANGER) {
                    LinkGuardNotifier.showDangerAlert(applicationContext, url, verdict)
                    Log.w(TAG, "LinkGuard flagged dangerous URL: $url (local ${verdict.localScore}, google ${verdict.google})")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "LinkGuard scan failed: ${e.message}")
        }

        // STEP 3.6: Pre-Inference Adversarial Prompt Injection Firewall
        val guardVerdict = app.promptInjectionGuard?.isDisclosureRisk(text)
        if (guardVerdict != null && guardVerdict.isBlocked) {
            Log.w(TAG, "PROMPT INJECTION BLOCKED: ${guardVerdict.reason} (prob=${guardVerdict.disclosureProbability})")
            app.database.taskDao().insertTask(
                Task(
                    title = "⚠️ Security Alert: Prompt Injection Blocked",
                    description = "Adversarial exploit attempt detected from $packageName.\nReason: ${guardVerdict.reason}\nSnippet: ${text.take(200)}",
                    status = "pending",
                    priority = 2,
                    sourceType = "security_sentinel",
                    sourceId = notifId.toInt()
                )
            )
            app.database.notificationDao().markProcessed(notifId.toInt())
            return
        }

        // STEP 3.7: Sub-Millisecond Threat Vector Classifier (Digital Arrest, Smishing, Power Cut Scam)
        val threatVerdict = app.threatVectorClassifier?.evaluate(text)
        if (threatVerdict != null && threatVerdict.isThreat) {
            Log.w(TAG, "THREAT DETECTED: ${threatVerdict.category} (similarity=${threatVerdict.similarity}, latency=${threatVerdict.latencyMs}ms)")
            val humanCategory = when (threatVerdict.category) {
                ThreatVectorClassifier.CATEGORY_DIGITAL_ARREST -> "Digital Arrest Scam"
                ThreatVectorClassifier.CATEGORY_ELECTRICITY_DISCONNECTION -> "Electricity Disconnection Fraud"
                ThreatVectorClassifier.CATEGORY_PART_TIME_JOB_FRAUD -> "Part-Time Job Scam"
                ThreatVectorClassifier.CATEGORY_MALICIOUS_APK_UPDATE -> "Malicious APK/Banking Update"
                else -> "Cyber Coercion Threat"
            }
            app.database.taskDao().insertTask(
                Task(
                    title = "🚨 SCAM ALERT: $humanCategory",
                    description = "Critical cyber threat detected in notification from $packageName!\nThreat category: ${threatVerdict.category}\nMatch confidence: ${(threatVerdict.similarity * 100).toInt()}%\nDo NOT send money or click unverified links.\n\nOriginal Text: ${text.take(400)}",
                    status = "pending",
                    priority = 2,
                    sourceType = "cyber_sentinel",
                    sourceId = notifId.toInt()
                )
            )
            app.database.notificationDao().markProcessed(notifId.toInt())
            return
        }

        // STEP 3.8: LAYA Fast Decision Gating
        val layaQuestions = listOf(
            com.teamtokito.tokito.models.laya.LayaQuestion(
                id = "is_actionable",
                type = com.teamtokito.tokito.models.laya.QuestionType.NOUL,
                instructions = "Does this message require a task, deadline, or meeting commitment?",
                options = listOf("yes", "no")
            ),
            com.teamtokito.tokito.models.laya.LayaQuestion(
                id = "category",
                type = com.teamtokito.tokito.models.laya.QuestionType.CHOICE,
                instructions = "What is the primary category?",
                options = listOf("work", "personal", "academic")
            ),
            com.teamtokito.tokito.models.laya.LayaQuestion(
                id = "urgency",
                type = com.teamtokito.tokito.models.laya.QuestionType.SCORE,
                instructions = "What is the urgency of this commitment?",
                options = listOf("low", "medium", "high")
            )
        )
        val layaDecisions = app.layaDecisionEngine?.decide(text, layaQuestions)

        // STEP 4: Cheap filter (regex-based pre-screening)
        if (!NotificationFilter.shouldProcess(text)) {
            Log.d(TAG, "SKIPPED by filter: ${text.take(80)}")
            return
        }
        Log.d(TAG, "PASSED FILTER ($packageName): $title - ${text.take(80)}")

        // STEP 5: extraction. Wait briefly for the LLM warm-up; if it is still not ready, use the
        // rule-based extractor instead of parking an empty "pending" event that nothing revisits.
        val engine = awaitEngine(app)
        var extracted = engine?.extract(text) ?: ExtractionEngine.ruleBased(text)

        // If rule-based extraction missed category or urgency, refine with LAYA calibrated predictions
        if (extracted != null && layaDecisions != null) {
            val layaCat = layaDecisions["category"]?.choice?.replaceFirstChar { it.uppercase() }
            val layaUrg = layaDecisions["urgency"]?.choice?.replaceFirstChar { it.uppercase() }
            extracted = extracted.copy(
                category = if (extracted.category.isBlank() || extracted.category == "Personal") (layaCat ?: extracted.category) else extracted.category,
                urgency = if (extracted.urgency.isBlank() || extracted.urgency == "Medium") (layaUrg ?: extracted.urgency) else extracted.urgency
            )
        }

        // STEP 6: Only save as task if extraction found something actionable
        if (extracted != null && extracted.what.isNotBlank()) {
            // STEP 7: Importance scoring
            val importanceScore = ImportanceScorer.score(
                extractedWhat = extracted.what,
                extractedWhen = extracted.whenTime,
                urgency = extracted.urgency,
                category = extracted.category,
                rawText = text
            )
            val priority = ImportanceScorer.toPriority(importanceScore)
            Log.d(TAG, "Extracted: ${extracted.what} | Score: $importanceScore | Priority: $priority")

            // STEP 8: Save to events table with priority (blank fields are stored as null)
            val eventId = app.database.eventDao().insertEvent(
                CapturedEvent(
                    sourceApp = packageName,
                    rawText = text,
                    extractedWhat = extracted.what,
                    extractedWhen = extracted.whenTime.ifBlank { null },
                    extractedWho = extracted.who.ifBlank { null },
                    category = extracted.category,
                    urgency = extracted.urgency,
                    status = "extracted",
                    timestamp = System.currentTimeMillis()
                )
            )

            // Also save it to the tasks table
            app.database.taskDao().insertTask(
                Task(
                    title = extracted.what,
                    description = "Source: $packageName\nDetails: ${text.take(500)}\nWhen: ${extracted.whenTime.ifBlank { "unspecified" }}\nCategory: ${extracted.category}",
                    status = "pending",
                    priority = priority,
                    sourceType = "notification",
                    sourceId = notifId.toInt()
                )
            )

            // Cache reply intent
            if (contentIntent != null) {
                app.replyIntents[eventId.toInt()] = contentIntent
            }

            app.database.notificationDao().markProcessed(notifId.toInt())
            Log.d(TAG, "Saved event #$eventId, notification #$notifId marked processed")
        } else {
            Log.d(TAG, "Not a task. Skipping event creation.")
            app.database.notificationDao().markProcessed(notifId.toInt())
        }
    }

    /** Polls for the warmed-up engine for up to ~15 s (model mapping takes a few seconds). */
    private suspend fun awaitEngine(app: TokitoApp): ExtractionEngine? {
        var attempts = 0
        while (app.extractionEngine == null && attempts < 30) {
            delay(500)
            attempts++
        }
        return app.extractionEngine
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
    }

    private companion object {
        const val TAG = "TokitoCapture"
    }
}
