package com.jocmp.capy.accounts.ssh

enum class SshAuthType {
    PASSWORD,
    PRIVATE_KEY,
}

class SshTunnelConfig(
    val host: String,
    val port: Int,
    val username: String,
    val authType: SshAuthType,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val remoteHost: String = "127.0.0.1",
    val remotePort: Int,
    val hostKeyFingerprint: String = "",
) {
    internal fun hasSameSettings(other: SshTunnelConfig): Boolean {
        // Fingerprint is only consulted when opening a new session; a live tunnel has
        // already authenticated the host key and can be reused after its fingerprint
        // is attached to the config.
        return host == other.host &&
            port == other.port &&
            username == other.username &&
            authType == other.authType &&
            password == other.password &&
            privateKey == other.privateKey &&
            passphrase == other.passphrase &&
            remoteHost == other.remoteHost &&
            remotePort == other.remotePort
    }

    fun copy(
        host: String = this.host,
        port: Int = this.port,
        username: String = this.username,
        authType: SshAuthType = this.authType,
        password: String = this.password,
        privateKey: String = this.privateKey,
        passphrase: String = this.passphrase,
        remoteHost: String = this.remoteHost,
        remotePort: Int = this.remotePort,
        hostKeyFingerprint: String = this.hostKeyFingerprint,
    ): SshTunnelConfig = SshTunnelConfig(
        host = host,
        port = port,
        username = username,
        authType = authType,
        password = password,
        privateKey = privateKey,
        passphrase = passphrase,
        remoteHost = remoteHost,
        remotePort = remotePort,
        hostKeyFingerprint = hostKeyFingerprint,
    )

    override fun toString(): String {
        return "SshTunnelConfig(" +
            "host=$host, " +
            "port=$port, " +
            "username=$username, " +
            "authType=$authType, " +
            "credentials=<redacted>, " +
            "remoteHost=$remoteHost, " +
            "remotePort=$remotePort, " +
            "hostKeyFingerprint=$hostKeyFingerprint" +
            ")"
    }
}
