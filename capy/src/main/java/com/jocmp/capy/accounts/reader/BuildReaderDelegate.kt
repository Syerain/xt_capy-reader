package com.jocmp.capy.accounts.reader

import com.jocmp.capy.AccountDelegate
import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.PlainTextSecretCipher
import com.jocmp.capy.SecretCipher
import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.capy.db.Database
import com.jocmp.readerclient.GoogleReader
import java.net.URI

internal fun buildReaderDelegate(
    source: Source,
    database: Database,
    path: URI,
    preferences: AccountPreferences,
    clientCertManager: ClientCertManager = ClientCertManager { builder, _ -> builder },
    sshTunnelManager: SshTunnelManager? = null,
    sessionKey: String = "",
    secretCipher: SecretCipher = PlainTextSecretCipher,
): AccountDelegate {
    val httpClient = ReaderOkHttpClient.forAccount(
        path = path,
        preferences = preferences,
        clientCertManager = clientCertManager,
        sshTunnelManager = sshTunnelManager,
        sessionKey = sessionKey,
        secretCipher = secretCipher,
    )

    return ReaderAccountDelegate(
        source = source,
        database = database,
        googleReader = GoogleReader.create(
            client = httpClient,
            baseURL = preferences.url.get()
        ),
        preferences = preferences,
    )
}
