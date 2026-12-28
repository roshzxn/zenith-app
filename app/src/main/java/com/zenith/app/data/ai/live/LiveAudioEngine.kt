package com.zenith.app.data.ai.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Full-duplex low-latency PCM audio engine for Gemini Live API:
 * - Capture: 16 kHz mono 16-bit PCM with hardware AEC, NS, and AGC attached.
 * - Playback: 24 kHz mono 16-bit PCM streaming AudioTrack with <50ms barge-in flush.
 */
class LiveAudioEngine(private val context: Context) {

    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        // 40 ms frame @ 16kHz 16-bit mono = 640 samples = 1280 bytes
        const val INPUT_FRAME_BYTES = 1280
        private const val SOFTWARE_ECHO_GATE_THRESHOLD = 0.08f
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var scope: CoroutineScope? = null
    private var captureJob: Job? = null
    private var playbackJob: Job? = null

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null
    private var hasHardwareAec: Boolean = false

    private var audioFocusRequest: AudioFocusRequest? = null
    private var savedAudioMode: Int = AudioManager.MODE_NORMAL
    private var savedSpeakerphoneOn: Boolean = false
    private var isAudioConfigured: Boolean = false

    @Volatile
    private var micMuted: Boolean = false

    @Volatile
    private var playbackQueue: Channel<ByteArray> = Channel(Channel.UNLIMITED)

    private val _micFrames = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    val micFrames: SharedFlow<ByteArray> = _micFrames.asSharedFlow()

    private val _userAudioLevel = MutableStateFlow(0f)
    val userAudioLevel: StateFlow<Float> = _userAudioLevel.asStateFlow()

    private val _modelAudioLevel = MutableStateFlow(0f)
    val modelAudioLevel: StateFlow<Float> = _modelAudioLevel.asStateFlow()

    private val _isPlayingModelAudio = MutableStateFlow(false)
    val isPlayingModelAudio: StateFlow<Boolean> = _isPlayingModelAudio.asStateFlow()

    private val _isMicSilencedBySystem = MutableStateFlow(false)
    val isMicSilencedBySystem: StateFlow<Boolean> = _isMicSilencedBySystem.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        stop()
        val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = engineScope

        configureAudioRouting()

        val recordStarted = initAudioRecord()
        initAudioTrack()

        if (!recordStarted) {
            stop()
            return false
        }

        playbackQueue = Channel(Channel.UNLIMITED)
        startCaptureLoop(engineScope)
        startPlaybackLoop(engineScope)
        return true
    }

    fun setMicMuted(muted: Boolean) {
        micMuted = muted
        if (muted) {
            _userAudioLevel.value = 0f
        }
    }

    fun enqueuePlayback(pcm24kHz: ByteArray) {
        if (pcm24kHz.isEmpty()) return
        playbackQueue.trySend(pcm24kHz)
    }

    /**
     * Immediately cuts off AI speech playback on barge-in interruption (<50ms).
     */
    fun flushPlayback() {
        while (playbackQueue.tryReceive().isSuccess) {
            // drain queued PCM frames
        }
        try {
            audioTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        } catch (_: Throwable) {
        }
        _modelAudioLevel.value = 0f
        _isPlayingModelAudio.value = false
    }

    fun stop() {
        captureJob?.cancel()
        playbackJob?.cancel()
        captureJob = null
        playbackJob = null

        scope?.cancel()
        scope = null

        while (playbackQueue.tryReceive().isSuccess) {
            // drain
        }

        releaseEffects()

        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null

        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        audioTrack = null

        restoreAudioRouting()
        _userAudioLevel.value = 0f
        _modelAudioLevel.value = 0f
        _isPlayingModelAudio.value = false
        _isMicSilencedBySystem.value = false
    }

    private fun configureAudioRouting() {
        val am = audioManager ?: return
        try {
            savedAudioMode = am.mode
            @Suppress("DEPRECATION")
            savedSpeakerphoneOn = am.isSpeakerphoneOn
            isAudioConfigured = true

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                am.requestAudioFocus(req)
                audioFocusRequest = req
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            }

            am.mode = AudioManager.MODE_IN_COMMUNICATION

            val hasExternalOutput = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = !hasExternalOutput
        } catch (_: Throwable) {
        }
    }

    private fun restoreAudioRouting() {
        val am = audioManager ?: return
        if (!isAudioConfigured) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
            audioFocusRequest = null
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = savedSpeakerphoneOn
            am.mode = savedAudioMode
        } catch (_: Throwable) {
        } finally {
            isAudioConfigured = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun initAudioRecord(): Boolean {
        return try {
            val minBuf = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return false
            val bufferSize = maxOf(minBuf * 2, INPUT_FRAME_BYTES * 4)
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return false
            }

            val sessionId = record.audioSessionId
            hasHardwareAec = try {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                    echoCanceler?.enabled == true
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            }
            try {
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
            } catch (_: Throwable) {
            }
            try {
                if (AutomaticGainControl.isAvailable()) {
                    gainControl = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
                }
            } catch (_: Throwable) {
            }

            record.startRecording()
            audioRecord = record
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun initAudioTrack() {
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf * 2, 4800)
            val builder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            val track = builder.build()
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.play()
                audioTrack = track
            } else {
                track.release()
            }
        } catch (_: Throwable) {
        }
    }

    private fun startCaptureLoop(engineScope: CoroutineScope) {
        captureJob = engineScope.launch {
            val buffer = ByteArray(INPUT_FRAME_BYTES)
            var frameCounter = 0
            while (isActive) {
                val record = audioRecord ?: break
                val read = try {
                    record.read(buffer, 0, buffer.size)
                } catch (_: Throwable) {
                    break
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && frameCounter++ % 10 == 0) {
                    val silenced = runCatching { record.activeRecordingConfiguration?.isClientSilenced == true }.getOrDefault(false)
                    if (_isMicSilencedBySystem.value != silenced) {
                        _isMicSilencedBySystem.value = silenced
                    }
                }
                if (read > 0) {
                    if (micMuted) {
                        _userAudioLevel.value = 0f
                        continue
                    }
                    val rms = computeNormalizedRms(buffer, read)
                    // Software echo-gate fallback if device has no hardware AEC
                    if (!hasHardwareAec && _isPlayingModelAudio.value && rms < SOFTWARE_ECHO_GATE_THRESHOLD) {
                        _userAudioLevel.value = 0f
                        continue
                    }
                    val smoothed = (_userAudioLevel.value * 0.45f) + (rms * 0.55f)
                    _userAudioLevel.value = smoothed.coerceIn(0f, 1f)
                    _micFrames.tryEmit(buffer.copyOf(read))
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun startPlaybackLoop(engineScope: CoroutineScope) {
        playbackJob = engineScope.launch {
            for (chunk in playbackQueue) {
                if (!isActive) break
                val track = audioTrack ?: continue
                if (track.state != AudioTrack.STATE_INITIALIZED) continue
                _isPlayingModelAudio.value = true
                val rms = computeNormalizedRms(chunk, chunk.size)
                _modelAudioLevel.value = ((_modelAudioLevel.value * 0.35f) + (rms * 0.65f)).coerceIn(0f, 1f)
                try {
                    track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING)
                } catch (_: Throwable) {
                }
                if (playbackQueue.isEmpty) {
                    _modelAudioLevel.value = 0f
                    _isPlayingModelAudio.value = false
                }
            }
        }
    }

    private fun releaseEffects() {
        runCatching { echoCanceler?.release() }
        runCatching { noiseSuppressor?.release() }
        runCatching { gainControl?.release() }
        echoCanceler = null
        noiseSuppressor = null
        gainControl = null
    }

    private fun computeNormalizedRms(pcm: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        val sampleCount = length / 2
        var i = 0
        while (i + 1 < length) {
            val lo = pcm[i].toInt() and 0xFF
            val hi = pcm[i + 1].toInt()
            val sample = (hi shl 8) or lo
            val norm = sample / 32768.0
            sumSq += norm * norm
            i += 2
        }
        val rms = sqrt(sumSq / sampleCount)
        return (rms * 4.5).toFloat().coerceIn(0f, 1f)
    }
}
