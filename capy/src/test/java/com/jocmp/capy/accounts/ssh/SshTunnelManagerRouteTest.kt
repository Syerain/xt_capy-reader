package com.jocmp.capy.accounts.ssh

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SshTunnelManagerRouteTest {
    private val config = SshTunnelConfig(
        host = "ssh.example.com",
        port = 22,
        username = "tunnel-user",
        authType = SshAuthType.PASSWORD,
        password = "SSH-PASSWORD",
        remoteHost = "127.0.0.1",
        remotePort = 8001,
    )

    @Test
    fun routeMatchesOnlyTheRegisteredHostAndPort() {
        val manager = SshTunnelManager()

        assertTrue(
            manager.registerRoute(
                serviceUrl = "https://JWULONG.syewiki.top:8001/api/greader.php",
                config = config,
                sessionKey = "account:1",
            )
        )

        val route = assertNotNull(manager.routeFor("jwulong.syewiki.top", 8001))
        assertEquals("account:1", route.sessionKey)
        assertNull(manager.routeFor("jwulong.syewiki.top", 443))
        assertNull(manager.routeFor("example.com", 8001))

        manager.unregisterRoutes("account:1")
        assertNull(manager.routeFor("jwulong.syewiki.top", 8001))
    }

    @Test
    fun routeUsesTheDefaultHttpsPortWhenTheUrlOmitsIt() {
        val manager = SshTunnelManager()

        manager.registerRoute(
            serviceUrl = "https://feeds.example.com/api/greader.php",
            config = config,
            sessionKey = "account:443",
        )

        assertNotNull(manager.routeFor("feeds.example.com", 443))
    }

    @Test
    fun invalidServiceUrlIsNotRegistered() {
        val manager = SshTunnelManager()

        assertFalse(manager.registerRoute("not a url", config, "account:1"))
        assertNull(manager.routeFor("not a url", 80))
    }

    @Test
    fun unregisteringAnOverwrittenRouteKeepsTheCurrentOwner() {
        val manager = SshTunnelManager()
        val secondConfig = config.copy(username = "second-user")

        manager.registerRoute("https://service.example.com:8001", config, "account:1")
        manager.registerRoute("https://service.example.com:8001", secondConfig, "account:2")

        manager.unregisterRoutes("account:1")
        val current = assertNotNull(manager.routeFor("service.example.com", 8001))
        assertEquals("account:2", current.sessionKey)
        assertEquals("second-user", current.config.username)

        manager.unregisterRoutes("account:2")
        assertNull(manager.routeFor("service.example.com", 8001))
    }
}
