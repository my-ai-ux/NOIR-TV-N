package com.nuvio.app.features.iptv

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal actual object IptvCredentialStorage {

    private const val PREFS_NAME = "noir_iptv_credentials"
    private const val KEY_ALIAS = "noir_iptv_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128

    private var preferences: SharedPreferences? = null

    fun initialize(context: Context) {
        preferences = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE,
        )
    }

    actual fun load(subscriptionId: String): String? {
        val stored = preferences?.getString(subscriptionId, null)
            ?: return null

        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val buffer = ByteBuffer.wrap(bytes)

            val ivLength = buffer.getInt()
            require(ivLength in 12..16)

            val iv = ByteArray(ivLength)
            buffer.get(iv)

            val encrypted = ByteArray(buffer.remaining())
            buffer.get(encrypted)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_LENGTH, iv),
            )

            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        }.getOrNull()
    }

    actual fun save(
        subscriptionId: String,
        credentials: String,
    ) {
        require(subscriptionId.isNotBlank())

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            getOrCreateKey(),
        )

        val iv = cipher.iv
        val encrypted = cipher.doFinal(credentials.toByteArray(Charsets.UTF_8))

        val stored = ByteBuffer.allocate(
            4 + iv.size + encrypted.size,
        ).apply {
            putInt(iv.size)
            put(iv)
            put(encrypted)
        }.array()

        val encoded = Base64.encodeToString(
            stored,
            Base64.NO_WRAP,
        )

        checkNotNull(preferences) {
            "IptvCredentialStorage is not initialized"
        }.edit()
            .putString(subscriptionId, encoded)
            .apply()
    }

    actual fun remove(subscriptionId: String) {
        preferences?.edit()
            ?.remove(subscriptionId)
            ?.apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore",
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )

        return generator.generateKey()
    }
}
