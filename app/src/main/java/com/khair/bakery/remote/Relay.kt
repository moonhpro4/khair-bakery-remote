package com.khair.bakery.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class RevokedException : Exception("revoked")

/** Talks to the message relay over HTTPS. The phone's own code (m_...) is the bearer token. */
object Relay {
    /** Default service (the Admin Panel can bake in another one when it makes apk_app). */
    const val DEFAULT_API = "https://describe-double-gmt-caps.trycloudflare.com/api/public/anything"
    val API: String get() = Look.cfg.service.ifBlank { DEFAULT_API }
    /** Services used by older versions - shops saved with these move to the new one by themselves. */
    val OLD_APIS = setOf(
        "https://lockable-bridge-api.lovable.app/api/public/anything",
        "https://coordination-heaven-earning-sets.trycloudflare.com/api/public/anything",
    )

    private suspend fun call(api: String, code: String, query: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            val c = URL(api + query).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10000
                c.readTimeout = 15000
                c.setRequestProperty("Authorization", "Bearer $code")
                c.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                if (c.responseCode == 401) throw RevokedException()
                if (c.responseCode !in 200..299) throw IOException("HTTP " + c.responseCode)
                val text = c.inputStream.bufferedReader().use { it.readText() }
                if (text.isBlank()) JSONObject() else JSONObject(text)
            } finally {
                c.disconnect()
            }
        }

    suspend fun fetch(code: String, after: String, api: String = API): JSONObject = call(api, code, "?after=$after", null)

    suspend fun send(code: String, type: String, payload: JSONObject, api: String = API) {
        val body = JSONObject().put("type", type).put("payload", payload).put("request_id", UUID.randomUUID().toString())
        call(api, code, "", body)
    }
}
