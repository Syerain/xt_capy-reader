package com.capyreader.app.common

import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.capy.accounts.ssh.SshTunnelRoute
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Routes Coil requests whose host and port match an SSH-tunnel account through that account's
 * tunnel. Original URLs, Host headers, TLS SNI and query parameters stay untouched; external
 * image hosts keep using the direct client.
 */
class SshTunnelImageCallFactory(
    private val baseClient: OkHttpClient,
    private val tunnelManager: SshTunnelManager,
) : Call.Factory {
    private val tunnelClients = ConcurrentHashMap<SshTunnelRoute, OkHttpClient>()

    override fun newCall(request: Request): Call {
        val route = tunnelManager.routeFor(request.url) ?: return baseClient.newCall(request)
        val client = tunnelClients.computeIfAbsent(route) { matched ->
            tunnelManager
                .configureClient(
                    builder = baseClient.newBuilder(),
                    config = matched.config,
                    sessionKey = matched.sessionKey,
                )
                .build()
        }

        return client.newCall(request)
    }
}
