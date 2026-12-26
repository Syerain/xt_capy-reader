package com.capyreader.app.ui.articles.detail.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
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
 * Renders the full article into a JPEG and publishes it through MediaStore.
 *
 * Files end up under /storage/emulated/0/Download/capy-xt/export/img/.
 */
object ArticleImageExporter {
    const val MIME_TYPE = "image/jpeg"
    val RELATIVE_PATH: String = Environment.DIRECTORY_DOWNLOADS + "/capy-xt/export/img/"
    private const val JPEG_QUALITY = 90

    suspend fun export(
        context: Context,
        article: Article,
        imageUnavailableLabel: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val bitmap = ArticleBitmapRenderer.render(
                context = appContext,
                article = article,
                imageUnavailableLabel = imageUnavailableLabel,
            )
            try {
                val fileName = ArticleExportNames.imageFileName(article.title)
                Result.success(writeImage(appContext, bitmap, fileName))
            } finally {
                bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            CapyLog.error(event = "export_article_image", error = e)
            Result.failure(IOException("Out of memory while rendering article image", e))
        } catch (e: Exception) {
            CapyLog.error(event = "export_article_image", error = e)
            Result.failure(e)
        }
    }

    private fun writeImage(context: Context, bitmap: Bitmap, fileName: String): Uri {
        val resolver = context.contentResolver
        // MediaStore.Images only accepts DCIM or Pictures on Android 10 and later, so the
        // requested Download path is rejected by that collection. Insert through the generic
        // files collection instead: it accepts Download while still classifying the entry as
        // MEDIA_TYPE_IMAGE from the JPEG MIME type, which keeps it visible to galleries.
        val collections = listOf(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
        )
        var lastError: Exception? = null

        for (collection in collections) {
            try {
                return writeImageToCollection(
                    context = context,
                    collection = collection,
                    bitmap = bitmap,
                    fileName = fileName,
                )
            } catch (e: SecurityException) {
                lastError = e
            } catch (e: IllegalArgumentException) {
                lastError = e
            } catch (e: IOException) {
                lastError = e
            }
        }

        throw lastError ?: IOException("Failed to create MediaStore image entry")
    }

    private fun writeImageToCollection(
        context: Context,
        collection: Uri,
        bitmap: Bitmap,
        fileName: String,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry")

        try {
            val stream = resolver.openOutputStream(uri)
                ?: throw IOException("Failed to open output stream")

            stream.use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)) {
                    throw IOException("Failed to encode image")
                }
            }

            val completed = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            val updated = resolver.update(uri, completed, null, null)
            if (updated <= 0) {
                throw IOException("Failed to publish image")
            }

            return uri
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }
}
