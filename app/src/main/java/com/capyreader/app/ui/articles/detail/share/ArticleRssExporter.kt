package com.capyreader.app.ui.articles.detail.share

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.jocmp.capy.Article
import com.jocmp.capy.logging.CapyLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Writes a single-article RSS 2.0 document into the public Downloads collection.
 *
 * Files end up under /storage/emulated/0/Download/capy-xt/export/rss/.
 */
object ArticleRssExporter {
    const val MIME_TYPE = "application/rss+xml"
    val RELATIVE_PATH: String = Environment.DIRECTORY_DOWNLOADS + "/capy-xt/export/rss/"

    suspend fun export(context: Context, article: Article): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val xml = ArticleRss.render(article)
            val fileName = ArticleExportNames.rssFileName(article.title)
            Result.success(writeToDownloads(context.applicationContext, xml, fileName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CapyLog.error(event = "export_article_rss", error = e)
            Result.failure(e)
        }
    }

    private fun writeToDownloads(context: Context, xml: String, fileName: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to create MediaStore entry")

        try {
            val stream = resolver.openOutputStream(uri)
                ?: throw IOException("Failed to open output stream")

            stream.use { output ->
                output.write(xml.toByteArray(Charsets.UTF_8))
            }

            return uri
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
}
