package com.capyreader.app.translation

import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationData
import com.jocmp.mallet.LinearTextAnnotationH1
import com.jocmp.mallet.LinearTextAnnotationH2
import com.jocmp.mallet.LinearTextAnnotationH3
import com.jocmp.mallet.LinearTextAnnotationH4
import com.jocmp.mallet.LinearTextAnnotationH5
import com.jocmp.mallet.LinearTextAnnotationH6
import com.jocmp.mallet.LinearTextAnnotationMath
import com.jocmp.mallet.LinearTextAnnotationMonospace

internal data class MarkedTranslation(
    val text: String,
    val metadata: TranslationMarkup,
)

internal data class TranslationMarkup(
    val markerPrefix: String,
    val styleTags: Map<Int, LinearTextAnnotationData>,
    val protectedTags: Map<Int, ProtectedText>,
)

internal data class ProtectedText(
    val text: String,
    val annotations: List<LinearTextAnnotationData>,
)

internal fun buildMarkedTranslation(
    text: String,
    annotations: List<LinearTextAnnotation>,
): MarkedTranslation {
    val clamped = annotations.mapIndexedNotNull { order, annotation ->
        annotation.toClamped(text.length, order)
    }
    val protectedAnnotations = clamped.filter { it.isProtected }
    val protectedIntervals = mergeProtectedIntervals(protectedAnnotations)

    val stylePieces = clamped
        .filterNot { it.isProtected || it.isHeading }
        .flatMap { annotation ->
            subtractProtected(
                start = annotation.start,
                endExclusive = annotation.endExclusive,
                protected = protectedIntervals,
            ).map { (start, endExclusive) ->
                StylePiece(
                    id = -1,
                    data = annotation.data,
                    start = start,
                    endExclusive = endExclusive,
                    order = annotation.order,
                )
            }
        }
        .sortedWith(compareBy({ it.start }, { it.endExclusive }, { it.order }))
        .mapIndexed { id, piece -> piece.copy(id = id) }

    val prefix = markerPrefix(text)
    val styleTags = stylePieces.associate { piece -> piece.id to piece.data }
    val protectedWithIds = protectedIntervals.mapIndexed { id, interval ->
        ProtectedIntervalWithId(
            id = id,
            start = interval.start,
            endExclusive = interval.endExclusive,
            annotations = interval.annotations,
        )
    }
    val protectedTags = protectedWithIds.associate { interval ->
        interval.id to ProtectedText(
            text = text.substring(interval.start, interval.endExclusive),
            annotations = interval.annotations,
        )
    }

    val opensAt = stylePieces
        .groupBy { it.start }
        .mapValues { (_, pieces) ->
            pieces.sortedWith(compareByDescending<StylePiece> { it.endExclusive }.thenBy { it.id })
        }
    val closesAt = stylePieces
        .groupBy { it.endExclusive }
        .mapValues { (_, pieces) ->
            pieces.sortedWith(compareByDescending<StylePiece> { it.start }.thenByDescending { it.id })
        }
    val protectedAt = protectedWithIds.associateBy { it.start }

    val marked = StringBuilder()
    var position = 0

    while (position <= text.length) {
        closesAt[position]?.forEach { piece ->
            marked.append(marker(prefix, kind = 'T', id = piece.id, closing = true))
        }
        opensAt[position]?.forEach { piece ->
            marked.append(marker(prefix, kind = 'T', id = piece.id, closing = false))
        }

        val protected = protectedAt[position]

        if (protected != null) {
            marked.append(marker(prefix, kind = 'P', id = protected.id, closing = false))
            position = protected.endExclusive
            continue
        }

        if (position == text.length) {
            break
        }

        marked.append(text[position])
        position += 1
    }

    return MarkedTranslation(
        text = marked.toString(),
        metadata = TranslationMarkup(
            markerPrefix = prefix,
            styleTags = styleTags,
            protectedTags = protectedTags,
        ),
    )
}

internal fun parseMarkedTranslation(
    raw: String,
    metadata: TranslationMarkup,
): TranslatedSegment? {
    val content = cleanModelResponse(raw)
    val prefix = metadata.markerPrefix
    val regex = markerRegex(prefix)
    val expectedStyleIds = metadata.styleTags.keys
    val expectedProtectedIds = metadata.protectedTags.keys

    val seenOpens = mutableSetOf<Int>()
    val seenCloses = mutableSetOf<Int>()
    val seenProtected = mutableSetOf<Int>()
    val openPositions = mutableMapOf<Int, Int>()
    val annotations = mutableListOf<LinearTextAnnotation>()
    val output = StringBuilder()
    var index = 0

    while (index < content.length) {
        val match = regex.find(content, index)

        if (match == null) {
            val literal = content.substring(index)

            if (literal.contains(prefix)) {
                return null
            }

            output.append(literal)
            break
        }

        val literal = content.substring(index, match.range.first)

        if (literal.contains(prefix)) {
            return null
        }

        output.append(literal)

        val closing = match.groupValues[1] == "/"
        val kind = match.groupValues[2]
        val id = match.groupValues[3].toIntOrNull() ?: return null

        when (kind) {
            "T" -> {
                val data = metadata.styleTags[id] ?: return null

                if (closing) {
                    val start = openPositions[id] ?: return null

                    if (id in seenCloses || id !in seenOpens) {
                        return null
                    }

                    seenCloses.add(id)
                    val endExclusive = output.length

                    if (endExclusive <= start) {
                        return null
                    }

                    annotations.add(
                        LinearTextAnnotation(
                            data = data,
                            start = start,
                            end = endExclusive - 1,
                        )
                    )
                } else {
                    if (id in seenOpens) {
                        return null
                    }

                    seenOpens.add(id)
                    openPositions[id] = output.length
                }
            }

            "P" -> {
                if (closing || id in seenProtected) {
                    return null
                }

                val protected = metadata.protectedTags[id] ?: return null
                val start = output.length

                seenProtected.add(id)
                output.append(protected.text)

                val endExclusive = output.length

                if (endExclusive > start) {
                    protected.annotations.forEach { data ->
                        annotations.add(
                            LinearTextAnnotation(
                                data = data,
                                start = start,
                                end = endExclusive - 1,
                            )
                        )
                    }
                }
            }

            else -> return null
        }

        index = match.range.last + 1
    }

    if (
        seenOpens != expectedStyleIds ||
        seenCloses != expectedStyleIds ||
        seenProtected != expectedProtectedIds
    ) {
        return null
    }

    if (output.isBlank()) {
        return null
    }

    return TranslatedSegment(
        text = output.toString(),
        annotations = annotations.sortedWith(compareBy({ it.start }, { it.end })),
    )
}

internal fun fallbackPlainTranslation(
    raw: String,
    metadata: TranslationMarkup,
): String {
    val content = cleanModelResponse(raw)
    val regex = markerRegex(metadata.markerPrefix)
    val restored = regex.replace(content) { match ->
        val closing = match.groupValues[1] == "/"
        val kind = match.groupValues[2]
        val id = match.groupValues[3].toIntOrNull()

        if (!closing && kind == "P" && id != null) {
            metadata.protectedTags[id]?.text.orEmpty()
        } else {
            ""
        }
    }

    return restored
        .replace(metadata.markerPrefix, "")
        .trim()
}

internal fun cleanModelResponse(raw: String): String {
    val trimmed = raw.trim()
    val fenced = codeFenceRegex.matchEntire(trimmed)
    val content = fenced?.groupValues?.get(1) ?: trimmed

    return content.trim()
}

private val codeFenceRegex = Regex("^```[^\\n`]*\\r?\\n([\\s\\S]*?)\\r?\\n?```$")

private fun markerRegex(prefix: String): Regex =
    Regex("${Regex.escape(prefix)}(/?)([TP])(\\d+)\\]\\]")

private fun marker(
    prefix: String,
    kind: Char,
    id: Int,
    closing: Boolean,
): String = buildString {
    append(prefix)

    if (closing) {
        append('/')
    }

    append(kind)
    append(id)
    append("]]")
}

private fun markerPrefix(text: String): String {
    var prefix = "[["

    while (text.contains(prefix)) {
        prefix += "["
    }

    return prefix
}

private fun subtractProtected(
    start: Int,
    endExclusive: Int,
    protected: List<ProtectedInterval>,
): List<Pair<Int, Int>> {
    val pieces = mutableListOf<Pair<Int, Int>>()
    var cursor = start

    protected.forEach { interval ->
        if (interval.endExclusive <= cursor) {
            return@forEach
        }

        if (interval.start >= endExclusive) {
            return@forEach
        }

        if (interval.start > cursor) {
            pieces.add(cursor to minOf(interval.start, endExclusive))
        }

        cursor = maxOf(cursor, interval.endExclusive)
    }

    if (cursor < endExclusive) {
        pieces.add(cursor to endExclusive)
    }

    return pieces.filter { (pieceStart, pieceEnd) -> pieceStart < pieceEnd }
}

private fun mergeProtectedIntervals(
    annotations: List<ClampedAnnotation>,
): List<ProtectedInterval> {
    val boundaries = sortedSetOf<Int>()

    annotations.forEach { annotation ->
        boundaries.add(annotation.start)
        boundaries.add(annotation.endExclusive)
    }

    val sortedBoundaries = boundaries.toList()
    val intervals = mutableListOf<ProtectedInterval>()

    sortedBoundaries.zipWithNext().forEach { (start, endExclusive) ->
        if (start >= endExclusive) {
            return@forEach
        }

        val covering = annotations
            .filter { annotation ->
                annotation.start <= start && annotation.endExclusive >= endExclusive
            }
            .map { it.data }
            .distinct()

        if (covering.isEmpty()) {
            return@forEach
        }

        val last = intervals.lastOrNull()

        if (last != null && last.endExclusive == start && last.annotations == covering) {
            last.endExclusive = endExclusive
        } else {
            intervals.add(
                ProtectedInterval(
                    start = start,
                    endExclusive = endExclusive,
                    annotations = covering,
                )
            )
        }
    }

    return intervals
}

private fun LinearTextAnnotation.toClamped(
    textLength: Int,
    order: Int,
): ClampedAnnotation? {
    val clampedStart = start.coerceIn(0, textLength)
    val clampedEndExclusive = (end.toLong() + 1L)
        .coerceIn(0L, textLength.toLong())
        .toInt()

    if (clampedStart >= clampedEndExclusive) {
        return null
    }

    return ClampedAnnotation(
        data = data,
        start = clampedStart,
        endExclusive = clampedEndExclusive,
        order = order,
    )
}

private data class ClampedAnnotation(
    val data: LinearTextAnnotationData,
    val start: Int,
    val endExclusive: Int,
    val order: Int,
) {
    val isProtected: Boolean
        get() = data is LinearTextAnnotationCode ||
            data is LinearTextAnnotationMonospace ||
            data is LinearTextAnnotationMath

    val isHeading: Boolean
        get() = data is LinearTextAnnotationH1 ||
            data is LinearTextAnnotationH2 ||
            data is LinearTextAnnotationH3 ||
            data is LinearTextAnnotationH4 ||
            data is LinearTextAnnotationH5 ||
            data is LinearTextAnnotationH6
}

private data class StylePiece(
    val id: Int,
    val data: LinearTextAnnotationData,
    val start: Int,
    val endExclusive: Int,
    val order: Int,
)

private data class ProtectedInterval(
    val start: Int,
    var endExclusive: Int,
    val annotations: List<LinearTextAnnotationData>,
)

private data class ProtectedIntervalWithId(
    val id: Int,
    val start: Int,
    val endExclusive: Int,
    val annotations: List<LinearTextAnnotationData>,
)
