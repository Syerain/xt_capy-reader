package com.capyreader.app.ui.articles.detail.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Html
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Base64
import com.jocmp.capy.Article
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URL
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders a complete article into a single bitmap without opening a WebView.
 *
 * The article HTML is parsed by [Html.fromHtml], so no script or embedded browser
 * engine is ever executed. Remote images are fetched eagerly with OkHttp and
 * inlined; any image that cannot be loaded is replaced by a readable placeholder
 * so the rest of the article still exports.
 *
 * Rendering is pure bitmap/text layout work and is safe to call off the main
 * thread. Output is capped at [PAGE_WIDTH_PX] x [MAX_OUTPUT_HEIGHT_PX] by scaling
 * the whole page uniformly, which keeps memory use bounded for very long articles.
 */
object ArticleBitmapRenderer {
    private const val PAGE_WIDTH_PX = 1080
    private const val MAX_OUTPUT_HEIGHT_PX = 9000
    private const val HORIZONTAL_PADDING_PX = 56
    private const val VERTICAL_PADDING_PX = 64
    private const val CONTENT_WIDTH_PX = PAGE_WIDTH_PX - HORIZONTAL_PADDING_PX * 2
    private const val MAX_INLINE_IMAGES = 5
    private const val MAX_IMAGE_ATTEMPTS = 7
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    private const val MAX_IMAGE_WIDTH_PX = CONTENT_WIDTH_PX
    private const val MAX_IMAGE_HEIGHT_PX = 800
    private const val TITLE_TEXT_SIZE = 54f
    private const val BYLINE_TEXT_SIZE = 28f
    private const val BODY_TEXT_SIZE = 36f
    private val TITLE_COLOR = 0xFF111111.toInt()
    private val BYLINE_COLOR = 0xFF666666.toInt()
    private val BODY_COLOR = 0xFF222222.toInt()
    private val DIVIDER_COLOR = 0xFFDDDDDD.toInt()
    private const val TITLE_GAP_PX = 12
    private const val DIVIDER_GAP_PX = 24
    private const val DIVIDER_HEIGHT_PX = 2
    private const val DEFAULT_TITLE = "Untitled"

    private val URL_ATTR_REGEX_TEMPLATE = """(?is)(?:\s|^)%s\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))"""
    private val IMG_TAG_REGEX = Regex("""(?is)<img\b[^>]*>""")
    private val HTML_TAG_REGEX = Regex("""(?i)</?[a-z][^>]*>""")
    private val ACTIVE_BLOCK_REGEX = Regex("""(?is)<(script|style|iframe|noscript)\b[^>]*>.*?</\1\s*>""")
    private val ACTIVE_TAG_REGEX = Regex("""(?is)</?(script|style|iframe|noscript)\b[^>]*>""")
    private val ENTITY_REGEX = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")
    private val PUBLISHED_AT_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

    private val imageHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun render(
        context: Context,
        article: Article,
        imageUnavailableLabel: String,
    ): Bitmap {
        val titleText = article.title.trim().ifBlank { article.feedName.trim() }.ifBlank { DEFAULT_TITLE }
        val bylineText = buildByline(article)
        val rawContent = article.content.ifBlank { article.contentHTML }.ifBlank { article.summary }
        val sourceHtml = normalizeContent(rawContent)
        val prepared = prepareHtml(
            context = context,
            article = article,
            html = sourceHtml,
            imageUnavailableLabel = imageUnavailableLabel,
        )

        val bodyText = Html.fromHtml(
            prepared.html,
            Html.FROM_HTML_MODE_LEGACY,
            imageGetter(prepared.images),
            null,
        )

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = TITLE_TEXT_SIZE
            color = TITLE_COLOR
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bylinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = BYLINE_TEXT_SIZE
            color = BYLINE_COLOR
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = BODY_TEXT_SIZE
            color = BODY_COLOR
        }

        val titleLayout = buildLayout(titleText, titlePaint, CONTENT_WIDTH_PX, lineSpacingMultiplier = 1.2f)
        val bylineLayout = bylineText?.let {
            buildLayout(it, bylinePaint, CONTENT_WIDTH_PX, lineSpacingMultiplier = 1.2f)
        }
        val bodyLayout = if (bodyText.isNotBlank()) {
            buildLayout(bodyText, bodyPaint, CONTENT_WIDTH_PX, lineSpacingMultiplier = 1.35f)
        } else {
            null
        }

        val titleTop = VERTICAL_PADDING_PX
        val bylineTop = titleTop + titleLayout.height + TITLE_GAP_PX
        val headerBottom = if (bylineLayout != null) {
            bylineTop + bylineLayout.height
        } else {
            titleTop + titleLayout.height
        }
        val dividerTop = headerBottom + DIVIDER_GAP_PX
        val bodyTop = dividerTop + DIVIDER_HEIGHT_PX + DIVIDER_GAP_PX
        val contentHeight = bodyTop + (bodyLayout?.height ?: 0) + VERTICAL_PADDING_PX

        val scale = min(1f, MAX_OUTPUT_HEIGHT_PX.toFloat() / contentHeight.toFloat())
        val outputWidth = (PAGE_WIDTH_PX * scale).roundToInt().coerceAtLeast(1)
        val outputHeight = (contentHeight * scale).roundToInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.scale(scale, scale)

        val left = HORIZONTAL_PADDING_PX.toFloat()
        val right = (PAGE_WIDTH_PX - HORIZONTAL_PADDING_PX).toFloat()
        drawLayout(canvas, titleLayout, left, titleTop)
        if (bylineLayout != null) {
            drawLayout(canvas, bylineLayout, left, bylineTop)
        }

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DIVIDER_COLOR }
        canvas.drawRect(left, dividerTop.toFloat(), right, (dividerTop + DIVIDER_HEIGHT_PX).toFloat(), dividerPaint)

        if (bodyLayout != null) {
            drawLayout(canvas, bodyLayout, left, bodyTop)
        }
        canvas.restore()

        return bitmap
    }

    private fun buildByline(article: Article): String? {
        val parts = listOfNotNull(
            article.feedName.trim().takeIf { it.isNotBlank() },
            article.author?.trim()?.takeIf { it.isNotBlank() },
            PUBLISHED_AT_FORMATTER.format(article.publishedAt),
        )
        return parts.joinToString(separator = " · ").ifBlank { null }
    }

    private fun buildLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        lineSpacingMultiplier: Float,
    ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setIncludePad(false)
        .setLineSpacing(0f, lineSpacingMultiplier)
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        .build()

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Int) {
        canvas.save()
        canvas.translate(x, y.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    private fun prepareHtml(
        context: Context,
        article: Article,
        html: String,
        imageUnavailableLabel: String,
    ): PreparedHtml {
        val sanitized = sanitizeHtml(html)
        if (!sanitized.contains("<img", ignoreCase = true)) {
            return PreparedHtml(html = sanitized, images = emptyMap())
        }

        val imageDrawables = mutableMapOf<String, Drawable>()
        var imageIndex = 0
        var imageCount = 0
        var imageAttempts = 0

        val processed = IMG_TAG_REGEX.replace(sanitized) { match ->
            val tag = match.value
            val alt = extractAttribute(tag, "alt").orEmpty()
            if (imageCount >= MAX_INLINE_IMAGES || imageAttempts >= MAX_IMAGE_ATTEMPTS) {
                return@replace imagePlaceholder(alt, imageUnavailableLabel)
            }

            val source = extractAttribute(tag, "src")
            imageAttempts += 1
            val bitmap = source?.let { loadImageBitmap(context, article, it) }
            if (bitmap == null) {
                return@replace imagePlaceholder(alt, imageUnavailableLabel)
            }

            val key = "capy-xt-image-${imageIndex++}"
            imageCount += 1
            imageDrawables[key] = BitmapDrawable(context.resources, bitmap)
            """<img src="$key" />"""
        }

        return PreparedHtml(html = processed, images = imageDrawables)
    }

    private fun sanitizeHtml(html: String): String {
        return html
            .replace(ACTIVE_BLOCK_REGEX, "")
            .replace(ACTIVE_TAG_REGEX, "")
    }

    /**
     * Plain-text summaries would otherwise collapse their line breaks in HTML.
     */
    private fun normalizeContent(content: String): String {
        if (HTML_TAG_REGEX.containsMatchIn(content)) {
            return content
        }
        return escapeHtml(content).replace("\r\n", "\n").replace("\n", "<br>")
    }

    private fun imagePlaceholder(alt: String, imageUnavailableLabel: String): String {
        val label = if (alt.isBlank()) imageUnavailableLabel else "$imageUnavailableLabel: $alt"
        return "[${escapeHtml(label)}]"
    }

    private fun imageGetter(images: Map<String, Drawable>): Html.ImageGetter = object : Html.ImageGetter {
        override fun getDrawable(source: String?): Drawable? {
            return source?.let { images[it] }?.also { drawable ->
                // Html.fromHtml does not size ImageGetter drawables for us. Without explicit
                // bounds the inline image would occupy zero space in the StaticLayout.
                drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
            }
        }
    }

    private fun extractAttribute(tag: String, name: String): String? {
        val pattern = Regex(URL_ATTR_REGEX_TEMPLATE.format(Regex.escape(name)))
        val match = pattern.find(tag) ?: return null
        val value = match.groups[1]?.value
            ?: match.groups[2]?.value
            ?: match.groups[3]?.value
            ?: return null
        return decodeHtmlEntities(value).trim()
    }

    private fun decodeHtmlEntities(value: String): String {
        return ENTITY_REGEX.replace(value) { match ->
            val entity = match.groupValues[1]
            val decoded = when {
                entity.startsWith("#x", ignoreCase = true) -> entity.substring(2).toIntOrNull(16)?.let { decodeCodePoint(it) }
                entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let { decodeCodePoint(it) }
                else -> when (entity.lowercase(Locale.US)) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> "\u00A0"
                    else -> null
                }
            }
            decoded ?: match.value
        }
    }

    private fun decodeCodePoint(codePoint: Int): String? =
        if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else null

    private fun escapeHtml(value: String): String = buildString(value.length) {
        value.forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                else -> append(char)
            }
        }
    }

    private fun loadImageBitmap(context: Context, article: Article, source: String): Bitmap? {
        if (source.isBlank()) return null
        val bytes = if (source.startsWith("data:", ignoreCase = true)) {
            decodeDataUri(source)
        } else {
            val url = resolveImageUrl(article, source) ?: return null
            fetchImageBytes(url)
        } ?: return null
        return decodeBitmap(bytes)
    }

    private fun resolveImageUrl(article: Article, source: String): String? {
        val candidate = source.trim()
        if (candidate.isBlank()) return null
        val resolved = try {
            when {
                candidate.startsWith("http://", ignoreCase = true) ||
                    candidate.startsWith("https://", ignoreCase = true) -> candidate
                candidate.startsWith("//") -> {
                    val base = (article.url?.toString() ?: article.siteURL) ?: return null
                    "${URL(base).protocol}:$candidate"
                }
                else -> {
                    val base = (article.url?.toString() ?: article.siteURL) ?: return null
                    URL(URL(base), candidate).toString()
                }
            }
        } catch (e: Exception) {
            return null
        }
        return resolved.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
    }

    private fun fetchImageBytes(url: String): ByteArray? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "image/*")
                .build()
            imageHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use null
                }
                val body = response.body
                val contentType = body.contentType()?.toString().orEmpty()
                if (contentType.isNotBlank() && !contentType.startsWith("image/", ignoreCase = true)) {
                    return@use null
                }
                if (body.contentLength() > MAX_IMAGE_BYTES.toLong()) {
                    return@use null
                }
                response.peekBody(MAX_IMAGE_BYTES + 1L).bytes()
                    .takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeDataUri(source: String): ByteArray? {
        val comma = source.indexOf(',')
        if (comma <= 0) return null
        val header = source.substring(0, comma)
        if (!header.startsWith("data:image/", ignoreCase = true)) return null
        if (!header.contains(";base64", ignoreCase = true)) return null
        val encoded = source.substring(comma + 1)
        if (encoded.length > MAX_IMAGE_BYTES * 2) return null
        return try {
            Base64.decode(encoded, Base64.DEFAULT)
                .takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES }
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private fun decodeBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (
            sampleSize < 4096 && (
                bounds.outWidth / (sampleSize * 2) >= MAX_IMAGE_WIDTH_PX ||
                    bounds.outHeight / (sampleSize * 2) >= MAX_IMAGE_HEIGHT_PX
                )
        ) {
            sampleSize *= 2
        }

        val decoded = try {
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        } catch (e: OutOfMemoryError) {
            return null
        }
        decoded.density = Bitmap.DENSITY_NONE
        val scale = min(
            MAX_IMAGE_WIDTH_PX.toFloat() / decoded.width,
            MAX_IMAGE_HEIGHT_PX.toFloat() / decoded.height,
        )
        if (scale >= 1f) {
            return decoded
        }

        return try {
            val width = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val height = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
            if (scaled !== decoded) {
                decoded.recycle()
            }
            scaled.density = Bitmap.DENSITY_NONE
            scaled
        } catch (e: OutOfMemoryError) {
            decoded.recycle()
            null
        }
    }

    private data class PreparedHtml(
        val html: String,
        val images: Map<String, Drawable>,
    )
}
