package com.spontic.assistant89.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spontic.assistant89.data.ActivityLogManager
import com.spontic.assistant89.data.ConversationManager
import com.spontic.assistant89.data.SettingsRepository
import com.spontic.assistant89.model.LogType
import com.spontic.assistant89.model.PendingReply
import com.spontic.assistant89.network.RenderApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class WhatsAppNotificationListener : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val apiClient = RenderApiClient()
    private lateinit var settingsRepository: SettingsRepository

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        ActivityLogManager.log(
            title = "Notification Listener Connected",
            detail = "Listening for WhatsApp and WhatsApp Business messages.",
            type = LogType.INFO
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val packageName = sbn.packageName ?: return

        if (packageName !in SUPPORTED_PACKAGES) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val settings = settingsRepository.getCurrentSettings()
        if (!settings.autoReplyEnabled || !settings.isConfigured) return

        val extras = notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawText = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (sender.isBlank() || rawText.isBlank()) return
        if (sender.equals("WhatsApp", ignoreCase = true) || sender.equals("WhatsApp Business", ignoreCase = true)) {
            return
        }

        val chatKey = ConversationManager.normalizeKey(sender, packageName)
        if (ConversationManager.isDuplicateOrEcho(chatKey, rawText)) return
        if (!ConversationManager.tryAcquireProcessing(chatKey)) return

        ActivityLogManager.log(
            title = "Incoming from $sender",
            detail = rawText,
            type = LogType.INCOMING
        )

        serviceScope.launch {
            try {
                val history = ConversationManager.getHistory(chatKey)
                val result = apiClient.sendChat(
                    serverUrl = settings.serverUrl,
                    apiKey = settings.apiKey,
                    model = settings.selectedModel.modelId,
                    message = rawText,
                    history = history,
                    systemPrompt = settings.systemPrompt
                )

                result.onSuccess { reply ->
                    ConversationManager.appendUserMessage(chatKey, rawText)
                    ConversationManager.appendAssistantMessage(chatKey, reply)
                    ConversationManager.markReplySent(chatKey, reply)

                    AutoReplyAccessibilityService.enqueueReply(
                        PendingReply(
                            sender = sender,
                            packageName = packageName,
                            replyText = reply
                        )
                    )

                    try {
                        notification.contentIntent?.send()
                    } catch (e: Exception) {
                        ActivityLogManager.log(
                            title = "Chat Open Warning",
                            detail = "Could not open chat automatically: ${e.message}",
                            type = LogType.ERROR
                        )
                    }
                }.onFailure { error ->
                    ActivityLogManager.log(
                        title = "AI Reply Failed",
                        detail = error.message ?: "Unknown error",
                        type = LogType.ERROR
                    )
                }
            } finally {
                ConversationManager.releaseProcessing(chatKey)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private val SUPPORTED_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b"
        )
    }
}
