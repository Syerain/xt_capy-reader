package com.jocmp.capy

import com.jocmp.capy.accounts.ssh.SshAuthType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountPreferencesSshTest {
    @Test
    fun defaults() {
        val preferences = AccountPreferences(InMemoryDataStore())

        assertEquals(false, preferences.sshTunnelEnabled.get())
        assertEquals("127.0.0.1", preferences.sshRemoteHost.get())
        assertEquals(SshAuthType.PASSWORD, preferences.sshAuthType.get())
        assertNull(preferences.sshTunnelConfig(PlainTextSecretCipher))
    }

    @Test
    fun sshConfigDecryptsSecretsWhenEnabled() {
        val cipher = TestSecretCipher()
        val preferences = AccountPreferences(InMemoryDataStore())

        preferences.sshTunnelEnabled.set(true)
        preferences.sshHost.set("ssh.example.com")
        preferences.sshPort.set(2222)
        preferences.sshUsername.set("feed-user")
        preferences.sshAuthType.set(SshAuthType.PRIVATE_KEY)
        preferences.sshPasswordEncrypted.set(cipher.encrypt("password-value"))
        preferences.sshPrivateKeyEncrypted.set(cipher.encrypt("private-key-value"))
        preferences.sshPassphraseEncrypted.set(cipher.encrypt("passphrase-value"))
        preferences.sshRemoteHost.set("feed.internal")
        preferences.sshRemotePort.set(8443)
        preferences.sshHostKeyFingerprint.set("SHA256:expected")

        val config = preferences.sshTunnelConfig(cipher)

        assertNotNull(config)
        assertEquals("ssh.example.com", config.host)
        assertEquals(2222, config.port)
        assertEquals("feed-user", config.username)
        assertEquals(SshAuthType.PRIVATE_KEY, config.authType)
        assertEquals("password-value", config.password)
        assertEquals("private-key-value", config.privateKey)
        assertEquals("passphrase-value", config.passphrase)
        assertEquals("feed.internal", config.remoteHost)
        assertEquals(8443, config.remotePort)
        assertEquals("SHA256:expected", config.hostKeyFingerprint)
        assertTrue(preferences.sshPasswordEncrypted.get().startsWith(TestSecretCipher.PREFIX))
    }

    @Test
    fun disabledConfigDoesNotDecryptSecrets() {
        val preferences = AccountPreferences(InMemoryDataStore())

        preferences.sshPasswordEncrypted.set("not-a-valid-ciphertext")

        assertNull(preferences.sshTunnelConfig(ThrowingSecretCipher))
    }

    private class TestSecretCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = PREFIX + plaintext

        override fun decrypt(ciphertext: String): String = ciphertext.removePrefix(PREFIX)

        companion object {
            const val PREFIX = "enc:"
        }
    }

    private object ThrowingSecretCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = throw IllegalStateException("unexpected")

        override fun decrypt(ciphertext: String): String = throw IllegalStateException("decryption failed")
    }
}
