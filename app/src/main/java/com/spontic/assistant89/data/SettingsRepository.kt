package com.spontic.assistant89.data

import android.content.Context
import android.content.SharedPreferences
import com.spontic.assistant89.model.AssistantSettings
import com.spontic.assistant89.model.GeminiModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AssistantSettings> = _settings.asStateFlow()

    private fun loadSettings(): AssistantSettings {
        val apiKey = prefs.getString(KEY_API_KEY, "")?.trim().orEmpty()
        val serverUrl = prefs.getString(KEY_SERVER_URL, "")?.trim().orEmpty()
        val modelId = prefs.getString(KEY_MODEL_ID, GeminiModel.GEMINI_3_5.modelId)
        val autoReply = prefs.getBoolean(KEY_AUTO_REPLY_ENABLED, false)
        val systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, DEFAULT_SYSTEM_PROMPT)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_SYSTEM_PROMPT

        return AssistantSettings(
            apiKey = apiKey,
            serverUrl = serverUrl,
            selectedModel = GeminiModel.fromId(modelId),
            autoReplyEnabled = autoReply,
            systemPrompt = systemPrompt
        )
    }

    fun getCurrentSettings(): AssistantSettings = _settings.value

    fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit().putString(KEY_API_KEY, cleaned).apply()
        _settings.value = _settings.value.copy(apiKey = cleaned)
    }

    fun saveServerUrl(serverUrl: String) {
        val cleaned = serverUrl.trim().trimEnd('/')
        prefs.edit().putString(KEY_SERVER_URL, cleaned).apply()
        _settings.value = _settings.value.copy(serverUrl = cleaned)
    }

    fun saveSelectedModel(model: GeminiModel) {
        prefs.edit().putString(KEY_MODEL_ID, model.modelId).apply()
        _settings.value = _settings.value.copy(selectedModel = model)
    }

    fun setAutoReplyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_REPLY_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(autoReplyEnabled = enabled)
    }

    fun saveSystemPrompt(prompt: String) {
        val cleaned = prompt.trim().ifBlank { DEFAULT_SYSTEM_PROMPT }
        prefs.edit().putString(KEY_SYSTEM_PROMPT, cleaned).apply()
        _settings.value = _settings.value.copy(systemPrompt = cleaned)
    }

    fun updateSettings(newSettings: AssistantSettings) {
        val cleanedUrl = newSettings.serverUrl.trim().trimEnd('/')
        val cleanedKey = newSettings.apiKey.trim()
        val cleanedPrompt = newSettings.systemPrompt.trim().ifBlank { DEFAULT_SYSTEM_PROMPT }
        prefs.edit()
            .putString(KEY_API_KEY, cleanedKey)
            .putString(KEY_SERVER_URL, cleanedUrl)
            .putString(KEY_MODEL_ID, newSettings.selectedModel.modelId)
            .putBoolean(KEY_AUTO_REPLY_ENABLED, newSettings.autoReplyEnabled)
            .putString(KEY_SYSTEM_PROMPT, cleanedPrompt)
            .apply()
        _settings.value = newSettings.copy(
            apiKey = cleanedKey,
            serverUrl = cleanedUrl,
            systemPrompt = cleanedPrompt
        )
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        _settings.value = AssistantSettings()
    }

    companion object {
        private const val PREFS_NAME = "assistant89_prefs"
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_SERVER_URL = "render_server_url"
        private const val KEY_MODEL_ID = "gemini_model_id"
        private const val KEY_AUTO_REPLY_ENABLED = "auto_reply_enabled"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val DEFAULT_SYSTEM_PROMPT =
            "You are Assistant 89, a helpful and concise WhatsApp AI assistant. Reply naturally in the same language as the user."
    }
}
