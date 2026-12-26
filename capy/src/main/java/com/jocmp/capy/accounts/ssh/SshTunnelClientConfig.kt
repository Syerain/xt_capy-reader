package com.jocmp.capy.accounts.ssh

import okhttp3.OkHttpClient

class SshTunnelClientConfig(
    val manager: SshTunnelManager,
    val config: SshTunnelConfig,
    val sessionKey: String,
) {
    override fun toString(): String {
        return "SshTunnelClientConfig(sessionKey=$sessionKey, config=$config)"
    }
}

internal fun OkHttpClient.Builder.applySshTunnel(
    sshTunnel: SshTunnelClientConfig?,
): OkHttpClient.Builder {
    if (sshTunnel == null) return this

    return sshTunnel.manager.configureClient(
        builder = this,
        config = sshTunnel.config,
        sessionKey = sshTunnel.sessionKey,
    )
}
