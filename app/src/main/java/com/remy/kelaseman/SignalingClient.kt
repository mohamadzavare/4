package com.remy.kelaseman

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * کلاینت سیگنالینگ کلاسِ من — WebSocket با OkHttp، پیام‌های JSON.
 * همه‌ی فراخوانی‌های listener روی نخ اصلی (Main) انجام می‌شود تا
 * به‌روزرسانی stateهای Compose امن باشد.
 */
class SignalingClient(
    serverUrl: String,
    private val listener: Listener,
) {
    interface Listener {
        fun onOpen()
        fun onMessage(msg: Incoming)
        fun onClosed()
        fun onFailure(message: String)
    }

    companion object {
        /** https→wss و http→ws، همان هاست، مسیر ریشه — مثل وب‌کلاینت. */
        fun wsUrlFrom(serverUrl: String): String {
            val u = serverUrl.trim().trimEnd('/')
            return when {
                u.startsWith("https://") -> "wss://" + u.removePrefix("https://")
                u.startsWith("http://") -> "ws://" + u.removePrefix("http://")
                u.startsWith("wss://") || u.startsWith("ws://") -> u
                else -> "ws://$u"
            }
        }
    }

    private val wsUrl = wsUrlFrom(serverUrl)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // WebSocket باز می‌ماند؛ تایم‌اوت خواندن ندارد
        .pingInterval(25, TimeUnit.SECONDS) // نگه‌داشتن اتصال (سرور هر ۳۰ ثانیه ping می‌زند)
        .build()
    private var ws: WebSocket? = null
    private var closed = false

    fun connect() {
        val request = Request.Builder().url(wsUrl).build()
        ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                mainHandler.post { listener.onOpen() }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = try {
                    SignalingMessages.parse(text)
                } catch (e: Exception) {
                    null
                } ?: return
                mainHandler.post { listener.onMessage(msg) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                mainHandler.post { listener.onClosed() }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                mainHandler.post { listener.onFailure(t.message ?: "اتصال برقرار نشد") }
            }
        })
    }

    fun send(obj: JSONObject) {
        ws?.send(obj.toString())
    }

    fun close() {
        if (closed) return
        closed = true
        try {
            ws?.close(1000, "leave")
        } catch (e: Exception) {
            // نادیده
        }
        ws = null
        client.dispatcher.executorService.shutdown()
    }
}
