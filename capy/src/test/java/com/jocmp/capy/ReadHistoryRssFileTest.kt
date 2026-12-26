package com.jocmp.capy

import com.jocmp.capy.fixtures.AccountFixture
import com.jocmp.capy.fixtures.ArticleFixture
import com.jocmp.capy.fixtures.FeedFixture
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadHistoryRssFileTest {
    @JvmField
    @Rule
    val folder = TemporaryFolder()

    @Test
    fun render_emptyHistory_producesValidRss() {
        val xml = ReadHistoryRssRenderer.render(emptyList())
        val document = parse(xml)
        val rss = document.documentElement

        assertEquals("rss", rss.tagName)
        assertEquals("2.0", rss.getAttribute("version"))
        assertTrue(
            xml.contains(
                """<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:dc="http://purl.org/dc/elements/1.1/">"""
            )
        )
        assertTrue(xml.startsWith("""<?xml version="1.0" encoding="UTF-8"?>"""))
        assertEquals(0, document.getElementsByTagName("item").length)

        val channel = document.getElementsByTagName("channel").item(0) as Element
        assertEquals("CapyXT Reading History", channel.textOf("title"))
        assertEquals("https://github.com/Syerain", channel.textOf("link"))
        assertTrue(channel.textOf("description").orEmpty().contains("CapyXT"))
    }

    @Test
    fun render_includesEntryFieldsWithXmlEscaping() {
        val entry = ReadHistoryEntry(
            id = "article-1",
            title = "R&D <Enterprise> \"Architecture\"",
            url = "https://example.com/a?x=1&y=2",
            author = "Jane & John",
            publishedAt = 1_700_000_000L,
            summary = "<p>Summary &amp; <b>bold</b></p>",
            contentHTML = "<p>Hello & <b>world</b></p>",
            feedTitle = "Feed <One>",
            lastReadAt = 1_700_000_100L,
        )

        val xml = ReadHistoryRssRenderer.render(listOf(entry))
        val document = parse(xml)
        val item = document.getElementsByTagName("item").item(0) as Element
        val guid = item.getElementsByTagName("guid").item(0) as Element

        assertEquals("R&D <Enterprise> \"Architecture\"", item.textOf("title"))
        assertEquals("https://example.com/a?x=1&y=2", item.textOf("link"))
        assertEquals("article-1", item.textOf("guid"))
        assertEquals("false", guid.getAttribute("isPermaLink"))
        assertEquals("Tue, 14 Nov 2023 22:13:20 GMT", item.textOf("pubDate"))
        assertEquals(
            "Jane & John",
            item.getElementsByTagNameNS(DC_NAMESPACE, "creator").item(0).textContent
        )
        assertEquals("Summary & bold", item.textOf("description"))
        assertEquals("Feed <One>", item.textOf("category"))
        assertEquals(
            "<p>Hello & <b>world</b></p>",
            item.getElementsByTagNameNS(CONTENT_NAMESPACE, "encoded").item(0).textContent
        )
        assertTrue(xml.contains("R&amp;D &lt;Enterprise&gt; &quot;Architecture&quot;"))
        assertTrue(xml.contains("https://example.com/a?x=1&amp;y=2"))
        assertTrue(xml.contains("Jane &amp; John"))
        assertTrue(xml.contains("Summary &amp; bold"))
    }

    @Test
    fun render_handlesBlankFieldsWithoutThrowing() {
        val entry = ReadHistoryEntry(
            id = "article-blank",
            title = "  ",
            url = null,
            author = "  ",
            publishedAt = null,
            summary = null,
            contentHTML = null,
            feedTitle = null,
            lastReadAt = null,
        )

        val document = parse(ReadHistoryRssRenderer.render(listOf(entry)))
        val item = document.getElementsByTagName("item").item(0) as Element

        assertEquals("Untitled", item.textOf("title"))
        assertEquals("article-blank", item.textOf("guid"))
        assertNull(item.textOf("link"))
        assertNull(item.textOf("pubDate"))
        assertNull(item.textOf("description"))
        assertNull(item.textOf("category"))
        assertNull(item.getElementsByTagNameNS(DC_NAMESPACE, "creator").item(0))
        assertNull(item.getElementsByTagNameNS(CONTENT_NAMESPACE, "encoded").item(0))
    }

    @Test
    fun render_usesUrlAsGuidWhenIdIsBlank() {
        val entry = ReadHistoryEntry(
            id = " ",
            title = "No ID",
            url = "https://example.com/no-id",
            author = null,
            publishedAt = null,
            summary = "Summary",
            contentHTML = null,
            feedTitle = null,
            lastReadAt = null,
        )

        val document = parse(ReadHistoryRssRenderer.render(listOf(entry)))
        val item = document.getElementsByTagName("item").item(0) as Element

        assertEquals("https://example.com/no-id", item.textOf("guid"))
    }

    @Test
    fun render_safelyEncodesCdataClosingSequence() {
        val content = "Before ]]> after <p>ok</p>"
        val entry = ReadHistoryEntry(
            id = "article-cdata",
            title = "CDATA",
            url = null,
            author = null,
            publishedAt = null,
            summary = null,
            contentHTML = content,
            feedTitle = null,
            lastReadAt = null,
        )

        val xml = ReadHistoryRssRenderer.render(listOf(entry))
        val document = parse(xml)
        val item = document.getElementsByTagName("item").item(0) as Element

        assertTrue(xml.contains("<![CDATA[Before ]]]]><![CDATA[> after <p>ok</p>]]>"))
        assertEquals(
            content,
            item.getElementsByTagNameNS(CONTENT_NAMESPACE, "encoded").item(0).textContent
        )
    }

    @Test
    fun render_containsOnlyProvidedEntries() {
        val entries = listOf(
            readHistoryEntry(id = "first", title = "First"),
            readHistoryEntry(id = "second", title = "Second"),
        )

        val document = parse(ReadHistoryRssRenderer.render(entries))
        val items = document.getElementsByTagName("item")

        assertEquals(2, items.length)
        assertEquals("First", (items.item(0) as Element).textOf("title"))
        assertEquals("Second", (items.item(1) as Element).textOf("title"))
    }

    @Test
    fun readHistoryRssDocument_onlyIncludesReadArticlesOrderedByLastReadAt() = runTest {
        val accountID = "777"
        val database = InMemoryDatabaseProvider.build(accountID)
        val account = AccountFixture.create(
            id = accountID,
            database = database,
            parentFolder = folder,
        )
        val feed = FeedFixture(database).create(
            title = "Example Feed",
            feedURL = "https://example.com/feed",
        )
        val articleFixture = ArticleFixture(database)

        val earlier = articleFixture.create(
            id = "article-earlier",
            title = "Earlier Read",
            feed = feed,
            read = true,
            publishedAt = 1_700_000_000L,
        )
        val later = articleFixture.create(
            id = "article-later",
            title = "Later Read",
            feed = feed,
            read = true,
            publishedAt = 1_700_000_100L,
        )
        articleFixture.create(
            id = "article-unread",
            title = "Still Unread",
            feed = feed,
            read = false,
            publishedAt = 1_700_000_200L,
        )

        database.articlesQueries.markRead(
            articleIDs = listOf(later.id),
            read = true,
            lastReadAt = 1_700_000_500L,
        )
        database.articlesQueries.markRead(
            articleIDs = listOf(earlier.id),
            read = true,
            lastReadAt = 1_700_000_400L,
        )

        val document = parse(account.readHistoryRssDocument())
        val items = document.getElementsByTagName("item")

        assertEquals(2, items.length)
        assertEquals("Later Read", (items.item(0) as Element).textOf("title"))
        assertEquals("Earlier Read", (items.item(1) as Element).textOf("title"))

        val first = items.item(0) as Element
        assertEquals("Example Feed", first.textOf("category"))
        assertEquals(
            "John Writer",
            first.getElementsByTagNameNS(DC_NAMESPACE, "creator").item(0).textContent
        )
        assertEquals("Test article here", first.textOf("description"))
        assertEquals(
            "<div>Test</div>",
            first.getElementsByTagNameNS(CONTENT_NAMESPACE, "encoded").item(0).textContent
        )
    }

    private fun readHistoryEntry(id: String, title: String) = ReadHistoryEntry(
        id = id,
        title = title,
        url = "https://example.com/$id",
        author = null,
        publishedAt = null,
        summary = null,
        contentHTML = null,
        feedTitle = null,
        lastReadAt = null,
    )

    private fun parse(xml: String): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true

        return factory.newDocumentBuilder().parse(
            ByteArrayInputStream(xml.toByteArray(StandardCharsets.UTF_8))
        )
    }

    private fun Element.textOf(tagName: String): String? {
        val node = getElementsByTagName(tagName).item(0) ?: return null

        return node.textContent
    }

    companion object {
        private const val CONTENT_NAMESPACE = "http://purl.org/rss/1.0/modules/content/"
        private const val DC_NAMESPACE = "http://purl.org/dc/elements/1.1/"
    }
}
