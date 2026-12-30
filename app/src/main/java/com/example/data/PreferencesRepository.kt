package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.skills.SkillRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.skyDiveDataStore: DataStore<Preferences> by preferencesDataStore(name = "skydive_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val CURSOR_STYLE = stringPreferencesKey("cursor_style")
        val CURSOR_PALETTE = stringPreferencesKey("cursor_palette")
        val CURSOR_SIZE = floatPreferencesKey("cursor_size")
        val CURSOR_GLOW = floatPreferencesKey("cursor_glow")
        val CURSOR_SPEED = floatPreferencesKey("cursor_speed")
        val CURSOR_TRAILS = booleanPreferencesKey("cursor_trails")
        val CURSOR_GLOBAL_OVERLAY = booleanPreferencesKey("cursor_global_overlay")

        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val HANDS_FREE = booleanPreferencesKey("hands_free")
        val PERSONA_ID = stringPreferencesKey("persona_id")
        val CUSTOM_PROMPT = stringPreferencesKey("custom_prompt")
        val TEMPERATURE = floatPreferencesKey("ai_temperature")
        val MAX_TOKENS = intPreferencesKey("ai_max_tokens")
        val COMM_MODE = stringPreferencesKey("communication_mode")

        val ACTIVE_PROVIDER_ID = stringPreferencesKey("active_provider_id")
        val ENABLED_SKILLS = stringSetPreferencesKey("enabled_skill_ids")
    }

    val cursorConfig: Flow<CursorConfig> = context.skyDiveDataStore.data.map { prefs ->
        val styleName = prefs[Keys.CURSOR_STYLE] ?: CursorStyle.ORB.name
        val style = CursorStyle.entries.firstOrNull { it.name == styleName } ?: CursorStyle.ORB
        CursorConfig(
            style = style,
            paletteId = prefs[Keys.CURSOR_PALETTE] ?: "sky_cyan",
            sizeScale = (prefs[Keys.CURSOR_SIZE] ?: 1.0f).coerceIn(0.6f, 1.8f),
            glowIntensity = (prefs[Keys.CURSOR_GLOW] ?: 0.78f).coerceIn(0f, 1f),
            motionSpeed = (prefs[Keys.CURSOR_SPEED] ?: 1.0f).coerceIn(0.25f, 2.0f),
            showTrails = prefs[Keys.CURSOR_TRAILS] ?: true,
            globalOverlayEnabled = prefs[Keys.CURSOR_GLOBAL_OVERLAY] ?: true,
        )
    }

    val voiceConfig: Flow<VoiceConfig> = context.skyDiveDataStore.data.map { prefs ->
        val modeName = prefs[Keys.COMM_MODE] ?: CommunicationMode.HYBRID.name
        val mode = CommunicationMode.entries.firstOrNull { it.name == modeName } ?: CommunicationMode.HYBRID
        VoiceConfig(
            speechRate = (prefs[Keys.VOICE_RATE] ?: 1.0f).coerceIn(0.6f, 1.8f),
            pitch = (prefs[Keys.VOICE_PITCH] ?: 1.0f).coerceIn(0.6f, 1.6f),
            voiceName = prefs[Keys.VOICE_NAME] ?: "",
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "",
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            handsFreeLoop = prefs[Keys.HANDS_FREE] ?: true,
            personaId = prefs[Keys.PERSONA_ID] ?: PersonaPresets.first().id,
            customSystemPrompt = prefs[Keys.CUSTOM_PROMPT] ?: PersonaPresets.first().prompt,
            temperature = (prefs[Keys.TEMPERATURE] ?: 0.7f).coerceIn(0f, 1.5f),
            maxOutputTokens = (prefs[Keys.MAX_TOKENS] ?: 1024).coerceIn(256, 4096),
            communicationMode = mode,
        )
    }

    val activeProviderId: Flow<String> = context.skyDiveDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROVIDER_ID] ?: BUILTIN_PROVIDER_ID
    }

    val enabledSkills: Flow<Set<String>> = context.skyDiveDataStore.data.map { prefs ->
        prefs[Keys.ENABLED_SKILLS] ?: SkillRegistry.defaultEnabledIds()
    }

    suspend fun updateCursorConfig(transform: (CursorConfig) -> CursorConfig) {
        context.skyDiveDataStore.edit { prefs ->
            val currentStyleName = prefs[Keys.CURSOR_STYLE] ?: CursorStyle.ORB.name
            val current = CursorConfig(
                style = CursorStyle.entries.firstOrNull { it.name == currentStyleName } ?: CursorStyle.ORB,
                paletteId = prefs[Keys.CURSOR_PALETTE] ?: "sky_cyan",
                sizeScale = prefs[Keys.CURSOR_SIZE] ?: 1.0f,
                glowIntensity = prefs[Keys.CURSOR_GLOW] ?: 0.78f,
                motionSpeed = prefs[Keys.CURSOR_SPEED] ?: 1.0f,
                showTrails = prefs[Keys.CURSOR_TRAILS] ?: true,
                globalOverlayEnabled = prefs[Keys.CURSOR_GLOBAL_OVERLAY] ?: true,
            )
            val next = transform(current)
            prefs[Keys.CURSOR_STYLE] = next.style.name
            prefs[Keys.CURSOR_PALETTE] = next.paletteId
            prefs[Keys.CURSOR_SIZE] = next.sizeScale
            prefs[Keys.CURSOR_GLOW] = next.glowIntensity
            prefs[Keys.CURSOR_SPEED] = next.motionSpeed
            prefs[Keys.CURSOR_TRAILS] = next.showTrails
            prefs[Keys.CURSOR_GLOBAL_OVERLAY] = next.globalOverlayEnabled
        }
    }

    suspend fun updateVoiceConfig(transform: (VoiceConfig) -> VoiceConfig) {
        context.skyDiveDataStore.edit { prefs ->
            val modeName = prefs[Keys.COMM_MODE] ?: CommunicationMode.HYBRID.name
            val current = VoiceConfig(
                speechRate = prefs[Keys.VOICE_RATE] ?: 1.0f,
                pitch = prefs[Keys.VOICE_PITCH] ?: 1.0f,
                voiceName = prefs[Keys.VOICE_NAME] ?: "",
                languageTag = prefs[Keys.LANGUAGE_TAG] ?: "",
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
                handsFreeLoop = prefs[Keys.HANDS_FREE] ?: true,
                personaId = prefs[Keys.PERSONA_ID] ?: PersonaPresets.first().id,
                customSystemPrompt = prefs[Keys.CUSTOM_PROMPT] ?: PersonaPresets.first().prompt,
                temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
                maxOutputTokens = prefs[Keys.MAX_TOKENS] ?: 1024,
                communicationMode = CommunicationMode.entries.firstOrNull { it.name == modeName } ?: CommunicationMode.HYBRID,
            )
            val next = transform(current)
            prefs[Keys.VOICE_RATE] = next.speechRate
            prefs[Keys.VOICE_PITCH] = next.pitch
            prefs[Keys.VOICE_NAME] = next.voiceName
            prefs[Keys.LANGUAGE_TAG] = next.languageTag
            prefs[Keys.AUTO_SPEAK] = next.autoSpeakReplies
            prefs[Keys.HANDS_FREE] = next.handsFreeLoop
            prefs[Keys.PERSONA_ID] = next.personaId
            prefs[Keys.CUSTOM_PROMPT] = next.customSystemPrompt
            prefs[Keys.TEMPERATURE] = next.temperature
            prefs[Keys.MAX_TOKENS] = next.maxOutputTokens
            prefs[Keys.COMM_MODE] = next.communicationMode.name
        }
    }

    suspend fun setActiveProviderId(providerId: String) {
        context.skyDiveDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROVIDER_ID] = providerId
        }
    }

    suspend fun setSkillEnabled(skillId: String, enabled: Boolean) {
        context.skyDiveDataStore.edit { prefs ->
            val current = (prefs[Keys.ENABLED_SKILLS] ?: SkillRegistry.defaultEnabledIds()).toMutableSet()
            if (enabled) current.add(skillId) else current.remove(skillId)
            prefs[Keys.ENABLED_SKILLS] = current
        }
    }
}
