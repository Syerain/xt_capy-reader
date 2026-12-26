package com.capyreader.app.common

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.jocmp.capy.SecretCipher
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts account secrets with a non-exportable Android Keystore AES-GCM key.
 *
 * Empty values stay empty so an unset preference does not create a Keystore entry. Every
 * encryption uses a fresh IV; the stored payload is versioned as `v1:<iv>:<ciphertext>`.
 */
class AndroidSecretCipher : SecretCipher {
    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    }

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder().withoutPadding()

        return "$VERSION_PREFIX${encoder.encodeToString(iv)}:${encoder.encodeToString(ciphertext)}"
    }

    override fun decrypt(ciphertext: String): String {
        if (ciphertext.isEmpty()) return ""

        require(ciphertext.startsWith(VERSION_PREFIX)) { "Unsupported encrypted secret format" }
        val payload = ciphertext.removePrefix(VERSION_PREFIX)
        val separator = payload.indexOf(':')
        require(separator > 0 && separator < payload.lastIndex) { "Malformed encrypted secret" }

        val decoder = Base64.getDecoder()
        val iv = decoder.decode(payload.substring(0, separator))
        val encrypted = decoder.decode(payload.substring(separator + 1))

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))

        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )

        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "capy_xt_ssh_secrets_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val VERSION_PREFIX = "v1:"
    }
}
