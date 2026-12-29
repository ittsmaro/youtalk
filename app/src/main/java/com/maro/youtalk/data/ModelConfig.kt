package com.maro.youtalk.data

/**
 * Single source of truth for literal Gemini model IDs.
 * Never silently rewrite or swap LIVE_MODEL_ID.
 */
object ModelConfig {
    const val LIVE_MODEL_ID: String = "gemini-4-live"
    const val DEFAULT_PRIMARY_EVAL_MODEL_ID: String = "gemini-3.8-flash"
    const val DEFAULT_FALLBACK_EVAL_MODEL_ID: String = ""

    const val AI_STUDIO_KEY_URL: String = "https://aistudio.google.com/apikey"
    const val LIVE_WS_BASE_URL: String =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    const val REST_BASE_URL: String = "https://generativelanguage.googleapis.com/v1beta"

    const val DEFAULT_VOICE: String = "Kore"
    const val DEFAULT_OUTPUT_GAIN: Float = 1.25f

    const val TIMEOUT_TRANSCRIPT_ONLY_SEC: Long = 30L
    const val TIMEOUT_AUDIO_TRANSCRIPT_SEC: Long = 45L
}
