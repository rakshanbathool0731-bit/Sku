package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "ApiKeyVault"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEY_ALIAS = "skydive_api_key_vault_aes"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val PREFS_NAME = "skydive_encrypted_vault"
private const val KEY_PROFILES_JSON = "provider_profiles_v1"
private const val KEY_SECRET_PREFIX = "enc_secret_"

class ApiKeyVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow<List<AiProviderProfile>>(loadProfilesInternal())
    val profiles: StateFlow<List<AiProviderProfile>> = _profiles.asStateFlow()

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(payload: String): String? {
        return try {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt stored API key", e)
            null
        }
    }

    private fun loadProfilesInternal(): List<AiProviderProfile> {
        val result = mutableListOf(builtInGeminiProfile())
        val raw = prefs.getString(KEY_PROFILES_JSON, null) ?: return result
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id")
                if (id.isBlank() || id == BUILTIN_PROVIDER_ID) continue
                val typeName = obj.optString("type", AiProviderType.OPENAI.name)
                val type = AiProviderType.entries.firstOrNull { it.name == typeName }
                    ?: AiProviderType.CUSTOM_OPENAI
                val hasKey = prefs.contains("$KEY_SECRET_PREFIX$id")
                result.add(
                    AiProviderProfile(
                        id = id,
                        label = obj.optString("label", type.displayName),
                        type = type,
                        baseUrl = obj.optString("baseUrl", type.defaultBaseUrl),
                        model = obj.optString("model", type.defaultModel),
                        hasApiKey = hasKey,
                        maskedKey = obj.optString("maskedKey", if (hasKey) "••••" else "Not set"),
                        isBuiltIn = false,
                        lastTestStatus = if (obj.has("lastTestStatus") && !obj.isNull("lastTestStatus")) {
                            obj.optString("lastTestStatus")
                        } else null,
                        lastTestSuccess = if (obj.has("lastTestSuccess") && !obj.isNull("lastTestSuccess")) {
                            obj.optBoolean("lastTestSuccess")
                        } else null,
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse provider profiles", e)
        }
        return result
    }

    private fun persistProfiles(list: List<AiProviderProfile>) {
        val array = JSONArray()
        list.filter { !it.isBuiltIn }.forEach { profile ->
            val obj = JSONObject().apply {
                put("id", profile.id)
                put("label", profile.label)
                put("type", profile.type.name)
                put("baseUrl", profile.baseUrl)
                put("model", profile.model)
                put("maskedKey", profile.maskedKey)
                put("lastTestStatus", profile.lastTestStatus)
                put("lastTestSuccess", profile.lastTestSuccess)
            }
            array.put(obj)
        }
        prefs.edit { putString(KEY_PROFILES_JSON, array.toString()) }
        _profiles.value = list
    }

    suspend fun saveProvider(
        existingId: String?,
        label: String,
        type: AiProviderType,
        baseUrl: String,
        model: String,
        newApiKey: String,
    ): Result<AiProviderProfile> = withContext(Dispatchers.IO) {
        val validatedUrl = EndpointValidator.validateHttpsEndpoint(baseUrl)
        if (validatedUrl.isFailure) {
            return@withContext Result.failure(
                validatedUrl.exceptionOrNull() ?: IllegalArgumentException("Invalid endpoint URL.")
            )
        }
        val cleanModel = model.trim()
        if (cleanModel.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Model name is required."))
        }
        val id = existingId ?: UUID.randomUUID().toString()
        val trimmedKey = newApiKey.trim()
        val editor = prefs.edit()
        val masked: String
        val hasKey: Boolean

        if (trimmedKey.isNotEmpty()) {
            try {
                editor.putString("$KEY_SECRET_PREFIX$id", encrypt(trimmedKey))
                masked = maskApiKey(trimmedKey)
                hasKey = true
            } catch (e: Exception) {
                Log.e(TAG, "Keystore encryption failed", e)
                return@withContext Result.failure(
                    IllegalStateException("Could not encrypt API key safely on this device.")
                )
            }
        } else {
            val prev = _profiles.value.firstOrNull { it.id == id }
            if (prev == null || !prev.hasApiKey) {
                return@withContext Result.failure(IllegalArgumentException("Enter an API key for this provider."))
            }
            masked = prev.maskedKey
            hasKey = true
        }
        editor.apply()

        val saved = AiProviderProfile(
            id = id,
            label = label.trim().ifEmpty { type.displayName },
            type = type,
            baseUrl = validatedUrl.getOrThrow(),
            model = cleanModel,
            hasApiKey = hasKey,
            maskedKey = masked,
            isBuiltIn = false,
            lastTestStatus = null,
            lastTestSuccess = null,
        )

        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = saved
        } else {
            current.add(saved)
        }
        persistProfiles(current)
        Result.success(saved)
    }

    suspend fun getApiKey(providerId: String): String? = withContext(Dispatchers.IO) {
        if (providerId == BUILTIN_PROVIDER_ID) return@withContext null
        val enc = prefs.getString("$KEY_SECRET_PREFIX$providerId", null) ?: return@withContext null
        decrypt(enc)
    }

    suspend fun updateTestStatus(
        providerId: String,
        success: Boolean,
        status: String,
    ) = withContext(Dispatchers.IO) {
        val updated = _profiles.value.map { profile ->
            if (profile.id == providerId) {
                profile.copy(lastTestSuccess = success, lastTestStatus = status)
            } else {
                profile
            }
        }
        persistProfiles(updated)
    }

    suspend fun deleteProvider(providerId: String) = withContext(Dispatchers.IO) {
        if (providerId == BUILTIN_PROVIDER_ID) return@withContext
        prefs.edit { remove("$KEY_SECRET_PREFIX$providerId") }
        val updated = _profiles.value.filterNot { it.id == providerId }
        persistProfiles(updated)
    }

    suspend fun clearAllCredentials() = withContext(Dispatchers.IO) {
        prefs.edit {
            _profiles.value.filter { !it.isBuiltIn }.forEach { p ->
                remove("$KEY_SECRET_PREFIX${p.id}")
            }
            remove(KEY_PROFILES_JSON)
        }
        _profiles.value = listOf(builtInGeminiProfile())
    }

    fun getProfileOrBuiltIn(providerId: String): AiProviderProfile =
        _profiles.value.firstOrNull { it.id == providerId } ?: builtInGeminiProfile()
}
