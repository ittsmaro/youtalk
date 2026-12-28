package com.youtalk.app

import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.youtalk.app.audio.OutputRoute
import com.youtalk.app.audio.RouteMode
import com.youtalk.app.audio.RoutingRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The routing decision is pure, so the three failures that matter can be pinned here:
 * a headset always beats the loudspeaker, Bluetooth gets an explicit SCO start on API 26-30,
 * and the loudspeaker is only ever chosen when nothing is plugged in.
 */
class AudioRoutingTest {

    private val speaker = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    private val earpiece = AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
    private val wired = AudioDeviceInfo.TYPE_WIRED_HEADPHONES
    private val wiredHeadset = AudioDeviceInfo.TYPE_WIRED_HEADSET
    private val usb = AudioDeviceInfo.TYPE_USB_HEADSET
    private val btSco = AudioDeviceInfo.TYPE_BLUETOOTH_SCO
    private val btA2dp = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP

    @Test
    fun wiredBeatsBluetoothAndSpeaker() {
        val plan = RoutingRules.decide(
            listOf(speaker, earpiece, btA2dp, wired),
            RouteMode.CALL_SCO,
            supportsCommunicationDevice = false
        )
        assertEquals(OutputRoute.WIRED, plan.route)
        assertFalse("a plugged-in headset must never leave the loudspeaker on", plan.speakerOn)
        assertFalse(plan.startSco)
    }

    @Test
    fun bluetoothWinsOverSpeakerAndStartsScoBelowApi31() {
        val plan = RoutingRules.decide(
            listOf(speaker, earpiece, btA2dp),
            RouteMode.CALL_SCO,
            supportsCommunicationDevice = false
        )
        assertEquals(OutputRoute.BLUETOOTH, plan.route)
        assertFalse(plan.speakerOn)
        assertTrue("API 26-30 needs an explicit SCO start for a Bluetooth headset", plan.startSco)
        assertEquals(AudioManager.MODE_IN_COMMUNICATION, plan.audioMode)
    }

    @Test
    fun bluetoothOnApi31LetsThePlatformPickTheDevice() {
        val plan = RoutingRules.decide(
            listOf(speaker, btSco),
            RouteMode.CALL_SCO,
            supportsCommunicationDevice = true
        )
        assertEquals(OutputRoute.BLUETOOTH, plan.route)
        assertFalse(plan.speakerOn)
        assertFalse("API 31+ uses setCommunicationDevice, not SCO", plan.startSco)
    }

    @Test
    fun mediaModeKeepsNormalModeForA2dpFallback() {
        val plan = RoutingRules.decide(
            listOf(speaker, btA2dp),
            RouteMode.MEDIA_A2DP,
            supportsCommunicationDevice = false
        )
        assertEquals(OutputRoute.BLUETOOTH, plan.route)
        assertFalse(plan.startSco)
        assertEquals(AudioManager.MODE_NORMAL, plan.audioMode)
        assertEquals(
            AudioManager.STREAM_MUSIC,
            RoutingRules.volumeStream(plan, RouteMode.MEDIA_A2DP)
        )
    }

    @Test
    fun speakerIsChosenOnlyWhenNothingIsPluggedIn() {
        val plan = RoutingRules.decide(
            listOf(speaker, earpiece),
            RouteMode.CALL_SCO,
            supportsCommunicationDevice = false
        )
        assertEquals(OutputRoute.SPEAKER, plan.route)
        assertTrue(plan.speakerOn)
        assertEquals(
            AudioManager.STREAM_VOICE_CALL,
            RoutingRules.volumeStream(plan, RouteMode.CALL_SCO)
        )
    }

    @Test
    fun usbHeadsetCountsAsWired() {
        val plan = RoutingRules.decide(listOf(speaker, usb), RouteMode.CALL_SCO, false)
        assertEquals(OutputRoute.WIRED, plan.route)
        assertFalse(plan.speakerOn)
    }

    @Test
    fun earpieceAloneIsNeverARoute() {
        val plan = RoutingRules.decide(listOf(earpiece), RouteMode.CALL_SCO, false)
        assertEquals(OutputRoute.SPEAKER, plan.route)
        assertTrue(plan.speakerOn)
    }

    @Test
    fun wiredHeadsetAndUsbAreBothDetected() {
        assertTrue(RoutingRules.hasWired(listOf(wiredHeadset)))
        assertTrue(RoutingRules.hasWired(listOf(usb)))
        assertFalse(RoutingRules.hasWired(listOf(speaker)))
        assertTrue(RoutingRules.hasBluetooth(listOf(btA2dp)))
        assertFalse(RoutingRules.hasBluetooth(listOf(wired)))
    }
}
