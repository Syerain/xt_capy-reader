package com.jocmp.capy.accounts.reader

import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.PlainTextSecretCipher
import com.jocmp.capy.SecretCipher
import com.jocmp.capy.accounts.BasicAuthInterceptor
import com.jocmp.capy.accounts.httpClientBuilder
import com.jocmp.capy.accounts.clientCertAlias
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import okhttp3.OkHttpClient
import java.net.URI

internal object ReaderOkHttpClient {
    fun forAccount(
        path: URI,
        preferences: AccountPreferences,
        clientCertManager: ClientCertManager,
        sshTunnelManager: SshTunnelManager? = null,
        sessionKey: String = "",
        secretCipher: SecretCipher = PlainTextSecretCipher,
    ): OkHttpClient {
        val builder = httpClientBuilder(cachePath = path)
            .addInterceptor(
                BasicAuthInterceptor {
                    val secret = preferences.password.get()

                    "GoogleLogin auth=${secret}"
                }
            )
            .clientCertAlias(clientCertManager, preferences.clientCertAlias.get())

        if (sshTunnelManager == null) {
            return builder.build()
        }

        return sshTunnelManager
            .configureClient(builder, preferences, sessionKey, secretCipher)
            .build()
    }
}
