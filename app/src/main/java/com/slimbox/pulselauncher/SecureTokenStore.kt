package com.slimbox.pulselauncher

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the GitHub update token encrypted with an AES key protected by Android Keystore.
 * The encrypted preferences file is excluded from Android backup/device transfer.
 */
class SecureTokenStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAndMigrate(legacyPrefs: SharedPreferences): String {
        val encrypted = prefs.getString(TOKEN_KEY, null)
        if (!encrypted.isNullOrBlank()) {
            return try {
                decrypt(encrypted)
            } catch (_: Exception) {
                // A restored ciphertext without its original Keystore key cannot be decrypted.
                prefs.edit().remove(TOKEN_KEY).apply()
                ""
            }
        }

        val legacyToken = legacyPrefs.getString(LEGACY_TOKEN_KEY, "").orEmpty()
        legacyPrefs.edit().remove(LEGACY_TOKEN_KEY).apply()
        if (legacyToken.isNotBlank()) save(legacyToken)
        return legacyToken
    }

    fun save(token: String) {
        if (token.isBlank()) {
            prefs.edit().remove(TOKEN_KEY).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val packed = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(ciphertext, 0, packed, iv.size, ciphertext.size)
        prefs.edit().putString(TOKEN_KEY, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    fun clear() {
        prefs.edit().remove(TOKEN_KEY).apply()
    }

    private fun decrypt(encoded: String): String {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > GCM_IV_BYTES) { "Invalid encrypted token" }
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return keyStore.getKey(KEY_ALIAS, null) as SecretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "secure_update_token"
        const val TOKEN_KEY = "encrypted_token"
        const val LEGACY_TOKEN_KEY = "s_update_token"
        const val KEY_ALIAS = "slimbox_update_token_aes"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
    }
}

/**
 * Moves existing launcher settings to a backup-safe preferences file.
 * The legacy file is excluded from backups because older versions stored the OTA token there.
 */
fun migrateLauncherPreferences(
    legacyPrefs: SharedPreferences,
    currentPrefs: SharedPreferences
) {
    const val MIGRATION_KEY = "internal_settings_migrated_v1"
    if (currentPrefs.getBoolean(MIGRATION_KEY, false)) return

    val editor = currentPrefs.edit()
    legacyPrefs.all.forEach { (key, value) ->
        if (key == "s_update_token" || key == MIGRATION_KEY) return@forEach
        when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
        }
    }
    editor.putBoolean(MIGRATION_KEY, true).apply()
    legacyPrefs.edit().clear().apply()
}
