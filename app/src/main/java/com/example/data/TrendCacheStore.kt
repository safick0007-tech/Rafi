package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistent store for synced YouTube & Facebook trending Shorts/Reels and Long videos
 * so Riya (Research & Idea Agent) always remembers and references them across sessions.
 */
class TrendCacheStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _trends = MutableStateFlow(loadTrends())
    val trends: StateFlow<List<TrendingVideoItem>> = _trends.asStateFlow()

    private val _lastUpdatedMs = MutableStateFlow(prefs.getLong(KEY_LAST_UPDATED, 0L))
    val lastUpdatedMs: StateFlow<Long> = _lastUpdatedMs.asStateFlow()

    private val _lastNiche = MutableStateFlow(prefs.getString(KEY_LAST_NICHE, "").orEmpty())
    val lastNiche: StateFlow<String> = _lastNiche.asStateFlow()

    private val _isGrounded = MutableStateFlow(prefs.getBoolean(KEY_IS_GROUNDED, false))
    val isGrounded: StateFlow<Boolean> = _isGrounded.asStateFlow()

    fun replaceFetchedTrends(
        fetched: List<TrendingVideoItem>,
        niche: String,
        grounded: Boolean
    ) {
        val customKept = _trends.value.filter { it.isCustom }
        val merged = (customKept + fetched)
            .distinctBy { it.title.trim().lowercase() + "|" + it.platform.wire }
            .take(MAX_ITEMS)
        val now = System.currentTimeMillis()
        persist(merged, now, niche.trim(), grounded)
        _trends.value = merged
        _lastUpdatedMs.value = now
        _lastNiche.value = niche.trim()
        _isGrounded.value = grounded
    }

    fun addOrUpdateCustomTrend(item: TrendingVideoItem) {
        val updated = (listOf(item.copy(isCustom = true)) +
            _trends.value.filterNot { it.id == item.id || it.title.equals(item.title, ignoreCase = true) })
            .take(MAX_ITEMS)
        val now = System.currentTimeMillis()
        persist(updated, now, _lastNiche.value, _isGrounded.value)
        _trends.value = updated
        _lastUpdatedMs.value = now
    }

    fun removeTrend(id: String) {
        val updated = _trends.value.filterNot { it.id == id }
        persist(updated, _lastUpdatedMs.value, _lastNiche.value, _isGrounded.value)
        _trends.value = updated
    }

    fun clearTrends() {
        persist(emptyList(), 0L, "", false)
        _trends.value = emptyList()
        _lastUpdatedMs.value = 0L
        _lastNiche.value = ""
        _isGrounded.value = false
    }

    private fun persist(
        items: List<TrendingVideoItem>,
        updatedMs: Long,
        niche: String,
        grounded: Boolean
    ) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("platform", item.platform.wire)
                    put("format", item.format.wire)
                    put("creator", item.creatorOrChannel)
                    put("viewsSignal", item.viewsSignal)
                    put("hookAnalysis", item.hookAnalysis)
                    put("whyViral", item.whyViral)
                    put("remakeIdea", item.remakeIdea)
                    put("sourceUrl", item.sourceUrl)
                    put("isLiveGrounded", item.isLiveGrounded)
                    put("isCustom", item.isCustom)
                    put("fetchedAt", item.fetchedAt)
                }
            )
        }
        prefs.edit()
            .putString(KEY_TRENDS_JSON, arr.toString())
            .putLong(KEY_LAST_UPDATED, updatedMs)
            .putString(KEY_LAST_NICHE, niche)
            .putBoolean(KEY_IS_GROUNDED, grounded)
            .apply()
    }

    private fun loadTrends(): List<TrendingVideoItem> {
        val raw = prefs.getString(KEY_TRENDS_JSON, "[]") ?: "[]"
        val list = mutableListOf<TrendingVideoItem>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                if (title.isEmpty()) continue
                list.add(
                    TrendingVideoItem(
                        id = obj.optString("id").ifBlank { "trend_$i" },
                        title = title,
                        platform = TrendPlatform.fromWire(obj.optString("platform")),
                        format = TrendFormat.fromWire(obj.optString("format")),
                        creatorOrChannel = obj.optString("creator").trim(),
                        viewsSignal = obj.optString("viewsSignal").trim(),
                        hookAnalysis = obj.optString("hookAnalysis").trim(),
                        whyViral = obj.optString("whyViral").trim(),
                        remakeIdea = obj.optString("remakeIdea").trim(),
                        sourceUrl = obj.optString("sourceUrl").trim(),
                        isLiveGrounded = obj.optBoolean("isLiveGrounded", false),
                        isCustom = obj.optBoolean("isCustom", false),
                        fetchedAt = obj.optLong("fetchedAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return list
    }

    companion object {
        private const val PREFS_NAME = "creator_crew_trend_radar_prefs"
        private const val KEY_TRENDS_JSON = "trends_json"
        private const val KEY_LAST_UPDATED = "trends_last_updated_ms"
        private const val KEY_LAST_NICHE = "trends_last_niche"
        private const val KEY_IS_GROUNDED = "trends_is_grounded"
        private const val MAX_ITEMS = 24

        fun buildPromptContext(
            items: List<TrendingVideoItem>,
            isLowBandwidth: Boolean
        ): String {
            if (items.isEmpty()) return ""
            val maxCount = if (isLowBandwidth) 3 else 8
            val lines = items.take(maxCount).mapIndexed { idx, item ->
                val tag = "${item.platform.label} ${item.format.label}"
                val views = if (item.viewsSignal.isNotBlank()) " | ${item.viewsSignal}" else ""
                val src = if (item.isCustom) "[Saved by Host]" else if (item.isLiveGrounded) "[Live Web Trend]" else "[Trend]"
                val hook = if (!isLowBandwidth && item.hookAnalysis.isNotBlank()) {
                    " | Hook: ${item.hookAnalysis.take(90)}"
                } else {
                    ""
                }
                val remake = if (item.remakeIdea.isNotBlank()) {
                    " | Idea: ${item.remakeIdea.take(if (isLowBandwidth) 70 else 110)}"
                } else {
                    ""
                }
                "${idx + 1}. $src ($tag$views) \"${item.title}\"$hook$remake"
            }
            return lines.joinToString("\n")
        }
    }
}
