package com.example.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.AgentRole
import com.example.data.AgentTurn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "VoiceQueueManager"

class VoiceQueueManager(context: Context) {
    private val appContext = context.applicationContext
    @Volatile private var isReady = false
    @Volatile private var isReleased = false
    private var tts: TextToSpeech? = null
    private val femaleVoicePool = mutableListOf<Voice>()
    private val maleVoicePool = mutableListOf<Voice>()
    private val bengaliLocale = Locale("bn", "BD")
    private val bengaliFallbackLocale = Locale("bn", "IN")

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS && !isReleased) {
                    isReady = true
                    indexVoices()
                } else {
                    Log.w(TAG, "TextToSpeech init status=$status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize TextToSpeech", e)
        }
    }

    private fun indexVoices() {
        val engine = tts ?: return
        try {
            val allVoices = engine.voices.orEmpty()
                .filter { it.locale.language == "en" || it.locale.language == "bn" }
            allVoices.forEach { voice ->
                val name = voice.name.lowercase()
                val looksFemale = name.contains("female") || name.contains("sfg") ||
                    name.contains("f-") || name.contains("iob") || name.contains("tpd")
                val looksMale = name.contains("male") || name.contains("iom") ||
                    name.contains("m-") || name.contains("tpc") || name.contains("rjs")
                when {
                    looksFemale -> femaleVoicePool.add(voice)
                    looksMale -> maleVoicePool.add(voice)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enumerate TTS voices", e)
        }
    }

    private fun selectLocaleFor(language: String): Locale {
        val engine = tts ?: return Locale.US
        if (language == "BN") {
            val bdCheck = engine.isLanguageAvailable(bengaliLocale)
            if (bdCheck >= TextToSpeech.LANG_AVAILABLE) return bengaliLocale
            val inCheck = engine.isLanguageAvailable(bengaliFallbackLocale)
            if (inCheck >= TextToSpeech.LANG_AVAILABLE) return bengaliFallbackLocale
        }
        return Locale.US
    }

    private fun selectVoiceFor(role: AgentRole, locale: Locale): Voice? {
        val pool = if (role.prefersFemaleVoice) femaleVoicePool else maleVoicePool
        val langMatch = pool.filter { it.locale.language == locale.language }
        if (langMatch.isNotEmpty()) {
            val idx = role.ordinal % langMatch.size
            return langMatch[idx]
        }
        return null
    }

    suspend fun speakTurnsSequentially(
        turns: List<AgentTurn>,
        voiceEnabled: Boolean,
        onActiveTurn: (AgentTurn) -> Unit,
        onAllDone: () -> Unit
    ) {
        try {
            for (turn in turns) {
                onActiveTurn(turn)
                if (voiceEnabled && isReady && !isReleased) {
                    speakSingleTurn(turn)
                } else {
                    // Readable pacing when voice output is muted or TTS unavailable
                    val readDuration = (turn.text.length * 36L).coerceIn(1800L, 4800L)
                    delay(readDuration)
                }
            }
        } catch (e: CancellationException) {
            stop()
            throw e
        } finally {
            onAllDone()
        }
    }

    private suspend fun speakSingleTurn(turn: AgentTurn) = withContext(Dispatchers.Main) {
        val engine = tts ?: return@withContext
        val utteranceId = "cc_${turn.agent.id}_${UUID.randomUUID()}"
        val locale = selectLocaleFor(turn.language)
        try {
            engine.language = locale
            selectVoiceFor(turn.agent, locale)?.let { engine.voice = it }
            engine.setPitch(turn.agent.ttsPitch)
            engine.setSpeechRate(turn.agent.ttsRate)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to apply persona voice config for ${turn.agent.displayName}", e)
        }

        suspendCancellableCoroutine<Unit> { continuation ->
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) {
                    if (id == utteranceId && continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
            })

            val queued = engine.speak(
                turn.text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                utteranceId
            )
            if (queued != TextToSpeech.SUCCESS && continuation.isActive) {
                continuation.resume(Unit)
            }

            continuation.invokeOnCancellation {
                try {
                    engine.stop()
                } catch (_: Exception) {
                    // Ignore stop failures on teardown
                }
            }
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Safe stop
        }
    }

    fun release() {
        isReleased = true
        isReady = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // Safe shutdown
        }
        tts = null
    }
}
