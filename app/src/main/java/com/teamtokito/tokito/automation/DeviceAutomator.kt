package com.teamtokito.tokito.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.teamtokito.tokito.services.TokitoAccessibilityService
import kotlinx.coroutines.delay

/**
 * On-Device UI Automation Engine inspired by andee (kuafuai/andee).
 * Operates purely locally via Tokito's Accessibility Service:
 * reads node hierarchies, finds elements by label/id, performs clicks, scrolls, and types text.
 */
object DeviceAutomator {

    private const val TAG = "TokitoDeviceAutomator"

    val isAccessibilityEnabled: Boolean
        get() = TokitoAccessibilityService.instance != null

    private fun service(): TokitoAccessibilityService? = TokitoAccessibilityService.instance

    /**
     * Finds all nodes matching [predicate] across active interactive windows.
     */
    fun findNodes(predicate: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> {
        val svc = service() ?: return emptyList()
        val root = svc.rootInActiveWindow ?: return emptyList()
        val results = mutableListOf<AccessibilityNodeInfo>()
        traverse(root, predicate, results)
        return results
    }

    private fun traverse(
        node: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean,
        out: MutableList<AccessibilityNodeInfo>
    ) {
        if (node == null) return
        if (predicate(node)) {
            out.add(node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            traverse(child, predicate, out)
        }
    }

    /**
     * Finds and clicks a node containing [label] in its text or content description.
     */
    fun clickByText(label: String, contains: Boolean = true): Boolean {
        val lower = label.lowercase().trim()
        val nodes = findNodes { node ->
            val txt = node.text?.toString()?.lowercase() ?: ""
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val id = node.viewIdResourceName?.lowercase() ?: ""
            if (contains) {
                txt.contains(lower) || desc.contains(lower) || id.contains(lower)
            } else {
                txt == lower || desc == lower
            }
        }

        for (node in nodes) {
            val target = findClickableParent(node) ?: node
            if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                Log.d(TAG, "Clicked node matching '$label'")
                return true
            }
        }
        return false
    }

    fun typeText(text: String, targetNode: AccessibilityNodeInfo? = null): Boolean {
        val svc = service() ?: return false
        val root = svc.rootInActiveWindow ?: return false
        val node = targetNode
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: svc.findFirstEditableNode(root)
            ?: return false

        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        Log.d(TAG, "typeText into ${node.className}: ok=$ok")
        return ok
    }

    fun findClickableParent(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var curr = node
        while (curr != null) {
            if (curr.isClickable) return curr
            curr = curr.parent
        }
        return null
    }

    /**
     * Scrolls the current scrollable container forward or backward.
     */
    fun scroll(forward: Boolean = true): Boolean {
        val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        val nodes = findNodes { it.isScrollable }
        for (node in nodes) {
            if (node.performAction(action)) {
                Log.d(TAG, "Scrolled container forward=$forward")
                return true
            }
        }
        return false
    }

    fun pressBack(): Boolean =
        service()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ?: false

    fun pressHome(): Boolean =
        service()?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ?: false

    private fun openWhatsAppDirect(context: Context, message: String) {
        val directUri = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(message)}")
        val directIntent = Intent(Intent.ACTION_VIEW, directUri).apply {
            setPackage(AppLauncher.WHATSAPP_PACKAGES.first())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(directIntent) }
    }

    suspend fun automateWhatsAppSend(
        context: Context,
        recipient: String,
        message: String,
        onStatus: ((String) -> Unit)? = null
    ): Boolean {
        onStatus?.invoke("Opening WhatsApp…")
        val pm = context.packageManager
        val launchIntent = AppLauncher.WHATSAPP_PACKAGES.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }

        if (launchIntent == null) {
            onStatus?.invoke("WhatsApp is not installed on this device.")
            return false
        }

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)

        if (!isAccessibilityEnabled) {
            openWhatsAppDirect(context, message)
            onStatus?.invoke("Opened WhatsApp with your drafted message.")
            return true
        }

        var waited = 0L
        val maxWait = 5000L
        while (waited < maxWait) {
            delay(350L)
            waited += 350L
            val currentPkg = service()?.rootInActiveWindow?.packageName?.toString()
            if (currentPkg?.contains("whatsapp") == true) break
        }

        onStatus?.invoke("Searching for $recipient…")
        delay(400L)

        val searchClicked = clickByText("search", contains = true) ||
            clickByText("Search…", contains = true)

        if (searchClicked) {
            delay(500L)
            typeText(recipient)
            delay(800L)

            val contactClicked = clickByText(recipient, contains = true)
            if (contactClicked) {
                delay(700L)
                onStatus?.invoke("Typing message…")
                typeText(message)
                delay(500L)
                val sent = clickByText("send", contains = true)
                onStatus?.invoke(if (sent) "Message sent to $recipient!" else "Drafted message for $recipient.")
                return true
            }
        }

        openWhatsAppDirect(context, message)
        onStatus?.invoke("Opened chat with message ready to send.")
        return true
    }
}
