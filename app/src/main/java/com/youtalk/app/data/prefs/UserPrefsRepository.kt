package com.youtalk.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.youtalk.app.core.config.GeminiConfig
import com.youtalk.app.core.security.KeyStoreCrypto
import com.youtalk.app.core.theme.AccentColor
import com.youtalk.app.core.theme.SurfaceTheme
import com.youtalk.app.data.model.PlacementResult
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.youTalkDataStore: DataStore<Preferences> by preferencesDataStore(name = "youtalk_prefs")

data class AppPrefs(
    val hasApiKey: Boolean = false,
    val theme: SurfaceTheme = SurfaceTheme.DARK,
    val accent: AccentColor = AccentColor.YELLOW,
    val voice: String = GeminiConfig.DEFAULT_VOICE,
    val languageCode: String = GeminiConfig.DEFAULT_LANGUAGE_CODE,
    val showTranscriptDefault: Boolean = false,
    val placementCompleted: Boolean = false,
    val speakingLevel: String = "",
    val ideasDepth: String = "",
    val primaryFocus: String = "",
    val includeAudioInEval: Boolean = false,
    val evalPrimaryModel: String = "",
    val evalFallbackModel: String = "",
    val showLiveDiagnostics: Boolean = false,
    val audioRouteMode: String = "CALL_SCO",
    val outputGain: Float = 1.25f
) {
    val levelLabel: String
        get() = if (speakingLevel.isBlank() && ideasDepth.isBlank()) "Unrated" else "$speakingLevel · $ideasDepth"
}

class UserPrefsRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val apiKeyCipher = stringPreferencesKey("encrypted_api_key")
        val apiKeyIv = stringPreferencesKey("api_key_iv")
        val themeMode = stringPreferencesKey("theme_mode")
        val accentColor = stringPreferencesKey("accent_color")
        val voiceName = stringPreferencesKey("voice_name")
        val languageCode = stringPreferencesKey("language_code")
        val showTranscript = booleanPreferencesKey("default_show_transcript")
        val placementCompleted = booleanPreferencesKey("placement_completed")
        val speakingLevel = stringPreferencesKey("speaking_level")
        val ideasDepth = stringPreferencesKey("ideas_depth")
        val primaryFocus = stringPreferencesKey("primary_focus")
        val includeAudioInEval = booleanPreferencesKey("include_audio_in_eval")
        val evalPrimaryModel = stringPreferencesKey("eval_primary_model")
        val evalFallbackModel = stringPreferencesKey("eval_fallback_model")
        val showLiveDiagnostics = booleanPreferencesKey("show_live_diagnostics")
        val audioRouteMode = stringPreferencesKey("audio_route_mode")
        val outputGain = stringPreferencesKey("output_gain")
    }

    val prefs: Flow<AppPrefs> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { stored ->
            AppPrefs(
                hasApiKey = !stored[Keys.apiKeyCipher].isNullOrBlank() && !stored[Keys.apiKeyIv].isNullOrBlank(),
                theme = stored[Keys.themeMode]?.let { runCatching { SurfaceTheme.valueOf(it) }.getOrNull() }
                    ?: SurfaceTheme.DARK,
                accent = stored[Keys.accentColor]?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() }
                    ?: AccentColor.YELLOW,
                voice = stored[Keys.voiceName]?.takeIf { it.isNotBlank() } ?: GeminiConfig.DEFAULT_VOICE,
                languageCode = stored[Keys.languageCode]?.takeIf { it.isNotBlank() }
                    ?: GeminiConfig.DEFAULT_LANGUAGE_CODE,
                showTranscriptDefault = stored[Keys.showTranscript] ?: false,
                placementCompleted = stored[Keys.placementCompleted] ?: false,
                speakingLevel = stored[Keys.speakingLevel].orEmpty(),
                ideasDepth = stored[Keys.ideasDepth].orEmpty(),
                primaryFocus = stored[Keys.primaryFocus].orEmpty(),
                includeAudioInEval = stored[Keys.includeAudioInEval] ?: false,
                evalPrimaryModel = stored[Keys.evalPrimaryModel].orEmpty(),
                evalFallbackModel = stored[Keys.evalFallbackModel].orEmpty(),
                showLiveDiagnostics = stored[Keys.showLiveDiagnostics] ?: false,
                audioRouteMode = stored[Keys.audioRouteMode]?.takeIf { it.isNotBlank() } ?: "CALL_SCO",
                outputGain = stored[Keys.outputGain]?.toFloatOrNull() ?: 1.25f
            )
        }

    suspend fun current(): AppPrefs = prefs.first()

    suspend fun saveApiKey(apiKey: String): Boolean {
        val sealed = KeyStoreCrypto.encrypt(apiKey.trim()) ?: return false
        dataStore.edit { stored ->
            stored[Keys.apiKeyCipher] = sealed.cipherText
            stored[Keys.apiKeyIv] = sealed.iv
        }
        return true
    }

    suspend fun apiKey(): String? {
        val stored = dataStore.data.first()
        val cipher = stored[Keys.apiKeyCipher] ?: return null
        val iv = stored[Keys.apiKeyIv] ?: return null
        return KeyStoreCrypto.decrypt(cipher, iv)?.takeIf { it.isNotBlank() }
    }

    suspend fun maskedApiKey(): String {
        val key = apiKey() ?: return ""
        val tail = key.takeLast(4)
        return "••••$tail"
    }

    suspend fun removeApiKey() {
        dataStore.edit { stored ->
            stored.remove(Keys.apiKeyCipher)
            stored.remove(Keys.apiKeyIv)
        }
    }

    suspend fun setTheme(theme: SurfaceTheme) = dataStore.edit { it[Keys.themeMode] = theme.name }

    suspend fun setAccent(accent: AccentColor) = dataStore.edit { it[Keys.accentColor] = accent.name }

    suspend fun setVoice(voice: String) = dataStore.edit { it[Keys.voiceName] = voice.trim() }

    suspend fun setLanguageCode(code: String) = dataStore.edit { it[Keys.languageCode] = code.trim() }

    suspend fun setShowTranscriptDefault(show: Boolean) = dataStore.edit { it[Keys.showTranscript] = show }

    suspend fun setIncludeAudioInEval(include: Boolean) =
        dataStore.edit { it[Keys.includeAudioInEval] = include }

    suspend fun setEvalPrimaryModel(model: String) =
        dataStore.edit { it[Keys.evalPrimaryModel] = model.trim() }

    suspend fun setEvalFallbackModel(model: String) =
        dataStore.edit { it[Keys.evalFallbackModel] = model.trim() }

    suspend fun setShowLiveDiagnostics(show: Boolean) =
        dataStore.edit { it[Keys.showLiveDiagnostics] = show }

    suspend fun setAudioRouteMode(mode: String) =
        dataStore.edit { it[Keys.audioRouteMode] = mode }

    suspend fun setOutputGain(gain: Float) =
        dataStore.edit { it[Keys.outputGain] = gain.coerceIn(1.0f, 2.5f).toString() }

    suspend fun savePlacement(result: PlacementResult) {
        dataStore.edit { stored ->
            stored[Keys.placementCompleted] = true
            stored[Keys.speakingLevel] = result.speakingLevel
            stored[Keys.ideasDepth] = result.ideasDepth
            stored[Keys.primaryFocus] = result.primaryFocus
        }
    }

    suspend fun markPlacementSkipped() = dataStore.edit { stored ->
        stored[Keys.placementCompleted] = true
        stored[Keys.speakingLevel] = ""
        stored[Keys.ideasDepth] = ""
        stored[Keys.primaryFocus] = ""
    }

    suspend fun clearPlacement() = dataStore.edit { stored ->
        stored[Keys.placementCompleted] = false
        stored[Keys.speakingLevel] = ""
        stored[Keys.ideasDepth] = ""
        stored[Keys.primaryFocus] = ""
    }

    suspend fun clearEverything(keepApiKey: Boolean) {
        dataStore.edit { stored ->
            val cipher = stored[Keys.apiKeyCipher]
            val iv = stored[Keys.apiKeyIv]
            stored.clear()
            if (keepApiKey && cipher != null && iv != null) {
                stored[Keys.apiKeyCipher] = cipher
                stored[Keys.apiKeyIv] = iv
            }
        }
    }

    companion object {
        fun create(context: Context): UserPrefsRepository =
            UserPrefsRepository(context.applicationContext.youTalkDataStore)
    }
}
