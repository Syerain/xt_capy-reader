package com.capyreader.app.common

import com.jocmp.capy.accounts.ssh.SshAuthType
import com.jocmp.capy.accounts.ssh.SshTunnelConfig
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SshTunnelImageCallFactoryTest {
    private val tunnelConfig = SshTunnelConfig(
        host = "",
        port = 22,
        username = "tunnel-user",
        authType = SshAuthType.PASSWORD,
        password = "SSH-PASSWORD",
        remotePort = 8001,
    )

    private val directFailureClient = OkHttpClient.Builder()
        .dns(
            object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    throw UnknownHostException("DIRECT_NETWORK")
                }
            }
        )
        .retryOnConnectionFailure(false)
        .build()

    @Test
    fun externalImageUsesTheDirectClient() {
        val factory = SshTunnelImageCallFactory(
            baseClient = directFailureClient,
            tunnelManager = SshTunnelManager(),
        )
        val call = factory.newCall(
            Request.Builder().url("https://external.example/photo.jpg").build()
        )

        val error = assertThrows(UnknownHostException::class.java) {
            call.execute()
        }

        assertEquals("DIRECT_NETWORK", error.message)
    }

    @Test
    fun matchingServerImageUsesTheTunnelAndKeepsItsUrl() {
        val manager = SshTunnelManager()
        manager.registerRoute(
            serviceUrl = "https://jwulong.syewiki.top:8001/api/greader.php",
            config = tunnelConfig,
            sessionKey = "account:1",
        )
        val factory = SshTunnelImageCallFactory(
            baseClient = directFailureClient,
            tunnelManager = manager,
        )
        val call = factory.newCall(
            Request.Builder()
                .url("https://jwulong.syewiki.top:8001/f.php?h=PhMwcc8Ia8s&t=1798337647")
                .build()
        )

        assertEquals("jwulong.syewiki.top", call.request().url.host)
        assertEquals(8001, call.request().url.port)
        assertEquals("/f.php", call.request().url.encodedPath)
        assertEquals("h=PhMwcc8Ia8s&t=1798337647", call.request().url.encodedQuery)

        val error = assertThrows(IOException::class.java) {
            call.execute()
        }

        assertTrue(error.message.orEmpty().contains("SSH host is required"))
        assertFalse(error.message.orEmpty().contains("DIRECT_NETWORK"))
    }
}
