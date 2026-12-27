package com.jocmp.capy

import com.jocmp.capy.accounts.FaviconPolicy
import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshTunnelConfig
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.capy.db.Database
import java.io.File
import java.io.FileFilter
import java.net.URI
import java.util.UUID

class AccountManager(
    val rootFolder: URI,
    private val cacheDirectory: URI,
    private val databaseProvider: DatabaseProvider,
    private val preferenceStoreProvider: PreferenceStoreProvider,
    private val faviconPolicy: FaviconPolicy,
    private val clientCertManager: ClientCertManager = ClientCertManager { builder, _ -> builder },
    private val userAgent: () -> String,
    private val acceptLanguage: String,
    private val sshTunnelManager: SshTunnelManager = SshTunnelManager(),
    private val secretCipher: SecretCipher = PlainTextSecretCipher,
) {
    fun findByID(
        id: String,
        database: Database = databaseProvider.build(id),
    ): Account? {
        val existingAccount = findAccountFile(id) ?: return null

        return buildAccount(existingAccount, database)
    }

    fun createAccount(
        username: String,
        password: String,
        url: String,
        source: Source,
        clientCertAlias: String = "",
        sshTunnel: SshTunnelConfig? = null,
    ): String {
        val accountID = createAccount(source = source)

        preferenceStoreProvider.build(accountID).let { preferences ->
            preferences.username.set(username)
            preferences.password.set(password)
            preferences.url.set(url)
            preferences.clientCertAlias.set(clientCertAlias)

            if (sshTunnel != null) {
                preferences.sshTunnelEnabled.set(true)
                preferences.sshHost.set(sshTunnel.host)
                preferences.sshPort.set(sshTunnel.port)
                preferences.sshUsername.set(sshTunnel.username)
                preferences.sshAuthType.set(sshTunnel.authType)
                preferences.sshPasswordEncrypted.set(encryptSecret(sshTunnel.password))
                preferences.sshPrivateKeyEncrypted.set(encryptSecret(sshTunnel.privateKey))
                preferences.sshPassphraseEncrypted.set(encryptSecret(sshTunnel.passphrase))
                preferences.sshRemoteHost.set(sshTunnel.remoteHost)
                preferences.sshRemotePort.set(sshTunnel.remotePort)
                preferences.sshHostKeyFingerprint.set(sshTunnel.hostKeyFingerprint)
            }

            syncSshRoute(accountID = accountID, preferences = preferences)
        }

        return accountID
    }

    fun createAccount(source: Source): String {
        val accountID = UUID.randomUUID().toString()

        accountFolder().apply {
            if (!exists()) {
                mkdir()
            }
        }

        preferenceStoreProvider.build(accountID).source.set(source)

        accountFile(accountID).apply { mkdir() }

        return accountID
    }

    fun removeAccount(accountID: String) {
        sshTunnelManager.unregisterRoutes(sessionKey = accountSessionKey(accountID))
        sshTunnelManager.close(sessionKey = accountSessionKey(accountID))

        val accountFile = findAccountFile(accountID)

        accountFile?.deleteRecursively()
        runCatching {
            File(cacheDirectory.path, accountID).deleteRecursively()
        }
        databaseProvider.delete(accountID)
        preferenceStoreProvider.delete(accountID)
    }

    fun removeAllAccounts() {
        val accounts = accountFolder()
            .takeIf { it.isDirectory }
            ?.listFiles()
            ?.filter { it.isDirectory }
            .orEmpty()

        accounts.forEach { account ->
            removeAccount(account.name)
        }
    }

    private fun accountFile(id: String): File {
        return File(accountFolder(), id)
    }

    private fun accountFolder() = File(rootFolder.path, DIRECTORY_NAME)

    private fun buildAccount(
        path: File,
        database: Database,
        preferences: AccountPreferences = preferenceStoreProvider.build(path.name)
    ): Account {
        val id = path.name
        val pathURI = path.toURI()
        val cacheDirectory = File(cacheDirectory.path, id).toURI()

        syncSshRoute(accountID = id, preferences = preferences)

        return Account(
            id = id,
            path = pathURI,
            cacheDirectory = cacheDirectory,
            database = database,
            source = preferences.source.get(),
            preferences = preferences,
            faviconPolicy = faviconPolicy,
            clientCertManager = clientCertManager,
            userAgent = userAgent,
            acceptLanguage = acceptLanguage,
            sshTunnelManager = sshTunnelManager,
            secretCipher = secretCipher,
        )
    }

    private fun encryptSecret(value: String): String {
        if (value.isEmpty()) return ""

        return secretCipher.encrypt(value)
    }

    private fun syncSshRoute(accountID: String, preferences: AccountPreferences) {
        val sessionKey = accountSessionKey(accountID)
        val config = runCatching { preferences.sshTunnelConfig(secretCipher) }.getOrNull()

        if (config != null) {
            sshTunnelManager.registerRoute(
                serviceUrl = preferences.url.get(),
                config = config,
                sessionKey = sessionKey,
            )
        } else {
            sshTunnelManager.unregisterRoutes(sessionKey = sessionKey)
        }
    }

    private fun accountSessionKey(accountID: String): String = "account:$accountID"

    private fun findAccountFile(id: String): File? {
        return accountFolder().listFiles(AccountFileFilter(id))?.firstOrNull()
    }

    companion object {
        private const val DIRECTORY_NAME = "accounts"
    }
}

private class AccountFileFilter(private val id: String) : FileFilter {
    override fun accept(pathname: File?) = pathname?.name == id
}
