package com.maro.youtalk.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

class SecureStorage(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "youtalk_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Fallback only if Keystore is corrupted on an emulator image
            context.getSharedPreferences("youtalk_secure_prefs_fallback", Context.MODE_PRIVATE)
        }
    }

    fun getApiKey(): String = prefs.getString(KEY_API_KEY, "").orEmpty()
    fun setApiKey(key: String) = prefs.edit().putString(KEY_API_KEY, key.trim()).apply()
    fun removeApiKey() = prefs.edit().remove(KEY_API_KEY).apply()

    fun loadSettings(): UserSettings {
        val theme = runCatching {
            SurfaceTheme.valueOf(prefs.getString(KEY_THEME, SurfaceTheme.DARK.name)!!)
        }.getOrDefault(SurfaceTheme.DARK)
        val accent = runCatching {
            AccentKey.valueOf(prefs.getString(KEY_ACCENT, AccentKey.YELLOW.name)!!)
        }.getOrDefault(AccentKey.YELLOW)
        val routeMode = runCatching {
            AudioRouteMode.valueOf(prefs.getString(KEY_ROUTE_MODE, AudioRouteMode.CALL_SCO.name)!!)
        }.getOrDefault(AudioRouteMode.CALL_SCO)
        return UserSettings(
            theme = theme,
            accent = accent,
            aiVoice = prefs.getString(KEY_AI_VOICE, ModelConfig.DEFAULT_VOICE) ?: ModelConfig.DEFAULT_VOICE,
            showTranscriptByDefault = prefs.getBoolean(KEY_DEFAULT_CAPTIONS, false),
            routeMode = routeMode,
            outputGain = prefs.getFloat(KEY_OUTPUT_GAIN, ModelConfig.DEFAULT_OUTPUT_GAIN).coerceIn(1.0f, 2.5f),
            aecEnabled = prefs.getBoolean(KEY_AEC, true),
            nsEnabled = prefs.getBoolean(KEY_NS, true),
            agcEnabled = prefs.getBoolean(KEY_AGC, false),
            primaryEvalModelId = prefs.getString(KEY_PRIMARY_EVAL, ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID)
                ?: ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID,
            fallbackEvalModelId = prefs.getString(KEY_FALLBACK_EVAL, ModelConfig.DEFAULT_FALLBACK_EVAL_MODEL_ID)
                ?: ModelConfig.DEFAULT_FALLBACK_EVAL_MODEL_ID,
            includeAudioInDebrief = prefs.getBoolean(KEY_INCLUDE_AUDIO, false),
            showLiveDiagnostics = prefs.getBoolean(KEY_SHOW_DIAG, false)
        )
    }

    fun saveSettings(s: UserSettings) {
        prefs.edit()
            .putString(KEY_THEME, s.theme.name)
            .putString(KEY_ACCENT, s.accent.name)
            .putString(KEY_AI_VOICE, s.aiVoice.trim().ifEmpty { ModelConfig.DEFAULT_VOICE })
            .putBoolean(KEY_DEFAULT_CAPTIONS, s.showTranscriptByDefault)
            .putString(KEY_ROUTE_MODE, s.routeMode.name)
            .putFloat(KEY_OUTPUT_GAIN, s.outputGain.coerceIn(1.0f, 2.5f))
            .putBoolean(KEY_AEC, s.aecEnabled)
            .putBoolean(KEY_NS, s.nsEnabled)
            .putBoolean(KEY_AGC, s.agcEnabled)
            .putString(KEY_PRIMARY_EVAL, s.primaryEvalModelId.trim().ifEmpty { ModelConfig.DEFAULT_PRIMARY_EVAL_MODEL_ID })
            .putString(KEY_FALLBACK_EVAL, s.fallbackEvalModelId.trim())
            .putBoolean(KEY_INCLUDE_AUDIO, s.includeAudioInDebrief)
            .putBoolean(KEY_SHOW_DIAG, s.showLiveDiagnostics)
            .apply()
    }

    fun savePlacement(profile: PlacementProfile) {
        val obj = JSONObject().apply {
            put("speakingLevel", profile.speakingLevel)
            put("ideasDepth", profile.ideasDepth)
            put("primaryFocus", profile.primaryFocus)
            put("rationale", profile.rationale)
        }
        prefs.edit().putString(KEY_PLACEMENT, obj.toString()).apply()
    }

    fun loadPlacement(): PlacementProfile? {
        val raw = prefs.getString(KEY_PLACEMENT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            PlacementProfile(
                speakingLevel = obj.optString("speakingLevel", "B1"),
                ideasDepth = obj.optString("ideasDepth", "B2+"),
                primaryFocus = obj.optString("primaryFocus", "Connect longer thoughts with fewer pauses"),
                rationale = obj.optString("rationale", "")
            )
        }.getOrNull()
    }

    fun saveLastTranscript(transcript: String, mode: PracticeMode, topic: String, durationSec: Int) {
        val obj = JSONObject().apply {
            put("transcript", transcript)
            put("mode", mode.name)
            put("topic", topic)
            put("durationSec", durationSec)
        }
        prefs.edit().putString(KEY_LAST_TRANSCRIPT, obj.toString()).apply()
    }

    fun loadLastTranscript(): PersistedTranscript? {
        val raw = prefs.getString(KEY_LAST_TRANSCRIPT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            PersistedTranscript(
                transcript = obj.optString("transcript", ""),
                mode = runCatching { PracticeMode.valueOf(obj.optString("mode")) }.getOrDefault(PracticeMode.FREE),
                topic = obj.optString("topic", ""),
                durationSec = obj.optInt("durationSec", 0)
            )
        }.getOrNull()
    }

    fun clearLastTranscript() {
        prefs.edit().remove(KEY_LAST_TRANSCRIPT).apply()
    }

    fun saveLastDebrief(result: DebriefResult) {
        val moments = JSONArray().apply {
            result.keyMoments.forEach { m ->
                put(JSONObject().apply {
                    put("originalPhrase", m.originalPhrase)
                    put("naturalPhrasing", m.naturalPhrasing)
                    put("reason", m.reason)
                })
            }
        }
        val vocabs = JSONArray().apply {
            result.vocabUpgrades.forEach { v ->
                put(JSONObject().apply {
                    put("basicPhrase", v.basicPhrase)
                    put("upgradedPhrase", v.upgradedPhrase)
                })
            }
        }
        val obj = JSONObject().apply {
            put("keyMoments", moments)
            put("vocabUpgrades", vocabs)
            put("nextSessionPrompt", result.nextSessionPrompt)
            put("modeLabel", result.modeLabel)
            put("durationSec", result.durationSec)
            put("warmUpOld", result.warmUpOld)
            put("warmUpNew", result.warmUpNew)
        }
        prefs.edit().putString(KEY_LAST_DEBRIEF, obj.toString()).apply()
    }

    fun loadLastDebrief(): DebriefResult? {
        val raw = prefs.getString(KEY_LAST_DEBRIEF, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val momentsArr = obj.optJSONArray("keyMoments") ?: JSONArray()
            val moments = (0 until momentsArr.length()).map { i ->
                val o = momentsArr.getJSONObject(i)
                KeyMoment(
                    originalPhrase = o.optString("originalPhrase"),
                    naturalPhrasing = o.optString("naturalPhrasing"),
                    reason = o.optString("reason")
                )
            }
            val vocabArr = obj.optJSONArray("vocabUpgrades") ?: JSONArray()
            val vocabs = (0 until vocabArr.length()).map { i ->
                val o = vocabArr.getJSONObject(i)
                VocabUpgrade(
                    basicPhrase = o.optString("basicPhrase"),
                    upgradedPhrase = o.optString("upgradedPhrase")
                )
            }
            DebriefResult(
                keyMoments = moments,
                vocabUpgrades = vocabs,
                nextSessionPrompt = obj.optString("nextSessionPrompt"),
                modeLabel = obj.optString("modeLabel", "Free Talk"),
                durationSec = obj.optInt("durationSec", 0),
                warmUpOld = obj.optString("warmUpOld", "“stop thinking”"),
                warmUpNew = obj.optString("warmUpNew", "“take a step back”")
            )
        }.getOrNull()
    }

    fun clearLocalData() {
        prefs.edit()
            .remove(KEY_PLACEMENT)
            .remove(KEY_LAST_DEBRIEF)
            .remove(KEY_LAST_TRANSCRIPT)
            .apply()
    }

    data class PersistedTranscript(
        val transcript: String,
        val mode: PracticeMode,
        val topic: String,
        val durationSec: Int
    )

    companion object {
        private const val KEY_API_KEY = "gemini_api_key"
        private const val KEY_THEME = "theme"
        private const val KEY_ACCENT = "accent"
        private const val KEY_AI_VOICE = "ai_voice"
        private const val KEY_DEFAULT_CAPTIONS = "default_captions"
        private const val KEY_ROUTE_MODE = "route_mode"
        private const val KEY_OUTPUT_GAIN = "output_gain"
        private const val KEY_AEC = "fx_aec"
        private const val KEY_NS = "fx_ns"
        private const val KEY_AGC = "fx_agc"
        private const val KEY_PRIMARY_EVAL = "primary_eval_model"
        private const val KEY_FALLBACK_EVAL = "fallback_eval_model"
        private const val KEY_INCLUDE_AUDIO = "include_audio_debrief"
        private const val KEY_SHOW_DIAG = "show_live_diagnostics"
        private const val KEY_PLACEMENT = "placement_profile"
        private const val KEY_LAST_DEBRIEF = "last_debrief"
        private const val KEY_LAST_TRANSCRIPT = "last_transcript"
    }
}
