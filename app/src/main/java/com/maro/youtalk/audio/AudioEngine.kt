package com.maro.youtalk.audio

import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.maro.youtalk.data.AudioRouteMode
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class AudioEngineTelemetry(
    val routeLabel: String,
    val audioMode: Int,
    val isSpeakerphoneOn: Boolean,
    val isBluetoothScoOn: Boolean,
    val scoState: String,
    val volumeText: String,
    val aecActive: Boolean,
    val nsActive: Boolean,
    val agcActive: Boolean,
    val micRms: Float,
    val micDb: Double,
    val aiRms: Float,
    val aiDb: Double,
    val queueMs: Long,
    val underrunCount: Int,
    val micFramesSent: Long
)

class AudioEngine(
    private val context: Context,
    private val onMicPcmFrame: (ByteArray) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerphone: Boolean = false
    private var focusRequest: AudioFocusRequest? = null
    private var scoReceiverRegistered = false
    private var scoStarted = false
    private var scoFailedFallback = false
    private var deviceCallbackRegistered = false
    private var currentRouteMode: AudioRouteMode = AudioRouteMode.CALL_SCO
    private var activeRouteLabel: String = "SPEAKER"
    private var scoStateLabel: String = "DISCONNECTED"

    @Volatile private var outputGain: Float = 1.25f
    @Volatile private var aecWanted: Boolean = true
    @Volatile private var nsWanted: Boolean = true
    @Volatile private var agcWanted: Boolean = false
    @Volatile private var muted: Boolean = false

    @Volatile private var micRmsLevel: Float = 0f
    @Volatile private var micDbFs: Double = -100.0
    @Volatile private var aiRmsLevel: Float = 0f
    @Volatile private var aiDbFs: Double = -100.0

    private val running = AtomicBoolean(false)
    private val micFramesSent = AtomicLong(0L)
    private val bufferedBytes = AtomicInteger(0)
    private val underrunCounter = AtomicInteger(0)

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var aecEffect: AcousticEchoCanceler? = null
    private var nsEffect: NoiseSuppressor? = null
    private var agcEffect: AutomaticGainControl? = null

    private var captureThread: Thread? = null
    private var playbackThread: Thread? = null

    private val playbackQueue = LinkedBlockingQueue<ByteArray>(256)
    private val flushRequested = AtomicBoolean(false)
    private var scoTimeoutRunnable: Runnable? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (running.get()) applyRouting()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            if (running.get()) applyRouting()
        }
    }

    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED) return
            when (intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, AudioManager.SCO_AUDIO_STATE_DISCONNECTED)) {
                AudioManager.SCO_AUDIO_STATE_CONNECTED -> {
                    scoStateLabel = "CONNECTED"
                    cancelScoTimeout()
                }
                AudioManager.SCO_AUDIO_STATE_CONNECTING -> scoStateLabel = "CONNECTING"
                AudioManager.SCO_AUDIO_STATE_DISCONNECTED -> {
                    scoStateLabel = "DISCONNECTED"
                    if (running.get() && scoStarted && !scoFailedFallback) {
                        scoFailedFallback = true
                        applyRouting()
                    }
                }
                AudioManager.SCO_AUDIO_STATE_ERROR -> {
                    scoStateLabel = "ERROR"
                    scoFailedFallback = true
                    if (running.get()) applyRouting()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        activity: Activity?,
        routeMode: AudioRouteMode,
        gain: Float,
        aec: Boolean,
        ns: Boolean,
        agc: Boolean
    ) {
        if (running.getAndSet(true)) return
        currentRouteMode = routeMode
        outputGain = gain.coerceIn(1.0f, 2.5f)
        aecWanted = aec
        nsWanted = ns
        agcWanted = agc
        scoFailedFallback = false
        micFramesSent.set(0L)
        underrunCounter.set(0)

        previousAudioMode = audioManager.mode
        @Suppress("DEPRECATION")
        previousSpeakerphone = audioManager.isSpeakerphoneOn

        requestFocus()
        registerDeviceCallback()
        registerScoReceiver()
        applyRouting()
        syncVolumeStream(activity)

        startPlaybackThread()
        startCaptureThread()
    }

    fun updateFx(aec: Boolean, ns: Boolean, agc: Boolean) {
        aecWanted = aec
        nsWanted = ns
        agcWanted = agc
        runCatching { aecEffect?.enabled = aec }
        runCatching { nsEffect?.enabled = ns }
        runCatching { agcEffect?.enabled = agc }
    }

    fun updateGain(gain: Float) {
        outputGain = gain.coerceIn(1.0f, 2.5f)
    }

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
        if (isMuted) {
            micRmsLevel = 0f
            micDbFs = -100.0
        }
    }

    fun switchRouteMode(activity: Activity?, newMode: AudioRouteMode) {
        currentRouteMode = newMode
        scoFailedFallback = false
        if (running.get()) {
            applyRouting()
            syncVolumeStream(activity)
        }
    }

    fun enqueueAiPcm(pcm24kMono: ByteArray) {
        if (!running.get() || pcm24kMono.isEmpty()) return
        if (playbackQueue.offer(pcm24kMono)) {
            bufferedBytes.addAndGet(pcm24kMono.size)
        }
    }

    fun flushPlayback() {
        flushRequested.set(true)
        playbackQueue.clear()
        bufferedBytes.set(0)
        aiRmsLevel = 0f
        aiDbFs = -100.0
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
        }
    }

    fun getMicLevel(): Float = if (muted) 0f else micRmsLevel
    fun getAiLevel(): Float = aiRmsLevel

    fun snapshotTelemetry(): AudioEngineTelemetry {
        val stream = if (currentRouteMode == AudioRouteMode.CALL_SCO && !scoFailedFallback) {
            AudioManager.STREAM_VOICE_CALL
        } else {
            AudioManager.STREAM_MUSIC
        }
        val vol = runCatching { audioManager.getStreamVolume(stream) }.getOrDefault(0)
        val maxVol = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        val queueMs = (bufferedBytes.get().toLong() * 1000L) / (OUT_SAMPLE_RATE * 2L)
        @Suppress("DEPRECATION")
        return AudioEngineTelemetry(
            routeLabel = activeRouteLabel,
            audioMode = audioManager.mode,
            isSpeakerphoneOn = audioManager.isSpeakerphoneOn,
            isBluetoothScoOn = audioManager.isBluetoothScoOn,
            scoState = scoStateLabel,
            volumeText = "$vol/$maxVol",
            aecActive = aecEffect?.enabled ?: false,
            nsActive = nsEffect?.enabled ?: false,
            agcActive = agcEffect?.enabled ?: false,
            micRms = getMicLevel(),
            micDb = micDbFs,
            aiRms = aiRmsLevel,
            aiDb = aiDbFs,
            queueMs = queueMs.coerceAtLeast(0L),
            underrunCount = underrunCounter.get(),
            micFramesSent = micFramesSent.get()
        )
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        cancelScoTimeout()
        flushPlayback()

        captureThread?.interrupt()
        playbackThread?.interrupt()
        captureThread = null
        playbackThread = null

        runCatching { aecEffect?.release() }
        runCatching { nsEffect?.release() }
        runCatching { agcEffect?.release() }
        aecEffect = null
        nsEffect = null
        agcEffect = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null

        unregisterDeviceCallback()
        unregisterScoReceiver()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        @Suppress("DEPRECATION")
        if (scoStarted) {
            runCatching {
                audioManager.stopBluetoothSco()
                audioManager.isBluetoothScoOn = false
            }
            scoStarted = false
        }
        audioManager.mode = previousAudioMode
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = previousSpeakerphone
        abandonFocus()
        micRmsLevel = 0f
        aiRmsLevel = 0f
    }

    private fun syncVolumeStream(activity: Activity?) {
        activity ?: return
        activity.volumeControlStream = if (currentRouteMode == AudioRouteMode.CALL_SCO && !scoFailedFallback) {
            AudioManager.STREAM_VOICE_CALL
        } else {
            AudioManager.STREAM_MUSIC
        }
    }

    private fun requestFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(
                if (currentRouteMode == AudioRouteMode.CALL_SCO) AudioAttributes.USAGE_VOICE_COMMUNICATION
                else AudioAttributes.USAGE_MEDIA
            )
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .build()
        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonFocus() {
        focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        focusRequest = null
    }

    private fun registerDeviceCallback() {
        if (deviceCallbackRegistered) return
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        deviceCallbackRegistered = true
    }

    private fun unregisterDeviceCallback() {
        if (!deviceCallbackRegistered) return
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        deviceCallbackRegistered = false
    }

    private fun registerScoReceiver() {
        if (scoReceiverRegistered) return
        runCatching {
            context.registerReceiver(
                scoReceiver,
                IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
            )
            scoReceiverRegistered = true
        }
    }

    private fun unregisterScoReceiver() {
        if (!scoReceiverRegistered) return
        runCatching { context.unregisterReceiver(scoReceiver) }
        scoReceiverRegistered = false
    }

    private fun cancelScoTimeout() {
        scoTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        scoTimeoutRunnable = null
    }

    private fun applyRouting() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasWired = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val hasBt = outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }

        val decision = AudioRoutePriority.decide(
            hasWiredOrUsb = hasWired,
            hasBluetooth = hasBt,
            routeMode = currentRouteMode,
            scoTimedOutOrFailed = scoFailedFallback
        )
        activeRouteLabel = decision.label

        val effectiveMode = if (currentRouteMode == AudioRouteMode.CALL_SCO && !scoFailedFallback) {
            AudioManager.MODE_IN_COMMUNICATION
        } else {
            AudioManager.MODE_NORMAL
        }
        audioManager.mode = effectiveMode

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val commDevices = audioManager.availableCommunicationDevices
            val target = when (decision.route) {
                ConnectedRoute.WIRED_OR_USB -> commDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                ConnectedRoute.BLUETOOTH -> if (decision.shouldStartSco) {
                    commDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                } else null
                ConnectedRoute.SPEAKER -> commDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
            }
            if (target != null) {
                runCatching { audioManager.setCommunicationDevice(target) }
            } else {
                runCatching { audioManager.clearCommunicationDevice() }
            }
            return
        }

        // API 26-30 (including Android 10)
        @Suppress("DEPRECATION")
        if (decision.shouldStartSco) {
            audioManager.isSpeakerphoneOn = false
            if (!scoStarted) {
                runCatching {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    scoStarted = true
                }
                cancelScoTimeout()
                val timeout = Runnable {
                    if (running.get() && scoStateLabel != "CONNECTED") {
                        scoFailedFallback = true
                        applyRouting()
                    }
                }
                scoTimeoutRunnable = timeout
                mainHandler.postDelayed(timeout, 4000L)
            }
        } else {
            cancelScoTimeout()
            if (scoStarted) {
                runCatching {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
                scoStarted = false
            }
            audioManager.isSpeakerphoneOn = decision.shouldEnableSpeakerphone
        }
    }

    @SuppressLint("MissingPermission")
    private fun startCaptureThread() {
        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val minBuf = AudioRecord.getMinBufferSize(
                IN_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf * 2, 6400)
            val source = if (currentRouteMode == AudioRouteMode.CALL_SCO && !scoFailedFallback) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.MIC
            }
            val recorder = runCatching {
                AudioRecord(
                    source,
                    IN_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull() ?: return@Thread

            audioRecord = recorder
            val sessionId = recorder.audioSessionId
            if (AcousticEchoCanceler.isAvailable()) {
                aecEffect = runCatching {
                    AcousticEchoCanceler.create(sessionId)?.apply { enabled = aecWanted }
                }.getOrNull()
            }
            if (NoiseSuppressor.isAvailable()) {
                nsEffect = runCatching {
                    NoiseSuppressor.create(sessionId)?.apply { enabled = nsWanted }
                }.getOrNull()
            }
            if (AutomaticGainControl.isAvailable()) {
                agcEffect = runCatching {
                    AutomaticGainControl.create(sessionId)?.apply { enabled = agcWanted }
                }.getOrNull()
            }

            val frameBuf = ByteArray(1280) // 40ms at 16kHz PCM16
            runCatching { recorder.startRecording() }
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val read = recorder.read(frameBuf, 0, frameBuf.size)
                if (read > 0) {
                    if (muted) {
                        micRmsLevel = 0f
                        micDbFs = -100.0
                    } else {
                        val reading = AudioMath.computePcm16Rms(frameBuf, read)
                        micRmsLevel = AudioMath.smoothLevel(micRmsLevel, reading.normalized)
                        micDbFs = reading.dbFs
                        onMicPcmFrame(frameBuf.copyOf(read))
                        micFramesSent.incrementAndGet()
                    }
                }
            }
        }, "YouTalk-Capture")
        captureThread = thread
        thread.start()
    }

    private fun startPlaybackThread() {
        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val minBuf = AudioTrack.getMinBufferSize(
                OUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            // ~1s ring buffer to prevent Android 10 choppy/cutting-out playback
            val bufSize = maxOf(minBuf * 4, 48000)
            val usage = if (currentRouteMode == AudioRouteMode.CALL_SCO && !scoFailedFallback) {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            } else {
                AudioAttributes.USAGE_MEDIA
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(OUT_SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            var startedPlaying = false
            var lastUnderruns = 0

            while (running.get() && !Thread.currentThread().isInterrupted) {
                if (flushRequested.getAndSet(false)) {
                    startedPlaying = false
                }
                if (!startedPlaying) {
                    // Pre-buffer ~400ms (~19.2KB at 24kHz PCM16) before calling play()
                    if (bufferedBytes.get() < PREBUFFER_BYTES) {
                        Thread.sleep(20)
                        continue
                    }
                    runCatching { track.play() }
                    startedPlaying = true
                }

                val chunk = playbackQueue.poll()
                if (chunk == null) {
                    aiRmsLevel = AudioMath.smoothLevel(aiRmsLevel, 0f)
                    val curUnderrun = track.underrunCount
                    if (curUnderrun > lastUnderruns) {
                        underrunCounter.addAndGet(curUnderrun - lastUnderruns)
                        lastUnderruns = curUnderrun
                        startedPlaying = false
                    }
                    Thread.sleep(15)
                    continue
                }
                bufferedBytes.addAndGet(-chunk.size)
                val gained = AudioMath.applyGainClamped(chunk, outputGain)
                val reading = AudioMath.computePcm16Rms(gained, gained.size)
                aiRmsLevel = AudioMath.smoothLevel(aiRmsLevel, reading.normalized)
                aiDbFs = reading.dbFs
                track.write(gained, 0, gained.size, AudioTrack.WRITE_BLOCKING)
            }
        }, "YouTalk-Playback")
        playbackThread = thread
        thread.start()
    }

    companion object {
        const val IN_SAMPLE_RATE = 16000
        const val OUT_SAMPLE_RATE = 24000
        // ~400ms of 24kHz mono PCM16 = 0.4 * 24000 * 2 = 19,200 bytes
        const val PREBUFFER_BYTES = 19200
    }
}
