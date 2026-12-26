package com.capyreader.app.ui.accounts

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import org.koin.androidx.compose.koinViewModel

@Composable
fun LoginScreen(
    viewModel: LoginViewModel = koinViewModel(),
    onNavigateBack: () -> Unit,
    onSuccess: () -> Unit,
) {
    val activity = LocalActivity.current
    val source = viewModel.source
    val sshState = viewModel.sshTunnelState
    val loginLoading = viewModel.loading
    val sshInputsLocked = sshState.enabled && (sshState.testing || loginLoading)
    val additionalFields: (@Composable () -> Unit)? = if (source.hasCustomURL) {
        {
            SshTunnelSection(
                state = sshState,
                loginLoading = loginLoading,
                onEnabledChange = viewModel::setSshEnabled,
                onHostChange = viewModel::setSshHost,
                onPortChange = viewModel::setSshPort,
                onUsernameChange = viewModel::setSshUsername,
                onAuthTypeChange = viewModel::setSshAuthType,
                onPasswordChange = viewModel::setSshPassword,
                onPrivateKeyChange = viewModel::setSshPrivateKey,
                onPassphraseChange = viewModel::setSshPassphrase,
                onRemoteHostChange = viewModel::setSshRemoteHost,
                onRemotePortChange = viewModel::setSshRemotePort,
                onRemotePathChange = viewModel::setSshRemotePath,
                onPrivateKeyFilePicked = viewModel::importPrivateKey,
                onTestConnection = viewModel::testConnection,
            )
        }
    } else {
        null
    }

    LoginView(
        source = source,
        onUsernameChange = viewModel::setUsername,
        onPasswordChange = viewModel::setPassword,
        onUrlChange = viewModel::setURL,
        onSubmit = {
            viewModel.submit {
                onSuccess()
            }
        },
        onNavigateBack = onNavigateBack,
        onChooseClientCert = {
            activity?.let(viewModel::chooseClientCert)
        },
        onClearClientCert = viewModel::clearClientCert,
        url = viewModel.url,
        username = viewModel.username,
        password = viewModel.password,
        clientCertAlias = viewModel.clientCertAlias,
        loading = loginLoading,
        errorMessage = viewModel.errorMessage,
        onUseApiTokenChange = viewModel::updateUseApiToken,
        additionalFields = additionalFields,
        showUrlField = !sshState.enabled,
        inputsEnabled = !sshInputsLocked,
        submitEnabled = !sshState.testing,
    )
}
