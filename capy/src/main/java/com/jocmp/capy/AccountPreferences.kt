package com.jocmp.capy

import com.jocmp.capy.accounts.AutoDelete
import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshAuthType
import com.jocmp.capy.accounts.ssh.SshTunnelConfig
import com.jocmp.capy.common.TimeHelpers
import com.jocmp.capy.preferences.Preference
import com.jocmp.capy.preferences.PreferenceStore
import com.jocmp.capy.preferences.getEnum
import java.time.ZonedDateTime

class AccountPreferences(
    private val store: PreferenceStore,
) {
    val source: Preference<Source>
        get() = store.getEnum("source", Source.LOCAL)

    val username: Preference<String>
        get() = store.getString("username", "")

    val url: Preference<String>
        get() = store.getString("api_url", "")

    val clientCertAlias: Preference<String>
        get() = store.getString("client_cert_alias", "")

    val password: Preference<String>
        get() = store.getString("password", "")

    val sshTunnelEnabled: Preference<Boolean>
        get() = store.getBoolean("ssh_tunnel_enabled", false)

    val sshHost: Preference<String>
        get() = store.getString("ssh_host", "")

    val sshPort: Preference<Int>
        get() = store.getInt("ssh_port", 0)

    val sshUsername: Preference<String>
        get() = store.getString("ssh_username", "")

    val sshAuthType: Preference<SshAuthType>
        get() = store.getEnum("ssh_auth_type", SshAuthType.PASSWORD)

    val sshPasswordEncrypted: Preference<String>
        get() = store.getString("ssh_password_encrypted", "")

    val sshPrivateKeyEncrypted: Preference<String>
        get() = store.getString("ssh_private_key_encrypted", "")

    val sshPassphraseEncrypted: Preference<String>
        get() = store.getString("ssh_passphrase_encrypted", "")

    val sshRemoteHost: Preference<String>
        get() = store.getString("ssh_remote_host", "127.0.0.1")

    val sshRemotePort: Preference<Int>
        get() = store.getInt("ssh_remote_port", 0)

    val sshHostKeyFingerprint: Preference<String>
        get() = store.getString("ssh_host_key_fingerprint", "")

    val autoDelete: Preference<AutoDelete>
        get() = store.getEnum("auto_delete_articles", AutoDelete.default)

    val filterKeywords: Preference<Set<String>>
        get() = store.getStringSet("keyword_blocklist")

    val canSaveArticleExternally: Preference<Boolean>
        get() = store.getBoolean("can_save_article_externally", false)

    val lastRefreshedAt: Preference<Long>
        get() = store.getLong("last_refreshed_at", 0L)

    suspend fun touchLastRefreshedAt(at: ZonedDateTime = TimeHelpers.nowUTC()) {
        lastRefreshedAt.set(at.toEpochSecond())
    }

    fun sshTunnelConfig(cipher: SecretCipher): SshTunnelConfig? {
        if (!sshTunnelEnabled.get()) return null

        return SshTunnelConfig(
            host = sshHost.get(),
            port = sshPort.get(),
            username = sshUsername.get(),
            authType = sshAuthType.get(),
            password = decrypt(cipher, sshPasswordEncrypted.get()),
            privateKey = decrypt(cipher, sshPrivateKeyEncrypted.get()),
            passphrase = decrypt(cipher, sshPassphraseEncrypted.get()),
            remoteHost = sshRemoteHost.get(),
            remotePort = sshRemotePort.get(),
            hostKeyFingerprint = sshHostKeyFingerprint.get(),
        )
    }

    private fun decrypt(cipher: SecretCipher, ciphertext: String): String {
        if (ciphertext.isEmpty()) return ""

        return cipher.decrypt(ciphertext)
    }
}
