package com.capyreader.app.ui.articles.reader

import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationMath
import com.jocmp.mallet.LinearTextAnnotationMonospace
import com.jocmp.mallet.LinearTextBlockStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class BionicReadingTest {
    @Test
    fun `prefix length grows with word length`() {
        assertEquals(0, bionicPrefixLength(0))
        assertEquals(1, bionicPrefixLength(1))
        assertEquals(1, bionicPrefixLength(3))
        assertEquals(2, bionicPrefixLength(4))
        assertEquals(2, bionicPrefixLength(5))
        assertEquals(3, bionicPrefixLength(6))
        assertEquals(3, bionicPrefixLength(8))
        assertEquals(4, bionicPrefixLength(9))
        assertEquals(4, bionicPrefixLength(11))
        assertEquals(5, bionicPrefixLength(12))
        assertEquals(5, bionicPrefixLength(24))
    }

    @Test
    fun `marks the leading letters of each word`() {
        assertEquals(
            listOf(
                BionicTextRange(start = 0, endExclusive = 1),
                BionicTextRange(start = 4, endExclusive = 6),
                BionicTextRange(start = 10, endExclusive = 12),
                BionicTextRange(start = 16, endExclusive = 17),
            ),
            bionicReadingRanges("The quick brown fox."),
        )
    }

    @Test
    fun `counts letters in apostrophized words and ignores numbers`() {
        assertEquals(
            listOf(
                BionicTextRange(start = 0, endExclusive = 2),
                BionicTextRange(start = 6, endExclusive = 8),
            ),
            bionicReadingRanges("don't stop 123"),
        )
    }

    @Test
    fun `skips code monospace and math annotations`() {
        val text = "use code and math here"
        val annotations = listOf(
            LinearTextAnnotation(LinearTextAnnotationCode, start = 4, end = 7),
            LinearTextAnnotation(LinearTextAnnotationMonospace, start = 9, end = 11),
            LinearTextAnnotation(LinearTextAnnotationMath("tex"), start = 13, end = 16),
        )

        assertEquals(
            listOf(
                BionicTextRange(start = 0, endExclusive = 1),
                BionicTextRange(start = 18, endExclusive = 20),
            ),
            bionicReadingRanges(text = text, annotations = annotations),
        )
    }

    @Test
    fun `adds bold spans without changing the text`() {
        val linearText = LinearText(
            ids = emptySet(),
            text = "The quick brown fox.",
            annotations = emptyList(),
            blockStyle = LinearTextBlockStyle.TEXT,
        )

        val annotated = buildAnnotatedString {
            append(linearText.text)
            addBionicReadingSpans(linearText)
        }

        assertEquals(linearText.text, annotated.text)
        assertEquals(
            listOf(0 to 1, 4 to 6, 10 to 12, 16 to 17),
            annotated.spanStyles
                .filter { it.item.fontWeight == FontWeight.Bold }
                .map { it.start to it.end },
        )
    }
}
