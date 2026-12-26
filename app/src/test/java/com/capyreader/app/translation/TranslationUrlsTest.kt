package com.capyreader.app.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TranslationUrlsTest {
    @Test
    fun `host-only URL gets v1 and chat completions path`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            TranslationUrls.chatCompletions("https://api.example.com")
        )
        assertEquals(
            "https://api.example.com/v1/models",
            TranslationUrls.models("https://api.example.com")
        )
    }

    @Test
    fun `trailing slash and existing v1 are normalized`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            TranslationUrls.chatCompletions("https://api.example.com/v1/")
        )
        assertEquals(
            "https://api.example.com/v1/models",
            TranslationUrls.models("https://api.example.com/v1/")
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            TranslationUrls.chatCompletions("http://localhost:11434/")
        )
    }

    @Test
    fun `full chat completions URL is accepted as base URL`() {
        val baseUrl = "https://api.example.com/v1/chat/completions"

        assertEquals(
            baseUrl,
            TranslationUrls.chatCompletions(baseUrl)
        )
        assertEquals(
            "https://api.example.com/v1/models",
            TranslationUrls.models(baseUrl)
        )
        assertEquals(
            baseUrl,
            TranslationUrls.chatCompletions("$baseUrl/")
        )
    }

    @Test
    fun `custom path prefix is preserved`() {
        assertEquals(
            "https://gateway.example.com/openai/v1/chat/completions",
            TranslationUrls.chatCompletions("https://gateway.example.com/openai/v1")
        )
        assertEquals(
            "https://gateway.example.com/openai/v1/models",
            TranslationUrls.models("https://gateway.example.com/openai/v1/chat/completions")
        )
    }

    @Test
    fun `OpenCode Go uses its fixed OpenAI-compatible endpoints`() {
        val config = TranslationConfig(
            baseUrl = "https://ignored.example/v1",
            apiKey = "opencode-key",
            model = "glm-5.3",
            targetLanguage = "简体中文",
            provider = TranslationProvider.OPENCODE_GO,
        )

        assertEquals(OPENCODE_GO_BASE_URL, config.resolvedBaseUrl)
        assertEquals(
            "https://opencode.ai/inference/go/openai/v1/chat/completions",
            TranslationUrls.chatCompletions(config),
        )
        assertEquals(
            "https://opencode.ai/inference/go/v1/models",
            TranslationUrls.models(TranslationProvider.OPENCODE_GO, ""),
        )
    }

    @Test
    fun `blank or malformed base URL is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            TranslationUrls.chatCompletions("")
        }
        assertThrows(IllegalArgumentException::class.java) {
            TranslationUrls.models("not a url")
        }
    }
}
