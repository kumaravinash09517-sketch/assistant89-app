package com.spontic.assistant89.model

enum class GeminiModel(val modelId: String, val displayName: String) {
    GEMINI_3_1("gemini-3.1", "Gemini 3.1"),
    GEMINI_3_5("gemini-3.5", "Gemini 3.5"),
    GEMINI_3_6("gemini-3.6", "Gemini 3.6");

    companion object {
        fun fromId(id: String?): GeminiModel {
            return entries.firstOrNull { it.modelId == id } ?: GEMINI_3_5
        }
    }
}

enum class LogType {
    INFO,
    INCOMING,
    REPLY_SENT,
    ERROR,
    VOICE
}

data class ChatMessage(
    val role: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ActivityLogEntry(
    val id: String,
    val timestamp: Long = System.currentTimeMillis(),
    val title: String,
    val detail: String,
    val type: LogType = LogType.INFO
)

data class PermissionStatus(
    val notificationListenerEnabled: Boolean = false,
    val accessibilityServiceEnabled: Boolean = false,
    val recordAudioGranted: Boolean = false,
    val postNotificationsGranted: Boolean = false
) {
    val allCorePermissionsReady: Boolean
        get() = notificationListenerEnabled && accessibilityServiceEnabled
}

data class AssistantSettings(
    val apiKey: String = "",
    val serverUrl: String = "",
    val selectedModel: GeminiModel = GeminiModel.GEMINI_3_5,
    val autoReplyEnabled: Boolean = false,
    val systemPrompt: String = "You are Assistant 89, a helpful and concise WhatsApp AI assistant. Reply naturally in the same language as the user."
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() && serverUrl.isNotBlank()
}

data class PendingReply(
    val sender: String,
    val packageName: String,
    val replyText: String,
    val timestamp: Long = System.currentTimeMillis()
)
