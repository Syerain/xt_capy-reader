package com.capyreader.app.ui.articles.detail.share

import com.jocmp.capy.Article
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Renders an [Article] as a standalone RSS 2.0 document containing a single item.
 *
 * The document only depends on the article fields and has no Android dependencies,
 * so it can be exercised by plain JVM tests.
 */
object ArticleRss {
    const val MIME_TYPE = "application/rss+xml"

    private const val CONTENT_NAMESPACE = "http://purl.org/rss/1.0/modules/content/"
    private const val DC_NAMESPACE = "http://purl.org/dc/elements/1.1/"
    private const val DEFAULT_TITLE = "Untitled"

    private val PUB_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.RFC_1123_DATE_TIME
        .withLocale(Locale.ENGLISH)
        .withZone(ZoneOffset.UTC)

    fun render(article: Article): String = buildString {
        val title = article.title.trim().ifBlank { article.feedName.trim() }.ifBlank { DEFAULT_TITLE }
        val articleLink = article.url?.toString()?.trim().orEmpty()
        val siteLink = article.siteURL?.trim().orEmpty()
        val channelLink = siteLink.ifBlank { articleLink }
        val channelTitle = article.feedName.trim().ifBlank { title }
        val itemLink = articleLink.ifBlank { siteLink }
        val author = article.author?.trim().orEmpty()
        val description = article.summary.ifBlank { article.content }
        val content = article.content.ifBlank { article.contentHTML }

        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine(
            """<rss version="2.0" xmlns:content="$CONTENT_NAMESPACE" xmlns:dc="$DC_NAMESPACE">"""
        )
        appendLine("  <channel>")
        appendLine("    <title>${escapeXml(channelTitle)}</title>")
        if (channelLink.isNotBlank()) {
            appendLine("    <link>${escapeXml(channelLink)}</link>")
        }
        appendLine("    <description>${escapeXml(description.ifBlank { channelTitle })}</description>")
        appendLine("    <item>")
        appendLine("      <title>${escapeXml(title)}</title>")
        if (itemLink.isNotBlank()) {
            appendLine("      <link>${escapeXml(itemLink)}</link>")
        }
        appendLine("""      <guid isPermaLink="false">${escapeXml(article.id)}</guid>""")
        appendLine("      <pubDate>${formatPubDate(article.publishedAt)}</pubDate>")
        if (author.isNotBlank()) {
            appendLine("      <dc:creator>${escapeXml(author)}</dc:creator>")
        }
        appendLine("      <description>${escapeXml(description)}</description>")
        if (content.isNotBlank()) {
            appendLine("      <content:encoded><![CDATA[${escapeCdata(content)}]]></content:encoded>")
        }
        article.enclosures.firstOrNull()?.let { enclosure ->
            appendLine(
                """      <enclosure url="${escapeXml(enclosure.url.toString())}" type="${escapeXml(enclosure.type)}" length="0" />"""
            )
        }
        appendLine("    </item>")
        appendLine("  </channel>")
        appendLine("</rss>")
    }

    fun formatPubDate(publishedAt: ZonedDateTime): String = PUB_DATE_FORMATTER.format(publishedAt)

    fun escapeXml(value: String): String = buildString(value.length) {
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

    fun escapeCdata(value: String): String = sanitizeXml(value).replace("]]>", "]]]]><![CDATA[>")

    private fun sanitizeXml(value: String): String = value.filter { char ->
        when {
            char == '\t' || char == '\n' || char == '\r' -> true
            char.code < 0x20 -> false
            char == '\uFFFE' || char == '\uFFFF' -> false
            else -> true
        }
    }
}
