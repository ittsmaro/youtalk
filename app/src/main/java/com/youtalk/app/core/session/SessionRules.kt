package com.youtalk.app.core.session

/** Pure session rules shared by Placement and Debrief (unit-tested off-device). */
object SessionRules {

    const val MIN_DEBRIEF_SECONDS = 5

    /** A session with no speech and no transcript cannot be debriefed. */
    fun isTooShort(durationSeconds: Int, transcript: String): Boolean =
        durationSeconds < MIN_DEBRIEF_SECONDS && transcript.isBlank()

    /** Evaluation calls are bounded so the UI can never wait forever. */
    const val EVAL_TIMEOUT_MS = 30_000L

    /** Audio finalisation is bounded so a stuck MediaCodec cannot block the report. */
    const val RECORDER_TIMEOUT_MS = 3_000L
}
