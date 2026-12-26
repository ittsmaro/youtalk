package com.youtalk.app.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Wire DTOs for the Gemini Live API (`BidiGenerateContent`) WebSocket.
 * Field names follow the official WebSockets reference (camelCase JSON).
 * Keep every protocol detail inside this file and GeminiConfig.
 */
@Serializable
data class ClientMessage(
    val setup: SetupMessage? = null,
    val clientContent: ClientContent? = null,
    val realtimeInput: RealtimeInput? = null
)

@Serializable
data class SetupMessage(
    val model: String,
    val generationConfig: LiveGenerationConfig? = null,
    val systemInstruction: Content? = null,
    val sessionResumption: SessionResumptionConfig? = null,
    val contextWindowCompression: ContextWindowCompressionConfig? = null,
    val inputAudioTranscription: AudioTranscriptionConfig? = null,
    val outputAudioTranscription: AudioTranscriptionConfig? = null
)

@Serializable
data class LiveGenerationConfig(
    // No default: with encodeDefaults=false a defaulted list is omitted from the wire payload.
    val responseModalities: List<String>,
    val speechConfig: SpeechConfig? = null,
    val thinkingConfig: ThinkingConfig? = null
)

@Serializable
data class SpeechConfig(
    val voiceConfig: VoiceConfig? = null,
    val languageCode: String? = null
)

@Serializable
data class VoiceConfig(
    val prebuiltVoiceConfig: PrebuiltVoiceConfig? = null
)

@Serializable
data class PrebuiltVoiceConfig(
    val voiceName: String
)

@Serializable
data class ThinkingConfig(
    val thinkingLevel: String? = null,
    val includeThoughts: Boolean? = null
)

@Serializable
data class SessionResumptionConfig(
    val handle: String? = null
)

@Serializable
data class ContextWindowCompressionConfig(
    val slidingWindow: SlidingWindow? = null,
    val triggerTokens: String? = null
)

@Serializable
data class SlidingWindow(
    val targetTokens: String? = null
)

@Serializable
data class AudioTranscriptionConfig(
    val customVocabulary: List<String>? = null
)

@Serializable
data class Content(
    val role: String? = null,
    val parts: List<Part> = emptyList()
)

@Serializable
data class Part(
    val text: String? = null,
    val inlineData: Blob? = null
)

@Serializable
data class Blob(
    val mimeType: String? = null,
    val data: String = ""
)

@Serializable
data class ClientContent(
    val turns: List<Content>,
    val turnComplete: Boolean = false
)

@Serializable
data class RealtimeInput(
    val audio: Blob? = null,
    val audioStreamEnd: Boolean? = null
)

// ---------------- server -> client ----------------

@Serializable
data class ServerMessage(
    val setupComplete: SetupComplete? = null,
    val serverContent: ServerContent? = null,
    val goAway: GoAway? = null,
    val sessionResumptionUpdate: SessionResumptionUpdate? = null
)

@Serializable
data class SetupComplete(
    val sessionId: String? = null
)

@Serializable
data class ServerContent(
    val modelTurn: Content? = null,
    val generationComplete: Boolean? = null,
    val turnComplete: Boolean? = null,
    val interrupted: Boolean? = null,
    val inputTranscription: Transcription? = null,
    val outputTranscription: Transcription? = null,
    val interactionStatus: String? = null,
    val waitingForInput: Boolean? = null
)

@Serializable
data class Transcription(
    val text: String? = null
)

@Serializable
data class GoAway(
    val timeLeft: String? = null
)

@Serializable
data class SessionResumptionUpdate(
    val newHandle: String? = null,
    val resumable: Boolean? = null
)

object LiveProtocolJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = false
        explicitNulls = false
    }

    fun setupMessage(
        modelResource: String,
        systemPrompt: String,
        voice: String,
        languageCode: String?,
        thinkingLevel: String?,
        resumptionHandle: String?,
        enableTranscriptions: Boolean
    ): ClientMessage = ClientMessage(
        setup = SetupMessage(
            model = modelResource,
            generationConfig = LiveGenerationConfig(
                responseModalities = listOf("AUDIO"),
                speechConfig = SpeechConfig(
                    voiceConfig = VoiceConfig(PrebuiltVoiceConfig(voiceName = voice)),
                    languageCode = languageCode
                ),
                thinkingConfig = thinkingLevel?.let { ThinkingConfig(thinkingLevel = it) }
            ),
            systemInstruction = Content(parts = listOf(Part(text = systemPrompt))),
            sessionResumption = SessionResumptionConfig(handle = resumptionHandle),
            contextWindowCompression = ContextWindowCompressionConfig(
                slidingWindow = SlidingWindow(targetTokens = "20000")
            ),
            inputAudioTranscription = if (enableTranscriptions) AudioTranscriptionConfig() else null,
            outputAudioTranscription = if (enableTranscriptions) AudioTranscriptionConfig() else null
        )
    )
}
