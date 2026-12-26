package com.jocmp.capy.accounts

import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.PlainTextSecretCipher
import com.jocmp.capy.SecretCipher
import com.jocmp.capy.accounts.miniflux.MinifluxOkHttpClient
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.minifluxclient.Miniflux
import java.net.URI


fun Miniflux.Companion.forAccount(
    path: URI,
    preferences: AccountPreferences,
    source: Source,
    clientCertManager: ClientCertManager = ClientCertManager { builder, _ -> builder },
    sshTunnelManager: SshTunnelManager? = null,
    sessionKey: String = "",
    secretCipher: SecretCipher = PlainTextSecretCipher,
) = create(
        client = MinifluxOkHttpClient.forAccount(
            path = path,
            preferences = preferences,
            source = source,
            clientCertManager = clientCertManager,
            sshTunnelManager = sshTunnelManager,
            sessionKey = sessionKey,
            secretCipher = secretCipher,
        ),
        baseURL = preferences.url.get()
    )

fun withMinifluxPath(url: String): String {
    return if (url.endsWith("/v1") || url.endsWith("/v1/")) {
        url
    } else {
        url.trimEnd('/') + "/v1/"
    }
}
