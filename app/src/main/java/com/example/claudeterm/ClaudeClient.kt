package com.example.claudeterm

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * عميل بسيط لنداء Anthropic Messages API.
 * يرسل سجل المحادثة كاملاً مع كل طلب (النموذج عديم الحالة بين الطلبات).
 */
class ClaudeClient(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val ENDPOINT = "https://api.anthropic.com/v1/messages"
        // عدّل اسم النموذج هنا إذا تغيّر لديك
        private const val MODEL = "claude-sonnet-4-5-20250929"
    }

    /**
     * messages: قائمة من Pair(role, content) حيث role هو "user" أو "assistant"
     * systemPrompt: تعليمات النظام التي تحدد سلوك الوكيل
     */
    @Throws(IOException::class)
    fun sendMessage(systemPrompt: String, messages: List<Pair<String, String>>): String {
        val messagesArray = JSONArray()
        for ((role, content) in messages) {
            val msgObj = JSONObject()
            msgObj.put("role", role)
            msgObj.put("content", content)
            messagesArray.put(msgObj)
        }

        val body = JSONObject().apply {
            put("model", MODEL)
            put("max_tokens", 1024)
            put("system", systemPrompt)
            put("messages", messagesArray)
        }

        val request = Request.Builder()
            .url(ENDPOINT)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("content-type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                throw IOException("خطأ من الخادم (${response.code}): $responseBody")
            }

            val json = JSONObject(responseBody)
            val contentArray = json.optJSONArray("content") ?: JSONArray()
            val sb = StringBuilder()
            for (i in 0 until contentArray.length()) {
                val block = contentArray.getJSONObject(i)
                if (block.optString("type") == "text") {
                    sb.append(block.optString("text"))
                }
            }
            return sb.toString()
        }
    }
}
