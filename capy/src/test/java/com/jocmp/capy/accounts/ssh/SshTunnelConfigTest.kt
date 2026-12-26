package com.jocmp.capy.accounts.ssh

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SshTunnelConfigTest {
    private val password = "correct-horse-battery-staple"
    private val passphrase = "private-key-passphrase"
    private val privateKey = """
        -----BEGIN OPENSSH PRIVATE KEY-----
        b3BlbnNzaC1rZXktdjEAAAAAsecretkeymaterialA
        -----END OPENSSH PRIVATE KEY-----
    """.trimIndent()

    private fun config(
        host: String = "ssh.example.com",
        port: Int = 2222,
        username: String = "feed-user",
        authType: SshAuthType = SshAuthType.PASSWORD,
        password: String = this.password,
        privateKey: String = this.privateKey,
        passphrase: String = this.passphrase,
        remoteHost: String = "feed.internal",
        remotePort: Int = 443,
        hostKeyFingerprint: String = "",
    ): SshTunnelConfig {
        return SshTunnelConfig(
            host = host,
            port = port,
            username = username,
            authType = authType,
            password = password,
            privateKey = privateKey,
            passphrase = passphrase,
            remoteHost = remoteHost,
            remotePort = remotePort,
            hostKeyFingerprint = hostKeyFingerprint,
        )
    }

    @Test
    fun configToStringHidesSecrets() {
        val text = config().toString()

        assertFalse(text.contains(password))
        assertFalse(text.contains(passphrase))
        assertFalse(text.contains("b3BlbnNzaC1rZXktdjEAAAAAsecretkeymaterialA"))
        assertFalse(text.contains("PRIVATE KEY"))
        assertTrue(text.contains("ssh.example.com"))
    }

    @Test
    fun clientConfigToStringHidesSecrets() {
        val text = SshTunnelClientConfig(
            manager = SshTunnelManager(),
            config = config(),
            sessionKey = "account:1",
        ).toString()

        assertFalse(text.contains(password))
        assertFalse(text.contains(passphrase))
        assertFalse(text.contains("b3BlbnNzaC1rZXktdjEAAAAAsecretkeymaterialA"))
    }

    @Test
    fun hostKeyRepositoryTrustsOnFirstUse() {
        val key = hostKeyBlob(seed = 1)
        val repository = SshHostKeyRepository()

        assertEquals(HostKeyRepository.OK, repository.check("ssh.example.com", key))

        val expected = expectedFingerprint(key)

        assertEquals(expected, repository.actualFingerprint)
        assertEquals(expected, HostKey("ssh.example.com", key).getFingerPrint(JSch()))
        assertFalse(repository.fingerprintMismatch)
    }

    @Test
    fun hostKeyRepositoryAcceptsPinnedFingerprint() {
        val key = hostKeyBlob(seed = 1)
        val repository = SshHostKeyRepository(
            expectedFingerprint = expectedFingerprint(key),
        )

        assertEquals(HostKeyRepository.OK, repository.check("ssh.example.com", key))
        assertFalse(repository.fingerprintMismatch)
    }

    @Test
    fun hostKeyRepositoryRejectsChangedFingerprint() {
        val original = hostKeyBlob(seed = 1)
        val changed = hostKeyBlob(seed = 2)
        val repository = SshHostKeyRepository(
            expectedFingerprint = expectedFingerprint(original),
        )

        assertEquals(HostKeyRepository.CHANGED, repository.check("ssh.example.com", changed))
        assertTrue(repository.fingerprintMismatch)
        assertEquals(expectedFingerprint(changed), repository.actualFingerprint)
    }

    @Test
    fun validationFailureEmitsStartThenFailureAndNoLaterStages() {
        runBlocking {
            val manager = SshTunnelManager()
            val events = mutableListOf<SshTunnelProgress>()

            val result = manager.establish(
                config = config(host = ""),
                sessionKey = "account:validation",
                onProgress = { events += it },
            )

            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals(
                listOf(
                    SshTunnelStage.VALIDATE to SshTunnelStageState.START,
                    SshTunnelStage.VALIDATE to SshTunnelStageState.FAILURE,
                ),
                events.map { it.stage to it.state },
            )
            assertNotNull(events.last().detail)
        }
    }

    @Test
    fun ensureTunnelFailsWithSanitizedIOExceptionForInvalidConfig() {
        val manager = SshTunnelManager()

        val failure = assertFailsWith<IOException> {
            manager.ensureTunnel(
                config = config(host = "", password = password),
                sessionKey = "account:validation",
            )
        }

        assertNotNull(failure.message)
        assertFalse(failure.message.orEmpty().contains(password))
    }

    @Test
    fun errorRedactionRemovesSecretsAndPlaintextFragments() {
        val message = redactSshSecrets(
            message = "auth failed password=$password passphrase=$passphrase key=$privateKey",
            config = config(),
        )

        assertFalse(message.contains(password))
        assertFalse(message.contains(passphrase))
        assertFalse(message.contains("b3BlbnNzaC1rZXktdjEAAAAAsecretkeymaterialA"))
        assertFalse(message.contains("PRIVATE KEY"))
    }

    private fun expectedFingerprint(key: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key)

        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    private fun hostKeyBlob(seed: Int): ByteArray {
        val modulus = ByteArray(16) { index -> (seed * 31 + index).toByte() }
        val output = ByteArrayOutputStream()

        DataOutputStream(output).use { data ->
            data.writeInt("ssh-rsa".length)
            data.write("ssh-rsa".toByteArray(Charsets.US_ASCII))
            data.writeInt(3)
            data.write(byteArrayOf(1, 0, 1))
            data.writeInt(modulus.size)
            data.write(modulus)
        }

        return output.toByteArray()
    }
}
