package com.spontic.assistant89.network

import com.spontic.assistant89.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class RenderApiClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(serverUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Render Server URL is empty"))
        }

        runCatching {
            val request = Request.Builder()
                .url("$cleanUrl/health")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}: $bodyString")
                }
                if (bodyString.isBlank()) "OK" else bodyString
            }
        }
    }

    suspend fun sendChat(
        serverUrl: String,
        apiKey: String,
        model: String,
        message: String,
        history: List<ChatMessage>,
        systemPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Render Server URL is not configured"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API Key is not configured"))
        }
        if (message.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Message cannot be empty"))
        }

        runCatching {
            val historyArray = JSONArray().apply {
                history.forEach { item ->
                    put(
                        JSONObject().apply {
                            put("role", item.role)
                            put("text", item.text)
                        }
                    )
                }
            }

            val payload = JSONObject().apply {
                put("api_key", apiKey.trim())
                put("model", model.trim())
                put("message", message)
                put("system_prompt", systemPrompt)
                put("history", historyArray)
            }

            val requestBody = payload.toString().toRequestBody(jsonMediaType)
            val request = Request.Builder()
                .url("$cleanUrl/chat")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errorDetail = try {
                        JSONObject(rawBody).optString("error", rawBody)
                    } catch (_: Exception) {
                        rawBody
                    }
                    throw IllegalStateException("Server error (${response.code}): $errorDetail")
                }

                val json = JSONObject(rawBody)
                val reply = json.optString("reply")
                    .ifBlank { json.optString("response") }
                    .ifBlank { json.optString("text") }
                    .trim()

                if (reply.isBlank()) {
                    throw IllegalStateException("Empty reply received from server")
                }
                reply
            }
        }
    }
}
