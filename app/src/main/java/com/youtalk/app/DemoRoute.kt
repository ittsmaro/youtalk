package com.youtalk.app

/**
 * Debug-only navigation shortcut for automated screenshots. Nothing in release builds ever sets
 * these values, and the app behaves exactly as before when they are null.
 */
object DemoRoute {
    var screen: String? = null
    var caption: String? = null
    var theme: String? = null
    var accent: String? = null
    var debrief: String? = null
}
