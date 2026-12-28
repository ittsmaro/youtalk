package com.youtalk.app.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where the voice should come out, decided from the devices that are actually plugged in.
 *
 * Priority is wired/USB, then Bluetooth, then the loudspeaker. The earpiece is never a target:
 * a voice session that quietly lands there is the failure this type exists to prevent.
 */
enum class OutputRoute { WIRED, BLUETOOTH, SPEAKER }

/** Call/SCO keeps the platform echo canceller working; Media/A2DP is the Android 10 escape hatch. */
enum class RouteMode { CALL_SCO, MEDIA_A2DP }

/**
 * The routing decision as data, so it can be tested without an AudioManager.
 *
 * [speakerOn] is only ever true when nothing is plugged in. [startSco] is true only for a
 * Bluetooth headset in Call mode on API 26-30, where the platform needs an explicit SCO start.
 */
data class RoutePlan(
    val route: OutputRoute,
    val speakerOn: Boolean,
    val startSco: Boolean,
    val audioMode: Int
)

object RoutingRules {

    private val WIRED = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_ACCESSORY
    )

    private val BLUETOOTH = buildSet {
        add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }

    fun hasWired(types: Collection<Int>): Boolean = types.any { it in WIRED }

    fun hasBluetooth(types: Collection<Int>): Boolean = types.any { it in BLUETOOTH }

    /**
     * @param outputTypes every connected output device type, in any order.
     * @param mode the user's chosen route mode.
     * @param supportsCommunicationDevice true on API 31+, where the platform picks the device.
     */
    fun decide(
        outputTypes: Collection<Int>,
        mode: RouteMode,
        supportsCommunicationDevice: Boolean
    ): RoutePlan {
        val wired = hasWired(outputTypes)
        val bluetooth = hasBluetooth(outputTypes)
        val route = when {
            wired -> OutputRoute.WIRED
            bluetooth -> OutputRoute.BLUETOOTH
            else -> OutputRoute.SPEAKER
        }
        // A headset of any kind means the loudspeaker stays off. Always.
        val speakerOn = route == OutputRoute.SPEAKER
        val startSco = route == OutputRoute.BLUETOOTH &&
            mode == RouteMode.CALL_SCO &&
            !supportsCommunicationDevice
        val audioMode = when {
            route == OutputRoute.BLUETOOTH && mode == RouteMode.MEDIA_A2DP -> AudioManager.MODE_NORMAL
            mode == RouteMode.MEDIA_A2DP && route == OutputRoute.SPEAKER -> AudioManager.MODE_NORMAL
            else -> AudioManager.MODE_IN_COMMUNICATION
        }
        return RoutePlan(route = route, speakerOn = speakerOn, startSco = startSco, audioMode = audioMode)
    }

    /** The stream the hardware volume keys should drive for this plan. */
    fun volumeStream(plan: RoutePlan, mode: RouteMode): Int =
        if (mode == RouteMode.MEDIA_A2DP) AudioManager.STREAM_MUSIC else AudioManager.STREAM_VOICE_CALL
}

/**
 * Applies [RoutingRules] to the live AudioManager and keeps it applied while devices come and go.
 *
 * On API 31+ the platform owns the choice through [AudioManager.setCommunicationDevice]. Below
 * that, a Bluetooth headset needs an explicit SCO start, which is the step v1.0.5 was missing:
 * it only flipped `isSpeakerphoneOn`, so Android 10 left the audio on the earpiece.
 */
class AudioRouter(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(RouterState())
    val state: StateFlow<RouterState> = _state.asStateFlow()

    private var mode: RouteMode = RouteMode.CALL_SCO
    private var previousMode = AudioManager.MODE_NORMAL
    private var previousSpeakerphone = false
    private var scoStarted = false
    private var registered = false

    private val handler = Handler(Looper.getMainLooper())

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = apply()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = apply()
    }

    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED) return
            val state = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
            _state.value = _state.value.copy(scoState = state, scoOn = audioManager.isBluetoothScoOn)
            // SCO dropped mid-session: fall back to media so the caller is never left in silence.
            if (state == AudioManager.SCO_AUDIO_STATE_DISCONNECTED && scoStarted) {
                scoStarted = false
                mode = RouteMode.MEDIA_A2DP
                apply()
            }
        }
    }

    fun start(routeMode: RouteMode = RouteMode.CALL_SCO) {
        mode = routeMode
        previousMode = audioManager.mode
        @Suppress("DEPRECATION")
        previousSpeakerphone = audioManager.isSpeakerphoneOn
        if (!registered) {
            audioManager.registerAudioDeviceCallback(deviceCallback, handler)
            @Suppress("DEPRECATION")
            runCatching {
                appContext.registerReceiver(
                    scoReceiver,
                    IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
                )
            }
            registered = true
        }
        apply()
    }

    fun setMode(routeMode: RouteMode) {
        mode = routeMode
        apply()
    }

    val routeMode: RouteMode get() = mode

    private fun outputTypes(): List<Int> =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }

    private fun apply() {
        val supportsComm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val plan = RoutingRules.decide(outputTypes(), mode, supportsComm)
        runCatching { audioManager.mode = plan.audioMode }

        if (supportsComm) {
            val wanted = when (plan.route) {
                OutputRoute.WIRED -> setOf(
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET
                )
                OutputRoute.BLUETOOTH -> setOf(
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLE_HEADSET
                )
                OutputRoute.SPEAKER -> setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            }
            val target = audioManager.availableCommunicationDevices.firstOrNull { it.type in wanted }
            runCatching { target?.let { audioManager.setCommunicationDevice(it) } }
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isSpeakerphoneOn = plan.speakerOn }
            if (plan.startSco && !scoStarted) {
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    scoStarted = true
                }
            } else if (!plan.startSco && scoStarted) {
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                    scoStarted = false
                }
            }
        }

        _state.value = RouterState(
            route = plan.route,
            mode = mode,
            audioMode = audioManager.mode,
            speakerOn = audioManager.isSpeakerphoneOn,
            scoOn = audioManager.isBluetoothScoOn,
            scoState = _state.value.scoState,
            volume = audioManager.getStreamVolume(RoutingRules.volumeStream(plan, mode)),
            volumeMax = audioManager.getStreamMaxVolume(RoutingRules.volumeStream(plan, mode)),
            stream = RoutingRules.volumeStream(plan, mode)
        )
    }

    /** Re-reads the live values for the diagnostics overlay. */
    fun refresh() = apply()

    fun stop() {
        if (scoStarted) {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
            }
            scoStarted = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        @Suppress("DEPRECATION")
        runCatching { audioManager.isSpeakerphoneOn = previousSpeakerphone }
        runCatching { audioManager.mode = previousMode }
        if (registered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
            runCatching { appContext.unregisterReceiver(scoReceiver) }
            registered = false
        }
    }
}

/** Everything the diagnostics overlay prints about the route. */
data class RouterState(
    val route: OutputRoute = OutputRoute.SPEAKER,
    val mode: RouteMode = RouteMode.CALL_SCO,
    val audioMode: Int = AudioManager.MODE_NORMAL,
    val speakerOn: Boolean = false,
    val scoOn: Boolean = false,
    val scoState: Int = AudioManager.SCO_AUDIO_STATE_DISCONNECTED,
    val volume: Int = 0,
    val volumeMax: Int = 0,
    val stream: Int = AudioManager.STREAM_VOICE_CALL
)
