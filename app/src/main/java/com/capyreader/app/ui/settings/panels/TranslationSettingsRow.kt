package com.capyreader.app.ui.settings.panels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.capyreader.app.R
import com.capyreader.app.common.RowItem
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.translation.TranslationApiClient
import com.capyreader.app.translation.TranslationProvider
import com.capyreader.app.ui.collectChangesWithCurrent
import com.capyreader.app.ui.components.DialogCard
import com.capyreader.app.ui.components.FormSection
import com.capyreader.app.ui.settings.PreferenceSelect
import com.jocmp.capy.articles.FontOption
import com.jocmp.capy.articles.FontSize
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
fun TranslationSettingsRow() {
    val context = LocalContext.current
    val appPreferences: AppPreferences = koinInject()
    val coroutineScope = rememberCoroutineScope()
    val apiClient = remember(context) { TranslationApiClient(context = context) }

    var provider by remember { mutableStateOf(appPreferences.translationApiProvider.get()) }
    var baseUrl by remember { mutableStateOf(appPreferences.translationApiUrl.get()) }
    var apiKey by remember { mutableStateOf(appPreferences.translationApiKey.get()) }
    var modelId by remember { mutableStateOf(appPreferences.translationModel.get()) }
    var targetLanguage by remember {
        mutableStateOf(appPreferences.translationTargetLanguage.get())
    }

    var showApiKey by remember { mutableStateOf(false) }
    var languageMenuOpen by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelsError by remember { mutableStateOf<String?>(null) }
    var showModelsDialog by remember { mutableStateOf(false) }

    val presetLanguages = stringArrayResource(R.array.translation_preset_languages)
    val translationFontSize by appPreferences.readerOptions.translationFontSize.collectChangesWithCurrent()
    val translationFontFamily by appPreferences.readerOptions.translationFontFamily.collectChangesWithCurrent()
    var sliderPosition by remember(translationFontSize) {
        mutableFloatStateOf(
            FontSize.scale.indexOf(translationFontSize).coerceAtLeast(0).toFloat()
        )
    }

    val updateProvider: (TranslationProvider) -> Unit = { value ->
        if (provider != value) {
            provider = value
            appPreferences.translationApiProvider.set(value)
            models = emptyList()
            modelsError = null
            loadingModels = false
            showModelsDialog = false
        }
    }
    val updateBaseUrl: (String) -> Unit = { value ->
        baseUrl = value
        appPreferences.translationApiUrl.set(value)
    }
    val updateApiKey: (String) -> Unit = { value ->
        apiKey = value
        appPreferences.translationApiKey.set(value)
    }
    val updateModelId: (String) -> Unit = { value ->
        modelId = value
        appPreferences.translationModel.set(value)
    }
    val updateTargetLanguage: (String) -> Unit = { value ->
        targetLanguage = value
        appPreferences.translationTargetLanguage.set(value)
    }

    val fetchModels: () -> Unit = {
        if (provider != TranslationProvider.OPENCODE_GO && baseUrl.isBlank()) {
            modelsError = context.getString(R.string.translation_error_invalid_url)
        } else {
            modelsError = null
            loadingModels = true
            coroutineScope.launch {
                val result = apiClient.listModels(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    provider = provider,
                )
                loadingModels = false

                result.onSuccess { fetchedModels ->
                    if (fetchedModels.isEmpty()) {
                        modelsError = context.getString(R.string.translation_models_empty)
                    } else {
                        models = fetchedModels
                        showModelsDialog = true
                    }
                }.onFailure { error ->
                    val detail = error.message
                        ?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.translation_error_unknown)
                    val safeDetail = redactSecret(detail, apiKey)

                    modelsError = context.getString(
                        R.string.translation_models_load_failed,
                        safeDetail,
                    )
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FormSection(title = stringResource(R.string.settings_translation_title)) {
            RowItem {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    PreferenceSelect(
                        selected = provider,
                        update = updateProvider,
                        options = TranslationProvider.entries,
                        optionText = { translationProviderLabel(it) },
                        label = R.string.translation_provider_label,
                    )

                    if (provider == TranslationProvider.OPENCODE_GO) {
                        Text(
                            text = stringResource(R.string.translation_opencode_go_endpoint_helper),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        TextField(
                            value = baseUrl,
                            onValueChange = updateBaseUrl,
                            label = { Text(stringResource(R.string.translation_api_url_label)) },
                            supportingText = {
                                Text(stringResource(R.string.translation_api_url_helper))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    TextField(
                        value = apiKey,
                        onValueChange = updateApiKey,
                        label = {
                            Text(
                                stringResource(
                                    if (provider == TranslationProvider.OPENCODE_GO) {
                                        R.string.translation_opencode_go_api_key_label
                                    } else {
                                        R.string.translation_api_key_label
                                    }
                                )
                            )
                        },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (provider == TranslationProvider.OPENCODE_GO) {
                                        R.string.translation_opencode_go_key_helper
                                    } else {
                                        R.string.translation_api_key_helper
                                    }
                                )
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next,
                        ),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) {
                                        Icons.Filled.Visibility
                                    } else {
                                        Icons.Filled.VisibilityOff
                                    },
                                    contentDescription = stringResource(
                                        if (showApiKey) {
                                            R.string.translation_hide_api_key
                                        } else {
                                            R.string.translation_show_api_key
                                        }
                                    ),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        TextField(
                            value = modelId,
                            onValueChange = updateModelId,
                            label = { Text(stringResource(R.string.translation_model_label)) },
                            supportingText = {
                                Text(stringResource(R.string.translation_model_helper))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f),
                        )

                        FilledTonalButton(
                            onClick = fetchModels,
                            enabled = !loadingModels,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    when {
                                        loadingModels -> R.string.translation_fetching_models
                                        models.isNotEmpty() -> R.string.translation_refresh_models
                                        else -> R.string.translation_fetch_models
                                    }
                                )
                            )
                        }
                    }

                    modelsError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Box {
                        TextField(
                            value = targetLanguage,
                            onValueChange = updateTargetLanguage,
                            label = {
                                Text(stringResource(R.string.translation_target_language_label))
                            },
                            supportingText = {
                                Text(stringResource(R.string.translation_target_language_helper))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            trailingIcon = {
                                IconButton(onClick = { languageMenuOpen = true }) {
                                    Icon(
                                        imageVector = Icons.Filled.ArrowDropDown,
                                        contentDescription = stringResource(
                                            R.string.translation_choose_language
                                        ),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        DropdownMenu(
                            expanded = languageMenuOpen,
                            onDismissRequest = { languageMenuOpen = false },
                        ) {
                            presetLanguages.forEach { language ->
                                DropdownMenuItem(
                                    text = { Text(language) },
                                    onClick = {
                                        updateTargetLanguage(language)
                                        languageMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        FormSection(title = stringResource(R.string.translation_settings_appearance_section)) {
            RowItem {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.translation_font_size_label),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Slider(
                            steps = FontSize.scale.size - 2,
                            valueRange = 0f..(FontSize.scale.size - 1).toFloat(),
                            value = sliderPosition,
                            onValueChange = { value ->
                                sliderPosition = value
                                FontSize.scale.getOrNull(value.roundToInt())?.let { size ->
                                    appPreferences.readerOptions.translationFontSize.set(size)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "$translationFontSize",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            PreferenceSelect(
                selected = translationFontFamily,
                update = { font ->
                    appPreferences.readerOptions.translationFontFamily.set(font)
                },
                options = FontOption.entries,
                label = R.string.translation_font_family_label,
                optionText = { option ->
                    stringResource(fontOptionLabel(option))
                },
            )
        }
    }

    if (showModelsDialog) {
        Dialog(onDismissRequest = { showModelsDialog = false }) {
            DialogCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.translation_choose_model_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )

                    Column(
                        modifier = Modifier
                            .heightIn(max = 400.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        models.forEach { candidate ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = candidate,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.clickable {
                                    updateModelId(candidate)
                                    showModelsDialog = false
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showModelsDialog = false }) {
                            Text(stringResource(R.string.translation_cancel))
                        }
                    }
                }
            }
        }
    }
}

private fun redactSecret(
    message: String,
    secret: String,
): String {
    val trimmedSecret = secret.trim()

    return if (trimmedSecret.isBlank()) {
        message
    } else {
        message.replace(trimmedSecret, "[redacted]")
    }
}

@Composable
private fun translationProviderLabel(provider: TranslationProvider): String {
    return stringResource(
        when (provider) {
            TranslationProvider.OPENAI_COMPATIBLE -> R.string.translation_provider_openai_compatible
            TranslationProvider.OPENCODE_GO -> R.string.translation_provider_opencode_go
        }
    )
}

private fun fontOptionLabel(option: FontOption): Int = when (option) {
    FontOption.SYSTEM_DEFAULT -> R.string.font_option_system_default
    FontOption.ATKINSON_HYPERLEGIBLE -> R.string.font_option_atkinson_hyperlegible
    FontOption.INTER -> R.string.font_option_inter
    FontOption.JOST -> R.string.font_option_jost
    FontOption.LITERATA -> R.string.font_option_literata
    FontOption.POPPINS -> R.string.font_option_poppins
    FontOption.VOLLKORN -> R.string.font_option_vollkorn
}
