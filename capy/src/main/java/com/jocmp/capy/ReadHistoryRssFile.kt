package com.jocmp.capy

import com.jocmp.capy.common.withIOContext
import org.jsoup.Jsoup
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class ReadHistoryEntry(
    val id: String,
    val title: String?,
    val url: String?,
    val author: String?,
    val publishedAt: Long?,
    val summary: String?,
    val contentHTML: String?,
    val feedTitle: String?,
    val lastReadAt: Long?,
)

class ReadHistoryRssFile(
    private val account: Account,
) {
    suspend fun rssDocument(): String = withIOContext {
        val entries = account.database.articlesQueries
            .readHistoryExports()
            .executeAsList()
            .map { row ->
                ReadHistoryEntry(
                    id = row.id,
                    title = row.title,
                    url = row.url,
                    author = row.author,
                    publishedAt = row.published_at,
                    summary = row.summary,
                    contentHTML = row.content_html,
                    feedTitle = row.feed_title,
                    lastReadAt = row.last_read_at,
                )
            }

        ReadHistoryRssRenderer.render(entries)
    }
}

object ReadHistoryRssRenderer {
    private const val CHANNEL_TITLE = "CapyXT Reading History"
    private const val CHANNEL_LINK = "https://github.com/Syerain"
    private const val CHANNEL_DESCRIPTION = "Reading history exported from CapyXT"

    fun render(entries: List<ReadHistoryEntry>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">"""
        )
        appendLine("  <channel>")
        appendLine("    <title>$CHANNEL_TITLE</title>")
        appendLine("    <link>$CHANNEL_LINK</link>")
        appendLine("    <description>$CHANNEL_DESCRIPTION</description>")

        entries.forEach { entry ->
            appendItem(entry)
        }

        appendLine("  </channel>")
        appendLine("</rss>")
    }

    private fun StringBuilder.appendItem(entry: ReadHistoryEntry) {
        val title = entry.title?.trim().orEmpty().ifBlank { "Untitled" }
        val url = entry.url?.trim().orEmpty()
        val author = entry.author?.trim().orEmpty()
        val feedTitle = entry.feedTitle?.trim().orEmpty()
        val contentHTML = entry.contentHTML.orEmpty()
        val guid = entry.id.trim().ifBlank { url }

        appendLine("    <item>")
        appendLine("      <title>${escapeXml(title)}</title>")

        if (url.isNotBlank()) {
            appendLine("      <link>${escapeXml(url)}</link>")
        }

        if (guid.isNotBlank()) {
            appendLine("""      <guid isPermaLink="false">${escapeXml(guid)}</guid>""")
        }

        formatPubDate(entry.publishedAt)?.let { pubDate ->
            appendLine("      <pubDate>$pubDate</pubDate>")
        }

        if (author.isNotBlank()) {
            appendLine("      <dc:creator>${escapeXml(author)}</dc:creator>")
        }

        val description = descriptionFor(entry)
        if (description.isNotBlank()) {
            appendLine("      <description>${escapeXml(description)}</description>")
        }

        if (feedTitle.isNotBlank()) {
            appendLine("      <category>${escapeXml(feedTitle)}</category>")
        }

        if (contentHTML.isNotBlank()) {
            appendLine("      <content:encoded><![CDATA[${escapeCDATA(contentHTML)}]]></content:encoded>")
        }

        appendLine("    </item>")
    }

    private fun descriptionFor(entry: ReadHistoryEntry): String {
        val source = entry.summary?.takeIf { it.isNotBlank() } ?: entry.contentHTML.orEmpty()

        if (source.isBlank()) {
            return ""
        }

        return Jsoup.parse(source).text().trim()
    }

    private fun formatPubDate(epochSeconds: Long?): String? {
        return epochSeconds?.let { seconds ->
            runCatching {
                DateTimeFormatter.RFC_1123_DATE_TIME.format(
                    Instant.ofEpochSecond(seconds).atOffset(ZoneOffset.UTC)
                )
            }.getOrNull()
        }
    }

    private fun escapeXml(value: String): String = buildString(value.length) {
        sanitizeXml(value).forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(char)
            }
        }
    }

    private fun escapeCDATA(value: String): String {
        return sanitizeXml(value).replace("]]>", "]]]]><![CDATA[>")
    }

    private fun sanitizeXml(value: String): String = value.filter { char ->
        when {
            char == '\t' || char == '\n' || char == '\r' -> true
            char.code < 0x20 -> false
            char == '\uFFFE' || char == '\uFFFF' -> false
            else -> true
        }
    }
}
