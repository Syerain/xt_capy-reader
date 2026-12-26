package com.capyreader.app.ui.accounts

import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshAuthType
import com.jocmp.capy.accounts.withFreshRSSPath
import com.jocmp.capy.accounts.withMinifluxPath
import com.jocmp.capy.common.withTrailingSeparator

const val SSH_LOG_TAG = "CapyXT-SSH"

const val DEFAULT_SSH_REMOTE_HOST = "127.0.0.1"

enum class SshLogLevel {
    INFO,
    SUCCESS,
    ERROR,
}

data class SshLogEntry(
    val id: Long,
    val level: SshLogLevel,
    val message: String,
    val detail: String? = null,
)

data class SshTunnelUiState(
    val enabled: Boolean = false,
    val host: String = "",
    val port: String = "",
    val username: String = "",
    val authType: SshAuthType = SshAuthType.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val remoteHost: String = DEFAULT_SSH_REMOTE_HOST,
    val remotePort: String = "",
    val remotePath: String = "",
    val hostKeyFingerprint: String = "",
    val testing: Boolean = false,
    val testProgress: String? = null,
    val testLogs: List<SshLogEntry> = emptyList(),
    val privateKeyImportError: String? = null,
)

internal fun sshServiceUrl(
    source: Source,
    remoteHost: String,
    remotePort: Int,
    remotePath: String,
): String {
    val host = remoteHost.trim().let { value ->
        if (value.contains(':') && !value.startsWith("[")) "[$value]" else value
    }
    val path = remotePath.trim().trim('/')
    val base = buildString {
        append("http://")
        append(host)
        append(':')
        append(remotePort)
        append('/')
        if (path.isNotEmpty()) {
            append(path)
            append('/')
        }
    }

    return base.withTrailingSeparator.let {
        when (source) {
            Source.MINIFLUX,
            Source.MINIFLUX_TOKEN -> withMinifluxPath(it)
            else -> withFreshRSSPath(it, source)
        }
    }
}
