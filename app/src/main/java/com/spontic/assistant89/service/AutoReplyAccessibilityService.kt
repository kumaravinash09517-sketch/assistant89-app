package com.spontic.assistant89.service

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.spontic.assistant89.data.ActivityLogManager
import com.spontic.assistant89.data.SettingsRepository
import com.spontic.assistant89.model.LogType
import com.spontic.assistant89.model.PendingReply
import java.util.concurrent.ConcurrentLinkedQueue

class AutoReplyAccessibilityService : AccessibilityService() {

    private lateinit var settingsRepository: SettingsRepository

    override fun onServiceConnected() {
        super.onServiceConnected()
        settingsRepository = SettingsRepository(applicationContext)
        isServiceConnected = true
        ActivityLogManager.log(
            title = "Accessibility Service Connected",
            detail = "Ready to auto-type and send WhatsApp replies.",
            type = LogType.INFO
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val currentPackage = event?.packageName?.toString() ?: return
        if (currentPackage !in SUPPORTED_PACKAGES) return
        if (pendingReplies.isEmpty()) return

        if (!::settingsRepository.isInitialized) {
            settingsRepository = SettingsRepository(applicationContext)
        }
        if (!settingsRepository.getCurrentSettings().autoReplyEnabled) return

        val nextReply = pendingReplies.peek() ?: return
        if (nextReply.packageName != currentPackage) return

        val rootNode = rootInActiveWindow ?: return
        val inputNode = findMessageInputNode(rootNode, currentPackage) ?: return

        val consumedReply = pendingReplies.poll() ?: return
        val textArgs = Bundle().apply {
            putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                consumedReply.replyText
            )
        }

        val textSet = inputNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, textArgs)
        if (!textSet) {
            ActivityLogManager.log(
                title = "Auto-Type Failed",
                detail = "Unable to insert reply text for ${consumedReply.sender}.",
                type = LogType.ERROR
            )
            return
        }

        val sendNode = findSendButtonNode(rootNode, currentPackage)
        if (sendNode != null && sendNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            ActivityLogManager.log(
                title = "Reply Sent to ${consumedReply.sender}",
                detail = consumedReply.replyText,
                type = LogType.REPLY_SENT
            )
        } else {
            ActivityLogManager.log(
                title = "Send Button Not Found",
                detail = "Typed reply for ${consumedReply.sender}, please tap Send manually.",
                type = LogType.ERROR
            )
        }
    }

    override fun onInterrupt() {
        isServiceConnected = false
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
    }

    private fun findMessageInputNode(
        root: AccessibilityNodeInfo,
        packageName: String
    ): AccessibilityNodeInfo? {
        val viewId = "$packageName:id/entry"
        val byId = root.findAccessibilityNodeInfosByViewId(viewId)
        if (!byId.isNullOrEmpty()) {
            return byId.firstOrNull { it.isEditable }
        }
        return findFirstEditableNode(root)
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.className?.toString() == "android.widget.EditText") {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findSendButtonNode(
        root: AccessibilityNodeInfo,
        packageName: String
    ): AccessibilityNodeInfo? {
        val viewId = "$packageName:id/send"
        val byId = root.findAccessibilityNodeInfosByViewId(viewId)
        if (!byId.isNullOrEmpty()) {
            return byId.firstOrNull { it.isClickable }
        }
        return findNodeByContentDescription(root, "Send")
            ?: findNodeByContentDescription(root, "भेजें")
    }

    private fun findNodeByContentDescription(
        node: AccessibilityNodeInfo?,
        description: String
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        val desc = node.contentDescription?.toString()
        if (desc != null && desc.equals(description, ignoreCase = true) && node.isClickable) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByContentDescription(node.getChild(i), description)
            if (found != null) return found
        }
        return null
    }

    companion object {
        private val SUPPORTED_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
        private val pendingReplies = ConcurrentLinkedQueue<PendingReply>()

        @Volatile
        var isServiceConnected: Boolean = false
            private set

        fun enqueueReply(reply: PendingReply) {
            pendingReplies.offer(reply)
        }

        fun clearPendingReplies() {
            pendingReplies.clear()
        }
    }
}
