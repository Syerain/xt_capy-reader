package com.capyreader.app.ui.accounts

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.security.KeyChain
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.capyreader.app.R
import com.capyreader.app.loadAccountModules
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.refresher.RefreshScheduler
import com.jocmp.capy.AccountManager
import com.jocmp.capy.ClientCertManager
import com.jocmp.capy.accounts.Credentials
import com.jocmp.capy.accounts.Source
import com.jocmp.capy.accounts.ssh.SshAuthType
import com.jocmp.capy.accounts.ssh.SshTunnelClientConfig
import com.jocmp.capy.accounts.ssh.SshTunnelConfig
import com.jocmp.capy.accounts.ssh.SshTunnelConnection
import com.jocmp.capy.accounts.ssh.SshTunnelManager
import com.jocmp.capy.accounts.ssh.SshTunnelProgress
import com.jocmp.capy.accounts.ssh.SshTunnelStage
import com.jocmp.capy.accounts.ssh.SshTunnelStageState
import com.jocmp.capy.accounts.withFreshRSSPath
import com.jocmp.capy.accounts.withMinifluxPath
import com.jocmp.capy.common.Async
import com.jocmp.capy.common.launchIO
import com.jocmp.capy.common.optionalURL
import com.jocmp.capy.common.withTrailingSeparator
import com.jocmp.feedfinder.withProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

class LoginViewModel(
    private val routeSource: Source,
    private val accountManager: AccountManager,
    private val appPreferences: AppPreferences,
    private val clientCertManager: ClientCertManager,
    private val refreshScheduler: RefreshScheduler,
    private val sshTunnelManager: SshTunnelManager,
    private val context: Context,
) : ViewModel() {
    private var _username by mutableStateOf("")
    private var _password by mutableStateOf("")
    private var _url by mutableStateOf("")
    private var _clientCertAlias by mutableStateOf("")
    private var _result by mutableStateOf<Async<Unit>>(Async.Uninitialized)
    private var _useApiToken by mutableStateOf(false)
    private var _sshTunnel by mutableStateOf(SshTunnelUiState())
    private var _nextSshLogID = 0L

    val source: Source
        get() = if (routeSource == Source.MINIFLUX && _useApiToken) {
            Source.MINIFLUX_TOKEN
        } else {
            routeSource
        }

    val useApiToken: Boolean
        get() = _useApiToken

    val username
        get() = _username

    val password
        get() = _password

    val url
        get() = _url

    val sshTunnelState: SshTunnelUiState
        get() = _sshTunnel

    val loading: Boolean
        get() = _result is Async.Loading

    val errorMessage: String?
        get() = (_result as? Async.Failure)?.error?.message

    private val useSshTunnel: Boolean
        get() = _sshTunnel.enabled && source.hasCustomURL

    fun setUsername(username: String) {
        if (_username == username) return
        _username = username
        clearSshTestFeedback()
    }

    fun setPassword(password: String) {
        if (_password == password) return
        _password = password
        clearSshTestFeedback()
    }

    fun setURL(url: String) {
        if (_url == url) return
        _url = url
        clearSshTestFeedback()
    }

    val clientCertAlias
        get() = _clientCertAlias

    fun chooseClientCert(activity: Activity) {
        KeyChain.choosePrivateKeyAlias(activity, { alias ->
            val selectedAlias = alias.orEmpty()
            if (_clientCertAlias != selectedAlias) {
                _clientCertAlias = selectedAlias
                clearSshTestFeedback()
            }
        }, null, null, null, null)
    }

    fun clearClientCert() {
        if (_clientCertAlias.isEmpty()) return
        _clientCertAlias = ""
        clearSshTestFeedback()
    }

    fun updateUseApiToken(useToken: Boolean) {
        if (_useApiToken == useToken) return
        _useApiToken = useToken
        clearSshTestFeedback()
    }

    fun setSshEnabled(enabled: Boolean) {
        if (_sshTunnel.enabled == enabled) return
        _sshTunnel = _sshTunnel.copy(
            enabled = enabled,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshHost(host: String) {
        if (_sshTunnel.host == host) return
        _sshTunnel = _sshTunnel.copy(
            host = host,
            hostKeyFingerprint = "",
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshPort(port: String) {
        if (_sshTunnel.port == port) return
        _sshTunnel = _sshTunnel.copy(
            port = port,
            hostKeyFingerprint = "",
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshUsername(username: String) {
        if (_sshTunnel.username == username) return
        _sshTunnel = _sshTunnel.copy(
            username = username,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshAuthType(authType: SshAuthType) {
        if (_sshTunnel.authType == authType) return
        _sshTunnel = _sshTunnel.copy(
            authType = authType,
            privateKeyImportError = null,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshPassword(password: String) {
        if (_sshTunnel.password == password) return
        _sshTunnel = _sshTunnel.copy(
            password = password,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshPrivateKey(privateKey: String) {
        if (_sshTunnel.privateKey == privateKey) return
        _sshTunnel = _sshTunnel.copy(
            privateKey = privateKey,
            privateKeyImportError = null,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshPassphrase(passphrase: String) {
        if (_sshTunnel.passphrase == passphrase) return
        _sshTunnel = _sshTunnel.copy(
            passphrase = passphrase,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshRemoteHost(remoteHost: String) {
        if (_sshTunnel.remoteHost == remoteHost) return
        _sshTunnel = _sshTunnel.copy(
            remoteHost = remoteHost,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshRemotePort(remotePort: String) {
        if (_sshTunnel.remotePort == remotePort) return
        _sshTunnel = _sshTunnel.copy(
            remotePort = remotePort,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun setSshRemotePath(remotePath: String) {
        if (_sshTunnel.remotePath == remotePath) return
        _sshTunnel = _sshTunnel.copy(
            remotePath = remotePath,
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    fun importPrivateKey(uri: Uri) {
        viewModelScope.launchIO {
            val result: Result<String> = try {
                val contents = readPrivateKeyFile(uri)

                if (contents.isBlank()) {
                    Result.failure<String>(EmptyPrivateKeyFileException())
                } else {
                    Result.success(contents)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }

            withContext(Dispatchers.Main.immediate) {
                result.fold(
                    onSuccess = { contents ->
                        _sshTunnel = _sshTunnel.copy(
                            authType = SshAuthType.PRIVATE_KEY,
                            privateKey = contents,
                            privateKeyImportError = null,
                            testLogs = emptyList(),
                            testProgress = null,
                        )
                    },
                    onFailure = { error ->
                        val message = context.getString(
                            if (error is EmptyPrivateKeyFileException) {
                                R.string.ssh_error_private_key_file_empty
                            } else {
                                R.string.ssh_error_private_key_import_failed
                            }
                        )

                        _sshTunnel = _sshTunnel.copy(privateKeyImportError = message)
                        Log.e(
                            SSH_LOG_TAG,
                            "$message | ${redactSshSecrets(error.logDetail())}",
                        )
                    },
                )
            }
        }
    }

    fun testConnection() {
        if (_sshTunnel.testing || loading) return
        if (!_sshTunnel.enabled || !source.hasCustomURL) return

        _sshTunnel = _sshTunnel.copy(
            testLogs = emptyList(),
            testProgress = sshStepProgressText(STEP_VALIDATE),
            testing = true,
        )
        appendSshLog(
            level = SshLogLevel.INFO,
            message = context.getString(R.string.ssh_log_test_started),
        )

        val errors = validateLoginInputs()
        if (errors.isNotEmpty()) {
            appendSshLog(
                level = SshLogLevel.ERROR,
                message = sshStepFailureText(STEP_VALIDATE),
                detail = errors.joinToString(separator = "\n"),
                sanitizeDetail = false,
            )
            _sshTunnel = _sshTunnel.copy(testing = false)
            return
        }

        appendSshLog(
            level = SshLogLevel.SUCCESS,
            message = sshStepSuccessText(STEP_VALIDATE),
        )

        val baseConfig = buildSshTunnelConfig()
        val serviceUrl = buildSshServiceUrl()
        val sessionKey = UUID.randomUUID().toString()

        viewModelScope.launchIO {
            try {
                val establishResult = establishTunnelWithProgress(config = baseConfig, sessionKey = sessionKey)
                val connection = establishResult.getOrNull()

                if (connection == null) {
                    recordEstablishFailure(establishResult.exceptionOrNull())
                    return@launchIO
                }

                val effectiveConfig = baseConfig.copy(hostKeyFingerprint = connection.hostKeyFingerprint)

                withContext(Dispatchers.Main.immediate) {
                    _sshTunnel = _sshTunnel.copy(
                        hostKeyFingerprint = connection.hostKeyFingerprint,
                        testProgress = sshStepProgressText(STEP_VERIFY_CREDENTIALS),
                    )
                }

                val verifyResult = verifyWithTunnel(
                    config = effectiveConfig,
                    sessionKey = sessionKey,
                    serviceUrl = serviceUrl,
                )
                val verifyError = verifyResult.exceptionOrNull()

                if (verifyError == null) {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.SUCCESS,
                            message = sshStepSuccessText(STEP_VERIFY_CREDENTIALS),
                        )
                        appendSshLog(
                            level = SshLogLevel.SUCCESS,
                            message = context.getString(R.string.ssh_test_passed),
                        )
                    }
                } else {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.ERROR,
                            message = sshStepFailureText(STEP_VERIFY_CREDENTIALS),
                            detail = verifyError.logDetail(),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val detail = e.logDetail()

                withContext(NonCancellable) {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.ERROR,
                            message = context.getString(R.string.ssh_log_unexpected_error),
                            detail = detail,
                        )
                    }
                }
            } finally {
                closeTunnelSafely(sessionKey)

                withContext(NonCancellable) {
                    withContext(Dispatchers.Main.immediate) {
                        _sshTunnel = _sshTunnel.copy(testing = false)
                    }
                }
            }
        }
    }

    fun submit(onSuccess: () -> Unit) {
        if (_sshTunnel.testing || loading) return

        if (useSshTunnel) {
            submitWithSshTunnel(onSuccess = onSuccess)
        } else {
            submitWithoutSshTunnel(onSuccess = onSuccess)
        }
    }

    private fun submitWithoutSshTunnel(onSuccess: () -> Unit) {
        val missingUsername = source.requiresUsername && username.isBlank()

        if (missingUsername || password.isBlank()) {
            _result = Async.Failure(loginError())
        }

        normalizeURL()

        viewModelScope.launchIO {
            _result = Async.Loading

            credentials.verify()
                .onSuccess { result ->
                    createAccount(credentials = result)

                    withContext(Dispatchers.Main) {
                        onSuccess()
                    }
                }
                .onFailure {
                    _result = Async.Failure(it)
                }
        }
    }

    private fun submitWithSshTunnel(onSuccess: () -> Unit) {
        val errors = validateLoginInputs()

        _sshTunnel = _sshTunnel.copy(
            testLogs = emptyList(),
            testProgress = sshStepProgressText(STEP_VALIDATE),
        )

        if (errors.isNotEmpty()) {
            val message = errors.joinToString(separator = "\n")

            appendSshLog(
                level = SshLogLevel.ERROR,
                message = sshStepFailureText(STEP_VALIDATE),
                detail = message,
                sanitizeDetail = false,
            )
            _result = Async.Failure(Error(message))
            return
        }

        appendSshLog(
            level = SshLogLevel.SUCCESS,
            message = sshStepSuccessText(STEP_VALIDATE),
        )

        _result = Async.Loading

        val baseConfig = buildSshTunnelConfig()
        val serviceUrl = buildSshServiceUrl()
        val sessionKey = UUID.randomUUID().toString()

        viewModelScope.launchIO {
            try {
                val establishResult = establishTunnelWithProgress(config = baseConfig, sessionKey = sessionKey)
                val connection = establishResult.getOrNull()

                if (connection == null) {
                    val error = establishResult.exceptionOrNull()
                    recordEstablishFailure(error)

                    withContext(Dispatchers.Main.immediate) {
                        _result = Async.Failure(
                            Error(
                                context.getString(
                                    R.string.ssh_error_tunnel_failed,
                                    redactedErrorDetail(error),
                                )
                            )
                        )
                    }
                    return@launchIO
                }

                val effectiveConfig = baseConfig.copy(hostKeyFingerprint = connection.hostKeyFingerprint)

                withContext(Dispatchers.Main.immediate) {
                    _sshTunnel = _sshTunnel.copy(
                        hostKeyFingerprint = connection.hostKeyFingerprint,
                        testProgress = sshStepProgressText(STEP_VERIFY_CREDENTIALS),
                    )
                }

                val verifyResult = verifyWithTunnel(
                    config = effectiveConfig,
                    sessionKey = sessionKey,
                    serviceUrl = serviceUrl,
                )
                val verifyError = verifyResult.exceptionOrNull()

                if (verifyError == null) {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.SUCCESS,
                            message = sshStepSuccessText(STEP_VERIFY_CREDENTIALS),
                        )
                    }

                    createAccount(credentials = verifyResult.getOrThrow(), sshTunnel = effectiveConfig)

                    withContext(Dispatchers.Main.immediate) {
                        onSuccess()
                    }
                } else {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.ERROR,
                            message = sshStepFailureText(STEP_VERIFY_CREDENTIALS),
                            detail = verifyError.logDetail(),
                        )
                        _result = Async.Failure(
                            Error(
                                context.getString(
                                    R.string.ssh_error_step_failed,
                                    sshStepName(STEP_VERIFY_CREDENTIALS),
                                    redactedErrorDetail(verifyError),
                                )
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val detail = e.logDetail()

                withContext(NonCancellable) {
                    withContext(Dispatchers.Main.immediate) {
                        appendSshLog(
                            level = SshLogLevel.ERROR,
                            message = context.getString(R.string.ssh_log_login_failed),
                            detail = detail,
                        )
                        _result = Async.Failure(
                            Error(
                                context.getString(
                                    R.string.ssh_error_login_failed,
                                    redactedErrorDetail(e),
                                )
                            )
                        )
                    }
                }
            } finally {
                closeTunnelSafely(sessionKey)
            }
        }
    }

    private fun normalizeURL() {
        if (!source.hasCustomURL || _url.isBlank()) {
            return
        }

        _url = normalizeServiceUrl(_url)
    }

    private fun normalizeServiceUrl(value: String): String {
        return value
            .trim()
            .withProtocol
            .withTrailingSeparator
            .let {
                when (source) {
                    Source.MINIFLUX,
                    Source.MINIFLUX_TOKEN -> withMinifluxPath(it)
                    else -> withFreshRSSPath(it, source)
                }
            }
    }

    private val credentials: Credentials
        get() = Credentials.from(
            source = source,
            username = username,
            password = password,
            url = url,
            clientCertAlias = clientCertAlias,
            clientCertManager = clientCertManager,
        )

    private fun createAccount(
        credentials: Credentials,
        sshTunnel: SshTunnelConfig? = null,
    ) {
        val accountID = accountManager.createAccount(
            username = credentials.username,
            password = credentials.secret,
            url = credentials.url,
            source = credentials.source,
            clientCertAlias = clientCertAlias,
            sshTunnel = sshTunnel,
        )

        selectAccount(accountID)

        loadAccountModules()

        refreshScheduler.initialize()
    }

    private fun selectAccount(id: String) {
        appPreferences.accountID.set(id)
    }

    private fun loginError() = Error("Error logging in")

    private fun validateLoginInputs(): List<String> = buildList {
        if ((!_sshTunnel.enabled || _url.isNotBlank()) && source.hasCustomURL) {
            validateLoginURL()?.let { error -> add(error) }
        }

        if (source.requiresUsername && _username.isBlank()) {
            add(context.getString(R.string.ssh_error_rss_username_required))
        }
        if (_password.isBlank()) {
            add(
                context.getString(
                    if (source == Source.MINIFLUX_TOKEN) {
                        R.string.ssh_error_rss_token_required
                    } else {
                        R.string.ssh_error_rss_password_required
                    }
                )
            )
        }

        addAll(validateSshFields())
    }

    private fun validateLoginURL(): String? {
        if (!source.hasCustomURL) return null

        val value = _url.trim()
        if (value.isEmpty()) {
            return context.getString(R.string.ssh_error_url_required)
        }

        val url = optionalURL(value.withProtocol)
        if (url == null || url.host.isNullOrBlank()) {
            return context.getString(R.string.ssh_error_url_invalid)
        }

        return null
    }

    private fun validateSshFields(): List<String> = buildList {
        if (_sshTunnel.host.isBlank()) {
            add(context.getString(R.string.ssh_error_host_required))
        }
        if (parsePort(_sshTunnel.port) == null) {
            add(context.getString(R.string.ssh_error_port_invalid))
        }
        if (_sshTunnel.username.isBlank()) {
            add(context.getString(R.string.ssh_error_username_required))
        }
        when (_sshTunnel.authType) {
            SshAuthType.PASSWORD -> if (_sshTunnel.password.isBlank()) {
                add(context.getString(R.string.ssh_error_password_required))
            }

            SshAuthType.PRIVATE_KEY -> if (_sshTunnel.privateKey.isBlank()) {
                add(context.getString(R.string.ssh_error_private_key_required))
            }
        }
        if (_sshTunnel.remoteHost.isBlank()) {
            add(context.getString(R.string.ssh_error_remote_host_required))
        }
        if (parsePort(_sshTunnel.remotePort) == null) {
            add(context.getString(R.string.ssh_error_remote_port_invalid))
        }
    }

    private fun parsePort(value: String): Int? {
        return value.trim().toIntOrNull()?.takeIf { it in PORT_RANGE }
    }

    private fun buildSshTunnelConfig(): SshTunnelConfig {
        return SshTunnelConfig(
            host = _sshTunnel.host.trim(),
            port = requireNotNull(parsePort(_sshTunnel.port)),
            username = _sshTunnel.username.trim(),
            authType = _sshTunnel.authType,
            password = _sshTunnel.password,
            privateKey = _sshTunnel.privateKey,
            passphrase = _sshTunnel.passphrase,
            remoteHost = _sshTunnel.remoteHost.trim(),
            remotePort = requireNotNull(parsePort(_sshTunnel.remotePort)),
            hostKeyFingerprint = _sshTunnel.hostKeyFingerprint,
        )
    }

    private fun buildSshServiceUrl(): String {
        if (_url.isNotBlank()) {
            return normalizeServiceUrl(_url)
        }

        return sshServiceUrl(
            source = source,
            remoteHost = _sshTunnel.remoteHost,
            remotePort = requireNotNull(parsePort(_sshTunnel.remotePort)),
            remotePath = _sshTunnel.remotePath,
        )
    }

    private suspend fun establishTunnelWithProgress(
        config: SshTunnelConfig,
        sessionKey: String,
    ): Result<SshTunnelConnection> {
        return try {
            sshTunnelManager.establish(
                config = config,
                sessionKey = sessionKey,
                onProgress = { progress -> onSshTunnelProgress(progress) },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private suspend fun onSshTunnelProgress(progress: SshTunnelProgress) {
        val step = progress.stage.toStepNumber() ?: return

        withContext(Dispatchers.Main.immediate) {
            _sshTunnel = _sshTunnel.copy(testProgress = sshStepProgressText(step))

            when (progress.state) {
                SshTunnelStageState.START -> Unit
                SshTunnelStageState.SUCCESS -> appendSshLog(
                    level = SshLogLevel.SUCCESS,
                    message = sshStepSuccessText(step),
                )

                SshTunnelStageState.FAILURE -> appendSshLog(
                    level = SshLogLevel.ERROR,
                    message = sshStepFailureText(step),
                    detail = progress.detail,
                )
            }
        }
    }

    private suspend fun recordEstablishFailure(error: Throwable?) {
        val rawDetail = error?.logDetail()

        withContext(Dispatchers.Main.immediate) {
            val lastError = _sshTunnel.testLogs.lastOrNull { it.level == SshLogLevel.ERROR }

            when {
                lastError == null -> appendSshLog(
                    level = SshLogLevel.ERROR,
                    message = context.getString(R.string.ssh_log_tunnel_failed),
                    detail = rawDetail,
                )

                lastError.detail == null && !rawDetail.isNullOrBlank() -> {
                    val detail = redactSshSecrets(rawDetail)

                    if (detail.isNotBlank()) {
                        val updated = lastError.copy(detail = detail)
                        _sshTunnel = _sshTunnel.copy(
                            testLogs = _sshTunnel.testLogs.map { entry ->
                                if (entry.id == lastError.id) updated else entry
                            }
                        )
                        logSshToLogcat(level = SshLogLevel.ERROR, message = updated.message, detail = detail)
                    }
                }
            }
        }
    }

    private suspend fun verifyWithTunnel(
        config: SshTunnelConfig,
        sessionKey: String,
        serviceUrl: String,
    ): Result<Credentials> {
        return try {
            val tunnelCredentials = Credentials.from(
                source = source,
                username = username,
                password = password,
                url = serviceUrl,
                clientCertAlias = clientCertAlias,
                clientCertManager = clientCertManager,
                sshTunnel = SshTunnelClientConfig(
                    manager = sshTunnelManager,
                    config = config,
                    sessionKey = sessionKey,
                ),
            )

            tunnelCredentials.verify()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun clearSshTestFeedback() {
        if (_sshTunnel.testLogs.isEmpty() && _sshTunnel.testProgress == null) return

        _sshTunnel = _sshTunnel.copy(
            testLogs = emptyList(),
            testProgress = null,
        )
    }

    private fun appendSshLog(
        level: SshLogLevel,
        message: String,
        detail: String? = null,
        sanitizeDetail: Boolean = true,
    ) {
        val preparedDetail = detail
            ?.let { if (sanitizeDetail) redactSshSecrets(it) else it }
            ?.takeIf { it.isNotBlank() }
        val entry = SshLogEntry(
            id = _nextSshLogID++,
            level = level,
            message = message,
            detail = preparedDetail,
        )

        _sshTunnel = _sshTunnel.copy(testLogs = _sshTunnel.testLogs + entry)
        logSshToLogcat(level = level, message = message, detail = preparedDetail)
    }

    private fun logSshToLogcat(
        level: SshLogLevel,
        message: String,
        detail: String?,
    ) {
        val line = if (detail.isNullOrBlank()) message else "$message | $detail"

        when (level) {
            SshLogLevel.ERROR -> Log.e(SSH_LOG_TAG, line)
            SshLogLevel.INFO,
            SshLogLevel.SUCCESS -> Log.i(SSH_LOG_TAG, line)
        }
    }

    private fun redactSshSecrets(text: String): String {
        val secrets = buildList {
            add(_sshTunnel.password)
            add(_sshTunnel.passphrase)
            add(_password)
            add(_sshTunnel.privateKey)
            add(_sshTunnel.privateKey.trim())
        }
            .filter { it.isNotBlank() }
            .distinct()
            .sortedByDescending { it.length }

        return secrets.fold(text) { redacted, secret ->
            redacted.replace(secret, REDACTED_SECRET)
        }
    }

    private fun redactedErrorDetail(error: Throwable?): String {
        val detail = error?.shortDetail() ?: return context.getString(R.string.ssh_error_unknown)

        return redactSshSecrets(detail).ifBlank { context.getString(R.string.ssh_error_unknown) }
    }

    private fun readPrivateKeyFile(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open the selected file")

        return stream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
    }

    private fun sshStepName(step: Int): String {
        return context.getString(
            when (step) {
                STEP_VALIDATE -> R.string.ssh_step_validate
                STEP_TCP_CONNECT -> R.string.ssh_step_tcp_connect
                STEP_SSH_SESSION -> R.string.ssh_step_ssh_session
                STEP_PORT_FORWARD -> R.string.ssh_step_port_forward
                STEP_REMOTE_TARGET -> R.string.ssh_step_remote_target
                STEP_VERIFY_CREDENTIALS -> R.string.ssh_step_verify_credentials
                else -> error("Unknown SSH step: $step")
            }
        )
    }

    private fun sshStepProgressText(step: Int): String {
        return context.getString(
            R.string.ssh_test_progress_step,
            step,
            TOTAL_SSH_STEPS,
            sshStepName(step),
        )
    }

    private fun sshStepSuccessText(step: Int): String {
        return context.getString(
            R.string.ssh_log_step_success,
            step,
            TOTAL_SSH_STEPS,
            sshStepName(step),
        )
    }

    private fun sshStepFailureText(step: Int): String {
        return context.getString(
            R.string.ssh_log_step_failure,
            step,
            TOTAL_SSH_STEPS,
            sshStepName(step),
        )
    }

    private fun closeTunnelSafely(sessionKey: String) {
        try {
            sshTunnelManager.close(sessionKey = sessionKey)
        } catch (e: Exception) {
            Log.e(SSH_LOG_TAG, "Failed to close SSH tunnel session | ${e.javaClass.simpleName}")
        }
    }

    private fun Throwable.shortDetail(): String {
        return message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName.ifBlank { "Unknown" }
    }

    private fun Throwable.logDetail(): String {
        return generateSequence(this) { cause -> cause.cause }
            .take(MAX_CAUSE_DEPTH)
            .joinToString(separator = " <- ") { cause ->
                val name = cause.javaClass.simpleName.ifBlank { "Throwable" }
                cause.message?.takeIf { it.isNotBlank() }?.let { "${name}: $it" } ?: name
            }
    }
}

private class EmptyPrivateKeyFileException : IOException("The selected private key file is empty")

private fun SshTunnelStage.toStepNumber(): Int? {
    return when (this) {
        SshTunnelStage.VALIDATE -> null
        SshTunnelStage.TCP_CONNECT -> STEP_TCP_CONNECT
        SshTunnelStage.SSH_SESSION -> STEP_SSH_SESSION
        SshTunnelStage.PORT_FORWARD -> STEP_PORT_FORWARD
        SshTunnelStage.REMOTE_TARGET -> STEP_REMOTE_TARGET
    }
}

private const val TOTAL_SSH_STEPS = 6
private const val STEP_VALIDATE = 1
private const val STEP_TCP_CONNECT = 2
private const val STEP_SSH_SESSION = 3
private const val STEP_PORT_FORWARD = 4
private const val STEP_REMOTE_TARGET = 5
private const val STEP_VERIFY_CREDENTIALS = 6
private const val MAX_CAUSE_DEPTH = 5
private const val REDACTED_SECRET = "[redacted]"
private val PORT_RANGE = 1..65535
