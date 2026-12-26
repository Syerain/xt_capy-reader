package com.capyreader.app.translation

import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationBold
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationLink
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TranslationCacheTest {
    private lateinit var directory: File
    private lateinit var cache: TranslationCache

    @Before
    fun setUp() {
        directory = Files.createTempDirectory("translation-cache-test").toFile()
        cache = TranslationCache(directory)
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun `persists and restores translations with annotations`() {
        val translation = TranslatedSegment(
            text = "你好 code",
            annotations = listOf(
                LinearTextAnnotation(LinearTextAnnotationBold, 0, 1),
                LinearTextAnnotation(LinearTextAnnotationLink("https://example.com"), 3, 6),
                LinearTextAnnotation(LinearTextAnnotationCode, 3, 6),
            ),
        )

        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash-1",
            translation = translation,
        )

        assertEquals(
            translation,
            cache.loadEntry(
                articleKey = "article",
                targetLanguage = "简体中文",
                model = "model-a",
                segmentKey = "0",
                sourceHash = "hash-1",
            )
        )
        assertFalse(directory.listFiles().orEmpty().any { it.name.endsWith(".tmp") })
    }

    @Test
    fun `rejects entries when source hash changes and accepts replaced source`() {
        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash-1",
            translation = TranslatedSegment("旧译文", emptyList()),
        )

        assertNull(
            cache.loadEntry(
                articleKey = "article",
                targetLanguage = "简体中文",
                model = "model-a",
                segmentKey = "0",
                sourceHash = "hash-2",
            )
        )

        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash-2",
            translation = TranslatedSegment("新译文", emptyList()),
        )

        assertEquals(
            "新译文",
            cache.loadEntry(
                articleKey = "article",
                targetLanguage = "简体中文",
                model = "model-a",
                segmentKey = "0",
                sourceHash = "hash-2",
            )?.text
        )
        assertNull(
            cache.loadEntry(
                articleKey = "article",
                targetLanguage = "简体中文",
                model = "model-a",
                segmentKey = "0",
                sourceHash = "hash-1",
            )
        )
    }

    @Test
    fun `isolates cache by article, language, and model`() {
        cache.saveEntry(
            articleKey = "article-a",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash",
            translation = TranslatedSegment("译文", emptyList()),
        )

        assertNull(load(articleKey = "article-b"))
        assertNull(load(targetLanguage = "English"))
        assertNull(load(model = "model-b"))
    }

    @Test
    fun `corrupt cache is ignored and can be replaced`() {
        val translation = TranslatedSegment("译文", emptyList())

        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash",
            translation = translation,
        )

        val file = directory.listFiles().orEmpty().single { it.extension == "json" }
        file.writeText("not json")

        assertNull(load(articleKey = "article"))

        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash",
            translation = translation,
        )

        assertEquals(translation, load(articleKey = "article"))
    }

    @Test
    fun `clear removes the current cache file`() {
        cache.saveEntry(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
            segmentKey = "0",
            sourceHash = "hash",
            translation = TranslatedSegment("译文", emptyList()),
        )

        cache.clear(
            articleKey = "article",
            targetLanguage = "简体中文",
            model = "model-a",
        )

        assertNull(load())
        assertFalse(directory.listFiles().orEmpty().any { it.extension == "json" })
    }

    private fun load(
        articleKey: String = "article-a",
        targetLanguage: String = "简体中文",
        model: String = "model-a",
    ): TranslatedSegment? = cache.loadEntry(
        articleKey = articleKey,
        targetLanguage = targetLanguage,
        model = model,
        segmentKey = "0",
        sourceHash = "hash",
    )
}
