package com.youtalk.app.session

/** Carries the Home screen's mode + topic into the Live Room. */
object SessionDraft {
    @Volatile
    var mode: String = "FREE_TALK"

    @Volatile
    var topic: String = ""
}
