package com.jocmp.capy.accounts.ssh

import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.InMemoryDataStore
import com.jocmp.capy.SecretCipher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Test
import java.io.IOException
import javax.net.SocketFactory
import javax.net.ssl.SSLSocketFactory
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SshTunnelManagerClientTest {
    private fun config(): SshTunnelConfig {
        return SshTunnelConfig(
            host = "ssh.example.com",
            port = 22,
            username = "feed-user",
            authType = SshAuthType.PASSWORD,
            password = "secret",
            remotePort = 443,
        )
    }

    @Test
    fun disabledPreferencesLeaveBuilderUnchanged() {
        val builder = OkHttpClient.Builder()

        val result = SshTunnelManager().configureClient(
            builder = builder,
            preferences = AccountPreferences(InMemoryDataStore()),
            sessionKey = "account:1",
        )

        assertSame(builder, result)
    }

    @Test
    fun configClientUsesLoopbackDnsAndCustomSocketFactory() {
        val client = SshTunnelManager()
            .configureClient(OkHttpClient.Builder(), config(), "account:1")
            .build()

        val addresses = client.dns.lookup("feed.example.com")

        assertTrue(addresses.isNotEmpty())
        assertTrue(addresses.all { it.isLoopbackAddress })
        assertNotSame(SocketFactory.getDefault(), client.socketFactory)
        assertFalse(client.socketFactory is SSLSocketFactory)
    }

    @Test
    fun enabledPreferencesUseManagerCipher() {
        val cipher = PrefixCipher()
        val manager = SshTunnelManager(cipher)
        val preferences = AccountPreferences(InMemoryDataStore()).apply {
            sshTunnelEnabled.set(true)
            sshHost.set("ssh.example.com")
            sshUsername.set("feed-user")
            sshAuthType.set(SshAuthType.PASSWORD)
            sshPasswordEncrypted.set(cipher.encrypt("secret"))
            sshRemoteHost.set("feed.internal")
            sshRemotePort.set(443)
        }

        val client = manager
            .configureClient(OkHttpClient.Builder(), preferences, "account:1")
            .build()

        assertTrue(client.dns.lookup("feed.example.com").all { it.isLoopbackAddress })
    }

    @Test
    fun decryptionFailureIsReportedAtConnectTime() {
        val manager = SshTunnelManager(ThrowingCipher)
        val preferences = AccountPreferences(InMemoryDataStore()).apply {
            sshTunnelEnabled.set(true)
            sshHost.set("ssh.example.com")
            sshUsername.set("feed-user")
            sshAuthType.set(SshAuthType.PASSWORD)
            sshPasswordEncrypted.set("ciphertext")
            sshRemoteHost.set("feed.internal")
            sshRemotePort.set(443)
        }
        val client = manager
            .configureClient(OkHttpClient.Builder(), preferences, "account:1")
            .build()
        val request = Request.Builder().url("http://feed.example.com/").build()

        val error = assertFailsWith<IOException> {
            client.newCall(request).execute()
        }

        assertTrue(error.message.orEmpty().isNotBlank())
    }

    private class PrefixCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = "enc:$plaintext"

        override fun decrypt(ciphertext: String): String = ciphertext.removePrefix("enc:")
    }

    private object ThrowingCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = throw IllegalStateException("unexpected")

        override fun decrypt(ciphertext: String): String = throw IllegalStateException("decryption failed")
    }
}
