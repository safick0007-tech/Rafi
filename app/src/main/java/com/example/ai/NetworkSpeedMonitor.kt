package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Adaptive network profile that shrinks audio/vision/prompt payloads and favors fast
 * lite Gemini models automatically when the creator is on slow 2G/3G or weak cellular data.
 */
data class NetworkProfile(
    val isLowBandwidth: Boolean,
    val vadSampleRateHz: Int,
    val maxVisionDim: Int,
    val visionJpegQuality: Int,
    val historyTurnsLimit: Int,
    val preferFastModel: Boolean,
    val label: String
) {
    companion object {
        val FAST = NetworkProfile(
            isLowBandwidth = false,
            vadSampleRateHz = 16_000,
            maxVisionDim = 480,
            visionJpegQuality = 60,
            historyTurnsLimit = 8,
            preferFastModel = false,
            label = "HD Live"
        )

        val SLOW_2G_3G = NetworkProfile(
            isLowBandwidth = true,
            vadSampleRateHz = 16_000, // Keep 16kHz so Bengali consonants (শ/স/চ/ছ/খ/থ/ধ) stay razor-sharp
            maxVisionDim = 320,
            visionJpegQuality = 44,
            historyTurnsLimit = 4,
            preferFastModel = true,
            label = "2G/3G Turbo"
        )
    }
}

class NetworkSpeedMonitor(context: Context) {
    private val connectivityManager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun currentProfile(): NetworkProfile {
        return try {
            val network = connectivityManager.activeNetwork ?: return NetworkProfile.SLOW_2G_3G
            val caps = connectivityManager.getNetworkCapabilities(network) ?: return NetworkProfile.SLOW_2G_3G

            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            ) {
                return if (caps.linkDownstreamBandwidthKbps in 1..1_000) {
                    NetworkProfile.SLOW_2G_3G
                } else {
                    NetworkProfile.FAST
                }
            }

            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                val down = caps.linkDownstreamBandwidthKbps
                val up = caps.linkUpstreamBandwidthKbps
                val isSlow = (down in 1..2_500) || (up in 1..700)
                return if (isSlow) NetworkProfile.SLOW_2G_3G else NetworkProfile.FAST
            }

            NetworkProfile.FAST
        } catch (_: Exception) {
            NetworkProfile.FAST
        }
    }
}
