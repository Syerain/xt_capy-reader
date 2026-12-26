package com.capyreader.app.translation

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.capyreader.app.R
import com.capyreader.app.preferences.AppPreferences
import com.jocmp.mallet.LinearArticle
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class TranslationSession(
    context: Context,
    private val appPreferences: AppPreferences,
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
) {
    private val appContext = context.applicationContext ?: context
    private val apiClient = TranslationApiClient(context = appContext)
    private val cache = TranslationCache(File(appContext.filesDir, CACHE_DIRECTORY))
    private val requestSemaphore = Semaphore(MAX_CONCURRENT_REQUESTS)

    val entries: SnapshotStateMap<String, TranslationEntry> = mutableStateMapOf()

    private var activeState by mutableStateOf(false)
    val active: Boolean
        get() = activeState

    private var translatingState by mutableStateOf(false)
    val translating: Boolean
        get() = translatingState

    private val completedCountState = mutableIntStateOf(0)
    val completedCount: Int
        get() = completedCountState.intValue

    private val totalCountState = mutableIntStateOf(0)
    val totalCount: Int
        get() = totalCountState.intValue

    val hasRenderableTranslations: Boolean
        get() = entries.values.any { it is TranslationEntry.Success }

    val allCollapsed: Boolean
        get() {
            val successKeys = entries
                .filterValues { it is TranslationEntry.Success }
                .keys

            return successKeys.isNotEmpty() && successKeys.all { isCollapsed(it) }
        }

    private val collapsedKeys = mutableStateMapOf<String, Boolean>()
    private val requestTokens = mutableMapOf<String, Long>()
    private val jobs = mutableMapOf<String, Job>()
    private var nextRequestToken = 0L
    private var plan: List<TranslationSource> = emptyList()
    private val planByKey = mutableMapOf<String, TranslationSource>()
    private var currentArticleID: String = ""
    private var currentTitle: String = ""
    private var currentConfigSignature: String = ""

    fun isTranslatable(key: String): Boolean = key in planByKey

    fun isCollapsed(key: String): Boolean = collapsedKeys[key] == true

    fun updateContent(
        articleID: String,
        title: String,
        flattened: LinearArticle?,
    ) {
        val newPlan = buildTranslationPlan(title, flattened)
        val config = currentConfig()
        val newSignature = configSignature(config)
        val articleChanged = articleID != currentArticleID
        val samePlan = !articleChanged &&
            title == currentTitle &&
            newPlan.size == plan.size &&
            newPlan.zip(plan).all { (newSource, oldSource) ->
                newSource.key == oldSource.key && newSource.fingerprint == oldSource.fingerprint
            }

        if (samePlan && newSignature == currentConfigSignature) {
            return
        }

        cancelRequests()

        val previousByKey = plan.associateBy { it.key }
        val configChanged = newSignature != currentConfigSignature

        currentArticleID = articleID
        currentTitle = title
        plan = newPlan
        planByKey.clear()
        planByKey.putAll(newPlan.associateBy { it.key })
        currentConfigSignature = newSignature

        if (configChanged || articleChanged) {
            entries.clear()
            collapsedKeys.clear()
        } else {
            val validKeys = newPlan.mapTo(mutableSetOf()) { it.key }
            val changedKeys = newPlan
                .filter { source -> previousByKey[source.key]?.fingerprint != source.fingerprint }
                .mapTo(mutableSetOf()) { it.key }

            entries.keys
                .filter { key ->
                    key !in validKeys ||
                        key in changedKeys ||
                        entries[key] is TranslationEntry.Loading
                }
                .forEach { key ->
                    entries.remove(key)
                    collapsedKeys.remove(key)
                }

            collapsedKeys.keys
                .filter { key -> key !in validKeys || key in changedKeys }
                .forEach { key -> collapsedKeys.remove(key) }
        }

        loadCacheIntoEntries(config)
        refreshProgress()

        if (activeState) {
            if (config.isConfigured) {
                startMissingSegments(config)
            } else {
                activeState = false
                refreshProgress()
            }
        }
    }

    fun start() {
        val config = currentConfig()

        applyConfigIfChanged(config)

        if (!config.isConfigured) {
            activeState = false
            showMessage(configErrorMessage(config))
            return
        }

        if (plan.isEmpty()) {
            activeState = false
            showMessage(message(R.string.translation_error_no_content))
            return
        }

        activeState = true
        loadCacheIntoEntries(config)
        refreshProgress()
        startMissingSegments(config)
    }

    fun show() {
        val config = currentConfig()

        applyConfigIfChanged(config)

        if (plan.isEmpty()) {
            activeState = false
            showMessage(message(R.string.translation_error_no_content))
            return
        }

        loadCacheIntoEntries(config)

        if (config.isConfigured) {
            activeState = true
            refreshProgress()
            startMissingSegments(config)
        } else if (hasRenderableTranslations) {
            activeState = true
            refreshProgress()
        } else {
            activeState = false
            showMessage(configErrorMessage(config))
        }
    }

    fun hide() {
        activeState = false
    }

    fun toggleAllCollapsed() {
        if (allCollapsed) {
            collapsedKeys.clear()
            return
        }

        entries
            .filterValues { it is TranslationEntry.Success }
            .keys
            .forEach { key -> collapsedKeys[key] = true }
    }

    fun toggleCollapsed(key: String) {
        if (collapsedKeys.remove(key) == null) {
            collapsedKeys[key] = true
        }
    }

    fun retry(key: String) {
        val source = planByKey[key] ?: return
        val config = currentConfig()

        if (!config.isConfigured) {
            showMessage(configErrorMessage(config))
            return
        }

        applyConfigIfChanged(config)
        loadCacheIntoEntries(config)
        refreshProgress()
        launchSegment(
            source = source,
            config = config,
            articleKey = cacheArticleKey(currentArticleID),
        )
    }

    fun retranslateAll() {
        val config = currentConfig()

        applyConfigIfChanged(config)
        cancelRequests()

        entries.clear()
        collapsedKeys.clear()
        cache.clear(
            articleKey = cacheArticleKey(currentArticleID),
            targetLanguage = config.targetLanguage,
            model = config.cacheModelKey,
        )

        activeState = true
        refreshProgress()

        if (!config.isConfigured) {
            activeState = false
            showMessage(configErrorMessage(config))
            return
        }

        if (plan.isEmpty()) {
            activeState = false
            showMessage(message(R.string.translation_error_no_content))
            return
        }

        startMissingSegments(config)
    }

    fun cancel() {
        val inFlightKeys = requestTokens.keys.toSet()

        requestTokens.clear()
        jobs.values.forEach { it.cancel() }
        jobs.clear()

        inFlightKeys.forEach { key ->
            if (entries[key] is TranslationEntry.Loading) {
                entries[key] = TranslationEntry.Error(message(R.string.translation_error_cancelled))
            }
        }

        refreshProgress()
    }

    fun dispose() {
        cancel()
    }

    private fun startMissingSegments(config: TranslationConfig) {
        if (!config.isConfigured) {
            refreshProgress()
            return
        }

        val articleKey = cacheArticleKey(currentArticleID)

        plan
            .filter { source ->
                entries[source.key] !is TranslationEntry.Success &&
                    requestTokens[source.key] == null
            }
            .forEach { source ->
                launchSegment(
                    source = source,
                    config = config,
                    articleKey = articleKey,
                )
            }

        refreshProgress()
    }

    private fun launchSegment(
        source: TranslationSource,
        config: TranslationConfig,
        articleKey: String,
    ) {
        val key = source.key
        val previousJob = jobs.remove(key)
        requestTokens.remove(key)
        previousJob?.cancel()

        val token = ++nextRequestToken

        requestTokens[key] = token
        collapsedKeys.remove(key)
        entries[key] = TranslationEntry.Loading
        refreshProgress()

        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val translation = withContext(Dispatchers.IO) {
                    requestSemaphore.withPermit {
                        translateSegment(source, config)
                    }
                }

                if (requestTokens[key] != token) {
                    return@launch
                }

                entries[key] = TranslationEntry.Success(translation)
                refreshProgress()

                withContext(NonCancellable + Dispatchers.IO) {
                    cache.saveEntry(
                        articleKey = articleKey,
                        targetLanguage = config.targetLanguage,
                        model = config.cacheModelKey,
                        segmentKey = key,
                        sourceHash = source.fingerprint,
                        translation = translation,
                    )
                }
            } catch (e: CancellationException) {
                if (requestTokens[key] == token && entries[key] is TranslationEntry.Loading) {
                    entries[key] = TranslationEntry.Error(message(R.string.translation_error_cancelled))
                }

                throw e
            } catch (e: Exception) {
                if (requestTokens[key] == token) {
                    entries[key] = TranslationEntry.Error(errorMessage(e, config))
                }
            } finally {
                if (requestTokens[key] == token) {
                    requestTokens.remove(key)
                    jobs.remove(key)
                    refreshProgress()
                }
            }
        }

        jobs[key] = job
        job.start()
    }

    private suspend fun translateSegment(
        source: TranslationSource,
        config: TranslationConfig,
    ): TranslatedSegment {
        val marked = buildMarkedTranslation(
            text = source.text,
            annotations = source.annotations,
        )
        val firstResponse = apiClient.translate(config, marked.text)
        val firstParsed = parseMarkedTranslation(firstResponse, marked.metadata)

        if (firstParsed != null) {
            return firstParsed
        }

        val secondResponse = apiClient.translate(config, marked.text)
        val secondParsed = parseMarkedTranslation(secondResponse, marked.metadata)

        if (secondParsed != null) {
            return secondParsed
        }

        val fallbackText = fallbackPlainTranslation(secondResponse, marked.metadata)

        if (fallbackText.isBlank()) {
            throw TranslationApiException(
                message(R.string.translation_error_invalid_response)
            )
        }

        return TranslatedSegment(
            text = fallbackText,
            annotations = emptyList(),
        )
    }

    private fun applyConfigIfChanged(config: TranslationConfig) {
        val signature = configSignature(config)

        if (signature == currentConfigSignature) {
            return
        }

        cancelRequests()
        entries.clear()
        collapsedKeys.clear()
        currentConfigSignature = signature
    }

    private fun cancelRequests() {
        requestTokens.clear()
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        translatingState = false
    }

    private fun loadCacheIntoEntries(config: TranslationConfig) {
        val articleKey = cacheArticleKey(currentArticleID)
        val cachedEntries = cache.loadEntries(
            articleKey = articleKey,
            targetLanguage = config.targetLanguage,
            model = config.cacheModelKey,
        )

        plan.forEach { source ->
            if (entries[source.key] is TranslationEntry.Success) {
                return@forEach
            }

            val cached = cachedEntries[source.key]
                ?.takeIf { it.sourceHash == source.fingerprint }
                ?.translation

            if (cached != null) {
                entries[source.key] = TranslationEntry.Success(cached)
            }
        }
    }

    private fun refreshProgress() {
        totalCountState.intValue = plan.size
        completedCountState.intValue = plan.count { source ->
            val entry = entries[source.key]

            entry is TranslationEntry.Success || entry is TranslationEntry.Error
        }
        translatingState = requestTokens.isNotEmpty()
    }

    private fun currentConfig(): TranslationConfig = appPreferences.translationConfig()

    private fun configSignature(config: TranslationConfig): String {
        return listOf(
            config.provider.name,
            config.resolvedBaseUrl,
            config.model.trim(),
            config.targetLanguage.trim(),
        ).joinToString(separator = "\u0000")
    }

    private fun configErrorMessage(config: TranslationConfig): String {
        return if (
            config.provider == TranslationProvider.OPENCODE_GO &&
            config.apiKey.isBlank()
        ) {
            message(R.string.translation_error_opencode_key_missing)
        } else {
            message(R.string.translation_error_not_configured)
        }
    }

    private fun errorMessage(
        exception: Exception,
        config: TranslationConfig,
    ): String {
        val raw = exception.message?.takeIf { it.isNotBlank() }
            ?: message(R.string.translation_error_unknown)
        val apiKey = config.apiKey.trim()

        return (if (apiKey.isBlank()) raw else raw.replace(apiKey, "[redacted]")).trim()
    }

    private fun message(
        @StringRes resource: Int,
        vararg args: Any,
    ): String = appContext.getString(resource, *args)

    private companion object {
        const val CACHE_DIRECTORY = "translation-cache"
        const val MAX_CONCURRENT_REQUESTS = 3
    }
}
