package com.example.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val VAD_TAG = "SilentVadAudioEngine"
private const val FRAME_MS = 20
private const val PRE_ROLL_FRAMES = 12          // 240ms pre-roll so first syllable is never clipped
private const val START_CONFIRM_FRAMES = 3      // 60ms sustained voice to trigger normal recording
private const val BARGE_IN_CONFIRM_FRAMES = 14  // 280ms sustained loud voice to interrupt agents
private const val END_SILENCE_MS = 680L         // Crisp ~0.68s end-of-speech for instant replies
private const val MIN_UTTERANCE_MS = 280L       // Ignore tiny taps/clicks
private const val MAX_UTTERANCE_MS = 15_000L    // Safety cap to keep uploads snappy on 2G/3G

/**
 * 100% Zero-Beep Voice Activity Detection (VAD) engine built directly on Android AudioRecord.
 * Never invokes SpeechRecognizer, completely eliminating start/restart/stop mic beep chimes
 * on Xiaomi/Redmi/Samsung/Vivo/Pixel devices, and attaches hardware AEC/NS/AGC when available.
 */
class SilentVadAudioEngine(
    private val onSpeechStarted: () -> Unit,
    private val onBargeInDetected: () -> Unit,
    private val onUtteranceReady: (wavBytes: ByteArray, sampleRateHz: Int) -> Unit,
    private val onListeningStateChanged: (isRunning: Boolean) -> Unit,
    private val onRmsLevel: (normalized: Float) -> Unit = {},
    private val onError: (message: String) -> Unit = {}
) {
    private val isRunning = AtomicBoolean(false)
    @Volatile private var agentsSpeakingFlag = false
    @Volatile private var currentSampleRateHz = 16_000
    @Volatile private var pauseCaptureFlag = false

    private var workerThread: Thread? = null
    private var activeRecorder: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null

    fun setAgentsSpeaking(speaking: Boolean) {
        agentsSpeakingFlag = speaking
    }

    /**
     * Temporarily pauses utterance emission while Gemini is processing, keeping hardware mic warm
     * (zero restart beep!).
     */
    fun setPausedForProcessing(paused: Boolean) {
        pauseCaptureFlag = paused
    }

    fun isActive(): Boolean = isRunning.get()

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start(sampleRateHz: Int = 16_000) {
        val targetRate = if (sampleRateHz == 8_000) 8_000 else 16_000
        if (isRunning.get() && currentSampleRateHz == targetRate) {
            pauseCaptureFlag = false
            return
        }
        stop()

        currentSampleRateHz = targetRate
        pauseCaptureFlag = false
        isRunning.set(true)

        val thread = Thread({
            runCaptureLoop(targetRate)
        }, "CreatorCrew-SilentVAD")
        thread.priority = Thread.MAX_PRIORITY - 1
        workerThread = thread
        thread.start()
    }

    @Synchronized
    fun stop() {
        isRunning.set(false)
        pauseCaptureFlag = false
        val recorder = activeRecorder
        activeRecorder = null
        try {
            recorder?.stop()
        } catch (_: Exception) {
            // Safe stop
        }
        releaseEffects()
        try {
            recorder?.release()
        } catch (_: Exception) {
            // Safe release
        }
        workerThread?.interrupt()
        workerThread = null
        onListeningStateChanged(false)
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRateHz: Int, bufferBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (source in sources) {
            try {
                val rec = AudioRecord(
                    source,
                    sampleRateHz,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    attachHardwareEffects(rec.audioSessionId)
                    return rec
                }
                rec.release()
            } catch (e: Exception) {
                Log.w(VAD_TAG, "AudioRecord init failed for source $source: ${e.message}")
            }
        }
        return null
    }

    private fun attachHardwareEffects(sessionId: Int) {
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
        } catch (_: Exception) {
            // Optional hardware DSP
        }
        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
        } catch (_: Exception) {
            // Optional hardware DSP
        }
        try {
            if (AutomaticGainControl.isAvailable()) {
                gainControl = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        } catch (_: Exception) {
            // Optional hardware DSP
        }
    }

    private fun releaseEffects() {
        try {
            echoCanceler?.release()
        } catch (_: Exception) { }
        echoCanceler = null
        try {
            noiseSuppressor?.release()
        } catch (_: Exception) { }
        noiseSuppressor = null
        try {
            gainControl?.release()
        } catch (_: Exception) { }
        gainControl = null
    }

    private fun runCaptureLoop(sampleRateHz: Int) {
        val frameSamples = (sampleRateHz * FRAME_MS) / 1000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRateHz,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameSamples * 4)
        val bufferBytes = max(minBuf, frameSamples * 2 * 8)

        val recorder = createBestAudioRecord(sampleRateHz, bufferBytes)
        if (recorder == null) {
            isRunning.set(false)
            onListeningStateChanged(false)
            onError("Microphone couldn't initialize — please check permission.")
            return
        }

        activeRecorder = recorder
        try {
            recorder.startRecording()
            onListeningStateChanged(true)
        } catch (e: Exception) {
            Log.e(VAD_TAG, "startRecording failed", e)
            stop()
            onError("Mic busy — please tap Mic again.")
            return
        }

        val frameShorts = ShortArray(frameSamples)
        val preRoll = ArrayDeque<ShortArray>(PRE_ROLL_FRAMES + 1)
        val utterancePcm = ByteArrayOutputStream(sampleRateHz * 2 * 5)

        var noiseFloor = 220.0
        var inSpeech = false
        var speechConfirmCount = 0
        var speechFramesCount = 0
        var silenceAccumMs = 0L
        var utteranceElapsedMs = 0L
        var levelTick = 0

        val endSilenceFramesMs = END_SILENCE_MS

        try {
            while (isRunning.get() && !Thread.currentThread().isInterrupted) {
                val readCount = recorder.read(frameShorts, 0, frameShorts.size)
                if (readCount <= 0) {
                    continue
                }

                // When processing a reply, drain hardware buffer silently without triggering STT
                if (pauseCaptureFlag && !agentsSpeakingFlag) {
                    if (inSpeech) {
                        inSpeech = false
                        utterancePcm.reset()
                        speechConfirmCount = 0
                        speechFramesCount = 0
                        silenceAccumMs = 0L
                        utteranceElapsedMs = 0L
                    }
                    preRoll.clear()
                    continue
                }

                val rms = computeRms(frameShorts, readCount)
                val zcr = computeZeroCrossingRate(frameShorts, readCount)

                val isSpeakingAgentNow = agentsSpeakingFlag
                // Voice likelihood: human speech has moderate ZCR (avoids low thumps / DC clicks)
                val voiceLikeZcr = zcr in 0.015f..0.48f

                val normalThreshold = max(noiseFloor * 2.55, 580.0)
                val bargeInThreshold = max(noiseFloor * 4.6, 2250.0)
                val activeThreshold = if (isSpeakingAgentNow) bargeInThreshold else normalThreshold
                val requiredConfirmFrames = if (isSpeakingAgentNow) BARGE_IN_CONFIRM_FRAMES else START_CONFIRM_FRAMES

                val frameIsSpeech = (rms > activeThreshold) && (voiceLikeZcr || rms > activeThreshold * 1.45)

                // Emit smooth RMS level occasionally for UI feedback
                levelTick++
                if (levelTick % 3 == 0) {
                    val norm = ((rms - 150.0) / 2800.0).toFloat().coerceIn(0f, 1f)
                    onRmsLevel(norm)
                }

                // Keep noise floor adapting slowly during quiet periods (only when agents aren't talking)
                if (!inSpeech && !isSpeakingAgentNow && rms < activeThreshold * 0.95) {
                    noiseFloor = (noiseFloor * 0.96) + (rms * 0.04)
                    noiseFloor = noiseFloor.coerceIn(120.0, 900.0)
                }

                val frameCopy = if (readCount == frameShorts.size) {
                    frameShorts.copyOf()
                } else {
                    frameShorts.copyOf(readCount)
                }

                if (!inSpeech) {
                    if (preRoll.size >= PRE_ROLL_FRAMES) {
                        preRoll.removeFirst()
                    }
                    preRoll.addLast(frameCopy)

                    if (frameIsSpeech) {
                        speechConfirmCount++
                        if (speechConfirmCount >= requiredConfirmFrames) {
                            inSpeech = true
                            speechConfirmCount = 0
                            speechFramesCount = preRoll.size
                            silenceAccumMs = 0L
                            utteranceElapsedMs = (preRoll.size * FRAME_MS).toLong()
                            utterancePcm.reset()
                            for (buffered in preRoll) {
                                appendShortsAsLittleEndian(utterancePcm, buffered)
                            }
                            preRoll.clear()

                            if (isSpeakingAgentNow) {
                                agentsSpeakingFlag = false
                                pauseCaptureFlag = false
                                onBargeInDetected()
                            } else {
                                onSpeechStarted()
                            }
                        }
                    } else {
                        speechConfirmCount = 0
                    }
                } else {
                    // Already recording active speech utterance
                    appendShortsAsLittleEndian(utterancePcm, frameCopy)
                    speechFramesCount++
                    utteranceElapsedMs += FRAME_MS

                    // Slightly lower sustain threshold once inside speech so soft trailing syllables survive
                    val sustainThreshold = max(noiseFloor * 1.9, 410.0)
                    if (rms > sustainThreshold) {
                        silenceAccumMs = 0L
                    } else {
                        silenceAccumMs += FRAME_MS
                    }

                    val reachedSilenceEnd = silenceAccumMs >= endSilenceFramesMs
                    val reachedMaxLen = utteranceElapsedMs >= MAX_UTTERANCE_MS

                    if (reachedSilenceEnd || reachedMaxLen) {
                        val totalSpeechMs = (speechFramesCount * FRAME_MS).toLong() - silenceAccumMs
                        val rawPcm = utterancePcm.toByteArray()
                        utterancePcm.reset()
                        inSpeech = false
                        speechConfirmCount = 0
                        speechFramesCount = 0
                        silenceAccumMs = 0L
                        utteranceElapsedMs = 0L

                        if (totalSpeechMs >= MIN_UTTERANCE_MS && rawPcm.isNotEmpty() && !pauseCaptureFlag) {
                            val wav = wrapPcm16MonoToWav(rawPcm, sampleRateHz)
                            onUtteranceReady(wav, sampleRateHz)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (isRunning.get()) {
                Log.w(VAD_TAG, "VAD loop stopped with error: ${e.message}")
            }
        } finally {
            isRunning.set(false)
            val rec = activeRecorder
            activeRecorder = null
            try {
                rec?.stop()
            } catch (_: Exception) { }
            releaseEffects()
            try {
                rec?.release()
            } catch (_: Exception) { }
            onListeningStateChanged(false)
        }
    }

    private fun computeRms(samples: ShortArray, count: Int): Double {
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / max(1, count))
    }

    private fun computeZeroCrossingRate(samples: ShortArray, count: Int): Float {
        if (count < 2) return 0f
        var crossings = 0
        var prev = samples[0].toInt()
        for (i in 1 until count) {
            val curr = samples[i].toInt()
            if ((prev >= 0 && curr < 0) || (prev < 0 && curr >= 0)) {
                crossings++
            }
            prev = curr
        }
        return crossings.toFloat() / (count - 1).toFloat()
    }

    private fun appendShortsAsLittleEndian(out: ByteArrayOutputStream, samples: ShortArray) {
        val bytes = ByteArray(samples.size * 2)
        var bi = 0
        for (s in samples) {
            val v = s.toInt()
            bytes[bi++] = (v and 0xFF).toByte()
            bytes[bi++] = ((v ushr 8) and 0xFF).toByte()
        }
        out.write(bytes)
    }

    private fun wrapPcm16MonoToWav(pcmData: ByteArray, sampleRateHz: Int): ByteArray {
        val byteRate = sampleRateHz * 2
        val headerSize = 44
        val totalDataLen = pcmData.size + headerSize - 8
        val out = ByteArray(headerSize + pcmData.size)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        bb.put('R'.code.toByte())
        bb.put('I'.code.toByte())
        bb.put('F'.code.toByte())
        bb.put('F'.code.toByte())
        bb.putInt(totalDataLen)
        bb.put('W'.code.toByte())
        bb.put('A'.code.toByte())
        bb.put('V'.code.toByte())
        bb.put('E'.code.toByte())

        bb.put('f'.code.toByte())
        bb.put('m'.code.toByte())
        bb.put('t'.code.toByte())
        bb.put(' '.code.toByte())
        bb.putInt(16)                     // Subchunk1Size (PCM)
        bb.putShort(1.toShort())          // AudioFormat (PCM = 1)
        bb.putShort(1.toShort())          // NumChannels (Mono = 1)
        bb.putInt(sampleRateHz)           // SampleRate
        bb.putInt(byteRate)               // ByteRate
        bb.putShort(2.toShort())          // BlockAlign
        bb.putShort(16.toShort())         // BitsPerSample

        bb.put('d'.code.toByte())
        bb.put('a'.code.toByte())
        bb.put('t'.code.toByte())
        bb.put('a'.code.toByte())
        bb.putInt(pcmData.size)

        System.arraycopy(pcmData, 0, out, headerSize, min(pcmData.size, out.size - headerSize))
        return out
    }
}
