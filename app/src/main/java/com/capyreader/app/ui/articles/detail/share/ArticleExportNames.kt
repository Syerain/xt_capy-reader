package com.capyreader.app.ui.articles.detail.share

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Builds MediaStore display names for article exports.
 */
object ArticleExportNames {
    private const val DEFAULT_TITLE = "article"
    private const val MAX_TITLE_LENGTH = 60
    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val WHITESPACE = Regex("""\s+""")
    private val TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)

    fun sanitizeTitle(title: String): String {
        val cleaned = title
            .replace(INVALID_FILENAME_CHARS, " ")
            .replace(WHITESPACE, " ")
            .trim()
            .take(MAX_TITLE_LENGTH)
            .trim()
            .replace(' ', '-')
            .trim('-', '.')
        return cleaned.ifBlank { DEFAULT_TITLE }
    }

    fun imageFileName(title: String, timestamp: ZonedDateTime = ZonedDateTime.now()): String =
        "capy-xt-${sanitizeTitle(title)}-${formatTimestamp(timestamp)}.jpg"

    fun rssFileName(title: String, timestamp: ZonedDateTime = ZonedDateTime.now()): String =
        "capy-xt-${sanitizeTitle(title)}-${formatTimestamp(timestamp)}.rss"

    private fun formatTimestamp(timestamp: ZonedDateTime): String = TIMESTAMP_FORMATTER.format(timestamp)
}
