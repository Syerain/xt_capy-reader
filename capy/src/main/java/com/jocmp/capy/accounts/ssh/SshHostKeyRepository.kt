package com.jocmp.capy.accounts.ssh

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import java.security.MessageDigest
import java.util.Base64

private const val SHA256_PREFIX = "SHA256:"

internal fun sshHostKeyFingerprint(key: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(key)
    val encoded = Base64.getEncoder().withoutPadding().encodeToString(digest)

    return SHA256_PREFIX + encoded
}

/**
 * Trust-on-first-use host key verification for a single SSH connection.
 *
 * When [expectedFingerprint] is empty the first key presented is accepted and remembered in
 * [actualFingerprint]. When it is present, the server key has to match exactly; a mismatch is
 * reported as [HostKeyRepository.CHANGED] so JSch refuses the connection.
 */
internal class SshHostKeyRepository(
    expectedFingerprint: String = "",
) : HostKeyRepository {
    private val expectedFingerprint = expectedFingerprint.trim()
    private val knownHostKeys = mutableListOf<HostKey>()

    @Volatile
    var actualFingerprint: String? = null
        private set

    @Volatile
    var fingerprintMismatch: Boolean = false
        private set

    override fun check(host: String, key: ByteArray): Int {
        val actual = try {
            sshHostKeyFingerprint(key)
        } catch (e: Exception) {
            return HostKeyRepository.CHANGED
        }

        actualFingerprint = actual

        if (expectedFingerprint.isEmpty()) return HostKeyRepository.OK

        if (actual == expectedFingerprint) return HostKeyRepository.OK

        fingerprintMismatch = true

        return HostKeyRepository.CHANGED
    }

    override fun add(hostkey: HostKey, ui: UserInfo?) {
        knownHostKeys.add(hostkey)

        if (actualFingerprint == null) {
            actualFingerprint = runCatching {
                sshHostKeyFingerprint(Base64.getDecoder().decode(hostkey.key))
            }.getOrNull()
        }
    }

    override fun remove(host: String?, type: String?) {
        if (host == null) {
            knownHostKeys.clear()
            return
        }

        knownHostKeys.removeAll { it.host == host && (type == null || it.type == type) }
    }

    override fun remove(host: String?, type: String?, key: ByteArray?) {
        if (host == null) {
            knownHostKeys.clear()
            return
        }

        knownHostKeys.removeAll {
            it.host == host &&
                (type == null || it.type == type) &&
                (key == null || it.key == Base64.getEncoder().encodeToString(key))
        }
    }

    override fun getKnownHostsRepositoryID(): String? = null

    override fun getHostKey(): Array<HostKey> = knownHostKeys.toTypedArray()

    override fun getHostKey(host: String?, type: String?): Array<HostKey> {
        return knownHostKeys
            .filter { (host == null || it.host == host) && (type == null || it.type == type) }
            .toTypedArray()
    }
}
