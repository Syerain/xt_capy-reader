package com.capyreader.app.translation

import com.jocmp.mallet.LinearArticle
import com.jocmp.mallet.LinearAudio
import com.jocmp.mallet.LinearAudioSource
import com.jocmp.mallet.LinearBlockQuote
import com.jocmp.mallet.LinearImage
import com.jocmp.mallet.LinearListItem
import com.jocmp.mallet.LinearMath
import com.jocmp.mallet.LinearTable
import com.jocmp.mallet.LinearTableCellItem
import com.jocmp.mallet.LinearTableCellItemType
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextBlockStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationPlanTest {
    @Test
    fun `extracts title, paragraphs, quotes, list items, table cells, and captions`() {
        val article = LinearArticle(
            elements = listOf(
                text("Code block", LinearTextBlockStyle.PRE_FORMATTED),
                text("Intro"),
                LinearBlockQuote(
                    ids = emptySet(),
                    cite = null,
                    content = listOf(
                        text("Quoted text"),
                        LinearListItem(
                            ids = emptySet(),
                            orderedIndex = null,
                            content = listOf(text("Quoted list item")),
                        ),
                    ),
                ),
                LinearListItem(
                    ids = emptySet(),
                    orderedIndex = 1,
                    content = listOf(text("List item")),
                ),
                LinearTable(
                    ids = emptySet(),
                    rowCount = 1,
                    colCount = 2,
                    cells = listOf(
                        cell("Cell A"),
                        cell("Cell B"),
                    ),
                    leftToRight = true,
                ),
                LinearImage(
                    ids = emptySet(),
                    sources = emptyList(),
                    caption = text("Caption"),
                    link = null,
                ),
                LinearMath(ids = emptySet(), tex = "x^2"),
                LinearAudio(
                    ids = emptySet(),
                    sources = listOf(LinearAudioSource("https://example.com/audio.mp3", "audio/mpeg")),
                ),
                text("123"),
                text("Last paragraph"),
            )
        )

        val plan = buildTranslationPlan("Article Title", article)

        assertEquals(
            listOf(
                "title",
                "1",
                "2.quote.0",
                "2.quote.1.item.0",
                "3.item.0",
                "4.table.0.0.0",
                "4.table.0.1.0",
                "5.caption",
                "9",
            ),
            plan.map { it.key }
        )
        assertEquals("Article Title", plan.first { it.key == "title" }.text)
        assertTrue(plan.first { it.key == "title" }.annotations.isEmpty())
        assertEquals("Quoted list item", plan.first { it.key == "2.quote.1.item.0" }.text)
        assertEquals("Cell B", plan.first { it.key == "4.table.0.1.0" }.text)
        assertEquals("Caption", plan.first { it.key == "5.caption" }.text)
    }

    @Test
    fun `skips title without letters and code blocks`() {
        val article = LinearArticle(
            elements = listOf(
                text("123 456"),
                text("Code", LinearTextBlockStyle.CODE_BLOCK),
                text("Readable"),
            )
        )

        val plan = buildTranslationPlan("123", article)

        assertEquals(listOf("2"), plan.map { it.key })
    }

    @Test
    fun `empty article has no translation plan`() {
        assertTrue(buildTranslationPlan("", null).isEmpty())
        assertTrue(buildTranslationPlan("   ", LinearArticle(emptyList())).isEmpty())
    }

    @Test
    fun `fingerprint changes when text or inline structure changes`() {
        val plain = text("Hello")
        val bold = LinearText(
            ids = emptySet(),
            text = "Hello",
            annotations = listOf(
                com.jocmp.mallet.LinearTextAnnotation(
                    com.jocmp.mallet.LinearTextAnnotationBold,
                    start = 0,
                    end = 4,
                )
            ),
            blockStyle = LinearTextBlockStyle.TEXT,
        )

        val plainPlan = buildTranslationPlan("", LinearArticle(listOf(plain))).single()
        val boldPlan = buildTranslationPlan("", LinearArticle(listOf(bold))).single()
        val changedPlan = buildTranslationPlan(
            "",
            LinearArticle(listOf(text("Hello there")))
        ).single()

        assertFalse(plainPlan.fingerprint == boldPlan.fingerprint)
        assertFalse(plainPlan.fingerprint == changedPlan.fingerprint)
        assertEquals(
            plainPlan.fingerprint,
            buildTranslationPlan("", LinearArticle(listOf(text("Hello")))).single().fingerprint,
        )
    }

    private fun text(
        value: String,
        style: LinearTextBlockStyle = LinearTextBlockStyle.TEXT,
    ): LinearText = LinearText(
        ids = emptySet(),
        text = value,
        annotations = emptyList(),
        blockStyle = style,
    )

    private fun cell(value: String): LinearTableCellItem = LinearTableCellItem(
        type = LinearTableCellItemType.DATA,
        colSpan = 1,
        rowSpan = 1,
        content = listOf(text(value)),
    )
}
