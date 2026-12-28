package com.example.ai

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

private const val BEEP_TAG = "MicBeepSilencer"

/**
 * Silences the Android SpeechRecognizer start/stop chime/beep cleanly while ensuring
 * media streams are ALWAYS restored before Gemini voice playback or teardown.
 */
class MicBeepSilencer(context: Context) {
    private val audioManager = context.applicationContext
        .getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val mutedStreams = mutableSetOf<Int>()
    private val savedVolumes = mutableMapOf<Int, Int>()
    private var restoreRunnable: Runnable? = null

    private val targetStreams = intArrayOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_SYSTEM
    )

    @Synchronized
    fun muteBrieflyForMicEvent(autoRestoreMs: Long = 900L) {
        cancelScheduledRestore()
        for (stream in targetStreams) {
            if (stream in mutedStreams) continue
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    if (!audioManager.isStreamMute(stream)) {
                        audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                        mutedStreams.add(stream)
                    }
                } else {
                    val current = audioManager.getStreamVolume(stream)
                    if (current > 0) {
                        savedVolumes[stream] = current
                        audioManager.setStreamVolume(stream, 0, 0)
                        mutedStreams.add(stream)
                    }
                }
            } catch (e: SecurityException) {
                Log.w(BEEP_TAG, "Cannot mute stream $stream due to DND policy", e)
            } catch (e: Exception) {
                Log.w(BEEP_TAG, "Mute skipped for stream $stream", e)
            }
        }
        val runnable = Runnable { forceRestore() }
        restoreRunnable = runnable
        mainHandler.postDelayed(runnable, autoRestoreMs)
    }

    @Synchronized
    fun scheduleRestoreAfter(delayMs: Long) {
        cancelScheduledRestore()
        val runnable = Runnable { forceRestore() }
        restoreRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    @Synchronized
    fun forceRestore() {
        cancelScheduledRestore()
        if (mutedStreams.isEmpty()) return
        val toRestore = mutedStreams.toList()
        mutedStreams.clear()
        for (stream in toRestore) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                } else {
                    savedVolumes.remove(stream)?.let { vol ->
                        audioManager.setStreamVolume(stream, vol, 0)
                    }
                }
            } catch (e: Exception) {
                Log.w(BEEP_TAG, "Restore failed for stream $stream", e)
            }
        }
        savedVolumes.clear()
    }

    private fun cancelScheduledRestore() {
        restoreRunnable?.let { mainHandler.removeCallbacks(it) }
        restoreRunnable = null
    }
}
