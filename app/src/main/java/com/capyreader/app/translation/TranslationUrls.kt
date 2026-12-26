package com.capyreader.app.translation

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal const val OPENCODE_GO_BASE_URL = "https://opencode.ai/inference/go/openai/v1"
internal const val OPENCODE_GO_MODELS_URL = "https://opencode.ai/inference/go/v1/models"

internal object TranslationUrls {
    fun chatCompletions(baseUrl: String): String = "${normalizedBase(baseUrl)}/chat/completions"

    fun chatCompletions(config: TranslationConfig): String = when (config.provider) {
        TranslationProvider.OPENAI_COMPATIBLE -> chatCompletions(config.baseUrl)
        TranslationProvider.OPENCODE_GO -> "$OPENCODE_GO_BASE_URL/chat/completions"
    }

    fun models(baseUrl: String): String = "${normalizedBase(baseUrl)}/models"

    fun models(provider: TranslationProvider, baseUrl: String): String = when (provider) {
        TranslationProvider.OPENAI_COMPATIBLE -> models(baseUrl)
        TranslationProvider.OPENCODE_GO -> OPENCODE_GO_MODELS_URL
    }

    private fun normalizedBase(baseUrl: String): String {
        val trimmed = baseUrl.trim()

        require(trimmed.isNotEmpty()) { "API base URL is empty" }

        val url = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid API base URL")

        val path = url.encodedPath.trimEnd('/')
        val basePath = when {
            path.isEmpty() || path == "/" -> "/v1"
            path.endsWith("/chat/completions") -> path.removeSuffix("/chat/completions")
            else -> path
        }
        val root = url.newBuilder()
            .encodedPath("/")
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .trimEnd('/')

        return if (basePath.isEmpty() || basePath == "/") {
            root
        } else {
            "$root$basePath"
        }
    }
}
