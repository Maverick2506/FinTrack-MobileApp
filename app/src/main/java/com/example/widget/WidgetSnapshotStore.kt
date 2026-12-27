package com.example.widget

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface WidgetCrypto {
    fun encrypt(plainText: String): String?
    fun decrypt(encoded: String): String?
}

/**
 * Encrypts widget snapshot payloads using the same Android Keystore AES-256-GCM approach
 * as [com.example.data.remote.SecureAuthStore].
 */
class AndroidKeystoreWidgetCrypto(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : WidgetCrypto {

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    override fun encrypt(plainText: String): String? = runCatching {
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

    override fun decrypt(encoded: String): String? = runCatching {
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
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "fintrack_widget_snapshot_aes_key"
        private const val AES_GCM_TRANSFORM = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}

interface WidgetSnapshotStorage {
    val snapshotFlow: StateFlow<WidgetSnapshot>
    val hideAmountsFlow: StateFlow<Boolean>
    val overviewPreferencesFlow: StateFlow<WidgetOverviewPreferences>
    fun readSnapshot(): WidgetSnapshot
    fun saveSnapshot(snapshot: WidgetSnapshot): Boolean
    fun clearSnapshot()
    fun isHideAmountsEnabled(): Boolean
    fun setHideAmountsEnabled(enabled: Boolean)
    fun toggleHideAmounts(): Boolean
    fun readOverviewPreferences(): WidgetOverviewPreferences
    fun saveOverviewPreferences(preferences: WidgetOverviewPreferences): Boolean
}

class WidgetSnapshotStore internal constructor(
    private val prefs: SharedPreferences,
    private val crypto: WidgetCrypto
) : WidgetSnapshotStorage {

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val _snapshotFlow = MutableStateFlow(readSnapshotFromPrefsLocked())
    override val snapshotFlow: StateFlow<WidgetSnapshot> = _snapshotFlow.asStateFlow()

    private val _hideAmounts = MutableStateFlow(prefs.getBoolean(KEY_HIDE_AMOUNTS, false))
    override val hideAmountsFlow: StateFlow<Boolean> = _hideAmounts.asStateFlow()

    private val _overviewPreferences = MutableStateFlow(readOverviewPrefsFromPrefsLocked())
    override val overviewPreferencesFlow: StateFlow<WidgetOverviewPreferences> = _overviewPreferences.asStateFlow()

    /** Alias used by [com.example.ui.viewmodel.FinTrackViewModel] for Settings binding. */
    val hideAmounts: StateFlow<Boolean>
        get() = hideAmountsFlow

    private fun readSnapshotFromPrefsLocked(): WidgetSnapshot {
        val encrypted = prefs.getString(KEY_ENC_SNAPSHOT, null) ?: return WidgetSnapshot()
        val decrypted = crypto.decrypt(encrypted) ?: return WidgetSnapshot()
        return runCatching { json.decodeFromString<WidgetSnapshot>(decrypted) }
            .getOrDefault(WidgetSnapshot())
    }

    private fun readOverviewPrefsFromPrefsLocked(): WidgetOverviewPreferences {
        val raw = prefs.getString(KEY_OVERVIEW_PREFS, null) ?: return WidgetOverviewPreferences()
        val decoded = runCatching { json.decodeFromString<WidgetOverviewPreferences>(raw) }
            .getOrDefault(WidgetOverviewPreferences())
        return decoded.normalized()
    }

    /**
     * Re-reads persisted preferences into all live [StateFlow]s.
     * Useful when a new Glance session starts to guarantee parity with disk.
     */
    fun reloadFromDisk() = synchronized(lock) {
        val latestSnapshot = readSnapshotFromPrefsLocked()
        if (_snapshotFlow.value != latestSnapshot) {
            _snapshotFlow.value = latestSnapshot
        }
        val latestHide = prefs.getBoolean(KEY_HIDE_AMOUNTS, false)
        if (_hideAmounts.value != latestHide) {
            _hideAmounts.value = latestHide
        }
        val latestOverviewPrefs = readOverviewPrefsFromPrefsLocked()
        if (_overviewPreferences.value != latestOverviewPrefs) {
            _overviewPreferences.value = latestOverviewPrefs
        }
    }

    override fun readSnapshot(): WidgetSnapshot = synchronized(lock) {
        val current = readSnapshotFromPrefsLocked()
        if (_snapshotFlow.value != current) {
            _snapshotFlow.value = current
        }
        current
    }

    override fun saveSnapshot(snapshot: WidgetSnapshot): Boolean = synchronized(lock) {
        val encoded = runCatching { json.encodeToString(snapshot) }.getOrNull() ?: return false
        val encrypted = crypto.encrypt(encoded) ?: return false
        val committed = prefs.edit().putString(KEY_ENC_SNAPSHOT, encrypted).commit()
        if (committed) {
            _snapshotFlow.value = snapshot
        }
        committed
    }

    override fun clearSnapshot() = synchronized(lock) {
        prefs.edit().remove(KEY_ENC_SNAPSHOT).commit()
        _snapshotFlow.value = WidgetSnapshot()
    }

    override fun isHideAmountsEnabled(): Boolean = synchronized(lock) {
        val current = prefs.getBoolean(KEY_HIDE_AMOUNTS, false)
        if (_hideAmounts.value != current) {
            _hideAmounts.value = current
        }
        current
    }

    override fun setHideAmountsEnabled(enabled: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_HIDE_AMOUNTS, enabled).commit()
        _hideAmounts.value = enabled
    }

    override fun toggleHideAmounts(): Boolean = synchronized(lock) {
        val next = !prefs.getBoolean(KEY_HIDE_AMOUNTS, false)
        prefs.edit().putBoolean(KEY_HIDE_AMOUNTS, next).commit()
        _hideAmounts.value = next
        next
    }

    override fun readOverviewPreferences(): WidgetOverviewPreferences = synchronized(lock) {
        val current = readOverviewPrefsFromPrefsLocked()
        if (_overviewPreferences.value != current) {
            _overviewPreferences.value = current
        }
        current
    }

    override fun saveOverviewPreferences(preferences: WidgetOverviewPreferences): Boolean = synchronized(lock) {
        val normalized = preferences.normalized()
        val encoded = runCatching { json.encodeToString(normalized) }.getOrNull() ?: return false
        val committed = prefs.edit().putString(KEY_OVERVIEW_PREFS, encoded).commit()
        if (committed) {
            _overviewPreferences.value = normalized
        }
        committed
    }

    companion object {
        const val PREFS_NAME = "fintrack_widget_snapshot_v1"
        private const val KEY_ENC_SNAPSHOT = "widget_enc_snapshot_v1"
        private const val KEY_HIDE_AMOUNTS = "widget_hide_amounts"
        private const val KEY_OVERVIEW_PREFS = "widget_overview_prefs_v1"

        @Volatile
        private var instance: WidgetSnapshotStore? = null

        fun getInstance(context: Context): WidgetSnapshotStore {
            return instance ?: synchronized(this) {
                instance ?: WidgetSnapshotStore(
                    prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    crypto = AndroidKeystoreWidgetCrypto()
                ).also { instance = it }
            }
        }
    }
}
