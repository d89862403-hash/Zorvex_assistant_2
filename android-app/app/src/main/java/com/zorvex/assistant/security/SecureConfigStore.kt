package com.zorvex.assistant.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.zorvex.assistant.BuildConfig
import org.json.JSONArray

/**
 * Android Keystore-backed encrypted storage (AES-256-GCM) for each user's
 * personal BYOK Gemini API key, feature states, and learned user preferences.
 */
class SecureConfigStore(context: Context) {

    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        prefs = EncryptedSharedPreferences.create(
            context,
            "zorvex_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getGeminiApiKey(): String = prefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()

    fun setGeminiApiKey(apiKey: String, validated: Boolean) {
        val clean = apiKey.trim()
        prefs.edit()
            .putString(KEY_GEMINI_API_KEY, clean)
            .putBoolean(KEY_GEMINI_VALIDATED, validated && clean.isNotEmpty())
            .apply()
    }

    fun isGeminiKeyValidated(): Boolean {
        val key = getGeminiApiKey()
        return key.isNotEmpty() && prefs.getBoolean(KEY_GEMINI_VALIDATED, false)
    }

    fun setGeminiKeyValidated(validated: Boolean) {
        prefs.edit().putBoolean(KEY_GEMINI_VALIDATED, validated && getGeminiApiKey().isNotEmpty()).apply()
    }

    fun removeGeminiApiKey() {
        prefs.edit()
            .remove(KEY_GEMINI_API_KEY)
            .putBoolean(KEY_GEMINI_VALIDATED, false)
            .apply()
    }

    fun getMaskedGeminiApiKey(): String = maskKey(getGeminiApiKey())

    fun getBackendUrl(): String {
        val raw = prefs.getString(KEY_BACKEND_URL, BuildConfig.ZORVEX_BACKEND_URL)
            ?.trim()
            ?.trimEnd('/')
            .orEmpty()
        return if (raw.isBlank()) "direct" else raw
    }

    fun setBackendUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        prefs.edit().putString(KEY_BACKEND_URL, if (clean.isBlank()) "direct" else clean).apply()
    }

    fun isDirectGeminiMode(): Boolean {
        val u = getBackendUrl().lowercase()
        return u == "direct" ||
            u.isBlank() ||
            u.contains("your-zorvex-backend.example.com") ||
            u.contains("ais-pre-vf5fuqsoq4gtedjiy3fhuw-758278205335")
    }

    fun getPreferredTextModel(): String =
        prefs.getString(KEY_TEXT_MODEL, DEFAULT_TEXT_MODEL)?.trim().takeUnless { it.isNullOrBlank() }
            ?: DEFAULT_TEXT_MODEL

    fun setPreferredTextModel(model: String) {
        val clean = model.removePrefix("models/").trim()
        if (clean.isNotEmpty()) {
            prefs.edit().putString(KEY_TEXT_MODEL, clean).apply()
        }
    }

    fun getPreferredLiveModel(): String =
        prefs.getString(KEY_LIVE_MODEL, DEFAULT_LIVE_MODEL)?.trim().takeUnless { it.isNullOrBlank() }
            ?: DEFAULT_LIVE_MODEL

    fun setPreferredLiveModel(model: String) {
        val clean = model.removePrefix("models/").trim()
        if (clean.isNotEmpty()) {
            prefs.edit().putString(KEY_LIVE_MODEL, clean).apply()
        }
    }

    fun getAuthToken(): String = prefs.getString(KEY_AUTH_TOKEN, "") ?: ""

    fun setAuthToken(token: String) {
        prefs.edit().putString(KEY_AUTH_TOKEN, token.trim()).apply()
    }

    fun clearAuthToken() {
        prefs.edit().remove(KEY_AUTH_TOKEN).apply()
    }

    // Real feature state preferences
    fun isTalkOverEnabled(): Boolean = prefs.getBoolean(KEY_TALK_OVER, true)
    fun setTalkOverEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_TALK_OVER, enabled).apply()

    fun isWaveInterruptEnabled(): Boolean = prefs.getBoolean(KEY_WAVE_INTERRUPT, false)
    fun setWaveInterruptEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_WAVE_INTERRUPT, enabled).apply()

    fun isPhoneSpeechEnabled(): Boolean = prefs.getBoolean(KEY_PHONE_SPEECH, false)
    fun setPhoneSpeechEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_PHONE_SPEECH, enabled).apply()

    fun isLocalCommandsEnabled(): Boolean = prefs.getBoolean(KEY_LOCAL_COMMANDS, true)
    fun setLocalCommandsEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_LOCAL_COMMANDS, enabled).apply()

    fun isWakeWordEnabled(): Boolean = prefs.getBoolean(KEY_WAKE_WORD, false)
    fun setWakeWordEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()

    fun isBackgroundEnabled(): Boolean = prefs.getBoolean(KEY_BACKGROUND, false)
    fun setBackgroundEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_BACKGROUND, enabled).apply()

    fun isLearningEnabled(): Boolean = prefs.getBoolean(KEY_LEARNING_ENABLED, false)
    fun setLearningEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_LEARNING_ENABLED, enabled).apply()

    fun recordLearnedPreference(note: String) {
        if (!isLearningEnabled()) return
        val clean = note.trim()
        if (clean.isEmpty()) return
        val current = getLearnedPreferences().toMutableList()
        current.removeAll { it.equals(clean, ignoreCase = true) }
        current.add(0, clean)
        val trimmed = current.take(15)
        prefs.edit().putString(KEY_LEARNED_NOTES, JSONArray(trimmed).toString()).apply()
    }

    fun getLearnedPreferences(): List<String> {
        val raw = prefs.getString(KEY_LEARNED_NOTES, "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optString(i).trim()
            if (item.isNotEmpty()) list.add(item)
        }
        return list
    }

    fun clearLearnedPreferences() {
        prefs.edit().remove(KEY_LEARNED_NOTES).apply()
    }

    companion object {
        private const val KEY_GEMINI_API_KEY = "user_gemini_api_key"
        private const val KEY_GEMINI_VALIDATED = "user_gemini_api_key_validated"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_AUTH_TOKEN = "backend_auth_token"
        private const val KEY_TEXT_MODEL = "preferred_text_model"
        private const val KEY_LIVE_MODEL = "preferred_live_model"

        const val DEFAULT_TEXT_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_LIVE_MODEL = "gemini-3.8-live"

        private const val KEY_TALK_OVER = "pref_talk_over"
        private const val KEY_WAVE_INTERRUPT = "pref_wave_interrupt"
        private const val KEY_PHONE_SPEECH = "pref_phone_speech"
        private const val KEY_LOCAL_COMMANDS = "pref_local_commands"
        private const val KEY_WAKE_WORD = "pref_wake_word"
        private const val KEY_BACKGROUND = "pref_background"
        private const val KEY_LEARNING_ENABLED = "pref_learning_enabled"
        private const val KEY_LEARNED_NOTES = "pref_learned_notes"

        fun maskKey(raw: String): String {
            val k = raw.trim()
            if (k.isEmpty()) return ""
            if (k.length <= 10) return "${k.take(2)}••••${k.takeLast(2)}"
            return "${k.take(4)}••••${k.takeLast(4)}"
        }
    }
}
