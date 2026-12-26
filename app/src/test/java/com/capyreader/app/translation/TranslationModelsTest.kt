package com.capyreader.app.translation

import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationItalic
import com.jocmp.mallet.LinearTextBlockStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationModelsTest {
    @Test
    fun `config only requires base URL and model`() {
        assertTrue(
            TranslationConfig(
                baseUrl = "https://api.example.com/v1",
                apiKey = "",
                model = "model-a",
                targetLanguage = "简体中文",
            ).isConfigured
        )
        assertFalse(
            TranslationConfig(
                baseUrl = " ",
                apiKey = "secret",
                model = "model-a",
                targetLanguage = "简体中文",
            ).isConfigured
        )
        assertFalse(
            TranslationConfig(
                baseUrl = "https://api.example.com/v1",
                apiKey = "secret",
                model = "",
                targetLanguage = "简体中文",
            ).isConfigured
        )
    }

    @Test
    fun `OpenCode Go config requires an API key and caches separately`() {
        val missingKey = TranslationConfig(
            baseUrl = "",
            apiKey = "",
            model = "glm-5.3",
            targetLanguage = "简体中文",
            provider = TranslationProvider.OPENCODE_GO,
        )
        assertFalse(missingKey.isConfigured)
        assertEquals("opencode-go:glm-5.3", missingKey.cacheModelKey)

        val configured = missingKey.copy(apiKey = "opencode-key")
        assertTrue(configured.isConfigured)
        assertEquals(OPENCODE_GO_BASE_URL, configured.resolvedBaseUrl)
    }

    @Test
    fun `translated segment converts to a TEXT linear text without ids`() {
        val annotation = LinearTextAnnotation(LinearTextAnnotationItalic, 0, 1)
        val linearText = TranslatedSegment(
            text = "你好",
            annotations = listOf(annotation),
        ).asLinearText()

        assertEquals("你好", linearText.text)
        assertEquals(listOf(annotation), linearText.annotations)
        assertEquals(LinearTextBlockStyle.TEXT, linearText.blockStyle)
        assertTrue(linearText.ids.isEmpty())
    }
}
