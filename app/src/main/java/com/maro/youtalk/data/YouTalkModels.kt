package com.maro.youtalk.data

enum class AppScreen {
    API_SETUP,
    PLACEMENT,
    HOME,
    LIVE_ROOM,
    DEBRIEF,
    SETTINGS
}

enum class SurfaceTheme(val label: String) {
    DARK("Dark"),
    WARM_PAPER("Warm Paper")
}

enum class AccentKey(val displayName: String, val shortLabel: String) {
    YELLOW("Solar Yellow", "Yellow"),
    TEAL("Teal", "Teal"),
    BLUE("Cobalt Blue", "Blue"),
    CORAL("Warm Coral", "Coral")
}

enum class PracticeMode(
    val label: String,
    val description: String,
    val tag: String,
    val defaultTopic: String
) {
    FREE(
        label = "Free Talk",
        description = "Relaxed chat to warm up & break hesitation.",
        tag = "Low latency",
        defaultTopic = "Should remote work replace traditional offices?"
    ),
    DRILL(
        label = "4/3/2 Drill",
        description = "Retell the same story: 4m → 3m → 2m.",
        tag = "Fluency timer",
        defaultTopic = "A small decision that turned out better than expected"
    ),
    DEEP(
        label = "Deep Topic",
        description = "Nuanced debate with thoughtful pushback.",
        tag = "Deep thinking",
        defaultTopic = "Is boredom necessary for original thinking?"
    )
}

enum class ThreadVisualState(val label: String) {
    IDLE("Ready"),
    CONNECTING("Connecting..."),
    STARTING("Starting conversation..."),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking..."),
    RECONNECTING("Reconnecting..."),
    MUTED("Muted · Data paused")
}

enum class AudioRouteMode(val label: String) {
    CALL_SCO("Call / SCO (default)"),
    MEDIA_A2DP("Media / A2DP (headset fallback)")
}

data class VoicePreset(val name: String, val tone: String) {
    val label: String get() = "$name · $tone"
}

val VOICE_PRESETS = listOf(
    VoicePreset("Kore", "Firm"),
    VoicePreset("Puck", "Upbeat"),
    VoicePreset("Zephyr", "Bright"),
    VoicePreset("Aoede", "Breezy"),
    VoicePreset("Charon", "Informative"),
    VoicePreset("Fenrir", "Excitable")
)

val SAMPLE_TOPICS = listOf(
    "Should remote work replace traditional offices?",
    "A book or idea that shifted your perspective",
    "Why modern tech makes us feel rushed",
    "Is boredom necessary for deep thinking?"
)

val HINT_STARTERS = listOf(
    "“One way to look at it is...”",
    "“What stood out to me was...”",
    "“To be fair, there’s another side...”",
    "“If I had to narrow it down...”"
)

data class PlacementStageInfo(
    val pill: String,
    val cue: String,
    val sub: String
)

val PLACEMENT_STAGES = listOf(
    PlacementStageInfo(
        pill = "Stage 1 of 3 · Warm-up",
        cue = "“Walk me through what a relaxing evening looks like for you.”",
        sub = "About 3–4 minutes. Speak naturally — this only sets your starting pace."
    ),
    PlacementStageInfo(
        pill = "Stage 2 of 3 · Share a short opinion",
        cue = "“Tell me about a small decision that turned out better than you expected.”",
        sub = "Focus on telling the story clearly at your own natural pace."
    ),
    PlacementStageInfo(
        pill = "Stage 3 of 3 · Deeper Question",
        cue = "“Some say social media brings us closer; others say lonelier. Where do you stand?”",
        sub = "Defend your point briefly — calibration wraps up right after."
    )
)

data class PlacementProfile(
    val speakingLevel: String,
    val ideasDepth: String,
    val primaryFocus: String,
    val rationale: String = ""
)

data class KeyMoment(
    val originalPhrase: String,
    val naturalPhrasing: String,
    val reason: String
)

data class VocabUpgrade(
    val basicPhrase: String,
    val upgradedPhrase: String
)

data class DebriefResult(
    val keyMoments: List<KeyMoment>,
    val vocabUpgrades: List<VocabUpgrade>,
    val nextSessionPrompt: String,
    val modeLabel: String,
    val durationSec: Int,
    val warmUpOld: String = "“stop thinking”",
    val warmUpNew: String = "“take a step back”"
)

data class EvalAttemptLog(
    val attemptNumber: Int,
    val modelId: String,
    val mode: String,
    val payloadBytes: Int,
    val httpCode: Int?,
    val retryAfterSec: Int?,
    val bodySnippet: String,
    val exceptionType: String?,
    val exceptionMsg: String?,
    val elapsedMs: Long
)

data class EvalFailure(
    val stage: String,
    val httpCode: Int?,
    val readableError: String,
    val modelId: String,
    val redactedKey: String,
    val attempts: List<EvalAttemptLog>,
    val liveModelId: String = ModelConfig.LIVE_MODEL_ID,
    val primaryEvalModelId: String = ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID,
    val fallbackEvalModelId: String = ModelConfig.DEFAULT_FALLBACK_EVAL_MODEL_ID,
    val appVersion: String = "1.0.0",
    val androidSdk: Int = 0
) {
    fun toDiagnosticReport(): String = buildString {
        appendLine("YouTalk Diagnostic Report")
        appendLine("App Version: $appVersion | Android SDK: $androidSdk")
        appendLine("LIVE_MODEL_ID: $liveModelId")
        appendLine("PRIMARY_EVAL_MODEL_ID: $primaryEvalModelId")
        appendLine("FALLBACK_EVAL_MODEL_ID: ${fallbackEvalModelId.ifBlank { "(none)" }}")
        appendLine("Stage: $stage")
        appendLine("HTTP: ${httpCode?.toString() ?: "N/A"}")
        appendLine("Error: $readableError")
        appendLine("Model Used: $modelId")
        appendLine("Key: $redactedKey (redacted)")
        appendLine("--- Attempts ---")
        attempts.forEach { a ->
            appendLine(
                "Attempt #${a.attemptNumber}: model=${a.modelId}, mode=${a.mode}, " +
                    "bytes=${a.payloadBytes}, http=${a.httpCode ?: "N/A"}, " +
                    "retryAfter=${a.retryAfterSec ?: "none"}, elapsed=${a.elapsedMs}ms" +
                    (if (!a.exceptionType.isNullOrBlank()) ", error=${a.exceptionType}: ${a.exceptionMsg}" else "") +
                    (if (a.bodySnippet.isNotBlank()) ", body=${a.bodySnippet.take(180)}" else "")
            )
        }
    }
}

sealed interface DebriefPaneState {
    data class Loading(
        val stageText: String = "Preparing payload",
        val elapsedSec: Int = 0
    ) : DebriefPaneState

    data class Loaded(val result: DebriefResult) : DebriefPaneState
    data class Error(val failure: EvalFailure) : DebriefPaneState
    data object ShortSession : DebriefPaneState
}

data class UserSettings(
    val theme: SurfaceTheme = SurfaceTheme.DARK,
    val accent: AccentKey = AccentKey.YELLOW,
    val aiVoice: String = ModelConfig.DEFAULT_VOICE,
    val showTranscriptByDefault: Boolean = false,
    val routeMode: AudioRouteMode = AudioRouteMode.CALL_SCO,
    val outputGain: Float = ModelConfig.DEFAULT_OUTPUT_GAIN,
    val aecEnabled: Boolean = true,
    val nsEnabled: Boolean = true,
    val agcEnabled: Boolean = false,
    val primaryEvalModelId: String = ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID,
    val fallbackEvalModelId: String = ModelConfig.DEFAULT_FALLBACK_EVAL_MODEL_ID,
    val includeAudioInDebrief: Boolean = false,
    val showLiveDiagnostics: Boolean = false
)

data class LiveDiagnosticsSnapshot(
    val liveModelId: String = ModelConfig.LIVE_MODEL_ID,
    val primaryEvalModelId: String = ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID,
    val fallbackEvalModelId: String = ModelConfig.DEFAULT_FALLBACK_EVAL_MODEL_ID,
    val routeName: String = "SPEAKER",
    val audioMode: Int = 0,
    val isSpeakerphoneOn: Boolean = false,
    val isBluetoothScoOn: Boolean = false,
    val scoState: String = "DISCONNECTED",
    val volumeText: String = "0/0",
    val aecOn: Boolean = true,
    val nsOn: Boolean = true,
    val agcOn: Boolean = false,
    val routeMode: AudioRouteMode = AudioRouteMode.CALL_SCO,
    val outputGain: Float = ModelConfig.DEFAULT_OUTPUT_GAIN,
    val micRms: Float = 0f,
    val micDb: Double = -100.0,
    val aiRms: Float = 0f,
    val aiDb: Double = -100.0,
    val wsState: String = "IDLE",
    val wsCloseCode: String = "-",
    val queueMs: Long = 0L,
    val underrunCount: Int = 0,
    val micFramesSent: Long = 0L,
    val lastEvalHttp: String = "-",
    val lastEvalMs: Long = 0L,
    val lastEvalModel: String = "-",
    val lastEvalAttempts: Int = 0
)

fun redactApiKey(rawKey: String?): String {
    val clean = rawKey?.trim().orEmpty()
    if (clean.isEmpty()) return "(not set)"
    val tail = if (clean.length >= 4) clean.takeLast(4) else clean
    return "••••$tail"
}
