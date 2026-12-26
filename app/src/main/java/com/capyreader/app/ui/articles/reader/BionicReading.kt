package com.capyreader.app.ui.articles.reader

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationMath
import com.jocmp.mallet.LinearTextAnnotationMonospace

internal val LocalBionicReading = compositionLocalOf { false }

internal data class BionicTextRange(
    val start: Int,
    val endExclusive: Int,
)

/**
 * Marks the leading letters of each Latin, Greek or Cyrillic word. Code, math and monospace
 * annotations are skipped so technical content stays readable and untouched.
 */
internal fun bionicReadingRanges(
    text: String,
    annotations: List<LinearTextAnnotation> = emptyList(),
): List<BionicTextRange> {
    if (text.isEmpty()) return emptyList()

    val excludedRanges = annotations
        .filter { annotation ->
            annotation.data is LinearTextAnnotationCode ||
                annotation.data is LinearTextAnnotationMonospace ||
                annotation.data is LinearTextAnnotationMath
        }
        .map { annotation -> annotation.start until annotation.endExclusive }

    return BIONIC_WORD_REGEX.findAll(text).mapNotNull { match ->
        val start = match.range.first
        val endExclusive = match.range.last + 1

        if (excludedRanges.any { range ->
                range.first < endExclusive && range.last >= start
            }
        ) {
            return@mapNotNull null
        }

        val prefixLength = bionicPrefixLength(match.value.count(Char::isLetter))
        if (prefixLength <= 0) return@mapNotNull null

        var letters = 0
        var prefixEnd = start

        for (index in start until endExclusive) {
            val character = text[index]

            if (character != '\'' && character != '\u2019') {
                letters += 1
            }

            if (letters == prefixLength) {
                prefixEnd = index + 1
                break
            }
        }

        if (prefixEnd <= start) {
            null
        } else {
            BionicTextRange(start = start, endExclusive = prefixEnd)
        }
    }.toList()
}

internal fun bionicPrefixLength(letterCount: Int): Int {
    return when {
        letterCount <= 0 -> 0
        letterCount <= 3 -> 1
        letterCount <= 5 -> 2
        letterCount <= 8 -> 3
        letterCount <= 11 -> 4
        else -> 5
    }
}

internal fun AnnotatedString.Builder.addBionicReadingSpans(linearText: LinearText) {
    bionicReadingRanges(
        text = linearText.text,
        annotations = linearText.annotations,
    ).forEach { range ->
        addStyle(
            style = SpanStyle(fontWeight = FontWeight.Bold),
            start = range.start,
            end = range.endExclusive,
        )
    }
}

private val BIONIC_WORD_REGEX = Regex(
    "[A-Za-z\\u00C0-\\u024F\\u1E00-\\u1EFF\\u0370-\\u03FF\\u1F00-\\u1FFF" +
        "\\u0400-\\u052F\\u2DE0-\\u2DFF\\uA640-\\uA69F]+" +
        "(?:['\u2019][A-Za-z\\u00C0-\\u024F\\u1E00-\\u1EFF\\u0370-\\u03FF\\u1F00-\\u1FFF" +
        "\\u0400-\\u052F\\u2DE0-\\u2DFF\\uA640-\\uA69F]+)*"
)
