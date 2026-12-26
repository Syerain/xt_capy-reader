package com.capyreader.app.translation

import com.jocmp.mallet.LinearArticle
import com.jocmp.mallet.LinearAudio
import com.jocmp.mallet.LinearBlockQuote
import com.jocmp.mallet.LinearElement
import com.jocmp.mallet.LinearImage
import com.jocmp.mallet.LinearListItem
import com.jocmp.mallet.LinearMath
import com.jocmp.mallet.LinearTable
import com.jocmp.mallet.LinearText
import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextBlockStyle
import com.jocmp.mallet.LinearVideo
import java.security.MessageDigest

internal data class TranslationSource(
    val key: String,
    val text: String,
    val annotations: List<LinearTextAnnotation>,
    val fingerprint: String,
)

internal fun buildTranslationPlan(
    title: String,
    article: LinearArticle?,
): List<TranslationSource> {
    val sources = mutableListOf<RawTranslationSource>()

    if (title.any { it.isLetter() }) {
        sources.add(
            RawTranslationSource(
                key = TITLE_KEY,
                text = title,
                annotations = emptyList(),
            )
        )
    }

    article?.elements?.forEachIndexed { index, element ->
        collectSources(
            element = element,
            path = index.toString(),
            target = sources,
        )
    }

    return sources.map { source ->
        TranslationSource(
            key = source.key,
            text = source.text,
            annotations = source.annotations,
            fingerprint = sourceFingerprint(
                text = source.text,
                annotations = source.annotations,
            ),
        )
    }
}

private fun collectSources(
    element: LinearElement,
    path: String,
    target: MutableList<RawTranslationSource>,
) {
    when (element) {
        is LinearText -> {
            if (element.blockStyle == LinearTextBlockStyle.TEXT && element.text.any { it.isLetter() }) {
                target.add(
                    RawTranslationSource(
                        key = path,
                        text = element.text,
                        annotations = element.annotations,
                    )
                )
            }
        }

        is LinearBlockQuote -> {
            element.content.forEachIndexed { index, child ->
                collectSources(
                    element = child,
                    path = "$path.quote.$index",
                    target = target,
                )
            }
        }

        is LinearListItem -> {
            element.content.forEachIndexed { index, child ->
                collectSources(
                    element = child,
                    path = "$path.item.$index",
                    target = target,
                )
            }
        }

        is LinearTable -> {
            element.cells.entries
                .filterNot { (_, cell) -> cell.isFiller }
                .sortedWith(compareBy({ it.key.row }, { it.key.col }))
                .forEach { (coordinate, cell) ->
                    cell.content.forEachIndexed { index, child ->
                        collectSources(
                            element = child,
                            path = "$path.table.${coordinate.row}.${coordinate.col}.$index",
                            target = target,
                        )
                    }
                }
        }

        is LinearImage -> {
            val caption = element.caption

            if (
                caption != null &&
                caption.blockStyle == LinearTextBlockStyle.TEXT &&
                caption.text.any { it.isLetter() }
            ) {
                target.add(
                    RawTranslationSource(
                        key = "$path.caption",
                        text = caption.text,
                        annotations = caption.annotations,
                    )
                )
            }
        }

        is LinearMath,
        is LinearAudio,
        is LinearVideo -> Unit
    }
}

internal fun cacheArticleKey(articleID: String): String = sha256Hex(articleID.trim())

internal fun sourceFingerprint(
    text: String,
    annotations: List<LinearTextAnnotation>,
): String {
    val annotationSignature = annotations
        .map { "${it.start}:${it.end}:${it.data}" }
        .sorted()
        .joinToString(separator = "|")

    return sha256Hex("$text\u0000$annotationSignature")
}

internal fun sha256Hex(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))

    return digest.joinToString(separator = "") { byte ->
        "%02x".format(byte.toInt() and 0xff)
    }
}

private data class RawTranslationSource(
    val key: String,
    val text: String,
    val annotations: List<LinearTextAnnotation>,
)

internal const val TITLE_KEY = "title"
