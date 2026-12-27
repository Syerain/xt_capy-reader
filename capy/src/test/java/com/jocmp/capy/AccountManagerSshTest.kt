package com.jocmp.capy

import com.jocmp.capy.accounts.FakeFaviconPolicy
import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshAuthType
import com.jocmp.capy.accounts.ssh.SshTunnelConfig
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.capy.db.Database
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AccountManagerSshTest {
    @JvmField
    @Rule
    var rootFolder = TemporaryFolder()

    private val preferencesByAccount = mutableMapOf<String, AccountPreferences>()

    private val preferenceStoreProvider = object : PreferenceStoreProvider {
        override fun build(accountID: String): AccountPreferences {
            return preferencesByAccount.getOrPut(accountID) {
                AccountPreferences(InMemoryDataStore())
            }
        }

        override fun delete(accountID: String) {
            preferencesByAccount.remove(accountID)
        }
    }

    private val databaseProvider = object : DatabaseProvider {
        override fun build(accountID: String): Database = error("Database should not be built in this test")

        override fun delete(accountID: String) = Unit
    }

    private fun buildManager(
        cipher: SecretCipher,
        root: File = rootFolder.newFolder(),
        cache: File = rootFolder.newFolder(),
        tunnelManager: SshTunnelManager = SshTunnelManager(cipher),
    ): AccountManager {
        return AccountManager(
            rootFolder = root.toURI(),
            cacheDirectory = cache.toURI(),
            databaseProvider = databaseProvider,
            preferenceStoreProvider = preferenceStoreProvider,
            faviconPolicy = FakeFaviconPolicy,
            userAgent = { "TestUserAgent" },
            acceptLanguage = "en-US",
            sshTunnelManager = tunnelManager,
            secretCipher = cipher,
        )
    }

    @Test
    fun createAccountStoresEncryptedSshSettings() {
        val cipher = PrefixCipher()
        val manager = buildManager(cipher)
        val tunnel = SshTunnelConfig(
            host = "ssh.example.com",
            port = 2222,
            username = "feed-user",
            authType = SshAuthType.PRIVATE_KEY,
            password = "SSH-PASSWORD",
            privateKey = "PRIVATE-KEY-MATERIAL",
            passphrase = "KEY-PASSPHRASE",
            remoteHost = "feed.internal",
            remotePort = 8443,
            hostKeyFingerprint = "SHA256:expected",
        )

        val accountID = manager.createAccount(
            username = "feed-user",
            password = "feed-password",
            url = "https://feed.example.com/",
            source = Source.FRESHRSS,
            clientCertAlias = "cert-alias",
            sshTunnel = tunnel,
        )

        val preferences = preferencesByAccount.getValue(accountID)

        assertEquals(true, preferences.sshTunnelEnabled.get())
        assertEquals("ssh.example.com", preferences.sshHost.get())
        assertEquals(2222, preferences.sshPort.get())
        assertEquals("feed-user", preferences.sshUsername.get())
        assertEquals(SshAuthType.PRIVATE_KEY, preferences.sshAuthType.get())
        assertEquals("enc:SSH-PASSWORD", preferences.sshPasswordEncrypted.get())
        assertEquals("enc:PRIVATE-KEY-MATERIAL", preferences.sshPrivateKeyEncrypted.get())
        assertEquals("enc:KEY-PASSPHRASE", preferences.sshPassphraseEncrypted.get())
        assertEquals("feed.internal", preferences.sshRemoteHost.get())
        assertEquals(8443, preferences.sshRemotePort.get())
        assertEquals("SHA256:expected", preferences.sshHostKeyFingerprint.get())
        assertEquals("cert-alias", preferences.clientCertAlias.get())

        val storedTunnel = assertNotNull(preferences.sshTunnelConfig(cipher))

        assertEquals(tunnel.host, storedTunnel.host)
        assertEquals(tunnel.port, storedTunnel.port)
        assertEquals(tunnel.username, storedTunnel.username)
        assertEquals(tunnel.authType, storedTunnel.authType)
        assertEquals(tunnel.password, storedTunnel.password)
        assertEquals(tunnel.privateKey, storedTunnel.privateKey)
        assertEquals(tunnel.passphrase, storedTunnel.passphrase)
        assertEquals(tunnel.remoteHost, storedTunnel.remoteHost)
        assertEquals(tunnel.remotePort, storedTunnel.remotePort)
        assertEquals(tunnel.hostKeyFingerprint, storedTunnel.hostKeyFingerprint)
    }

    @Test
    fun createAccountRegistersTunnelRouteAndRemoveUnregistersIt() {
        val cipher = PrefixCipher()
        val tunnelManager = SshTunnelManager(cipher)
        val manager = buildManager(cipher = cipher, tunnelManager = tunnelManager)
        val tunnel = SshTunnelConfig(
            host = "ssh.example.com",
            port = 22,
            username = "tunnel-user",
            authType = SshAuthType.PASSWORD,
            password = "SSH-PASSWORD",
            remotePort = 8001,
        )

        val accountID = manager.createAccount(
            username = "feed-user",
            password = "feed-password",
            url = "https://jwulong.syewiki.top:8001/api/greader.php",
            source = Source.FRESHRSS,
            sshTunnel = tunnel,
        )

        val route = assertNotNull(tunnelManager.routeFor("jwulong.syewiki.top", 8001))
        assertEquals("account:$accountID", route.sessionKey)
        assertNull(tunnelManager.routeFor("jwulong.syewiki.top", 443))

        manager.removeAccount(accountID)

        assertNull(tunnelManager.routeFor("jwulong.syewiki.top", 8001))
    }

    @Test
    fun createAccountWithoutSshLeavesTunnelDisabled() {
        val manager = buildManager(PrefixCipher())

        val accountID = manager.createAccount(
            username = "feed-user",
            password = "feed-password",
            url = "https://feed.example.com/",
            source = Source.FRESHRSS,
        )

        val preferences = preferencesByAccount.getValue(accountID)

        assertEquals(false, preferences.sshTunnelEnabled.get())
        assertEquals("", preferences.sshPasswordEncrypted.get())
        assertNull(preferences.sshTunnelConfig(PrefixCipher()))
    }

    @Test
    fun removeAccountClearsCacheAndAccountFiles() {
        val cipher = PrefixCipher()
        val root = rootFolder.newFolder()
        val cache = rootFolder.newFolder()
        val manager = buildManager(cipher = cipher, root = root, cache = cache)
        val accountID = manager.createAccount("foo", "bar", "", Source.LOCAL)
        val cacheFolder = File(cache, accountID).apply { mkdirs() }
        File(cacheFolder, "http_cache").mkdirs()

        manager.removeAccount(accountID)

        assertFalse(cacheFolder.exists())
        assertFalse(File(root, "accounts").resolve(accountID).exists())
        assertNull(preferencesByAccount[accountID])
    }

    @Test
    fun removeAllAccountsRemovesEveryAccount() {
        val cipher = PrefixCipher()
        val root = rootFolder.newFolder()
        val cache = rootFolder.newFolder()
        val manager = buildManager(cipher = cipher, root = root, cache = cache)
        val first = manager.createAccount("first", "password", "", Source.LOCAL)
        val second = manager.createAccount("second", "password", "", Source.LOCAL)

        manager.removeAllAccounts()

        val remaining = File(root, "accounts").listFiles().orEmpty().filter { it.isDirectory }

        assertEquals(emptyList(), remaining.map { it.name })
        assertFalse(File(root, "accounts").resolve(first).exists())
        assertFalse(File(root, "accounts").resolve(second).exists())
        assertNull(preferencesByAccount[first])
        assertNull(preferencesByAccount[second])
    }

    @Test
    fun removeAllAccountsWithoutAccountsFolderDoesNothing() {
        val root = rootFolder.newFolder()
        val manager = buildManager(cipher = PrefixCipher(), root = root)

        manager.removeAllAccounts()

        assertFalse(File(root, "accounts").exists())
    }

    private class PrefixCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = "enc:$plaintext"

        override fun decrypt(ciphertext: String): String = ciphertext.removePrefix("enc:")
    }
}
