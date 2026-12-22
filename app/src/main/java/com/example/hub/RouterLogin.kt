// Adapted from Buddy Android OpenRouterAuth.java (Apache-2.0).
// Omni uses a single ephemeral loopback listener and encrypted storage.
package com.example.hub

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import com.example.data.local.DataStoreManager
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

object RouterLogin {
    private fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes,
        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    private fun random(n: Int) = encode(ByteArray(n).also { SecureRandom().nextBytes(it) })

    suspend fun start(context: Context) = withContext(Dispatchers.IO) {
        val verifier = random(32)
        val state = random(18)
        val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val code = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 500
            val host = "localhost:" + server.localPort
            val link = Uri.parse("https://openrouter.ai/auth").buildUpon()
                .appendQueryParameter("callback_url", "http://$host/omni-return?state=$state")
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("key_label", "Omni").build()
            withContext(Dispatchers.Main) {
                context.startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            val deadline = SystemClock.elapsedRealtime() + 300000L
            var result = ""
            while (result.isEmpty() && SystemClock.elapsedRealtime() < deadline) {
                ensureActive()
                try {
                    server.accept().use connection@{ peer ->
                        peer.soTimeout = 1500
                        val input = peer.getInputStream().buffered()
                        val line = StringBuilder()
                        while (line.length < 4096 && SystemClock.elapsedRealtime() < deadline) {
                            ensureActive()
                            val c = input.read()
                            if (c < 0 || c == 10) break
                            if (c != 13) line.append(c.toChar())
                        }
                        val path = line.toString().substringBefore(" HTTP/").removePrefix("GET ")
                        if (!line.startsWith("GET /omni-return?")) return@connection
                        val uri = Uri.parse("http://$host$path")
                        if (uri.getQueryParameter("state") != state) return@connection
                        result = uri.getQueryParameter("code").orEmpty()
                        val notice = if (result.isEmpty()) "Вход отменён." else "Вернитесь в Omni для проверки подключения."
                        val response = "HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n$notice"
                        peer.getOutputStream().write(response.toByteArray())
                        if (result.isEmpty()) throw IllegalStateException("Отменено")
                    }
                } catch (_: SocketTimeoutException) { continue }
            }
            result.ifEmpty { error("Истекло время входа") }
        }
        ensureActive()
        val body = JSONObject().put("code", code).put("code_verifier", verifier)
            .put("code_challenge_method", "S256").toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("https://openrouter.ai/api/v1/auth/keys").post(body).build()
        val key = OkHttpClient.Builder().followRedirects(false).callTimeout(25, TimeUnit.SECONDS)
            .build().newCall(request).execute().use {
                check(it.isSuccessful)
                JSONObject(it.body?.string().orEmpty()).getString("key").also { k -> require(k.isNotBlank()) }
            }
        ensureActive()
        DataStoreManager(context).useAccount(key)
    }
}
