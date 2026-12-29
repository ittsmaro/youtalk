package com.maro.youtalk.audio

import com.maro.youtalk.data.AudioRouteMode

enum class ConnectedRoute {
    WIRED_OR_USB,
    BLUETOOTH,
    SPEAKER
}

data class RoutingDecision(
    val route: ConnectedRoute,
    val shouldEnableSpeakerphone: Boolean,
    val shouldStartSco: Boolean,
    val label: String
)

object AudioRoutePriority {
    /**
     * Strict priority: Wired/USB > Bluetooth > Built-in loudspeaker.
     * NEVER enable speakerphone when a wired or Bluetooth headset is connected.
     */
    fun decide(
        hasWiredOrUsb: Boolean,
        hasBluetooth: Boolean,
        routeMode: AudioRouteMode,
        scoTimedOutOrFailed: Boolean = false
    ): RoutingDecision {
        return when {
            hasWiredOrUsb -> RoutingDecision(
                route = ConnectedRoute.WIRED_OR_USB,
                shouldEnableSpeakerphone = false,
                shouldStartSco = false,
                label = "WIRED"
            )
            hasBluetooth -> {
                val useSco = routeMode == AudioRouteMode.CALL_SCO && !scoTimedOutOrFailed
                RoutingDecision(
                    route = ConnectedRoute.BLUETOOTH,
                    shouldEnableSpeakerphone = false,
                    shouldStartSco = useSco,
                    label = if (useSco) "BT_SCO" else "BT_A2DP"
                )
            }
            else -> RoutingDecision(
                route = ConnectedRoute.SPEAKER,
                shouldEnableSpeakerphone = true,
                shouldStartSco = false,
                label = "SPEAKER"
            )
        }
    }
}
