package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.AgentRole
import com.example.data.AgentTurn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

private const val VOICE_TAG = "GeminiVoiceQueue"
private const val DEFAULT_PCM_RATE = 24_000
private const val WRITE_CHUNK_BYTES = 4096
private const val TURN_GAP_MS = 90L

private data class DecodedPcmAudio(
    val pcmBytes: ByteArray,
    val sampleRateHz: Int
)

/**
 * 100% Google Gemini TTS Audio Engine.
 * Zero Android phone TextToSpeech fallback — plays authentic Gemini prebuilt voices
 * (3 female, 3 male) directly via AudioTrack with pipelined prefetching for instant turn-taking.
 */
class VoiceQueueManager(
    context: Context,
    private val router: GeminiRouter,
    private val beepSilencer: MicBeepSilencer
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var playbackStopped = false
    @Volatile private var lastWorkingTtsModel: String? = null

    private var audioFocusRequest: AudioFocusRequest? = null

    // Put widely available low-latency Gemini 2.5 Flash TTS FIRST to avoid 2-4s 404/timeout probe delays
    private val baseTtsModels = listOf(
        "gemini-2.5-flash-preview-tts",
        "gemini-3.8-flash-tts",
        "gemini-2.5-pro-preview-tts"
    )

    private fun orderedTtsModels(): List<String> {
        val cached = lastWorkingTtsModel
        return if (cached != null) {
            (listOf(cached) + baseTtsModels).distinct()
        } else {
            baseTtsModels
        }
    }

    suspend fun speakTurnsSequentially(
        turns: List<AgentTurn>,
        voiceEnabled: Boolean,
        mutedAgents: Set<AgentRole> = emptySet(),
        onActiveTurn: (AgentTurn) -> Unit,
        onAllDone: () -> Unit
    ) {
        if (turns.isEmpty()) {
            onAllDone()
            return
        }
        playbackStopped = false

        try {
            if (!voiceEnabled) {
                for ((idx, turn) in turns.withIndex()) {
                    if (playbackStopped) break
                    onActiveTurn(turn)
                    val readDuration = (turn.text.length * 36L).coerceIn(1600L, 4200L)
                    delay(readDuration)
                    if (idx + 1 < turns.size && !playbackStopped) {
                        delay(TURN_GAP_MS)
                    }
                }
                return
            }

            coroutineScope {
                var currentFetch: Deferred<DecodedPcmAudio?>? = if (turns.first().agent in mutedAgents) {
                    null
                } else {
                    async(Dispatchers.IO) { fetchGeminiAudio(turns.first()) }
                }

                for (i in turns.indices) {
                    if (!isActive || playbackStopped) break
                    val turn = turns[i]
                    val isMuted = turn.agent in mutedAgents

                    // Start prefetching the NEXT unmuted speaker's Gemini voice BEFORE current audio finishes
                    // so transitions stay snappy with ~150ms live-meeting gaps
                    val nextFetch: Deferred<DecodedPcmAudio?>? = if (
                        i + 1 < turns.size && isActive && !playbackStopped && turns[i + 1].agent !in mutedAgents
                    ) {
                        async(Dispatchers.IO) {
                            // Prefetch next agent immediately in parallel for zero-gap transitions
                            if (playbackStopped) null else fetchGeminiAudio(turns[i + 1])
                        }
                    } else {
                        null
                    }

                    onActiveTurn(turn)

                    if (isMuted) {
                        val readDuration = (turn.text.length * 28L).coerceIn(1100L, 2600L)
                        delay(readDuration)
                    } else {
                        val audio = try {
                            currentFetch?.await()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(VOICE_TAG, "Gemini TTS fetch error for ${turn.agent.displayName}", e)
                            null
                        }

                        if (audio != null && audio.pcmBytes.isNotEmpty() && !playbackStopped) {
                            playPcmAudio(audio)
                        } else if (!playbackStopped) {
                            // Never use phone TTS fallback — keep subtle caption pacing only
                            router.setRouterStatus("Gemini voice busy • showing caption")
                            val readDuration = (turn.text.length * 32L).coerceIn(1400L, 3800L)
                            delay(readDuration)
                        }
                    }

                    if (i + 1 < turns.size && isActive && !playbackStopped) {
                        // Crisp 150ms overlapping-style crew turn gap
                        delay(TURN_GAP_MS)
                        currentFetch = nextFetch
                    }
                }
            }
        } catch (e: CancellationException) {
            stop()
            throw e
        } finally {
            abandonAudioFocus()
            onAllDone()
        }
    }

    private suspend fun fetchGeminiAudio(turn: AgentTurn): DecodedPcmAudio? {
        val cleanSpoken = sanitizeForSpeech(turn.text)
        if (cleanSpoken.isBlank()) return null

        val prompt = buildTtsPrompt(turn.agent, cleanSpoken, turn.language)
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray(listOf("AUDIO")))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", turn.agent.geminiVoiceName)
                            )
                        )
                    )
                }
            )
        }.toString()

        return try {
            val result = withTimeoutOrNull(9_000L) {
                router.executeGenerateContent(
                    payloadJson = payload,
                    overrideModels = orderedTtsModels(),
                    updateActiveModel = false,
                    quietStatus = true,
                    useFastClient = true
                )
            } ?: return null
            lastWorkingTtsModel = result.usedModel
            extractPcmAudio(result.rawBody)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "All Gemini TTS attempts failed: ${e.message}")
            null
        }
    }

    private fun buildTtsPrompt(agent: AgentRole, text: String, language: String): String {
        val isBengali = language == "BN" || text.any { it in '\u0980'..'\u09FF' }
        return if (isBengali) {
            "Read the following Bengali (বাংলা) sentence aloud clearly with natural native Bengali pronunciation and a ${agent.ttsStyleCue} tone. Output only the spoken words:\n$text"
        } else {
            "Read the following English line aloud naturally in a ${agent.ttsStyleCue} tone. Output only the spoken words:\n$text"
        }
    }

    private fun sanitizeForSpeech(raw: String): String =
        raw.replace(Regex("[*_`#~]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun extractPcmAudio(rawResponse: String): DecodedPcmAudio? {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates") ?: return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: return null

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data") ?: continue
            val b64 = inline.optString("data")
            if (b64.isBlank()) continue

            val mime = inline.optString("mimeType").ifBlank { inline.optString("mime_type") }
            val rate = parseSampleRate(mime)
            val decoded = Base64.decode(b64, Base64.DEFAULT)
            val pcm = stripWavHeaderIfPresent(decoded)
            if (pcm.isNotEmpty()) {
                return DecodedPcmAudio(pcmBytes = pcm, sampleRateHz = rate)
            }
        }
        return null
    }

    private fun parseSampleRate(mimeType: String): Int {
        val match = Regex("rate=(\\d+)").find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 48_000)
            ?: DEFAULT_PCM_RATE
    }

    private fun stripWavHeaderIfPresent(bytes: ByteArray): ByteArray {
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            // Find "data" chunk cleanly in case extra WAV metadata chunks exist
            var idx = 12
            while (idx + 8 <= bytes.size) {
                if (bytes[idx] == 'd'.code.toByte() &&
                    bytes[idx + 1] == 'a'.code.toByte() &&
                    bytes[idx + 2] == 't'.code.toByte() &&
                    bytes[idx + 3] == 'a'.code.toByte()
                ) {
                    val dataStart = idx + 8
                    if (dataStart < bytes.size) {
                        return bytes.copyOfRange(dataStart, bytes.size)
                    }
                    break
                }
                val chunkSize = (bytes[idx + 4].toInt() and 0xFF) or
                    ((bytes[idx + 5].toInt() and 0xFF) shl 8) or
                    ((bytes[idx + 6].toInt() and 0xFF) shl 16) or
                    ((bytes[idx + 7].toInt() and 0xFF) shl 24)
                idx += 8 + max(0, chunkSize)
            }
            return bytes.copyOfRange(44, bytes.size)
        }
        return bytes
    }

    private suspend fun playPcmAudio(audio: DecodedPcmAudio) = withContext(Dispatchers.IO) {
        if (playbackStopped) return@withContext

        // STREAM_MUSIC is never muted by MicBeepSilencer, so keep system chimes silent during transitions
        requestAudioFocus()

        val evenLength = audio.pcmBytes.size - (audio.pcmBytes.size % 2)
        if (evenLength <= 0) return@withContext

        val minBuf = AudioTrack.getMinBufferSize(
            audio.sampleRateHz,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(WRITE_CHUNK_BYTES * 2)

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(audio.sampleRateHz)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Failed to create AudioTrack", e)
            return@withContext
        }

        activeTrack = track
        try {
            track.play()
            var offset = 0
            while (offset < evenLength && currentCoroutineContext().isActive && !playbackStopped) {
                val len = min(WRITE_CHUNK_BYTES, evenLength - offset)
                val written = track.write(audio.pcmBytes, offset, len)
                if (written <= 0) break
                offset += written
            }

            // Wait smoothly for buffered tail frames to finish so the final word isn't clipped
            if (currentCoroutineContext().isActive && !playbackStopped) {
                val totalFrames = (offset / 2).toLong()
                val maxWaitMs = ((totalFrames * 1000L) / audio.sampleRateHz.toLong()) + 400L
                val deadline = System.currentTimeMillis() + maxWaitMs.coerceAtMost(8_000L)
                while (currentCoroutineContext().isActive && !playbackStopped && System.currentTimeMillis() < deadline) {
                    val head = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (head >= totalFrames) break
                    delay(35L)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "AudioTrack playback error", e)
        } finally {
            try {
                track.pause()
                track.flush()
                track.release()
            } catch (_: Exception) {
                // Safe teardown
            }
            if (activeTrack === track) {
                activeTrack = null
            }
        }
    }

    private fun requestAudioFocus() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Exception) {
            // Best-effort focus
        }
    }

    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
            // Safe abandon
        }
    }

    fun stop() {
        playbackStopped = true
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            try {
                track.pause()
                track.flush()
                track.stop()
            } catch (_: Exception) {
                // Safe interrupt
            }
        }
        abandonAudioFocus()
    }

    fun release() {
        stop()
        beepSilencer.forceRestore()
    }
}
