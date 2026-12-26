package com.capyreader.app.ui.articles.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.translation.TranslationEntry
import com.capyreader.app.translation.TranslationSession
import com.capyreader.app.translation.asLinearText

val LocalTranslationSession = compositionLocalOf<TranslationSession?> { null }

internal val LocalCompactTranslation = compositionLocalOf { false }

@Composable
fun TranslationBlock(
    translationKey: String,
    idToIndex: Map<String, Int>,
    actions: ReaderActions,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val session = LocalTranslationSession.current ?: return

    if (!session.active || !session.isTranslatable(translationKey)) {
        return
    }

    val entry = session.entries[translationKey] ?: return
    val resolvedCompact = compact || LocalCompactTranslation.current

    when (entry) {
        is TranslationEntry.Loading -> TranslationLoading(
            modifier = modifier,
            compact = resolvedCompact,
        )

        is TranslationEntry.Success -> TranslationSuccess(
            translationKey = translationKey,
            entry = entry,
            session = session,
            idToIndex = idToIndex,
            actions = actions,
            modifier = modifier,
            compact = resolvedCompact,
        )

        is TranslationEntry.Error -> TranslationError(
            translationKey = translationKey,
            entry = entry,
            session = session,
            modifier = modifier,
            compact = resolvedCompact,
        )
    }
}

@Composable
private fun TranslationSuccess(
    translationKey: String,
    entry: TranslationEntry.Success,
    session: TranslationSession,
    idToIndex: Map<String, Int>,
    actions: ReaderActions,
    modifier: Modifier,
    compact: Boolean,
) {
    val collapsed = session.isCollapsed(translationKey)

    if (collapsed) {
        CollapsedTranslationButton(
            onClick = { session.toggleCollapsed(translationKey) },
            modifier = modifier,
            compact = compact,
        )
        return
    }

    val translated = remember(entry.translation) { entry.translation.asLinearText() }
    val readerStyle = LocalReaderStyle.current
    val translationStyle = readerStyle.translationTextStyle.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val collapseLabel = stringResource(R.string.translation_reader_collapse_segment)

    TranslationContainer(
        modifier = modifier,
        compact = compact,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ProvideTextStyle(translationStyle) {
                TextElement(
                    linearText = translated,
                    idToIndex = idToIndex,
                    actions = actions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 36.dp),
                )
            }
            IconButton(
                onClick = { session.toggleCollapsed(translationKey) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ExpandLess,
                    contentDescription = collapseLabel,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CollapsedTranslationButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val showLabel = stringResource(R.string.translation_reader_show_segment)
    val padding = if (compact) {
        PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    } else {
        PaddingValues(horizontal = 8.dp, vertical = 0.dp)
    }

    TextButton(
        onClick = onClick,
        contentPadding = padding,
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = showLabel,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = showLabel,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun TranslationLoading(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val loadingLabel = stringResource(R.string.translation_reader_translating)

    TranslationContainer(
        modifier = modifier,
        compact = compact,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = loadingLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TranslationError(
    translationKey: String,
    entry: TranslationEntry.Error,
    session: TranslationSession,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val failedLabel = stringResource(R.string.translation_reader_failed)
    val retryLabel = stringResource(R.string.translation_reader_retry)

    TranslationContainer(
        modifier = modifier,
        compact = compact,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = failedLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
            if (entry.message.isNotBlank() && entry.message != failedLabel) {
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { session.retry(translationKey) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = retryLabel,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun TranslationContainer(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 4.dp else 8.dp,
            ),
        ) {
            content()
        }
    }
}
