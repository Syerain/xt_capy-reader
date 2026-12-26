package com.capyreader.app.translation

import com.capyreader.app.preferences.AppPreferences
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextBlockStyle

enum class TranslationProvider {
    OPENAI_COMPATIBLE,
    OPENCODE_GO,
}

data class TranslationConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val targetLanguage: String,
    val provider: TranslationProvider = TranslationProvider.OPENAI_COMPATIBLE,
) {
    val resolvedBaseUrl: String
        get() = when (provider) {
            TranslationProvider.OPENAI_COMPATIBLE -> baseUrl.trim()
            TranslationProvider.OPENCODE_GO -> OPENCODE_GO_BASE_URL
        }

    val isConfigured: Boolean
        get() = resolvedBaseUrl.isNotBlank() &&
            model.isNotBlank() &&
            (provider != TranslationProvider.OPENCODE_GO || apiKey.isNotBlank())

    val cacheModelKey: String
        get() = when (provider) {
            TranslationProvider.OPENAI_COMPATIBLE -> model.trim()
            TranslationProvider.OPENCODE_GO -> "opencode-go:${model.trim()}"
        }
}

data class TranslatedSegment(
    val text: String,
    val annotations: List<LinearTextAnnotation>,
)

fun TranslatedSegment.asLinearText(): LinearText = LinearText(
    ids = emptySet(),
    text = text,
    annotations = annotations,
    blockStyle = LinearTextBlockStyle.TEXT,
)

sealed interface TranslationEntry {
    data object Loading : TranslationEntry

    data class Success(val translation: TranslatedSegment) : TranslationEntry

    data class Error(val message: String) : TranslationEntry
}

internal fun AppPreferences.translationConfig(): TranslationConfig {
    val provider = translationApiProvider.get()

    return TranslationConfig(
        baseUrl = when (provider) {
            TranslationProvider.OPENAI_COMPATIBLE -> translationApiUrl.get().trim()
            TranslationProvider.OPENCODE_GO -> OPENCODE_GO_BASE_URL
        },
        apiKey = translationApiKey.get().trim(),
        model = translationModel.get().trim(),
        targetLanguage = translationTargetLanguage.get().trim().ifBlank { DEFAULT_TARGET_LANGUAGE },
        provider = provider,
    )
}

internal const val DEFAULT_TARGET_LANGUAGE = "简体中文"
