package com.example.sim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

enum class P2pCallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    ACTIVE
}

data class P2pVoiceCallState(
    val phase: P2pCallPhase = P2pCallPhase.IDLE,
    val callId: String = "",
    val peerNumber: String = "",
    val peerName: String = "",
    val peerIp: String = "",
    val connectedAtMs: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true
)

object VoiceUdpPacket {
    const val HEADER_BYTES = 8
    private const val MAGIC_0: Byte = 'S'.code.toByte()
    private const val MAGIC_1: Byte = 'T'.code.toByte()
    private const val MAGIC_2: Byte = 'V'.code.toByte()
    private const val MAGIC_3: Byte = '1'.code.toByte()

    fun pack(seq: Int, samples: ShortArray, sampleCount: Int = samples.size): ByteArray {
        val count = sampleCount.coerceIn(0, samples.size)
        val packet = ByteArray(HEADER_BYTES + count * 2)
        packet[0] = MAGIC_0
        packet[1] = MAGIC_1
        packet[2] = MAGIC_2
        packet[3] = MAGIC_3
        packet[4] = ((seq ushr 24) and 0xFF).toByte()
        packet[5] = ((seq ushr 16) and 0xFF).toByte()
        packet[6] = ((seq ushr 8) and 0xFF).toByte()
        packet[7] = (seq and 0xFF).toByte()
        for (i in 0 until count) {
            val s = samples[i].toInt()
            val offset = HEADER_BYTES + i * 2
            packet[offset] = (s and 0xFF).toByte()
            packet[offset + 1] = ((s ushr 8) and 0xFF).toByte()
        }
        return packet
    }

    fun unpack(bytes: ByteArray, length: Int = bytes.size): Pair<Int, ShortArray>? {
        val safeLen = length.coerceAtMost(bytes.size)
        if (safeLen < HEADER_BYTES) return null
        if (bytes[0] != MAGIC_0 || bytes[1] != MAGIC_1 || bytes[2] != MAGIC_2 || bytes[3] != MAGIC_3) {
            return null
        }
        val seq = ((bytes[4].toInt() and 0xFF) shl 24) or
            ((bytes[5].toInt() and 0xFF) shl 16) or
            ((bytes[6].toInt() and 0xFF) shl 8) or
            (bytes[7].toInt() and 0xFF)
        val payloadBytes = safeLen - HEADER_BYTES
        val sampleCount = payloadBytes / 2
        val out = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val offset = HEADER_BYTES + i * 2
            val lo = bytes[offset].toInt() and 0xFF
            val hi = bytes[offset + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return seq to out
    }
}

class P2pVoiceCallEngine(private val context: Context) {

    companion object {
        const val VOICE_SAMPLE_RATE = 16000
        const val FRAME_SAMPLES = 320 // 20 ms @ 16 kHz
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(P2pVoiceCallState())
    val state: StateFlow<P2pVoiceCallState> = _state.asStateFlow()

    private var ringJob: Job? = null
    private var txJob: Job? = null
    private var rxJob: Job? = null
    private var voiceSocket: DatagramSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    fun startOutgoingRinging(callId: String, peerNumber: String, peerName: String, peerIp: String) {
        stopCallAudioInternal()
        _state.value = P2pVoiceCallState(
            phase = P2pCallPhase.OUTGOING_RINGING,
            callId = callId,
            peerNumber = peerNumber,
            peerName = peerName,
            peerIp = peerIp,
            connectedAtMs = null,
            isMuted = false,
            isSpeakerOn = true
        )
        startRingToneLoop(outgoing = true)
    }

    fun startIncomingRinging(callId: String, peerNumber: String, peerName: String, peerIp: String) {
        if (_state.value.phase != P2pCallPhase.IDLE) return
        stopCallAudioInternal()
        _state.value = P2pVoiceCallState(
            phase = P2pCallPhase.INCOMING_RINGING,
            callId = callId,
            peerNumber = peerNumber,
            peerName = peerName,
            peerIp = peerIp,
            connectedAtMs = null,
            isMuted = false,
            isSpeakerOn = true
        )
        startRingToneLoop(outgoing = false)
    }

    fun beginActiveCall(peerIp: String) {
        val current = _state.value
        if (current.phase == P2pCallPhase.IDLE) return
        ringJob?.cancel()
        ringJob = null
        val targetIp = peerIp.ifBlank { current.peerIp }
        _state.value = current.copy(
            phase = P2pCallPhase.ACTIVE,
            peerIp = targetIp,
            connectedAtMs = System.currentTimeMillis()
        )
        applyAudioRouting(current.isSpeakerOn)
        startFullDuplexStreams(targetIp)
    }

    fun endCall() {
        stopCallAudioInternal()
        _state.value = P2pVoiceCallState()
    }

    fun toggleMute() {
        val current = _state.value
        if (current.phase != P2pCallPhase.ACTIVE) return
        _state.value = current.copy(isMuted = !current.isMuted)
    }

    fun toggleSpeaker() {
        val current = _state.value
        val next = !current.isSpeakerOn
        _state.value = current.copy(isSpeakerOn = next)
        applyAudioRouting(next)
    }

    fun release() {
        stopCallAudioInternal()
        _state.value = P2pVoiceCallState()
    }

    private fun startRingToneLoop(outgoing: Boolean) {
        ringJob?.cancel()
        ringJob = scope.launch {
            val toneGen = runCatching { ToneGenerator(AudioManager.STREAM_RING, 75) }.getOrNull()
            try {
                while (isActive &&
                    (_state.value.phase == P2pCallPhase.OUTGOING_RINGING ||
                        _state.value.phase == P2pCallPhase.INCOMING_RINGING)
                ) {
                    if (outgoing) {
                        toneGen?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 900)
                        delay(2600L)
                    } else {
                        toneGen?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 650)
                        vibrateOnce(350L)
                        delay(1800L)
                    }
                }
            } finally {
                runCatching {
                    toneGen?.stopTone()
                    toneGen?.release()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startFullDuplexStreams(remoteIp: String) {
        stopStreamsOnly()
        if (remoteIp.isBlank()) return

        val sock = runCatching {
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(P2pWireCodec.UDP_VOICE_PORT))
            }
        }.getOrElse {
            runCatching { DatagramSocket() }.getOrNull()
        } ?: return
        voiceSocket = sock

        // Playback receiver track
        val minOutBytes = AudioTrack.getMinBufferSize(
            VOICE_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 4)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(VOICE_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minOutBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        }.getOrNull()
        audioTrack = track

        rxJob = scope.launch {
            val buf = ByteArray(2048)
            while (isActive && _state.value.phase == P2pCallPhase.ACTIVE && !sock.isClosed) {
                val pkt = DatagramPacket(buf, buf.size)
                val ok = runCatching {
                    sock.receive(pkt)
                    true
                }.getOrDefault(false)
                if (!ok) continue
                val unpacked = VoiceUdpPacket.unpack(pkt.data, pkt.length) ?: continue
                val samples = unpacked.second
                if (samples.isNotEmpty()) {
                    runCatching {
                        track?.write(samples, 0, samples.size)
                    }
                }
            }
        }

        // Microphone transmitter
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        val minInBytes = AudioRecord.getMinBufferSize(
            VOICE_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 4)

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                VOICE_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minInBytes * 2
            )
        }.getOrNull()

        if (record != null && record.state == AudioRecord.STATE_INITIALIZED) {
            audioRecord = record
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching {
                    AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching {
                    NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            runCatching { record.startRecording() }

            txJob = scope.launch {
                val targetAddr = runCatching { InetAddress.getByName(remoteIp) }.getOrNull()
                    ?: return@launch
                val frameBuf = ShortArray(FRAME_SAMPLES)
                var seq = 0
                while (isActive && _state.value.phase == P2pCallPhase.ACTIVE && !sock.isClosed) {
                    val read = runCatching { record.read(frameBuf, 0, frameBuf.size) }.getOrDefault(0)
                    if (read > 0 && !_state.value.isMuted) {
                        val payload = VoiceUdpPacket.pack(seq++, frameBuf, read)
                        runCatching {
                            sock.send(
                                DatagramPacket(payload, payload.size, targetAddr, P2pWireCodec.UDP_VOICE_PORT)
                            )
                        }
                    } else {
                        delay(20L)
                    }
                }
            }
        }
    }

    private fun applyAudioRouting(speakerOn: Boolean) {
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn
        }
    }

    private fun stopCallAudioInternal() {
        ringJob?.cancel()
        ringJob = null
        stopStreamsOnly()
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun stopStreamsOnly() {
        txJob?.cancel()
        txJob = null
        rxJob?.cancel()
        rxJob = null
        runCatching { voiceSocket?.close() }
        voiceSocket = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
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
    }

    private fun vibrateOnce(durationMs: Long) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        }
    }
}
