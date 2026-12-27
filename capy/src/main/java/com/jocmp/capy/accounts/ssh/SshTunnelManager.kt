package com.jocmp.capy.accounts.ssh

import com.jocmp.capy.AccountPreferences
import com.jocmp.capy.PlainTextSecretCipher
import com.jocmp.capy.SecretCipher
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchChangedHostKeyException
import com.jcraft.jsch.Logger
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.ConcurrentHashMap
import javax.net.SocketFactory

private const val CONNECT_TIMEOUT_MS = 15_000
private const val SERVER_ALIVE_INTERVAL_MS = 15_000
private const val SERVER_ALIVE_COUNT_MAX = 3
private const val REDACTED = "[redacted]"

private val LOOPBACK_ADDRESS: InetAddress =
    InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

class SshTunnelRoute internal constructor(
    val sessionKey: String,
    val config: SshTunnelConfig,
    internal val routeKey: String,
)

class SshTunnelManager(
    private val secretCipher: SecretCipher = PlainTextSecretCipher,
) {
    private val tunnels = ConcurrentHashMap<String, CachedTunnel>()
    private val mutexes = ConcurrentHashMap<String, Mutex>()
    private val routes = ConcurrentHashMap<String, SshTunnelRoute>()
    private val routeKeysBySession = ConcurrentHashMap<String, MutableSet<String>>()
    private val routeLock = Any()

    /**
     * Registers the authority that Coil-style image requests must send through the account tunnel.
     * Returns true when [serviceUrl] is a valid HTTP(S) URL and the route was stored.
     */
    fun registerRoute(
        serviceUrl: String,
        config: SshTunnelConfig,
        sessionKey: String,
    ): Boolean {
        val url = serviceUrl.trim().toHttpUrlOrNull() ?: return false
        val key = routeKey(url.host, url.port)

        synchronized(routeLock) {
            unregisterRoutesLocked(sessionKey)
            routes[key] = SshTunnelRoute(
                sessionKey = sessionKey,
                config = config,
                routeKey = key,
            )
            routeKeysBySession[sessionKey] = mutableSetOf(key)
        }

        return true
    }

    fun unregisterRoutes(sessionKey: String) {
        synchronized(routeLock) {
            unregisterRoutesLocked(sessionKey)
        }
    }

    fun routeFor(host: String, port: Int): SshTunnelRoute? {
        return routes[routeKey(host, port)]
    }

    fun routeFor(url: HttpUrl): SshTunnelRoute? {
        return routeFor(host = url.host, port = url.port)
    }

    private fun unregisterRoutesLocked(sessionKey: String) {
        routeKeysBySession.remove(sessionKey)?.forEach { key ->
            routes.computeIfPresent(key) { _, current ->
                if (current.sessionKey == sessionKey) null else current
            }
        }
    }

    private fun routeKey(host: String, port: Int): String {
        return "${host.lowercase()}:$port"
    }

    suspend fun establish(
        config: SshTunnelConfig,
        sessionKey: String,
        onProgress: suspend (SshTunnelProgress) -> Unit = {},
    ): Result<SshTunnelConnection> = withContext(Dispatchers.IO) {
        mutexFor(sessionKey).withLock {
            closeLocked(sessionKey)

            val result = runCatching {
                openTunnel(
                    config = config,
                    onProgress = onProgress,
                )
            }

            result.fold(
                onSuccess = { tunnel ->
                    tunnels[sessionKey] = tunnel

                    Result.success(
                        SshTunnelConnection(
                            localPort = tunnel.localPort,
                            hostKeyFingerprint = tunnel.hostKeyFingerprint,
                        )
                    )
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error

                    if (error is SshTunnelFailure) {
                        Result.failure(IOException(error.message.orEmpty()))
                    } else {
                        Result.failure(
                            IOException(
                                redactSshSecrets(
                                    message = "SSH tunnel failed: ${describeError(error)}",
                                    config = config,
                                )
                            )
                        )
                    }
                },
            )
        }
    }

    fun ensureTunnel(config: SshTunnelConfig, sessionKey: String): Int = runBlocking {
        mutexFor(sessionKey).withLock {
            val existing = tunnels[sessionKey]

            if (existing != null && existing.isAlive() && existing.config.hasSameSettings(config)) {
                return@withLock existing.localPort
            }

            if (existing != null) {
                closeLocked(sessionKey)
            }

            try {
                val tunnel = openTunnel(
                    config = config,
                    onProgress = null,
                )

                tunnels[sessionKey] = tunnel

                tunnel.localPort
            } catch (error: SshTunnelFailure) {
                throw IOException(error.message.orEmpty())
            } catch (error: Throwable) {
                throw IOException(
                    redactSshSecrets(
                        message = "SSH tunnel failed: ${describeError(error)}",
                        config = config,
                    )
                )
            }
        }
    }

    fun configureClient(
        builder: OkHttpClient.Builder,
        preferences: AccountPreferences,
        sessionKey: String,
    ): OkHttpClient.Builder {
        return configureClient(
            builder = builder,
            preferences = preferences,
            sessionKey = sessionKey,
            cipher = secretCipher,
        )
    }

    internal fun configureClient(
        builder: OkHttpClient.Builder,
        preferences: AccountPreferences,
        sessionKey: String,
        cipher: SecretCipher,
    ): OkHttpClient.Builder {
        if (!preferences.sshTunnelEnabled.get()) return builder

        val config = try {
            preferences.sshTunnelConfig(cipher)
        } catch (error: Exception) {
            return builder
                .dns(SshTunnelDns)
                .proxy(Proxy.NO_PROXY)
                .socketFactory(FailingSocketFactory(decryptionFailureMessage(sessionKey)))
        }

        if (config == null) return builder

        return configureClient(
            builder = builder,
            config = config,
            sessionKey = sessionKey,
        )
    }

    fun configureClient(
        builder: OkHttpClient.Builder,
        config: SshTunnelConfig,
        sessionKey: String,
    ): OkHttpClient.Builder {
        return builder
            .dns(SshTunnelDns)
            .proxy(Proxy.NO_PROXY)
            .socketFactory(
                SshTunnelSocketFactory(
                    SshTunnelClientConfig(
                        manager = this,
                        config = config,
                        sessionKey = sessionKey,
                    )
                )
            )
    }

    fun close(sessionKey: String) {
        runBlocking {
            mutexFor(sessionKey).withLock {
                closeLocked(sessionKey)
            }
        }
    }

    fun closeAll() {
        val keys = (tunnels.keys + mutexes.keys).toSet()

        keys.forEach { sessionKey ->
            runBlocking {
                mutexFor(sessionKey).withLock {
                    closeLocked(sessionKey)
                }
            }
        }
    }

    fun encryptSecret(value: String): String {
        if (value.isEmpty()) return ""

        return secretCipher.encrypt(value)
    }

    fun decryptSecret(ciphertext: String): String {
        if (ciphertext.isEmpty()) return ""

        return secretCipher.decrypt(ciphertext)
    }

    private fun mutexFor(sessionKey: String): Mutex {
        return mutexes.computeIfAbsent(sessionKey) { Mutex() }
    }

    private fun closeLocked(sessionKey: String) {
        val tunnel = tunnels.remove(sessionKey) ?: return

        runCatching { tunnel.session.delPortForwardingL(tunnel.localPort) }
        runCatching { tunnel.session.disconnect() }
    }

    private suspend fun openTunnel(
        config: SshTunnelConfig,
        onProgress: (suspend (SshTunnelProgress) -> Unit)?,
    ): CachedTunnel {
        emit(onProgress, SshTunnelProgress(SshTunnelStage.VALIDATE, SshTunnelStageState.START))

        val validationError = validateSshTunnelConfig(config)

        if (validationError != null) {
            emit(
                onProgress,
                SshTunnelProgress(
                    stage = SshTunnelStage.VALIDATE,
                    state = SshTunnelStageState.FAILURE,
                    detail = validationError,
                )
            )

            throw SshTunnelFailure(validationError)
        }

        emit(
            onProgress,
            SshTunnelProgress(
                stage = SshTunnelStage.VALIDATE,
                state = SshTunnelStageState.SUCCESS,
                detail = "SSH tunnel configuration is valid",
            )
        )

        emit(onProgress, SshTunnelProgress(SshTunnelStage.TCP_CONNECT, SshTunnelStageState.START))

        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(config.host, config.port), CONNECT_TIMEOUT_MS)
            }
        } catch (error: Exception) {
            val message = redactSshSecrets(
                message = "Could not connect to SSH server ${config.host}:${config.port}: ${describeError(error)}",
                config = config,
            )

            emit(
                onProgress,
                SshTunnelProgress(
                    stage = SshTunnelStage.TCP_CONNECT,
                    state = SshTunnelStageState.FAILURE,
                    detail = message,
                )
            )

            throw SshTunnelFailure(message)
        }

        emit(
            onProgress,
            SshTunnelProgress(
                stage = SshTunnelStage.TCP_CONNECT,
                state = SshTunnelStageState.SUCCESS,
                detail = "Connected to SSH server ${config.host}:${config.port}",
            )
        )

        var session: Session? = null
        var localPort: Int? = null

        try {
            emit(onProgress, SshTunnelProgress(SshTunnelStage.SSH_SESSION, SshTunnelStageState.START))

            val jsch = JSch().apply {
                setInstanceLogger(NoOpLogger)
            }
            val hostKeyRepository = SshHostKeyRepository(
                expectedFingerprint = config.hostKeyFingerprint,
            )

            jsch.hostKeyRepository = hostKeyRepository

            val connectedSession = try {
                jsch.getSession(config.username, config.host, config.port).also { newSession ->
                    session = newSession

                    configureSession(
                        jsch = jsch,
                        session = newSession,
                        config = config,
                    )

                    newSession.connect(CONNECT_TIMEOUT_MS)
                }
            } catch (error: Exception) {
                val message = sshSessionErrorMessage(
                    error = error,
                    hostKeyRepository = hostKeyRepository,
                    config = config,
                )

                emit(
                    onProgress,
                    SshTunnelProgress(
                        stage = SshTunnelStage.SSH_SESSION,
                        state = SshTunnelStageState.FAILURE,
                        detail = message,
                    )
                )

                throw SshTunnelFailure(message)
            }

            val fingerprint = hostKeyRepository.actualFingerprint
                ?: runCatching { connectedSession.hostKey?.getFingerPrint(jsch) }
                    .getOrNull()
                    .orEmpty()

            if (fingerprint.isBlank()) {
                val message = "SSH host key fingerprint could not be determined"

                emit(
                    onProgress,
                    SshTunnelProgress(
                        stage = SshTunnelStage.SSH_SESSION,
                        state = SshTunnelStageState.FAILURE,
                        detail = message,
                    )
                )

                throw SshTunnelFailure(message)
            }

            emit(
                onProgress,
                SshTunnelProgress(
                    stage = SshTunnelStage.SSH_SESSION,
                    state = SshTunnelStageState.SUCCESS,
                    detail = "SSH session established with ${config.host}:${config.port}",
                    hostKeyFingerprint = fingerprint,
                )
            )

            emit(onProgress, SshTunnelProgress(SshTunnelStage.PORT_FORWARD, SshTunnelStageState.START))

            val boundPort = try {
                connectedSession.setPortForwardingL(
                    "127.0.0.1",
                    0,
                    config.remoteHost,
                    config.remotePort,
                )
            } catch (error: Exception) {
                val message = redactSshSecrets(
                    message = "Could not open local SSH port forwarding: ${describeError(error)}",
                    config = config,
                )

                emit(
                    onProgress,
                    SshTunnelProgress(
                        stage = SshTunnelStage.PORT_FORWARD,
                        state = SshTunnelStageState.FAILURE,
                        detail = message,
                    )
                )

                throw SshTunnelFailure(message)
            }

            localPort = boundPort

            if (boundPort <= 0) {
                val message = "Could not open local SSH port forwarding: no local port was assigned"

                emit(
                    onProgress,
                    SshTunnelProgress(
                        stage = SshTunnelStage.PORT_FORWARD,
                        state = SshTunnelStageState.FAILURE,
                        detail = message,
                    )
                )

                throw SshTunnelFailure(message)
            }

            emit(
                onProgress,
                SshTunnelProgress(
                    stage = SshTunnelStage.PORT_FORWARD,
                    state = SshTunnelStageState.SUCCESS,
                    detail = "Forwarding 127.0.0.1:$boundPort to ${config.remoteHost}:${config.remotePort}",
                )
            )

            emit(onProgress, SshTunnelProgress(SshTunnelStage.REMOTE_TARGET, SshTunnelStageState.START))

            try {
                val channel = connectedSession.openChannel("direct-tcpip") as? ChannelDirectTCPIP
                    ?: throw IOException("direct-tcpip channel is unavailable")

                channel.setHost(config.remoteHost)
                channel.setPort(config.remotePort)
                channel.connect(CONNECT_TIMEOUT_MS)

                if (!channel.isConnected) {
                    throw IOException("direct-tcpip channel was not opened")
                }

                channel.disconnect()
            } catch (error: Exception) {
                val message = redactSshSecrets(
                    message = "Remote target ${config.remoteHost}:${config.remotePort} is not reachable through the SSH server: ${describeError(error)}",
                    config = config,
                )

                emit(
                    onProgress,
                    SshTunnelProgress(
                        stage = SshTunnelStage.REMOTE_TARGET,
                        state = SshTunnelStageState.FAILURE,
                        detail = message,
                    )
                )

                throw SshTunnelFailure(message)
            }

            emit(
                onProgress,
                SshTunnelProgress(
                    stage = SshTunnelStage.REMOTE_TARGET,
                    state = SshTunnelStageState.SUCCESS,
                    detail = "Remote target ${config.remoteHost}:${config.remotePort} is reachable",
                )
            )

            return CachedTunnel(
                config = config,
                session = connectedSession,
                localPort = boundPort,
                hostKeyFingerprint = fingerprint,
            )
        } catch (error: Throwable) {
            localPort?.let { port ->
                runCatching { session?.delPortForwardingL(port) }
            }
            runCatching { session?.disconnect() }

            throw error
        }
    }

    private fun configureSession(
        jsch: JSch,
        session: Session,
        config: SshTunnelConfig,
    ) {
        session.setConfig("StrictHostKeyChecking", "yes")
        session.setConfig("HashKnownHosts", "no")
        session.setConfig("FingerprintHash", "sha256")
        session.setTimeout(CONNECT_TIMEOUT_MS)
        session.setServerAliveInterval(SERVER_ALIVE_INTERVAL_MS)
        session.setServerAliveCountMax(SERVER_ALIVE_COUNT_MAX)
        session.setDaemonThread(true)
        session.userInfo = object : UserInfo {
            override fun getPassphrase(): String? =
                config.passphrase.takeIf { it.isNotEmpty() }

            override fun getPassword(): String? =
                config.password.takeIf { it.isNotEmpty() }

            override fun promptPassword(message: String?): Boolean =
                config.password.isNotEmpty()

            override fun promptPassphrase(message: String?): Boolean =
                config.passphrase.isNotEmpty()

            override fun promptYesNo(message: String?): Boolean = false

            override fun showMessage(message: String?) = Unit
        }

        when (config.authType) {
            SshAuthType.PASSWORD -> {
                session.setConfig("PreferredAuthentications", "password,keyboard-interactive")
                session.setPassword(config.password.toByteArray(Charsets.UTF_8))
            }

            SshAuthType.PRIVATE_KEY -> {
                session.setConfig("PreferredAuthentications", "publickey")

                val passphrase = config.passphrase
                    .takeIf { it.isNotEmpty() }
                    ?.toByteArray(Charsets.UTF_8)

                jsch.addIdentity(
                    "capy-ssh-key",
                    config.privateKey.toByteArray(Charsets.UTF_8),
                    null,
                    passphrase,
                )
            }
        }
    }

    private suspend fun emit(
        onProgress: (suspend (SshTunnelProgress) -> Unit)?,
        progress: SshTunnelProgress,
    ) {
        if (onProgress == null) return

        try {
            onProgress(progress)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            // A progress callback failure must not take down an otherwise healthy tunnel.
        }
    }

    private fun sshSessionErrorMessage(
        error: Exception,
        hostKeyRepository: SshHostKeyRepository,
        config: SshTunnelConfig,
    ): String {
        val rawMessage = error.message.orEmpty()
        val loweredMessage = rawMessage.lowercase()
        val hostKeyChanged = hostKeyRepository.fingerprintMismatch ||
            generateSequence<Throwable>(error) { it.cause }
                .any { it is JSchChangedHostKeyException }

        val message = when {
            hostKeyChanged -> buildString {
                append("SSH host key verification failed: the host key for ${config.host}:${config.port} has changed")
                if (config.hostKeyFingerprint.isNotBlank()) {
                    append(" (expected ${config.hostKeyFingerprint.trim()}, received ${hostKeyRepository.actualFingerprint.orEmpty()})")
                } else {
                    append(" (received ${hostKeyRepository.actualFingerprint.orEmpty()})")
                }
                append(". Refusing to connect.")
            }

            loweredMessage.contains("auth fail") ||
                loweredMessage.contains("auth cancel") ||
                loweredMessage.contains("authentication fail") ->
                "SSH authentication failed for ${config.username}@${config.host}:${config.port}"

            loweredMessage.contains("passphrase") ||
                loweredMessage.contains("private key") ||
                loweredMessage.contains("privatekey") ->
                "SSH private key could not be loaded: ${describeError(error)}"

            else -> "SSH session to ${config.host}:${config.port} failed: ${describeError(error)}"
        }

        return redactSshSecrets(
            message = message,
            config = config,
        )
    }

    private fun decryptionFailureMessage(sessionKey: String): String {
        return "Unable to read the SSH tunnel configuration for session '$sessionKey': " +
            "stored credentials could not be decrypted"
    }

    private class CachedTunnel(
        val config: SshTunnelConfig,
        val session: Session,
        val localPort: Int,
        val hostKeyFingerprint: String,
    ) {
        fun isAlive(): Boolean = session.isConnected
    }

    private class SshTunnelFailure(message: String) : IOException(message)
}

internal fun validateSshTunnelConfig(config: SshTunnelConfig): String? {
    return when {
        config.host.isBlank() -> "SSH host is required"
        config.port !in 1..65535 -> "SSH port must be between 1 and 65535"
        config.username.isBlank() -> "SSH username is required"
        config.remoteHost.isBlank() -> "SSH remote host is required"
        config.remotePort !in 1..65535 -> "SSH remote port must be between 1 and 65535"
        config.authType == SshAuthType.PASSWORD && config.password.isBlank() ->
            "SSH password is required for password authentication"

        config.authType == SshAuthType.PRIVATE_KEY && config.privateKey.isBlank() ->
            "SSH private key is required for private key authentication"

        else -> null
    }
}

internal fun redactSshSecrets(message: String, config: SshTunnelConfig): String {
    if (message.isEmpty()) return message

    var result = message

    listOf(config.password, config.passphrase).forEach { secret ->
        if (secret.isNotEmpty()) {
            result = result.replace(secret, REDACTED)

            if (secret.length >= 8) {
                (0..secret.length - 4).forEach { index ->
                    val fragment = secret.substring(index, index + 4)

                    if (fragment.isNotBlank()) {
                        result = result.replace(fragment, REDACTED)
                    }
                }
            }
        }
    }

    val privateKey = config.privateKey

    if (privateKey.isNotEmpty()) {
        result = result.replace(privateKey, REDACTED)
        result = PEM_BLOCK_REGEX.replace(result, REDACTED)
        privateKey.lines()
            .map { it.trim() }
            .filter { it.length >= 8 }
            .forEach { line -> result = result.replace(line, REDACTED) }
    }

    return result
}

private val PEM_BLOCK_REGEX = Regex("-----BEGIN [^-]+-----[\\s\\S]*?-----END [^-]+-----")

private fun describeError(error: Throwable): String {
    return error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
}

private object NoOpLogger : Logger {
    override fun isEnabled(level: Int): Boolean = false

    override fun log(level: Int, message: String) = Unit
}

private object SshTunnelDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> = listOf(LOOPBACK_ADDRESS)
}

private class SshTunnelSocketFactory(
    private val clientConfig: SshTunnelClientConfig,
) : SocketFactory() {
    override fun createSocket(): Socket = SshTunnelSocket(clientConfig)

    override fun createSocket(host: String?, port: Int): Socket = connectedSocket()

    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = boundSocket(localHost, localPort)

    override fun createSocket(host: InetAddress?, port: Int): Socket = connectedSocket()

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = boundSocket(localAddress, localPort)

    private fun connectedSocket(): Socket {
        return SshTunnelSocket(clientConfig).also { socket ->
            socket.connect(InetSocketAddress(LOOPBACK_ADDRESS, 0), CONNECT_TIMEOUT_MS)
        }
    }

    private fun boundSocket(localAddress: InetAddress?, localPort: Int): Socket {
        return SshTunnelSocket(clientConfig).also { socket ->
            if (localAddress != null) {
                socket.bind(InetSocketAddress(localAddress, localPort))
            }

            socket.connect(InetSocketAddress(LOOPBACK_ADDRESS, 0), CONNECT_TIMEOUT_MS)
        }
    }
}

private class SshTunnelSocket(
    private val clientConfig: SshTunnelClientConfig,
) : Socket() {
    override fun connect(endpoint: SocketAddress, timeout: Int) {
        val localPort = clientConfig.manager.ensureTunnel(
            config = clientConfig.config,
            sessionKey = clientConfig.sessionKey,
        )

        super.connect(InetSocketAddress(LOOPBACK_ADDRESS, localPort), timeout)
    }

    override fun connect(endpoint: SocketAddress) {
        connect(endpoint, 0)
    }
}

private class FailingSocketFactory(
    private val message: String,
) : SocketFactory() {
    override fun createSocket(): Socket = throw IOException(message)

    override fun createSocket(host: String?, port: Int): Socket = throw IOException(message)

    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = throw IOException(message)

    override fun createSocket(host: InetAddress?, port: Int): Socket = throw IOException(message)

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = throw IOException(message)
}
