package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EpicSessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val refreshExpiresAtEpochMs: Long,
    val accountId: String,
    val displayName: String,
) {
    fun isAccessTokenExpiringSoon(nowMs: Long = System.currentTimeMillis(), skewMs: Long = 60_000L): Boolean =
        accessToken.isBlank() || expiresAtEpochMs <= nowMs + skewMs

    fun isRefreshTokenExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        refreshToken.isBlank() || (refreshExpiresAtEpochMs > 0L && refreshExpiresAtEpochMs <= nowMs)
}

interface TokenCipher {
    fun encrypt(plainText: String): String
    fun decrypt(cipherText: String): String?
}

/**
 * Encrypts sensitive strings with an AES-256-GCM key stored exclusively in AndroidKeyStore.
 * Never logs or exposes plaintext keys/tokens outside process memory.
 */
class AndroidKeystoreTokenCipher(
    private val keyAlias: String = "omegame_epic_oauth_aes_key",
) : TokenCipher {

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    @Synchronized
    override fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    @Synchronized
    override fun decrypt(cipherText: String): String? = runCatching {
        val parts = cipherText.split(":")
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/**
 * Local encrypted persistence for Epic OAuth tokens.
 * Tokens remain strictly on-device and are never sent to our backend or logged.
 */
class EpicTokenStore(
    private val prefs: SharedPreferences,
    private val cipher: TokenCipher,
) {
    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        cipher = AndroidKeystoreTokenCipher(),
    )

    fun saveSession(tokens: EpicSessionTokens) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, cipher.encrypt(tokens.accessToken))
            .putString(KEY_REFRESH_TOKEN, cipher.encrypt(tokens.refreshToken))
            .putLong(KEY_EXPIRES_AT, tokens.expiresAtEpochMs)
            .putLong(KEY_REFRESH_EXPIRES_AT, tokens.refreshExpiresAtEpochMs)
            .putString(KEY_ACCOUNT_ID, tokens.accountId)
            .putString(KEY_DISPLAY_NAME, tokens.displayName)
            .putBoolean(KEY_NEEDS_RECONNECT, false)
            .apply()
    }

    fun loadSession(): EpicSessionTokens? {
        val encAccess = prefs.getString(KEY_ACCESS_TOKEN, null) ?: return null
        val encRefresh = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return null
        val access = cipher.decrypt(encAccess)
        val refresh = cipher.decrypt(encRefresh)
        if (access.isNullOrBlank() || refresh.isNullOrBlank()) {
            // Flag session as corrupted/invalidated so UI prompts the user to reconnect instead of hanging.
            setNeedsReconnect(true)
            return null
        }
        return EpicSessionTokens(
            accessToken = access,
            refreshToken = refresh,
            expiresAtEpochMs = prefs.getLong(KEY_EXPIRES_AT, 0L),
            refreshExpiresAtEpochMs = prefs.getLong(KEY_REFRESH_EXPIRES_AT, 0L),
            accountId = prefs.getString(KEY_ACCOUNT_ID, "").orEmpty(),
            displayName = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty(),
        )
    }

    fun hasStoredAccount(): Boolean =
        !needsReconnect() && (
            !prefs.getString(KEY_REFRESH_TOKEN, null).isNullOrBlank() ||
                !prefs.getString(KEY_ACCOUNT_ID, null).isNullOrBlank()
            )

    fun getAccountDisplayName(): String = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty()

    fun getAccountId(): String = prefs.getString(KEY_ACCOUNT_ID, "").orEmpty()

    fun setLastSyncEpoch(epochMs: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_EPOCH, epochMs).apply()
    }

    fun getLastSyncEpoch(): Long = prefs.getLong(KEY_LAST_SYNC_EPOCH, 0L)

    fun setNeedsReconnect(needsReconnect: Boolean) {
        prefs.edit().putBoolean(KEY_NEEDS_RECONNECT, needsReconnect).apply()
    }

    fun needsReconnect(): Boolean = prefs.getBoolean(KEY_NEEDS_RECONNECT, false)

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "omegame_epic_secure_store"
        private const val KEY_ACCESS_TOKEN = "enc_access"
        private const val KEY_REFRESH_TOKEN = "enc_refresh"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_REFRESH_EXPIRES_AT = "refresh_expires_at_ms"
        private const val KEY_ACCOUNT_ID = "account_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_LAST_SYNC_EPOCH = "last_sync_epoch"
        private const val KEY_NEEDS_RECONNECT = "needs_reconnect"
    }
}
