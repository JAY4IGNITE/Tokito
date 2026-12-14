package com.teamtokito.tokito.automation

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import android.util.Log
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.security.LinkGuardActivity
import com.teamtokito.tokito.security.LinkScanner
import com.teamtokito.tokito.db.entities.AutomationHistory
import com.teamtokito.tokito.db.entities.Memory
import com.teamtokito.tokito.db.entities.Reminder
import com.teamtokito.tokito.db.entities.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Executes the whitelisted Android actions in [ActionRegistry].
 * All actions go through permission checking, optional confirmation, execution, and audit logging.
 */
class ActionExecutor(
    private val context: Context,
    private val database: AppDatabase
) {
    private val tag = "TokitoAction"
    private var flashlightOn = false

    /**
     * Execute an action. Returns a result description string.
     * Caller is responsible for showing confirmation dialog if action.needsConfirmation is true.
     */
    suspend fun execute(action: ActionId, params: Map<String, String> = emptyMap(), userConfirmed: Boolean = false): ActionResult {
        // 1. Permission check
        if (!PermissionChecker.hasPermissions(context, action)) {
            val missing = PermissionChecker.getMissingPermissions(context, action)
            val result = ActionResult(false, "Missing permissions: ${missing.joinToString()}")
            logAction(action, params, result, userConfirmed)
            return result
        }

        // 2. Confirmation check
        if (action.needsConfirmation && !userConfirmed) {
            return ActionResult(false, "Action requires user confirmation", needsConfirmation = true)
        }

        // 3. Execute
        val result = try {
            when (action) {
                ActionId.OPEN_APP -> openApp(params["packageName"] ?: "")
                ActionId.OPEN_DEEP_LINK -> openDeepLink(params["url"] ?: "")
                ActionId.CREATE_REMINDER -> createReminder(
                    params["title"] ?: "Reminder",
                    params["triggerTime"]?.toLongOrNull() ?: (System.currentTimeMillis() + 3600000)
                )
                ActionId.CREATE_CALENDAR_EVENT -> createCalendarEvent(
                    params["title"] ?: "",
                    params["description"] ?: "",
                    params["startTime"]?.toLongOrNull(),
                    params["endTime"]?.toLongOrNull(),
                    params["location"] ?: ""
                )
                ActionId.DRAFT_MESSAGE -> draftMessage(
                    params["to"] ?: "",
                    params["text"] ?: ""
                )
                ActionId.SEND_MESSAGE -> ActionResult(false, "Direct SMS sending disabled for safety")
                ActionId.SHARE_TEXT -> shareText(params["text"] ?: "")
                ActionId.OPEN_SETTINGS -> openSettings()
                ActionId.TOGGLE_FLASHLIGHT -> toggleFlashlight(params["on"]?.toBooleanStrictOrNull())
                ActionId.START_VOICE_INPUT -> ActionResult(true, "Voice input started")
                ActionId.SET_PRIORITY -> setPriority(
                    params["taskId"]?.toIntOrNull() ?: 0,
                    params["priority"]?.toIntOrNull() ?: 0
                )
                ActionId.MARK_DONE -> markDone(params["taskId"]?.toIntOrNull() ?: 0)
                ActionId.SNOOZE -> snooze(
                    params["taskId"]?.toIntOrNull() ?: 0,
                    params["minutes"]?.toIntOrNull() ?: 15
                )
                ActionId.DELETE_TASK -> deleteTask(params["taskId"]?.toIntOrNull() ?: 0)
                ActionId.ADD_TO_MEMORY -> addToMemory(
                    params["key"] ?: "",
                    params["value"] ?: "",
                    params["category"] ?: "note"
                )
                ActionId.QUERY_MEMORY -> queryMemory(params["query"] ?: "")
                ActionId.LAUNCH_CAMERA -> launchCamera()
                ActionId.EMAIL_READ, ActionId.EMAIL_DRAFT, ActionId.EMAIL_SEND, ActionId.EMAIL_DELETE ->
                    ActionResult(true, "Email action handled via EmailAgentController")
            }
        } catch (e: Exception) {
            Log.e(tag, "Action execution failed: ${e.message}", e)
            ActionResult(false, "Error: ${e.message}")
        }

        // 4. Audit log
        logAction(action, params, result, userConfirmed)
        return result
    }

    private fun openApp(packageName: String): ActionResult {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            ActionResult(true, "Opened $packageName")
        } else {
            ActionResult(false, "App not found: $packageName")
        }
    }

    private fun openDeepLink(url: String): ActionResult {
        // LinkGuard checks every URL (on the phone, plus Google Safe Browsing when online) and
        // either hands it to the browser or explains why it is unsafe. The local verdict here is
        // only for the action log.
        val verdict = LinkScanner.scan(url)
        LinkGuardActivity.open(context, url)
        return if (verdict.level == LinkScanner.RiskLevel.SAFE) {
            ActionResult(true, "Opened link: $url (LinkGuard: safe)")
        } else {
            ActionResult(true, "LinkGuard warning shown (${verdict.level}, score ${verdict.score}): $url")
        }
    }

    private suspend fun createReminder(title: String, triggerTime: Long): ActionResult {
        if (triggerTime <= System.currentTimeMillis()) {
            return ActionResult(false, "That time is already in the past.")
        }
        // Persist first so BootReceiver can re-schedule after a reboot (alarms do not survive one).
        val taskId = database.taskDao().insertTask(
            Task(
                title = title,
                description = "Reminder set via Tokito",
                status = "pending",
                priority = 1,
                sourceType = "voice"
            )
        ).toInt()
        database.reminderDao().insertReminder(Reminder(taskId = taskId, triggerTime = triggerTime))

        val exact = ReminderScheduler.schedule(context, taskId, title, triggerTime)
        return ActionResult(true, if (exact) "Reminder set: $title" else "Reminder set (inexact, exact alarms not permitted): $title")
    }

    private fun createCalendarEvent(
        title: String,
        description: String,
        startTime: Long?,
        endTime: Long?,
        location: String
    ): ActionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.Events.EVENT_LOCATION, location)
            startTime?.let { putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
            endTime?.let { putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionResult(true, "Calendar event created: $title")
    }

    private fun draftMessage(to: String, text: String): ActionResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$to")
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionResult(true, "Message drafted to: $to")
    }

    private fun shareText(text: String): ActionResult {
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return ActionResult(true, "Sharing text")
    }

    private fun openSettings(): ActionResult {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionResult(true, "Opened app settings")
    }

    private fun toggleFlashlight(turnOn: Boolean? = null): ActionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            // Pick a camera that actually has a flash unit (prefer the back camera); the first id
            // is the front camera on some devices and has no torch.
            val cameraId = cameraManager.cameraIdList
                .filter { id ->
                    cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                .sortedBy { id ->
                    if (cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) 0 else 1
                }
                .firstOrNull()
                ?: return ActionResult(false, "This device has no camera flash to use as a torch.")

            val next = turnOn ?: !flashlightOn
            flashlightOn = next
            cameraManager.setTorchMode(cameraId, next)
            ActionResult(true, "Flashlight ${if (next) "turned on." else "turned off."}")
        } catch (e: Exception) {
            ActionResult(false, "Could not toggle the flashlight: ${e.message}")
        }
    }

    private suspend fun setPriority(taskId: Int, priority: Int): ActionResult {
        withContext(Dispatchers.IO) {
            database.taskDao().setPriority(taskId, priority)
        }
        return ActionResult(true, "Priority set to $priority for task $taskId")
    }

    private suspend fun markDone(taskId: Int): ActionResult {
        withContext(Dispatchers.IO) {
            database.taskDao().markDone(taskId)
            ReminderScheduler.cancel(context, taskId)
            database.reminderDao().deleteByTaskId(taskId)
        }
        return ActionResult(true, "Task $taskId marked as done")
    }

    private suspend fun snooze(taskId: Int, minutes: Int): ActionResult = withContext(Dispatchers.IO) {
        val task = database.taskDao().getTaskById(taskId)
        if (task == null) {
            ActionResult(false, "Task $taskId not found")
        } else {
            val newTime = System.currentTimeMillis() + (minutes * 60_000L)
            ReminderScheduler.schedule(context, taskId, task.title, newTime)
            database.reminderDao().insertReminder(Reminder(taskId = taskId, triggerTime = newTime))
            ActionResult(true, "Task '${task.title}' snoozed by $minutes minutes")
        }
    }

    private suspend fun deleteTask(taskId: Int): ActionResult {
        withContext(Dispatchers.IO) {
            ReminderScheduler.cancel(context, taskId)
            database.reminderDao().deleteByTaskId(taskId)
            database.taskDao().deleteTaskById(taskId)
        }
        return ActionResult(true, "Task $taskId deleted")
    }

    private suspend fun addToMemory(key: String, value: String, category: String): ActionResult {
        withContext(Dispatchers.IO) {
            val existing = database.memoryDao().findMemory(key, category)
            if (existing != null) {
                database.memoryDao().updateMemory(existing.copy(value = value, updatedAt = System.currentTimeMillis()))
            } else {
                database.memoryDao().insertMemory(Memory(key = key, value = value, category = category))
            }
        }
        return ActionResult(true, "Memory saved: $key = $value")
    }

    private suspend fun queryMemory(query: String): ActionResult = withContext(Dispatchers.IO) {
        val memories = database.memoryDao().searchMemories(query).first()
        if (memories.isEmpty()) {
            ActionResult(true, "No memories found matching '$query'")
        } else {
            val summary = memories.take(5).joinToString("; ") { "${it.key}: ${it.value}" }
            ActionResult(true, "Found: $summary")
        }
    }

    private fun launchCamera(): ActionResult {
        val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionResult(true, "Camera launched")
        } catch (e: Exception) {
            Log.w(tag, "Camera launch failed: ${e.message}")
            ActionResult(false, "Could not open the camera: ${e.message}")
        }
    }

    /**
     * Records an action that was executed elsewhere (app launch, flashlight, file search from the
     * dispatcher) so it appears in the automation audit log.
     */
    suspend fun recordExternal(action: ActionId, params: Map<String, String>, success: Boolean, message: String) {
        logAction(action, params, ActionResult(success, message), userConfirmed = true)
    }

    private suspend fun logAction(action: ActionId, params: Map<String, String>, result: ActionResult, userConfirmed: Boolean) {
        try {
            withContext(Dispatchers.IO) {
                database.automationHistoryDao().insertHistory(
                    AutomationHistory(
                        actionType = action.name,
                        parameters = JSONObject(params).toString(),
                        result = if (result.success) "success" else "failed: ${result.message}",
                        userConfirmed = userConfirmed
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to log action: ${e.message}")
        }
    }
}

data class ActionResult(
    val success: Boolean,
    val message: String,
    val needsConfirmation: Boolean = false
)
