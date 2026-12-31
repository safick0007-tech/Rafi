package com.example.ai

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.TargetLanguage

private const val GOOGLE_VOICE_TAG = "GoogleLiveVoice"

/**
 * Exact AI-Studio / Google-Voice-Typing style live streaming speech engine.
 * Uses Android's native Google SpeechRecognizer (`bn-BD` / `bn-IN` / `en-US`) with:
 * - REAL-TIME word-by-word Bengali partial results straight into the live caption bar
 * - Zero WAV upload delay (sends tiny UTF-8 text instantly to Groq/Gemini!)
 * - Automatic MicBeepSilencer around start/stop (never touches STREAM_MUSIC Gemini TTS!)
 * - Safe automatic fallback flag (`isAvailable`) for devices without Google Speech Services
 */
class GoogleLiveVoiceEngine(
    context: Context,
    private val beepSilencer: MicBeepSilencer,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onRmsLevel: (Float) -> Unit,
    private val onHearingChanged: (Boolean) -> Unit,
    private val onListeningStateChanged: (Boolean) -> Unit,
    private val onSoftError: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var desiredRunning = false
    private var currentlyListening = false
    private var activeLanguage: TargetLanguage = TargetLanguage.BN
    private var lastPartialText: String = ""
    private var restartRunnable: Runnable? = null

    fun isAvailable(): Boolean = try {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    } catch (_: Exception) {
        false
    }

    fun start(language: TargetLanguage) {
        mainHandler.post {
            activeLanguage = language
            desiredRunning = true
            cancelRestart()
            beginListeningInternal()
        }
    }

    fun updateLanguage(language: TargetLanguage) {
        activeLanguage = language
    }

    fun stop() {
        mainHandler.post {
            desiredRunning = false
            cancelRestart()
            lastPartialText = ""
            onHearingChanged(false)
            onRmsLevel(0f)
            stopRecognizerInternal(destroy = true)
            onListeningStateChanged(false)
        }
    }

    fun pauseForPlayback() {
        mainHandler.post {
            cancelRestart()
            lastPartialText = ""
            onHearingChanged(false)
            onRmsLevel(0f)
            stopRecognizerInternal(destroy = false)
            onListeningStateChanged(false)
        }
    }

    private fun createBestRecognizer(): SpeechRecognizer? {
        // Prefer Google's own recognition service for exact AI-Studio / Gboard Bengali accuracy
        return try {
            val googleComponent = findGoogleRecognitionComponent()
            if (googleComponent != null) {
                SpeechRecognizer.createSpeechRecognizer(appContext, googleComponent)
            } else {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            }
        } catch (e: Exception) {
            Log.w(GOOGLE_VOICE_TAG, "Preferred recognizer failed, using default: ${e.message}")
            try {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            } catch (e2: Exception) {
                Log.e(GOOGLE_VOICE_TAG, "SpeechRecognizer unavailable: ${e2.message}")
                null
            }
        }
    }

    private fun findGoogleRecognitionComponent(): ComponentName? {
        return try {
            val intent = Intent("android.speech.RecognitionService")
            val services = appContext.packageManager.queryIntentServices(intent, PackageManager.MATCH_DEFAULT_ONLY)
            val preferredPackages = listOf(
                "com.google.android.tts",
                "com.google.android.googlequicksearchbox",
                "com.google.android.as"
            )
            for (pkg in preferredPackages) {
                val match = services.firstOrNull { it.serviceInfo.packageName == pkg }
                if (match != null) {
                    return ComponentName(match.serviceInfo.packageName, match.serviceInfo.name)
                }
            }
            services.firstOrNull()?.let { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
        } catch (_: Exception) {
            null
        }
    }

    private fun beginListeningInternal() {
        if (!desiredRunning) return
        if (currentlyListening) return

        if (recognizer == null) {
            val rec = createBestRecognizer()
            if (rec == null) {
                desiredRunning = false
                onListeningStateChanged(false)
                onSoftError("Google Voice service unavailable")
                return
            }
            rec.setRecognitionListener(createListener())
            recognizer = rec
        }

        val langTag = if (activeLanguage == TargetLanguage.EN) "en-US" else "bn-BD"
        val supported = if (activeLanguage == TargetLanguage.EN) {
            arrayListOf("en-US", "en-IN", "bn-BD")
        } else {
            arrayListOf("bn-BD", "bn-IN", "en-US")
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", supported.toTypedArray())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Snappy end-of-speech matching AI Studio's quick send
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 220L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
        }

        lastPartialText = ""
        try {
            beepSilencer.muteBrieflyForMicEvent(750L)
            recognizer?.startListening(intent)
            currentlyListening = true
            onListeningStateChanged(true)
        } catch (e: Exception) {
            Log.w(GOOGLE_VOICE_TAG, "startListening error: ${e.message}")
            currentlyListening = false
            stopRecognizerInternal(destroy = true)
            scheduleRestart(600L)
        }
    }

    private fun stopRecognizerInternal(destroy: Boolean) {
        currentlyListening = false
        val rec = recognizer ?: return
        try {
            beepSilencer.muteBrieflyForMicEvent(500L)
            rec.cancel()
        } catch (_: Exception) {
            // Safe cancel
        }
        if (destroy) {
            recognizer = null
            try {
                rec.destroy()
            } catch (_: Exception) {
                // Safe destroy
            }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelRestart()
        if (!desiredRunning) return
        val r = Runnable {
            if (desiredRunning && !currentlyListening) {
                beginListeningInternal()
            }
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun cancelRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun createListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            currentlyListening = true
            onListeningStateChanged(true)
        }

        override fun onBeginningOfSpeech() {
            onHearingChanged(true)
        }

        override fun onRmsChanged(rmsdB: Float) {
            // Android SpeechRecognizer rmsdB typically spans -2..10 dB
            val norm = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
            onRmsLevel(norm)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            onHearingChanged(false)
            onRmsLevel(0f)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val best = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (best.isNotEmpty() && best != lastPartialText) {
                lastPartialText = best
                onHearingChanged(true)
                onPartialTranscript(best)
            }
        }

        override fun onResults(results: Bundle?) {
            currentlyListening = false
            onHearingChanged(false)
            onRmsLevel(0f)
            val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = candidates.firstOrNull { it.isNotBlank() }?.trim()
                ?: lastPartialText.trim()
            lastPartialText = ""
            if (best.isNotEmpty()) {
                // Hand crisp final Bengali/English text straight to ViewModel (0ms WAV upload!)
                desiredRunning = false
                onListeningStateChanged(false)
                onFinalTranscript(best)
            } else if (desiredRunning) {
                scheduleRestart(380L)
            }
        }

        override fun onError(error: Int) {
            currentlyListening = false
            onHearingChanged(false)
            onRmsLevel(0f)
            val fallbackPartial = lastPartialText.trim()
            lastPartialText = ""

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (fallbackPartial.isNotEmpty()) {
                        desiredRunning = false
                        onListeningStateChanged(false)
                        onFinalTranscript(fallbackPartial)
                    } else if (desiredRunning) {
                        scheduleRestart(420L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    stopRecognizerInternal(destroy = true)
                    scheduleRestart(750L)
                }
                SpeechRecognizer.ERROR_CLIENT -> {
                    if (desiredRunning) {
                        scheduleRestart(550L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    desiredRunning = false
                    onListeningStateChanged(false)
                    onSoftError("Microphone permission required.")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onListeningStateChanged(false)
                    if (desiredRunning) {
                        onSoftError("Weak network — trying again…")
                        scheduleRestart(1200L)
                    }
                }
                else -> {
                    Log.w(GOOGLE_VOICE_TAG, "SpeechRecognizer error code=$error")
                    if (desiredRunning) {
                        stopRecognizerInternal(destroy = true)
                        scheduleRestart(650L)
                    } else {
                        onListeningStateChanged(false)
                    }
                }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun release() {
        stop()
        mainHandler.removeCallbacksAndMessages(null)
    }
}
