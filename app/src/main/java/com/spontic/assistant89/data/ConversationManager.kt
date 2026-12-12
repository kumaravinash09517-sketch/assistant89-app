package com.spontic.assistant89.data

import com.spontic.assistant89.model.ChatMessage
import java.util.concurrent.ConcurrentHashMap

object ConversationManager {

    private const val MAX_HISTORY_PER_CHAT = 20
    private const val DUPLICATE_WINDOW_MS = 6_000L
    private const val ECHO_WINDOW_MS = 20_000L

    private data class MessageStamp(
        val normalizedText: String,
        val timestamp: Long
    )

    private val histories = ConcurrentHashMap<String, MutableList<ChatMessage>>()
    private val lastIncoming = ConcurrentHashMap<String, MessageStamp>()
    private val lastSentReply = ConcurrentHashMap<String, MessageStamp>()
    private val processingChats = ConcurrentHashMap.newKeySet<String>()

    fun normalizeKey(sender: String, packageName: String): String {
        return "${packageName.trim()}::${sender.trim().lowercase()}"
    }

    fun getHistory(chatKey: String): List<ChatMessage> {
        val list = histories[chatKey] ?: return emptyList()
        synchronized(list) {
            return list.toList()
        }
    }

    fun appendUserMessage(chatKey: String, text: String) {
        appendMessage(chatKey, ChatMessage(role = "user", text = text.trim()))
    }

    fun appendAssistantMessage(chatKey: String, text: String) {
        appendMessage(chatKey, ChatMessage(role = "assistant", text = text.trim()))
    }

    private fun appendMessage(chatKey: String, message: ChatMessage) {
        val list = histories.getOrPut(chatKey) { mutableListOf() }
        synchronized(list) {
            list.add(message)
            while (list.size > MAX_HISTORY_PER_CHAT) {
                list.removeAt(0)
            }
        }
    }

    fun isDuplicateOrEcho(chatKey: String, incomingText: String): Boolean {
        val normalized = incomingText.trim().lowercase()
        if (normalized.isBlank()) return true

        val now = System.currentTimeMillis()

        val sent = lastSentReply[chatKey]
        if (sent != null && sent.normalizedText == normalized && (now - sent.timestamp) < ECHO_WINDOW_MS) {
            return true
        }

        val previous = lastIncoming[chatKey]
        if (previous != null && previous.normalizedText == normalized && (now - previous.timestamp) < DUPLICATE_WINDOW_MS) {
            return true
        }

        lastIncoming[chatKey] = MessageStamp(normalized, now)
        return false
    }

    fun markReplySent(chatKey: String, replyText: String) {
        val normalized = replyText.trim().lowercase()
        if (normalized.isNotBlank()) {
            lastSentReply[chatKey] = MessageStamp(normalized, System.currentTimeMillis())
        }
    }

    fun tryAcquireProcessing(chatKey: String): Boolean {
        return processingChats.add(chatKey)
    }

    fun releaseProcessing(chatKey: String) {
        processingChats.remove(chatKey)
    }

    fun clearHistory(chatKey: String) {
        histories.remove(chatKey)
        lastIncoming.remove(chatKey)
        lastSentReply.remove(chatKey)
        processingChats.remove(chatKey)
    }

    fun clearAll() {
        histories.clear()
        lastIncoming.clear()
        lastSentReply.clear()
        processingChats.clear()
    }
}
