package com.capyreader.app.ui.articles.detail.share

import com.jocmp.capy.Article
import com.jocmp.capy.Enclosure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ArticleRssTest {
    private val publishedAt = ZonedDateTime.of(2024, 5, 6, 7, 8, 9, 0, ZoneOffset.UTC)

    @Test
    fun `renders an RSS 2_0 document with one escaped item`() {
        val xml = ArticleRss.render(article())

        assertTrue(xml.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertTrue(
            xml.contains(
                """<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">"""
            )
        )
        assertTrue(xml.contains("<channel>"))
        assertTrue(xml.contains("<title>Capy &amp; Feed</title>"))
        assertTrue(xml.contains("<title>A &amp; B &lt;C&gt;</title>"))
        assertTrue(xml.contains("<link>https://example.com/</link>"))
        assertTrue(xml.contains("<link>https://example.com/post?a=1&amp;b=2</link>"))
        assertTrue(xml.contains("""<guid isPermaLink="false">article-1</guid>"""))
        assertTrue(xml.contains("<pubDate>Mon, 6 May 2024 07:08:09 GMT</pubDate>"))
        assertTrue(xml.contains("<dc:creator>Jane &amp; John</dc:creator>"))
        assertTrue(xml.contains("<description>Summary &lt;b&gt;text&lt;/b&gt; &amp; more</description>"))
        assertTrue(
            xml.contains(
                "<content:encoded><![CDATA[<p>Hello ]]]]><![CDATA[> <b>world</b></p>]]></content:encoded>"
            )
        )
        assertTrue(xml.trimEnd().endsWith("</rss>"))
    }

    @Test
    fun `omits link and creator when the article has neither`() {
        val xml = ArticleRss.render(article(url = null, siteURL = null, author = null))

        assertFalse(xml.contains("<link>"))
        assertFalse(xml.contains("<dc:creator>"))
        assertTrue(xml.contains("""<guid isPermaLink="false">article-1</guid>"""))
        assertTrue(xml.contains("<pubDate>Mon, 6 May 2024 07:08:09 GMT</pubDate>"))
    }

    @Test
    fun `falls back to the site url for the item link`() {
        val xml = ArticleRss.render(article(url = null, siteURL = "https://example.com/"))

        assertEquals(2, xml.split("<link>https://example.com/</link>").size - 1)
    }

    @Test
    fun `escapes enclosure attributes`() {
        val enclosure = Enclosure(
            url = URL("https://cdn.example.com/a.mp3?x=1&y=2"),
            type = "audio/mpeg",
            itunesDurationSeconds = 60L,
            itunesImage = null,
        )

        val xml = ArticleRss.render(article(enclosures = listOf(enclosure)))

        assertTrue(
            xml.contains(
                """<enclosure url="https://cdn.example.com/a.mp3?x=1&amp;y=2" type="audio/mpeg" length="0" />"""
            )
        )
    }

    @Test
    fun `strips invalid XML control characters`() {
        val xml = ArticleRss.render(article(title = "Bad\u0001Title"))

        assertTrue(xml.contains("<title>BadTitle</title>"))
        assertFalse(xml.contains('\u0001'))
    }

    @Test
    fun `builds safe export file names`() {
        val timestamp = ZonedDateTime.of(2024, 5, 6, 7, 8, 9, 0, ZoneOffset.UTC)

        assertEquals(
            "capy-xt-Hello-World-Test-20240506-070809.jpg",
            ArticleExportNames.imageFileName("Hello/World: Test?", timestamp)
        )
        assertEquals(
            "capy-xt-Hello-World-Test-20240506-070809.rss",
            ArticleExportNames.rssFileName("Hello/World: Test?", timestamp)
        )
        assertEquals("article", ArticleExportNames.sanitizeTitle("  /:*?  "))
        assertEquals("article", ArticleExportNames.sanitizeTitle("  ..  "))
    }

    private fun article(
        title: String = "A & B <C>",
        url: URL? = URL("https://example.com/post?a=1&b=2"),
        siteURL: String? = "https://example.com/",
        author: String? = "Jane & John",
        summary: String = "Summary <b>text</b> & more",
        content: String = "<p>Hello ]]> <b>world</b></p>",
        enclosures: List<Enclosure> = emptyList(),
    ) = Article(
        id = "article-1",
        feedID = "feed-1",
        title = title,
        author = author,
        contentHTML = content,
        url = url,
        summary = summary,
        imageURL = null,
        updatedAt = publishedAt,
        publishedAt = publishedAt,
        read = false,
        starred = false,
        feedName = "Capy & Feed",
        siteURL = siteURL,
        content = content,
        enclosures = enclosures,
    )
}
