package com.stardeveloperai.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts provider credentials with a non-exportable Android Keystore AES key.
 * Only the ciphertext and IV are persisted in app-private preferences.
 */
object ApiKeyStore {
    private const val PREFS = "star_secure_provider_keys"
    private const val ALIAS = "star_developer_ai_api_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun save(context: Context, provider: String, value: String) {
        require(provider in listOf("groq", "openai", "deepseek", "gemini", "openrouter", "github"))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(provider, Base64.encodeToString(packed, Base64.NO_WRAP))
        if (provider != "github") {
            val current = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString("active_provider", null)
            if (current.isNullOrBlank() || get(context, current).isBlank()) {
                editor.putString("active_provider", provider)
            }
        }
        editor.apply()
    }

    fun get(context: Context, provider: String): String {
        val packedText = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(provider, null) ?: return ""
        return try {
            val packed = Base64.decode(packedText, Base64.NO_WRAP)
            if (packed.size <= 12) return ""
            val iv = packed.copyOfRange(0, 12)
            val ciphertext = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun remove(context: Context, provider: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit().remove(provider)
        if (prefs.getString("active_provider", null) == provider) editor.remove("active_provider")
        editor.apply()
    }

    private val aiProviders = listOf("groq", "openai", "deepseek", "gemini", "openrouter")

    fun savedProviders(context: Context): List<String> =
        aiProviders.filter { get(context, it).isNotBlank() }

    fun selectedProvider(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("active_provider", null)
            ?.takeIf { it in aiProviders && get(context, it).isNotBlank() }

    fun setActiveProvider(context: Context, provider: String): Boolean {
        if (provider !in aiProviders || get(context, provider).isBlank()) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("active_provider", provider).apply()
        return true
    }

    fun hasAny(context: Context): Boolean = savedProviders(context).isNotEmpty()

    fun active(context: Context): Pair<String, String>? {
        val selected = selectedProvider(context) ?: return null
        return selected to get(context, selected)
    }

    fun setModel(context: Context, provider: String, model: String) {
        require(provider in aiProviders && model.isNotBlank())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("model_$provider", model).apply()
    }

    fun model(context: Context, provider: String): String {
        val defaults = mapOf(
            "groq" to "openai/gpt-oss-120b",
            "openai" to "gpt-4o-mini",
            "deepseek" to "deepseek-chat",
            "gemini" to "gemini-4-hydrogen",
            "openrouter" to "openrouter/free"
        )
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("model_$provider", defaults[provider]) ?: defaults[provider].orEmpty()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
