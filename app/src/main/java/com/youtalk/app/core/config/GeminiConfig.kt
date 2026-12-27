package com.youtalk.app.core.config

/**
 * Every Gemini endpoint, model id, wire constant and audio parameter lives here so that a
 * Google-side change is a one-file edit. Values verified against the official Gemini API
 * documentation (Live API WebSockets reference, capabilities guide, models and rate-limit pages).
 */
object GeminiConfig {

    /** Raw BidiGenerateContent WebSocket endpoint (v1beta). The API key is appended as `?key=`. */
    const val WS_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val REST_BASE = "https://generativelanguage.googleapis.com/v1beta"

    /** Live voice model used for every spoken session. */
    const val LIVE_MODEL_ID = "gemini-4-live"

    /** Stable multimodal Flash model used for Placement scoring and Debrief reports. */
    const val EVAL_MODEL_ID = "gemini-3.8-flash"

    /** Official AI Studio key page, opened in the device browser. */
    const val AI_STUDIO_URL = "https://aistudio.google.com/apikey"

    /** Model list used for the lightweight key validation ping. */
    const val MODELS_PATH = "/models"

    /** Voices endpoint of the extended voice library. */
    const val VOICES_PATH = "/voices?pageSize=100&filter=type%3Dprebuilt"

    // Audio format: 16-bit PCM little-endian, mono.
    const val INPUT_SAMPLE_RATE = 16_000
    const val OUTPUT_SAMPLE_RATE = 24_000
    const val INPUT_MIME = "audio/pcm;rate=16000"
    const val OUTPUT_MIME = "audio/pcm;rate=24000"

    /** 40 ms of 16 kHz mono PCM16 = 1280 bytes per frame. */
    const val INPUT_CHUNK_BYTES = INPUT_SAMPLE_RATE / 1000 * 40 * 2

    // Session behaviour.
    const val CONNECTION_LIFETIME_SECONDS = 60 * 60
    const val INACTIVITY_TIMEOUT_SECONDS = 120
    /** Handshake + setupComplete watchdog. The UI never sits on "Connecting" longer than this. */
    const val CONNECT_TIMEOUT_SECONDS = 12

    const val RECONNECT_MAX_ATTEMPTS = 3
    const val RECONNECT_BASE_DELAY_MS = 1_000L

    // Temp compressed mic recording (MediaCodec AAC inside MediaMuxer).
    const val RECORDING_MAX_BYTES = 10 * 1024 * 1024
    const val RECORDING_BITRATE = 28_000
    const val RECORDING_MIME = "audio/mp4a-latm"
    const val RECORDING_FILE_MIME = "audio/mp4"

    // Placement stage lengths in milliseconds (3–4 minutes total).
    const val PLACEMENT_STAGE_ONE_MS = 60_000L
    const val PLACEMENT_STAGE_TWO_MS = 90_000L
    const val PLACEMENT_STAGE_THREE_MS = 75_000L

    /** 4-3-2 drill rounds. */
    val DRILL_ROUND_MS = listOf(240_000L, 180_000L, 120_000L)

    const val DEFAULT_VOICE = "Zephyr"
    const val DEFAULT_LANGUAGE_CODE = "en-US"

    /**
     * The 30 curated prebuilt studio voices documented for the Gemini API speech pages.
     * Gemini 4 Live also exposes a much larger extended library through [VOICES_PATH];
     * Settings lets the user type any additional voice name.
     */
    val PREBUILT_VOICES: List<Pair<String, String>> = listOf(
        "Kore" to "Firm",
        "Puck" to "Upbeat",
        "Zephyr" to "Bright",
        "Charon" to "Informative",
        "Fenrir" to "Excitable",
        "Aoede" to "Breezy",
        "Leda" to "Youthful",
        "Orus" to "Firm"
    )

    fun wsUrl(apiKey: String): String = "$WS_ENDPOINT?key=$apiKey"

    fun modelResource(modelId: String): String =
        if (modelId.startsWith("models/")) modelId else "models/$modelId"
}
