package com.youtalk.app.core.session

/** Pure session rules shared by Placement and Debrief (unit-tested off-device). */
object SessionRules {

    const val MIN_DEBRIEF_SECONDS = 5

    /** A session with no speech and no transcript cannot be debriefed. */
    fun isTooShort(durationSeconds: Int, transcript: String): Boolean =
        durationSeconds < MIN_DEBRIEF_SECONDS && transcript.isBlank()

    /**
     * The opening turn may only be sent once the session is actually live (i.e. after
     * `setupComplete`), and only once per connection.
     */
    fun shouldSendOpening(stage: com.youtalk.app.network.LiveStage, alreadySent: Boolean): Boolean =
        stage == com.youtalk.app.network.LiveStage.LIVE && !alreadySent

    /**
     * A session with nothing worth reviewing: under five seconds, or no transcript and no
     * recorded audio at all. Such a session skips the network call entirely.
     */
    fun isTooShortToDebrief(elapsedSeconds: Long, transcriptChars: Int, hasAudio: Boolean): Boolean =
        elapsedSeconds < 5L || (transcriptChars == 0 && !hasAudio)

    /** Evaluation calls are bounded so the UI can never wait forever. */
    const val EVAL_TIMEOUT_MS = 20_000L

    /** Audio finalisation is bounded so a stuck MediaCodec cannot block the report. */
    const val RECORDER_TIMEOUT_MS = 3_000L
}
