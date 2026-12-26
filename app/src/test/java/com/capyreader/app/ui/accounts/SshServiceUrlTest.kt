package com.capyreader.app.ui.accounts

import com.jocmp.capy.accounts.Source
import org.junit.Assert.assertEquals
import org.junit.Test

class SshServiceUrlTest {
    @Test
    fun `FreshRSS derives an HTTP URL and appends its API path`() {
        assertEquals(
            "http://127.0.0.1:8080/api/greader.php/",
            sshServiceUrl(
                source = Source.FRESHRSS,
                remoteHost = "127.0.0.1",
                remotePort = 8080,
                remotePath = "",
            ),
        )
        assertEquals(
            "http://rss.internal:8080/freshrss/api/greader.php/",
            sshServiceUrl(
                source = Source.FRESHRSS,
                remoteHost = "rss.internal",
                remotePort = 8080,
                remotePath = "/freshrss/",
            ),
        )
    }

    @Test
    fun `Miniflux appends v1 and Reader keeps the explicit path`() {
        assertEquals(
            "http://127.0.0.1:8081/v1/",
            sshServiceUrl(
                source = Source.MINIFLUX_TOKEN,
                remoteHost = "127.0.0.1",
                remotePort = 8081,
                remotePath = "",
            ),
        )
        assertEquals(
            "http://feed.internal:9000/custom/reader/",
            sshServiceUrl(
                source = Source.READER,
                remoteHost = "feed.internal",
                remotePort = 9000,
                remotePath = "custom/reader",
            ),
        )
    }

    @Test
    fun `IPv6 forwarding target is bracketed`() {
        assertEquals(
            "http://[::1]:8080/api/greader.php/",
            sshServiceUrl(
                source = Source.FRESHRSS,
                remoteHost = "::1",
                remotePort = 8080,
                remotePath = "",
            ),
        )
    }
}
