package com.taocrypt.micmask

import micmask.core.PostFxPreset
import micmask.core.PostFxSettings
import org.json.JSONException
import org.json.JSONObject

/** Shared by the settings preference and the optional tail of the live tune parcel. */
internal object PostFxConfig {
    const val PREF_KEY = "post_processing"

    fun encode(settings: PostFxSettings): String = with(settings) {
        JSONObject().put("enabled", enabled)
            .put("gateEnabled", gateEnabled).put("gateThresholdDb", gateThresholdDb.toDouble())
            .put("compressorEnabled", compressorEnabled).put("compressorThresholdDb", compressorThresholdDb.toDouble())
            .put("compressorRatio", compressorRatio.toDouble())
            .put("eqEnabled", eqEnabled).put("eqPreset", eqPreset?.id ?: "custom")
            .put("eqGains", org.json.JSONArray(eqGains))
            .put("outputGainDb", outputGainDb.toDouble())
            .toString()
    }

    fun decode(raw: String?): PostFxSettings {
        if (raw.isNullOrEmpty()) return PostFxSettings()
        val json = try { JSONObject(raw) } catch (_: JSONException) { return PostFxSettings() }
        fun number(key: String, default: Float, min: Float, max: Float): Float =
            json.optDouble(key, default.toDouble()).toFloat().let { if (it.isFinite()) it.coerceIn(min, max) else default }
        val id = json.optString("eqPreset", PostFxPreset.FLAT.id)
        val preset = if (id == "custom") null else PostFxPreset.entries.find { it.id == id } ?: PostFxPreset.FLAT
        val gains = json.optJSONArray("eqGains")
        return PostFxSettings(
            enabled = json.optBoolean("enabled", false),
            gateEnabled = json.optBoolean("gateEnabled", true),
            gateThresholdDb = number("gateThresholdDb", -50f, -80f, -20f),
            compressorEnabled = json.optBoolean("compressorEnabled", true),
            compressorThresholdDb = number("compressorThresholdDb", -20f, -60f, 0f),
            compressorRatio = number("compressorRatio", 4f, 1f, 20f),
            eqEnabled = json.optBoolean("eqEnabled", true),
            eqPreset = preset,
            eqGains = preset?.gains ?: List(PostFxPreset.frequencies.size) { i ->
                val db = gains?.optDouble(i, 0.0)?.toFloat() ?: 0f
                if (db.isFinite()) db.coerceIn(-12f, 12f) else 0f
            },
            outputGainDb = number("outputGainDb", 0f, -12f, 12f),
        )
    }
}
