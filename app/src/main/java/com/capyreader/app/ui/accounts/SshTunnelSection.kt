package com.capyreader.app.ui.accounts

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.ui.components.TextSwitch
import com.capyreader.app.ui.theme.CapyTheme
import com.jocmp.capy.accounts.ssh.SshAuthType

@Composable
fun SshTunnelSection(
    state: SshTunnelUiState,
    loginLoading: Boolean = false,
    onEnabledChange: (Boolean) -> Unit = {},
    onHostChange: (String) -> Unit = {},
    onPortChange: (String) -> Unit = {},
    onUsernameChange: (String) -> Unit = {},
    onAuthTypeChange: (SshAuthType) -> Unit = {},
    onPasswordChange: (String) -> Unit = {},
    onPrivateKeyChange: (String) -> Unit = {},
    onPassphraseChange: (String) -> Unit = {},
    onRemoteHostChange: (String) -> Unit = {},
    onRemotePortChange: (String) -> Unit = {},
    onRemotePathChange: (String) -> Unit = {},
    onPrivateKeyFilePicked: (Uri) -> Unit = {},
    onTestConnection: () -> Unit = {},
) {
    val controlsEnabled = !state.testing && !loginLoading
    val fieldsEnabled = state.enabled && controlsEnabled
    val privateKeyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onPrivateKeyFilePicked(uri)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        TextSwitch(
            onCheckedChange = onEnabledChange,
            checked = state.enabled,
            title = stringResource(R.string.ssh_tunnel_enable),
            subtitle = stringResource(R.string.ssh_tunnel_subtitle),
            enabled = controlsEnabled,
        )

        if (state.enabled) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SshTextField(
                    value = state.host,
                    onValueChange = onHostChange,
                    label = stringResource(R.string.ssh_label_host),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Uri,
                )
                SshTextField(
                    value = state.port,
                    onValueChange = onPortChange,
                    label = stringResource(R.string.ssh_label_port),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Number,
                )
                SshTextField(
                    value = state.username,
                    onValueChange = onUsernameChange,
                    label = stringResource(R.string.ssh_label_username),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Text,
                )

                SshAuthTypeSelector(
                    authType = state.authType,
                    enabled = fieldsEnabled,
                    onAuthTypeChange = onAuthTypeChange,
                )

                if (state.authType == SshAuthType.PASSWORD) {
                    SshSecretField(
                        value = state.password,
                        onValueChange = onPasswordChange,
                        label = stringResource(R.string.ssh_label_password),
                        enabled = fieldsEnabled,
                        showLabel = stringResource(R.string.ssh_show_password),
                        hideLabel = stringResource(R.string.ssh_hide_password),
                    )
                } else {
                    OutlinedButton(
                        onClick = { privateKeyPicker.launch(arrayOf("*/*")) },
                        enabled = fieldsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.ssh_import_private_key))
                    }

                    state.privateKeyImportError?.let { error ->
                        Text(
                            text = error,
                            color = colorScheme.error,
                            style = typography.bodySmall,
                        )
                    }

                    TextField(
                        value = state.privateKey,
                        onValueChange = onPrivateKeyChange,
                        enabled = fieldsEnabled,
                        singleLine = false,
                        minLines = 4,
                        maxLines = 10,
                        label = {
                            Text(stringResource(R.string.ssh_label_private_key))
                        },
                        placeholder = {
                            Text(stringResource(R.string.ssh_private_key_placeholder))
                        },
                        textStyle = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            autoCorrectEnabled = false,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SshSecretField(
                        value = state.passphrase,
                        onValueChange = onPassphraseChange,
                        label = stringResource(R.string.ssh_label_passphrase),
                        enabled = fieldsEnabled,
                        showLabel = stringResource(R.string.ssh_show_passphrase),
                        hideLabel = stringResource(R.string.ssh_hide_passphrase),
                    )
                }

                Text(
                    text = stringResource(R.string.ssh_remote_target_description),
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                SshTextField(
                    value = state.remoteHost,
                    onValueChange = onRemoteHostChange,
                    label = stringResource(R.string.ssh_label_remote_host),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Uri,
                )
                SshTextField(
                    value = state.remotePort,
                    onValueChange = onRemotePortChange,
                    label = stringResource(R.string.ssh_label_remote_port),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                )
                SshTextField(
                    value = state.remotePath,
                    onValueChange = onRemotePathChange,
                    label = stringResource(R.string.ssh_label_remote_path),
                    enabled = fieldsEnabled,
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                )

                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = controlsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        stringResource(
                            if (state.testing) {
                                R.string.ssh_test_connection_in_progress
                            } else {
                                R.string.ssh_test_connection
                            }
                        )
                    )
                }

                val hasTestFeedback = state.testProgress != null || state.testLogs.isNotEmpty()
                if (hasTestFeedback) {
                    SshTestFeedback(state = state)
                }

                if (state.hostKeyFingerprint.isNotBlank()) {
                    SshHostKeyFingerprint(fingerprint = state.hostKeyFingerprint)
                }
            }
        }
    }
}

@Composable
private fun SshAuthTypeSelector(
    authType: SshAuthType,
    enabled: Boolean,
    onAuthTypeChange: (SshAuthType) -> Unit,
) {
    val labelColor = if (enabled) {
        colorScheme.onSurface
    } else {
        colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.ssh_label_auth_type),
            style = typography.labelLarge,
            color = labelColor,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SshAuthTypeOption(
                label = stringResource(R.string.ssh_auth_type_password),
                selected = authType == SshAuthType.PASSWORD,
                enabled = enabled,
                onClick = { onAuthTypeChange(SshAuthType.PASSWORD) },
            )
            SshAuthTypeOption(
                label = stringResource(R.string.ssh_auth_type_private_key),
                selected = authType == SshAuthType.PRIVATE_KEY,
                enabled = enabled,
                onClick = { onAuthTypeChange(SshAuthType.PRIVATE_KEY) },
            )
        }
    }
}

@Composable
private fun SshAuthTypeOption(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(end = 8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled,
        )
        Text(
            text = label,
            style = typography.bodyMedium,
            color = if (enabled) {
                colorScheme.onSurface
            } else {
                colorScheme.onSurface.copy(alpha = 0.38f)
            },
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun SshTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    keyboardType: KeyboardType,
    imeAction: ImeAction = ImeAction.Next,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        label = {
            Text(label)
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SshSecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    showLabel: String,
    hideLabel: String,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val transformation = if (visible) {
        VisualTransformation.None
    } else {
        PasswordVisualTransformation()
    }

    TextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        label = {
            Text(label)
        },
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Next,
        ),
        trailingIcon = {
            IconButton(
                onClick = { visible = !visible },
                enabled = enabled,
            ) {
                Icon(
                    imageVector = if (visible) {
                        Icons.Filled.Visibility
                    } else {
                        Icons.Filled.VisibilityOff
                    },
                    contentDescription = if (visible) hideLabel else showLabel,
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SshTestFeedback(state: SshTunnelUiState) {
    val scrollState = rememberScrollState()

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colorScheme.surfaceVariant)
            .padding(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ssh_test_log_title),
            style = typography.titleSmall,
        )

        state.testProgress?.let { progress ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(
                    text = progress,
                    style = typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (state.testLogs.isNotEmpty()) {
            SelectionContainer {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(scrollState),
                ) {
                    state.testLogs.forEach { entry ->
                        SshLogRow(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun SshLogRow(entry: SshLogEntry) {
    val color = when (entry.level) {
        SshLogLevel.INFO -> colorScheme.onSurfaceVariant
        SshLogLevel.SUCCESS -> colorScheme.primary
        SshLogLevel.ERROR -> colorScheme.error
    }
    val icon = when (entry.level) {
        SshLogLevel.INFO -> Icons.Rounded.Info
        SshLogLevel.SUCCESS -> Icons.Rounded.CheckCircle
        SshLogLevel.ERROR -> Icons.Rounded.Cancel
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = entry.message,
                style = typography.bodySmall,
                color = color,
            )
            entry.detail?.let { detail ->
                Text(
                    text = detail,
                    style = typography.bodySmall,
                    color = color.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
private fun SshHostKeyFingerprint(fingerprint: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colorScheme.surfaceVariant)
            .padding(8.dp),
    ) {
        Text(
            text = stringResource(R.string.ssh_host_key_fingerprint_label),
            style = typography.titleSmall,
        )
        SelectionContainer {
            Text(
                text = fingerprint,
                style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
        }
        Text(
            text = stringResource(R.string.ssh_host_key_fingerprint_description),
            style = typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
private fun SshTunnelSectionPreview() {
    CapyTheme {
        SshTunnelSection(
            state = SshTunnelUiState(
                enabled = true,
                host = "bastion.example.com",
                port = "22",
                username = "capy",
                authType = SshAuthType.PASSWORD,
                password = "secret",
                remotePort = "8080",
                hostKeyFingerprint = "SHA256:examplefingerprint",
                testProgress = "Step 3/6: SSH handshake and authentication",
                testLogs = listOf(
                    SshLogEntry(
                        id = 1,
                        level = SshLogLevel.SUCCESS,
                        message = "Step 1/6 succeeded: Validate configuration",
                    ),
                    SshLogEntry(
                        id = 2,
                        level = SshLogLevel.ERROR,
                        message = "Step 2/6 failed: Connect to SSH host",
                        detail = "Connection refused",
                    ),
                ),
            ),
        )
    }
}
