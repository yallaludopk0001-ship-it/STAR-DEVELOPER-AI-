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
        require(provider in listOf("groq", "openai", "deepseek", "github"))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(provider, Base64.encodeToString(packed, Base64.NO_WRAP))
        if (provider != "github") editor.putString("active_provider", provider)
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
        if (prefs.getString("active_provider", "groq") == provider) editor.remove("active_provider")
        editor.apply()
    }

    fun hasAny(context: Context): Boolean =
        listOf("groq", "openai", "deepseek").any { get(context, it).isNotBlank() }

    fun active(context: Context): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val selected = prefs.getString("active_provider", "groq")?.takeIf { it in listOf("groq", "openai", "deepseek") } ?: "groq"
        val preferred = get(context, selected)
        if (preferred.isNotBlank()) return selected to preferred
        return listOf("groq", "openai", "deepseek")
            .filter { it != selected }
            .map { it to get(context, it) }
            .firstOrNull { it.second.isNotBlank() }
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
