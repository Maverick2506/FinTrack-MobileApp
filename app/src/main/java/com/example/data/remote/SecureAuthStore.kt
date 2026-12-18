package com.example.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the Fintrack-backend JWT token encrypted with an Android Keystore AES-256-GCM key,
 * alongside the user's configured HTTPS backend base URL and offline preference.
 */
class SecureAuthStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val tokenLock = Any()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var tokenLoaded: Boolean = false

    fun getToken(): String? {
        if (tokenLoaded) return cachedToken
        synchronized(tokenLock) {
            if (!tokenLoaded) {
                val raw = prefs.getString(KEY_ENC_TOKEN, null)
                cachedToken = raw?.let { decrypt(it) }
                tokenLoaded = true
            }
            return cachedToken
        }
    }

    fun saveToken(token: String) {
        synchronized(tokenLock) {
            val encrypted = encrypt(token) ?: return
            prefs.edit()
                .putString(KEY_ENC_TOKEN, encrypted)
                .putBoolean(KEY_OFFLINE_BYPASS, false)
                .apply()
            cachedToken = token
            tokenLoaded = true
        }
    }

    fun clearToken() {
        synchronized(tokenLock) {
            prefs.edit().remove(KEY_ENC_TOKEN).apply()
            cachedToken = null
            tokenLoaded = true
        }
    }

    /**
     * Clears the stored token only if it still equals [expectedToken], preventing an older
     * in-flight 401 response from wiping a newly saved session token.
     */
    fun clearTokenIfMatches(expectedToken: String): Boolean {
        synchronized(tokenLock) {
            if (!tokenLoaded) {
                val raw = prefs.getString(KEY_ENC_TOKEN, null)
                cachedToken = raw?.let { decrypt(it) }
                tokenLoaded = true
            }
            if (cachedToken != expectedToken) return false
            prefs.edit().remove(KEY_ENC_TOKEN).apply()
            cachedToken = null
            return true
        }
    }

    fun isOfflineModeSelected(): Boolean = prefs.getBoolean(KEY_OFFLINE_BYPASS, false)

    fun setOfflineModeSelected(selected: Boolean) {
        prefs.edit().putBoolean(KEY_OFFLINE_BYPASS, selected).apply()
    }

    fun getBaseUrl(): String {
        val stored = prefs.getString(KEY_BASE_URL, null)
        return normalizeApiBaseUrl(stored) ?: BuildConfig.DEFAULT_API_BASE_URL
    }

    fun saveBaseUrl(rawUrl: String): String? {
        val normalized = normalizeApiBaseUrl(rawUrl) ?: return null
        prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        return normalized
    }

    fun resetBaseUrl(): String {
        prefs.edit().remove(KEY_BASE_URL).apply()
        return BuildConfig.DEFAULT_API_BASE_URL
    }

    fun isBiometricLockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_LOCK_ENABLED, true)

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK_ENABLED, enabled).apply()
    }

    fun getRelockTimeoutSeconds(): Int = prefs.getInt(KEY_RELOCK_TIMEOUT_SECONDS, DEFAULT_RELOCK_TIMEOUT_SECONDS)

    fun setRelockTimeoutSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_RELOCK_TIMEOUT_SECONDS, seconds.coerceIn(0, 600)).apply()
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    private fun encrypt(plainText: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val key = getOrCreateKey() ?: return null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= GCM_IV_LENGTH) return null
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "fintrack_backend_auth_v1"
        private const val KEY_ENC_TOKEN = "jwt_enc_token"
        private const val KEY_BASE_URL = "api_base_url"
        private const val KEY_OFFLINE_BYPASS = "offline_mode_bypass"
        private const val KEY_BIOMETRIC_LOCK_ENABLED = "biometric_lock_enabled"
        private const val KEY_RELOCK_TIMEOUT_SECONDS = "relock_timeout_seconds"
        private const val DEFAULT_RELOCK_TIMEOUT_SECONDS = 30
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "fintrack_jwt_aes_key"
        private const val AES_GCM_TRANSFORM = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128

        /**
         * Normalizes a user-provided FinTrack backend URL into a safe Retrofit base URL ending with `/api/`.
         * Enforces HTTPS to prevent cleartext credential transmission.
         */
        fun normalizeApiBaseUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            if (!trimmed.startsWith("https://", ignoreCase = true)) return null
            val withoutTrailing = trimmed.trimEnd('/')
            val withApi = if (withoutTrailing.endsWith("/api", ignoreCase = true)) {
                "$withoutTrailing/"
            } else {
                "$withoutTrailing/api/"
            }
            // Basic host validation
            val afterScheme = withApi.substringAfter("://")
            val host = afterScheme.substringBefore('/').substringBefore(':')
            if (host.isBlank() || !host.contains('.')) return null
            return withApi
        }
    }
}
