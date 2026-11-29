package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiSpeedProfile
import com.example.model.AssistantLanguage
import com.example.model.AssistantSettings
import com.example.model.ListeningMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "selam_voice_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BACKGROUND_SERVICE = booleanPreferencesKey("background_service_enabled")
        val SHAKE_TO_WAKE = booleanPreferencesKey("shake_to_wake_enabled")
        val SHAKE_SENSITIVITY = floatPreferencesKey("shake_sensitivity")
        val VOICE_FEEDBACK = booleanPreferencesKey("voice_feedback_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive_actions")
        val DARK_HIGH_CONTRAST = booleanPreferencesKey("dark_high_contrast")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val LISTENING_MODE = stringPreferencesKey("listening_mode")
        val AI_SPEED_PROFILE = stringPreferencesKey("ai_speed_profile")
        val AUTO_STOP_SILENCE = booleanPreferencesKey("auto_stop_on_silence")
        val SUPPORTED_CREATOR_UIDS = stringSetPreferencesKey("supported_creator_uids")
    }

    val supportedCreatorUidsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.SUPPORTED_CREATOR_UIDS] ?: emptySet()
    }

    val settingsFlow: Flow<AssistantSettings> = context.dataStore.data.map { prefs ->
        AssistantSettings(
            backgroundServiceEnabled = prefs[Keys.BACKGROUND_SERVICE] ?: true,
            shakeToWakeEnabled = prefs[Keys.SHAKE_TO_WAKE] ?: true,
            shakeSensitivity = prefs[Keys.SHAKE_SENSITIVITY] ?: 0.55f,
            voiceFeedbackEnabled = prefs[Keys.VOICE_FEEDBACK] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 0.95f,
            confirmSensitiveActions = prefs[Keys.CONFIRM_SENSITIVE] ?: true,
            darkHighContrast = prefs[Keys.DARK_HIGH_CONTRAST] ?: true,
            preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE]?.let {
                runCatching { AssistantLanguage.valueOf(it) }.getOrNull()
            } ?: AssistantLanguage.AMHARIC,
            listeningMode = prefs[Keys.LISTENING_MODE]?.let {
                runCatching { ListeningMode.valueOf(it) }.getOrNull()
            } ?: ListeningMode.SPEECH_RECOGNIZER,
            aiSpeedProfile = prefs[Keys.AI_SPEED_PROFILE]?.let {
                runCatching { AiSpeedProfile.valueOf(it) }.getOrNull()
            } ?: AiSpeedProfile.ULTRA_FAST,
            autoStopOnSilence = prefs[Keys.AUTO_STOP_SILENCE] ?: true
        )
    }

    suspend fun setBackgroundServiceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_SERVICE] = enabled }
    }

    suspend fun setShakeToWakeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHAKE_TO_WAKE] = enabled }
    }

    suspend fun setShakeSensitivity(value: Float) {
        context.dataStore.edit { it[Keys.SHAKE_SENSITIVITY] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setVoiceFeedbackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_FEEDBACK] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.5f) }
    }

    suspend fun setConfirmSensitiveActions(confirm: Boolean) {
        context.dataStore.edit { it[Keys.CONFIRM_SENSITIVE] = confirm }
    }

    suspend fun setDarkHighContrast(dark: Boolean) {
        context.dataStore.edit { it[Keys.DARK_HIGH_CONTRAST] = dark }
    }

    suspend fun setPreferredLanguage(language: AssistantLanguage) {
        context.dataStore.edit { it[Keys.PREFERRED_LANGUAGE] = language.name }
    }

    suspend fun setListeningMode(mode: ListeningMode) {
        context.dataStore.edit { it[Keys.LISTENING_MODE] = mode.name }
    }

    suspend fun setAiSpeedProfile(profile: AiSpeedProfile) {
        context.dataStore.edit { it[Keys.AI_SPEED_PROFILE] = profile.name }
    }

    suspend fun setAutoStopOnSilence(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_STOP_SILENCE] = enabled }
    }

    suspend fun markCreatorSupportedLocal(uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SUPPORTED_CREATOR_UIDS] ?: emptySet()
            prefs[Keys.SUPPORTED_CREATOR_UIDS] = current + cleanUid
        }
    }
}
