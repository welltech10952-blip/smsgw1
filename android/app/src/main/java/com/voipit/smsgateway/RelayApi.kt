package com.voipit.smsgateway

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class OutboxItem(val id: Int, val to: String, val body: String)

/**
 * Talks to the smsrelay server's api/android endpoints (inbound, outbox,
 * ack). Server URL and auth token come from Config; every call is a plain
 * blocking HTTP request, so callers must run this off the main thread.
 */
class RelayApi(private val serverUrl: String, private val token: String) {

    private fun request(path: String, method: String, body: JSONObject? = null): JSONObject? {
        val url = URL(serverUrl.trimEnd('/') + path)
        val conn = url.openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = method
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000

            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                android.util.Log.w("RelayApi", "$method $path -> HTTP $code: $text")
                return null
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: Exception) {
            android.util.Log.w("RelayApi", "$method $path failed: ${e.message}")
            null
        } finally {
            conn.disconnect()
        }
    }

    fun sendInbound(from: String, body: String): Boolean {
        val payload = JSONObject().put("from", from).put("body", body)
        return request("/api/android/inbound", "POST", payload) != null
    }

    fun fetchOutbox(): List<OutboxItem> {
        val response = request("/api/android/outbox", "GET") ?: return emptyList()
        val arr: JSONArray = response.optJSONArray("messages") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            OutboxItem(o.getInt("id"), o.getString("to"), o.getString("body"))
        }
    }

    fun ack(id: Int, success: Boolean, error: String? = null) {
        val payload = JSONObject().put("id", id).put("success", success)
        if (error != null) payload.put("error", error)
        request("/api/android/ack", "POST", payload)
    }
}
