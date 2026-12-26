package com.jocmp.capy

interface SecretCipher {
    fun encrypt(plaintext: String): String

    fun decrypt(ciphertext: String): String
}

object PlainTextSecretCipher : SecretCipher {
    override fun encrypt(plaintext: String): String = plaintext

    override fun decrypt(ciphertext: String): String = ciphertext
}
