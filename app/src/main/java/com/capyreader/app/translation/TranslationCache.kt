package com.capyreader.app.translation

import com.jocmp.mallet.LinearTextAnnotation
import com.jocmp.mallet.LinearTextAnnotationBold
import com.jocmp.mallet.LinearTextAnnotationCode
import com.jocmp.mallet.LinearTextAnnotationFont
import com.jocmp.mallet.LinearTextAnnotationH1
import com.jocmp.mallet.LinearTextAnnotationH2
import com.jocmp.mallet.LinearTextAnnotationH3
import com.jocmp.mallet.LinearTextAnnotationH4
import com.jocmp.mallet.LinearTextAnnotationH5
import com.jocmp.mallet.LinearTextAnnotationH6
import com.jocmp.mallet.LinearTextAnnotationItalic
import com.jocmp.mallet.LinearTextAnnotationLink
import com.jocmp.mallet.LinearTextAnnotationMath
import com.jocmp.mallet.LinearTextAnnotationMonospace
import com.jocmp.mallet.LinearTextAnnotationStrikethrough
import com.jocmp.mallet.LinearTextAnnotationSubscript
import com.jocmp.mallet.LinearTextAnnotationSuperscript
import com.jocmp.mallet.LinearTextAnnotationUnderline
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal class TranslationCache(
    private val directory: File,
    private val json: Json = defaultCacheJson,
) {
    internal data class CachedEntry(
        val sourceHash: String,
        val translation: TranslatedSegment,
    )

    fun loadEntries(
        articleKey: String,
        targetLanguage: String,
        model: String,
    ): Map<String, CachedEntry> {
        val file = fileFor(articleKey, targetLanguage, model)

        return synchronized(lockFor(file)) {
            val cache = read(file) ?: return@synchronized emptyMap()

            cache.entries.mapNotNull { (segmentKey, entry) ->
                if (entry.text.isBlank()) {
                    return@mapNotNull null
                }

                val annotations = entry.annotations.map { it.toAnnotation(entry.text.length) }

                if (annotations.any { it == null }) {
                    return@mapNotNull null
                }

                segmentKey to CachedEntry(
                    sourceHash = entry.sourceHash,
                    translation = TranslatedSegment(
                        text = entry.text,
                        annotations = annotations.filterNotNull(),
                    ),
                )
            }.toMap()
        }
    }

    fun loadEntry(
        articleKey: String,
        targetLanguage: String,
        model: String,
        segmentKey: String,
        sourceHash: String,
    ): TranslatedSegment? {
        val entry = loadEntries(
            articleKey = articleKey,
            targetLanguage = targetLanguage,
            model = model,
        )[segmentKey] ?: return null

        return entry.translation.takeIf { entry.sourceHash == sourceHash }
    }

    fun saveEntry(
        articleKey: String,
        targetLanguage: String,
        model: String,
        segmentKey: String,
        sourceHash: String,
        translation: TranslatedSegment,
    ) {
        val file = fileFor(articleKey, targetLanguage, model)

        synchronized(lockFor(file)) {
            try {
                val existing = read(file)
                val entries = (existing?.entries.orEmpty()) + (
                    segmentKey to CachedTranslation(
                        sourceHash = sourceHash,
                        text = translation.text,
                        annotations = translation.annotations.map { it.toCached() },
                    )
                )
                writeAtomically(
                    file = file,
                    cache = CacheFile(
                        version = CACHE_VERSION,
                        articleKey = articleKey,
                        targetLanguage = targetLanguage,
                        model = model,
                        entries = entries,
                    ),
                )
            } catch (e: Exception) {
                // A cache write must never fail the translation itself.
            }
        }
    }

    fun clear(
        articleKey: String,
        targetLanguage: String,
        model: String,
    ) {
        val file = fileFor(articleKey, targetLanguage, model)

        synchronized(lockFor(file)) {
            try {
                Files.deleteIfExists(file.toPath())
            } catch (e: Exception) {
                // A stale cache is harmless because source hashes are checked on read.
            }
        }
    }

    private fun read(file: File): CacheFile? {
        if (!file.isFile) {
            return null
        }

        return try {
            val cache = json.decodeFromString<CacheFile>(file.readText())

            if (cache.version != CACHE_VERSION) {
                null
            } else {
                cache
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun writeAtomically(
        file: File,
        cache: CacheFile,
    ) {
        directory.mkdirs()
        val temp = File(directory, ".${file.name}.${UUID.randomUUID()}.tmp")

        try {
            temp.writeText(json.encodeToString(cache))

            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (temp.exists()) {
                temp.delete()
            }
        }
    }

    private fun fileFor(
        articleKey: String,
        targetLanguage: String,
        model: String,
    ): File {
        val name = sha256Hex("$articleKey\u0000${targetLanguage.trim()}\u0000${model.trim()}")

        return File(directory, "$name.json")
    }

    private fun lockFor(file: File): Any {
        return fileLocks.computeIfAbsent(file.absolutePath) { Any() }
    }

    @Serializable
    private data class CacheFile(
        val version: Int = CACHE_VERSION,
        val articleKey: String = "",
        val targetLanguage: String = "",
        val model: String = "",
        val entries: Map<String, CachedTranslation> = emptyMap(),
    )

    @Serializable
    private data class CachedTranslation(
        val sourceHash: String = "",
        val text: String = "",
        val annotations: List<CachedAnnotation> = emptyList(),
    )

    @Serializable
    private data class CachedAnnotation(
        val type: String = "",
        val start: Int = 0,
        val end: Int = 0,
        val href: String? = null,
        val face: String? = null,
        val tex: String? = null,
    )

    private fun LinearTextAnnotation.toCached(): CachedAnnotation {
        return when (val annotation = data) {
            LinearTextAnnotationBold -> cached("BOLD")
            LinearTextAnnotationItalic -> cached("ITALIC")
            LinearTextAnnotationUnderline -> cached("UNDERLINE")
            LinearTextAnnotationStrikethrough -> cached("STRIKETHROUGH")
            LinearTextAnnotationSuperscript -> cached("SUPERSCRIPT")
            LinearTextAnnotationSubscript -> cached("SUBSCRIPT")
            LinearTextAnnotationMonospace -> cached("MONOSPACE")
            LinearTextAnnotationCode -> cached("CODE")
            LinearTextAnnotationH1 -> cached("H1")
            LinearTextAnnotationH2 -> cached("H2")
            LinearTextAnnotationH3 -> cached("H3")
            LinearTextAnnotationH4 -> cached("H4")
            LinearTextAnnotationH5 -> cached("H5")
            LinearTextAnnotationH6 -> cached("H6")
            is LinearTextAnnotationLink -> cached("LINK", href = annotation.href)
            is LinearTextAnnotationFont -> cached("FONT", face = annotation.face)
            is LinearTextAnnotationMath -> cached("MATH", tex = annotation.tex)
        }
    }

    private fun LinearTextAnnotation.cached(
        type: String,
        href: String? = null,
        face: String? = null,
        tex: String? = null,
    ): CachedAnnotation = CachedAnnotation(
        type = type,
        start = start,
        end = end,
        href = href,
        face = face,
        tex = tex,
    )

    private fun CachedAnnotation.toAnnotation(textLength: Int): LinearTextAnnotation? {
        val data = when (type) {
            "BOLD" -> LinearTextAnnotationBold
            "ITALIC" -> LinearTextAnnotationItalic
            "UNDERLINE" -> LinearTextAnnotationUnderline
            "STRIKETHROUGH" -> LinearTextAnnotationStrikethrough
            "SUPERSCRIPT" -> LinearTextAnnotationSuperscript
            "SUBSCRIPT" -> LinearTextAnnotationSubscript
            "MONOSPACE" -> LinearTextAnnotationMonospace
            "CODE" -> LinearTextAnnotationCode
            "H1" -> LinearTextAnnotationH1
            "H2" -> LinearTextAnnotationH2
            "H3" -> LinearTextAnnotationH3
            "H4" -> LinearTextAnnotationH4
            "H5" -> LinearTextAnnotationH5
            "H6" -> LinearTextAnnotationH6
            "LINK" -> LinearTextAnnotationLink(href.orEmpty())
            "FONT" -> LinearTextAnnotationFont(face.orEmpty())
            "MATH" -> LinearTextAnnotationMath(tex.orEmpty())
            else -> return null
        }

        if (start < 0 || end < start || end >= textLength) {
            return null
        }

        return LinearTextAnnotation(
            data = data,
            start = start,
            end = end,
        )
    }

    private companion object {
        const val CACHE_VERSION = 1

        val fileLocks = ConcurrentHashMap<String, Any>()

        val defaultCacheJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }
    }
}
