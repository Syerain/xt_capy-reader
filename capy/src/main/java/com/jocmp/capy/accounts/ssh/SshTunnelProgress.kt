package com.jocmp.capy.accounts.ssh

enum class SshTunnelStage {
    VALIDATE,
    TCP_CONNECT,
    SSH_SESSION,
    PORT_FORWARD,
    REMOTE_TARGET,
}

enum class SshTunnelStageState {
    START,
    SUCCESS,
    FAILURE,
}

data class SshTunnelProgress(
    val stage: SshTunnelStage,
    val state: SshTunnelStageState,
    val detail: String? = null,
    val hostKeyFingerprint: String? = null,
)

data class SshTunnelConnection(
    val localPort: Int,
    val hostKeyFingerprint: String,
)
