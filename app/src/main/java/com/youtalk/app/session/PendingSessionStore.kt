package com.youtalk.app.session

import java.io.File

data class PendingSession(
    val mode: String,
    val topic: String,
    val durationSeconds: Int,
    val audioFile: File?,
    val transcript: String
)

/** Hand-off slot between the Live Room and the Debrief screen. */
object PendingSessionStore {
    @Volatile
    var pending: PendingSession? = null

    fun take(): PendingSession? {
        val value = pending
        pending = null
        return value
    }
}
