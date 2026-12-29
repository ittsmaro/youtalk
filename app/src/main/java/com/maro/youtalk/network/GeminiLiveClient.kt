package com.maro.youtalk.network

import android.util.Base64
import com.maro.youtalk.data.ModelConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

interface LiveSessionListener {
    fun onStateChanged(wsState: String, closeCode: String? = null)
    fun onSetupComplete()
    fun onAiAudioChunk(pcm24kMono: ByteArray)
    fun onTranscript(speaker: String, text: String)
    fun onInterrupted()
    fun onError(message: String)
}

class GeminiLiveClient(
    private val listener: LiveSessionListener
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    @Volatile var isConnected: Boolean = false
        private set

    fun connect(
        apiKey: String,
        voiceName: String,
        systemInstruction: String
    ) {
        disconnect()
        listener.onStateChanged("CONNECTING")
        val url = "${ModelConfig.LIVE_WS_BASE_URL}?key=${apiKey.trim()}"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                listener.onStateChanged("SETUP")
                sendSetupMessage(webSocket, voiceName, systemInstruction)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingJson(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                listener.onStateChanged("CLOSING", code.toString())
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                listener.onStateChanged("CLOSED", code.toString())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                val code = response?.code?.toString()
                listener.onStateChanged("ERROR", code)
                listener.onError(t.message ?: "WebSocket connection failed")
            }
        })
    }

    private fun sendSetupMessage(ws: WebSocket, voiceName: String, systemInstruction: String) {
        val setup = JSONObject().put(
            "setup",
            JSONObject()
                .put("model", "models/${ModelConfig.LIVE_MODEL_ID}")
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", voiceName)
                                )
                            )
                        )
                )
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
        )
        ws.send(setup.toString())
    }

    fun sendSpeakFirstPrompt(text: String) {
        val msg = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", text)))
                    )
                )
                .put("turnComplete", true)
        )
        webSocket?.send(msg.toString())
    }

    fun sendMicPcm16k(pcmBytes: ByteArray) {
        val ws = webSocket ?: return
        if (!isConnected || pcmBytes.isEmpty()) return
        val b64 = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val msg = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", b64)
                )
            )
        )
        ws.send(msg.toString())
    }

    private fun handleIncomingJson(raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        if (obj.has("setupComplete")) {
            listener.onStateChanged("OPEN")
            listener.onSetupComplete()
            return
        }
        val sc = obj.optJSONObject("serverContent") ?: return
        if (sc.optBoolean("interrupted", false)) {
            listener.onInterrupted()
            return
        }
        sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            listener.onTranscript("User", it)
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
            listener.onTranscript("YouTalk", it)
        }
        val modelTurn = sc.optJSONObject("modelTurn") ?: return
        val parts = modelTurn.optJSONArray("parts") ?: return
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            part.optString("text").takeIf { it.isNotBlank() }?.let {
                listener.onTranscript("YouTalk", it)
            }
            val inline = part.optJSONObject("inlineData") ?: continue
            val data = inline.optString("data")
            if (data.isNotBlank()) {
                val decoded = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()
                if (decoded != null && decoded.isNotEmpty()) {
                    listener.onAiAudioChunk(decoded)
                }
            }
        }
    }

    fun disconnect() {
        isConnected = false
        runCatching { webSocket?.close(1000, "Session ended") }
        webSocket = null
    }
}
