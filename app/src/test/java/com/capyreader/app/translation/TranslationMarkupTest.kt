package com.capyreader.app.translation

import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationBold
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationH2
import com.jocmp.mallet.LinearTextAnnotationLink
import com.jocmp.mallet.LinearTextAnnotationMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationMarkupTest {
    @Test
    fun `preserves bold and link annotations and cleans a code fence`() {
        val text = "Hello world"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(
                annotation(LinearTextAnnotationBold, 0, 4),
                annotation(LinearTextAnnotationLink("https://example.com"), 6, 10),
            ),
        )
        val translated = marked.text
            .replace("Hello", "你好")
            .replace("world", "世界")
        val parsed = parseMarkedTranslation(
            raw = "```text\n$translated\n```",
            metadata = marked.metadata,
        )

        assertNotNull(parsed)
        assertEquals("你好 世界", parsed!!.text)

        val bold = parsed.annotations.single { it.data == LinearTextAnnotationBold }
        assertEquals(0, bold.start)
        assertEquals(1, bold.end)

        val link = parsed.annotations.single { it.data is LinearTextAnnotationLink }
        assertEquals("https://example.com", (link.data as LinearTextAnnotationLink).href)
        assertEquals(3, link.start)
        assertEquals(4, link.end)
    }

    @Test
    fun `protects inline code and restores it with annotations`() {
        val text = "Use code here"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(
                annotation(LinearTextAnnotationLink("https://example.com/code"), 0, 12),
                annotation(LinearTextAnnotationCode, 4, 7),
            ),
        )

        assertFalse(marked.text.contains("code"))

        val translated = marked.text
            .replace("Use", "使用")
            .replace("here", "这里")
        val parsed = parseMarkedTranslation(translated, marked.metadata)

        assertNotNull(parsed)
        assertEquals("使用 code 这里", parsed!!.text)

        val code = parsed.annotations.single { it.data == LinearTextAnnotationCode }
        assertEquals(3, code.start)
        assertEquals(6, code.end)

        val links = parsed.annotations.filter { it.data is LinearTextAnnotationLink }
        assertEquals(2, links.size)
        assertEquals(listOf(0 to 2, 7 to 9), links.map { it.start to it.end })
        assertTrue(links.all { (it.data as LinearTextAnnotationLink).href == "https://example.com/code" })
    }

    @Test
    fun `protects inline math and restores the original formula`() {
        val text = "Area is x^2 units"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(
                annotation(LinearTextAnnotationMath("x^2"), 8, 10),
            ),
        )

        assertFalse(marked.text.contains("x^2"))

        val translated = marked.text
            .replace("Area", "面积")
            .replace("units", "单位")
        val parsed = parseMarkedTranslation(translated, marked.metadata)

        assertNotNull(parsed)
        assertEquals("面积 is x^2 单位", parsed!!.text)
        assertEquals(
            LinearTextAnnotationMath("x^2"),
            parsed.annotations.single().data,
        )
    }

    @Test
    fun `skips heading annotations while preserving other formatting`() {
        val marked = buildMarkedTranslation(
            text = "Heading",
            annotations = listOf(
                annotation(LinearTextAnnotationH2, 0, 6),
                annotation(LinearTextAnnotationBold, 0, 6),
            ),
        )
        val parsed = parseMarkedTranslation(
            raw = marked.text.replace("Heading", "标题"),
            metadata = marked.metadata,
        )

        assertNotNull(parsed)
        assertEquals("标题", parsed!!.text)
        assertEquals(listOf(LinearTextAnnotationBold), parsed.annotations.map { it.data })
    }

    @Test
    fun `uses UTF-16 indices for annotations after supplementary characters`() {
        val text = "😀 Hello"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(
                annotation(LinearTextAnnotationBold, 3, 7),
            ),
        )
        val parsed = parseMarkedTranslation(
            raw = marked.text.replace("Hello", "你好"),
            metadata = marked.metadata,
        )

        assertNotNull(parsed)
        assertEquals("😀 你好", parsed!!.text)
        val bold = parsed.annotations.single()
        assertEquals(3, bold.start)
        assertEquals(4, bold.end)
    }

    @Test
    fun `returns null for missing or duplicated placeholder tokens`() {
        val text = "Hello"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(annotation(LinearTextAnnotationBold, 0, 4)),
        )
        val valid = marked.text.replace("Hello", "你好")
        val prefix = marked.metadata.markerPrefix
        val duplicatedOpen = valid.replace(
            "${prefix}T0]]",
            "${prefix}T0]]${prefix}T0]]",
        )

        assertNull(parseMarkedTranslation("你好", marked.metadata))
        assertNull(parseMarkedTranslation(duplicatedOpen, marked.metadata))
        assertNull(
            parseMarkedTranslation(
                raw = "${prefix}T0]]你好",
                metadata = marked.metadata,
            )
        )
    }

    @Test
    fun `fallback strips placeholders and restores protected text without formatting`() {
        val marked = buildMarkedTranslation(
            text = "Use code here",
            annotations = listOf(
                annotation(LinearTextAnnotationLink("https://example.com/code"), 0, 12),
                annotation(LinearTextAnnotationCode, 4, 7),
            ),
        )
        val prefix = marked.metadata.markerPrefix
        val translated = marked.text
            .replace("Use", "使用")
            .replace("here", "这里")
        val firstStyleId = marked.metadata.styleTags.keys.first()
        val broken = translated.replace("${prefix}/T$firstStyleId]]", "")

        assertNull(parseMarkedTranslation(broken, marked.metadata))
        assertEquals(
            "使用 code 这里",
            fallbackPlainTranslation(broken, marked.metadata),
        )
    }

    @Test
    fun `text without annotations parses as plain translation`() {
        val marked = buildMarkedTranslation(
            text = "Hello",
            annotations = emptyList(),
        )

        assertEquals("Hello", marked.text)
        assertTrue(marked.metadata.styleTags.isEmpty())
        assertTrue(marked.metadata.protectedTags.isEmpty())

        val parsed = parseMarkedTranslation(
            raw = "你好",
            metadata = marked.metadata,
        )

        assertNotNull(parsed)
        assertEquals("你好", parsed!!.text)
        assertTrue(parsed.annotations.isEmpty())
    }

    @Test
    fun `marker prefix avoids text that already contains double brackets`() {
        val text = "Literal [[word]] here"
        val marked = buildMarkedTranslation(
            text = text,
            annotations = listOf(
                annotation(LinearTextAnnotationBold, 0, 6),
            ),
        )

        assertTrue(marked.metadata.markerPrefix != "[[")
        val parsed = parseMarkedTranslation(
            raw = marked.text.replace("Literal", "文本"),
            metadata = marked.metadata,
        )

        assertNotNull(parsed)
        assertEquals("文本 [[word]] here", parsed!!.text)
        assertEquals(0, parsed.annotations.single().start)
        assertEquals(1, parsed.annotations.single().end)
    }

    @Test
    fun `translated segment converts to a TEXT linear text`() {
        val linearText = TranslatedSegment(
            text = "你好",
            annotations = listOf(annotation(LinearTextAnnotationBold, 0, 1)),
        ).asLinearText()

        assertEquals("你好", linearText.text)
        assertEquals(1, linearText.annotations.size)
        assertTrue(linearText.ids.isEmpty())
    }

    private fun annotation(
        data: com.jocmp.mallet.LinearTextAnnotationData,
        start: Int,
        end: Int,
    ): LinearTextAnnotation = LinearTextAnnotation(
        data = data,
        start = start,
        end = end,
    )
}
