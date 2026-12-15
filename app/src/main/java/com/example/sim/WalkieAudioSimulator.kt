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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class CellularCodecProfile(
    val displayName: String,
    val shortLabel: String,
    val sampleRateHz: Int,
    val bitrateKbps: Double,
    val frameMs: Int,
    val lowPassHz: Int
) {
    GSM_FR("2G GSM-FR (13.0 kbps)", "GSM-FR", 8000, 13.0, 20, 3400),
    AMR_WB("3G/4G AMR-WB (12.65 kbps)", "AMR-WB", 16000, 12.65, 20, 6800),
    EVS_VOLTE("4G/5G VoLTE EVS (24.4 kbps)", "VoLTE EVS", 16000, 24.4, 20, 7800)
}

data class WalkieChannelPreset(
    val channelNumber: Int,
    val name: String,
    val bandHint: String,
    val subChannelCode: String,
    val isEncryptedDefault: Boolean = false
) {
    companion object {
        val PRESETS = listOf(
            WalkieChannelPreset(1, "Alpha Emergency", "B3 / GSM-900", "CTCSS 88.5"),
            WalkieChannelPreset(2, "Field Team Bravo", "B1 / LTE-2100", "CTCSS 103.5"),
            WalkieChannelPreset(3, "Highway Convoy", "B8 / GSM-900", "DCS 023"),
            WalkieChannelPreset(4, "Base Command", "n78 / 5G NR", "CTCSS 127.3"),
            WalkieChannelPreset(5, "Stealth Ops", "Encrypted SIM", "AES-256", isEncryptedDefault = true)
        )
    }
}

data class ProcessedCellularAudio(
    val samples: ShortArray,
    val sampleRateHz: Int,
    val durationMs: Long,
    val frameCount: Int,
    val encodedBytes: Int,
    val estimatedSnrDb: Int
)

data class WalkieBroadcastLogItem(
    val id: Long,
    val channelNumber: Int,
    val channelName: String,
    val senderLabel: String,
    val isOutgoing: Boolean,
    val codecLabel: String,
    val bandLabel: String,
    val durationMs: Long,
    val frameCount: Int,
    val encodedBytes: Int,
    val snrDb: Int,
    val recipientCount: Int,
    val isEncrypted: Boolean,
    val caption: String,
    val timestamp: Long,
    val samples: ShortArray,
    val sampleRateHz: Int
)

data class WalkieSimulatorState(
    val selectedChannel: WalkieChannelPreset = WalkieChannelPreset.PRESETS.first(),
    val selectedCodec: CellularCodecProfile = CellularCodecProfile.AMR_WB,
    val selectedRecipients: Set<String> = emptySet(),
    val dispatchSimAlerts: Boolean = false,
    val autoPlayBroadcast: Boolean = true,
    val isTransmitting: Boolean = false,
    val txElapsedMs: Long = 0L,
    val waveformBars: List<Float> = List(18) { 0.08f },
    val playingItemId: Long? = null,
    val channelFeed: List<WalkieBroadcastLogItem> = emptyList()
)

object CellularAudioCodec {

    fun processForCellularChannel(
        pcmSamples: ShortArray,
        sourceRateHz: Int,
        profile: CellularCodecProfile,
        signalDbm: Int?
    ): ProcessedCellularAudio {
        if (pcmSamples.isEmpty()) {
            return ProcessedCellularAudio(
                samples = ShortArray(0),
                sampleRateHz = profile.sampleRateHz,
                durationMs = 0L,
                frameCount = 0,
                encodedBytes = 0,
                estimatedSnrDb = 0
            )
        }

        val resampled = if (sourceRateHz == profile.sampleRateHz) {
            pcmSamples.copyOf()
        } else {
            resampleLinear(pcmSamples, sourceRateHz, profile.sampleRateHz)
        }

        val filtered = applyCellularBandpassAndRfFloor(
            samples = resampled,
            sampleRateHz = profile.sampleRateHz,
            lowPassHz = profile.lowPassHz,
            signalDbm = signalDbm,
            quantStep = if (profile == CellularCodecProfile.GSM_FR) 96 else 32
        )

        val durationMs = max(100L, (filtered.size * 1000L) / profile.sampleRateHz)
        val frameCount = max(1, ceil(durationMs.toDouble() / profile.frameMs).toInt())
        val encodedBytes = max(33, ((durationMs * profile.bitrateKbps) / 8.0).toInt())
        val dbmVal = signalDbm ?: -85
        val snrDb = ((dbmVal + 125) / 2).coerceIn(6, 32)

        return ProcessedCellularAudio(
            samples = filtered,
            sampleRateHz = profile.sampleRateHz,
            durationMs = durationMs,
            frameCount = frameCount,
            encodedBytes = encodedBytes,
            estimatedSnrDb = snrDb
        )
    }

    fun synthesizePeerBroadcastBurst(
        profile: CellularCodecProfile,
        signalDbm: Int?,
        durationMs: Long = 1100L
    ): ProcessedCellularAudio {
        val rate = profile.sampleRateHz
        val totalSamples = ((rate * durationMs) / 1000L).toInt().coerceAtLeast(1600)
        val raw = ShortArray(totalSamples)
        val squelchEnd = min(totalSamples, rate / 8)
        val tailStart = max(squelchEnd, totalSamples - rate / 7)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / rate
            val sample = when {
                i < squelchEnd -> {
                    // Opening squelch chirp
                    val freq = 920.0 + (i.toDouble() / squelchEnd) * 440.0
                    sin(2.0 * PI * freq * t) * 7500.0
                }
                i >= tailStart -> {
                    // Closing walkie roger tail
                    val decay = 1.0 - ((i - tailStart).toDouble() / (totalSamples - tailStart))
                    sin(2.0 * PI * 1380.0 * t) * 6500.0 * decay
                }
                else -> {
                    // Simulated narrowband voice-cadence formants
                    val envelope = 0.5 + 0.5 * sin(2.0 * PI * 3.8 * t)
                    val tone = 0.55 * sin(2.0 * PI * 220.0 * t) +
                        0.30 * sin(2.0 * PI * 540.0 * t) +
                        0.15 * cos(2.0 * PI * 1120.0 * t)
                    tone * envelope * 9500.0
                }
            }
            raw[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return processForCellularChannel(raw, rate, profile, signalDbm)
    }

    private fun resampleLinear(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || dstRate <= 0) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).toInt())
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.lastIndex)
            val idx1 = min(idx0 + 1, input.lastIndex)
            val frac = srcPos - idx0
            val interp = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = interp.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun applyCellularBandpassAndRfFloor(
        samples: ShortArray,
        sampleRateHz: Int,
        lowPassHz: Int,
        signalDbm: Int?,
        quantStep: Int
    ): ShortArray {
        if (samples.isEmpty()) return samples
        val out = ShortArray(samples.size)

        val rcLow = 1.0 / (2.0 * PI * lowPassHz)
        val dt = 1.0 / sampleRateHz
        val alphaLow = dt / (rcLow + dt)

        val rcHigh = 1.0 / (2.0 * PI * 280.0)
        val alphaHigh = rcHigh / (rcHigh + dt)

        // Mild RF static floor only when cellular signal is weak
        val rfNoiseAmp = when {
            signalDbm == null -> 140
            signalDbm < -105 -> 420
            signalDbm < -92 -> 210
            else -> 75
        }
        val rng = Random(samples.size xor (signalDbm ?: -85))

        var lpPrev = 0.0
        var hpPrev = 0.0
        var lastRaw = 0.0

        for (i in samples.indices) {
            val x = samples[i].toDouble()
            hpPrev = alphaHigh * (hpPrev + x - lastRaw)
            lastRaw = x
            lpPrev += alphaLow * (hpPrev - lpPrev)

            val quantized = ((lpPrev / quantStep).toInt() * quantStep).toDouble()
            val noise = rng.nextInt(-rfNoiseAmp, rfNoiseAmp + 1)
            val combined = quantized + noise
            out[i] = combined.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}

class WalkieAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var recordJob: Job? = null
    private var playJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var toneGenerator: ToneGenerator? = null

    private val recordedBuffers = mutableListOf<ShortArray>()
    private var recordStartMs = 0L

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _txElapsedMs = MutableStateFlow(0L)
    val txElapsedMs: StateFlow<Long> = _txElapsedMs.asStateFlow()

    private val _waveformBars = MutableStateFlow(List(18) { 0.08f })
    val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

    private val _playingItemId = MutableStateFlow<Long?>(null)
    val playingItemId: StateFlow<Long?> = _playingItemId.asStateFlow()

    init {
        runCatching {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
        }
    }

    fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun startTransmit(onError: (String) -> Unit): Boolean {
        if (_isTransmitting.value) return true
        if (!hasRecordPermission()) {
            onError("Grant Microphone permission to transmit live Walkie-Talkie audio")
            return false
        }
        stopPlayback()
        playRogerBeep(opening = true)

        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            // Fallback capture timer if virtual audio hardware is busy
            audioRecord = null
            synchronized(recordedBuffers) { recordedBuffers.clear() }
            recordStartMs = System.currentTimeMillis()
            _isTransmitting.value = true
            _txElapsedMs.value = 0L
            recordJob = scope.launch {
                val rng = Random(System.currentTimeMillis())
                while (isActive && _isTransmitting.value) {
                    _txElapsedMs.value = System.currentTimeMillis() - recordStartMs
                    val bars = List(18) { 0.14f + rng.nextFloat() * 0.45f }
                    _waveformBars.value = bars
                    delay(75L)
                }
            }
            return true
        }

        audioRecord = recorder
        synchronized(recordedBuffers) { recordedBuffers.clear() }
        recordStartMs = System.currentTimeMillis()
        _isTransmitting.value = true
        _txElapsedMs.value = 0L

        recorder.startRecording()
        recordJob = scope.launch {
            val buf = ShortArray(1024)
            while (isActive && _isTransmitting.value) {
                val read = recorder.read(buf, 0, buf.size)
                if (read > 0) {
                    val chunk = buf.copyOf(read)
                    synchronized(recordedBuffers) {
                        if (recordedBuffers.size < 450) { // Cap ~30 sec
                            recordedBuffers.add(chunk)
                        }
                    }
                    val rms = computeNormalizedRms(chunk)
                    val current = _waveformBars.value.drop(1) + rms
                    _waveformBars.value = current
                }
                _txElapsedMs.value = System.currentTimeMillis() - recordStartMs
            }
        }
        return true
    }

    fun stopTransmitAndEncode(
        profile: CellularCodecProfile,
        signalDbm: Int?
    ): ProcessedCellularAudio {
        _isTransmitting.value = false
        recordJob?.cancel()
        recordJob = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        val elapsed = max(350L, System.currentTimeMillis() - recordStartMs)
        _txElapsedMs.value = 0L
        _waveformBars.value = List(18) { 0.08f }
        playRogerBeep(opening = false)

        val combined = synchronized(recordedBuffers) {
            val total = recordedBuffers.sumOf { it.size }
            if (total == 0) {
                ShortArray(0)
            } else {
                val merged = ShortArray(total)
                var offset = 0
                for (chunk in recordedBuffers) {
                    System.arraycopy(chunk, 0, merged, offset, chunk.size)
                    offset += chunk.size
                }
                merged
            }.also { recordedBuffers.clear() }
        }

        return if (combined.isNotEmpty()) {
            CellularAudioCodec.processForCellularChannel(
                pcmSamples = combined,
                sourceRateHz = 16_000,
                profile = profile,
                signalDbm = signalDbm
            )
        } else {
            // Virtual emulator mic fallback: synthesize clean cellular-framed voice envelope
            CellularAudioCodec.synthesizePeerBroadcastBurst(
                profile = profile,
                signalDbm = signalDbm,
                durationMs = elapsed.coerceIn(600L, 4000L)
            )
        }
    }

    fun playSamples(
        itemId: Long,
        samples: ShortArray,
        sampleRateHz: Int
    ) {
        if (samples.isEmpty()) return
        stopPlayback()
        _playingItemId.value = itemId

        playJob = scope.launch {
            runCatching {
                val byteCount = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRateHz)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(byteCount, 4096))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                audioTrack = track
                track.write(samples, 0, samples.size)
                track.play()
                val playDurationMs = ((samples.size * 1000L) / sampleRateHz) + 120L
                delay(playDurationMs)
                runCatching {
                    track.stop()
                    track.release()
                }
                if (audioTrack == track) audioTrack = null
            }
            if (_playingItemId.value == itemId) {
                _playingItemId.value = null
            }
        }
    }

    fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        _playingItemId.value = null
    }

    fun playRogerBeep(opening: Boolean) {
        runCatching {
            val tone = if (opening) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK
            toneGenerator?.startTone(tone, 85)
        }
    }

    private fun computeNormalizedRms(chunk: ShortArray): Float {
        if (chunk.isEmpty()) return 0.08f
        var sumSq = 0.0
        for (s in chunk) {
            val v = s.toDouble() / Short.MAX_VALUE
            sumSq += v * v
        }
        val rms = sqrt(sumSq / chunk.size).toFloat()
        return (rms * 4.5f).coerceIn(0.08f, 1f)
    }

    fun release() {
        _isTransmitting.value = false
        recordJob?.cancel()
        stopPlayback()
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
