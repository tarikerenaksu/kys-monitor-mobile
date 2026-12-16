package com.kysmonitor.app.data.prefs

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "Sistem"),
    LIGHT("light", "Açık"),
    DARK("dark", "Koyu");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var email: String
        get() = prefs.getString(KEY_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMAIL, value.trim()).apply()

    var password: String
        get() {
            val enc = prefs.getString(KEY_PASSWORD_ENC, null) ?: return ""
            return decrypt(enc) ?: ""
        }
        set(value) {
            if (value.isEmpty()) {
                prefs.edit().remove(KEY_PASSWORD_ENC).apply()
            } else {
                val enc = encrypt(value)
                prefs.edit().putString(KEY_PASSWORD_ENC, enc).apply()
            }
        }

    fun hasCredentials(): Boolean = email.isNotBlank() && password.isNotBlank()

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_EMAIL)
            .remove(KEY_PASSWORD_ENC)
            .apply()
    }

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.key))
        set(value) = prefs.edit().putString(KEY_THEME_MODE, value.key).apply()

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS, value).apply()

    var syncIntervalMinutes: Int
        get() = prefs.getInt(KEY_SYNC_INTERVAL_MIN, 30).coerceIn(15, 360)
        set(value) = prefs.edit().putInt(KEY_SYNC_INTERVAL_MIN, value.coerceIn(15, 360)).apply()

    var lastCheckUnix: Long
        get() = prefs.getLong(KEY_LAST_CHECK, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECK, value).apply()

    var lastError: String?
        get() = prefs.getString(KEY_LAST_ERROR, null)
        set(value) = prefs.edit().putString(KEY_LAST_ERROR, value).apply()

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + ciphertext.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
            "v1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            "b64:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
    }

    private fun decrypt(encoded: String): String? {
        return try {
            when {
                encoded.startsWith("v1:") -> {
                    val combined = Base64.decode(encoded.substring(3), Base64.NO_WRAP)
                    val ivLen = combined[0].toInt() and 0xFF
                    val iv = combined.copyOfRange(1, 1 + ivLen)
                    val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                    String(cipher.doFinal(ciphertext), Charsets.UTF_8)
                }
                encoded.startsWith("b64:") -> {
                    String(Base64.decode(encoded.substring(4), Base64.NO_WRAP), Charsets.UTF_8)
                }
                else -> encoded
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val PREFS_NAME = "kys_monitor_app_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "kys_monitor_cred_key"
        private const val KEY_EMAIL = "t3_email"
        private const val KEY_PASSWORD_ENC = "t3_password_enc"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_NOTIFICATIONS = "notifications_enabled"
        private const val KEY_SYNC_INTERVAL_MIN = "sync_interval_min"
        private const val KEY_LAST_CHECK = "last_check_unix"
        private const val KEY_LAST_ERROR = "last_error"
    }
}
