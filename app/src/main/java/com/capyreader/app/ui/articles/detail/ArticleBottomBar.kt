package com.capyreader.app.ui.articles.detail

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.capyreader.app.R
import com.capyreader.app.common.shareArticle
import com.capyreader.app.common.toast
import com.capyreader.app.ui.articles.FullContentLoadingIcon
import com.capyreader.app.ui.articles.detail.share.ArticleImageExporter
import com.capyreader.app.ui.articles.detail.share.ArticleRssExporter
import com.capyreader.app.ui.articles.detail.share.ArticleShareSheet
import com.capyreader.app.ui.components.LocalSnackbarHost
import com.capyreader.app.ui.components.ToolbarTooltip
import com.jocmp.capy.Article
import com.jocmp.capy.Article.FullContentState.LOADED
import com.jocmp.capy.Article.FullContentState.LOADING
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val slideSpec = spring<IntOffset>(stiffness = 700f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArticleBottomBar(
    show: Boolean,
    article: Article,
    hasNextArticle: Boolean,
    onToggleExtractContent: () -> Unit,
    onToggleRead: () -> Unit,
    onToggleStar: () -> Unit,
    onSelectNext: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHost = LocalSnackbarHost.current
    val scope = rememberCoroutineScope()

    var isShareSheetOpen by rememberSaveable { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val shareMessage = stringResource(R.string.article_share)
    val imageExportingMessage = stringResource(R.string.capy_xt_share_image_exporting)
    val imageSuccessMessage = stringResource(R.string.capy_xt_share_image_success)
    val imageFailureMessage = stringResource(R.string.capy_xt_share_image_failure)
    val imageUnavailableLabel = stringResource(R.string.capy_xt_share_image_unavailable)
    val rssExportingMessage = stringResource(R.string.capy_xt_share_rss_exporting)
    val rssSuccessMessage = stringResource(R.string.capy_xt_share_rss_success)
    val rssFailureMessage = stringResource(R.string.capy_xt_share_rss_failure)
    val linkUnavailableMessage = stringResource(R.string.capy_xt_share_link_unavailable)

    fun showMessage(message: String) {
        scope.launch {
            snackbarHost.showSnackbar(message)
        }
    }

    fun exportArticleImage() {
        if (isExporting) return

        isShareSheetOpen = false
        isExporting = true
        context.toast(text = imageExportingMessage)

        scope.launch {
            val result: Result<Uri> = try {
                ArticleImageExporter.export(
                    context = context.applicationContext,
                    article = article,
                    imageUnavailableLabel = imageUnavailableLabel,
                )
            } catch (e: CancellationException) {
                isExporting = false
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            isExporting = false
            snackbarHost.showSnackbar(
                if (result.isSuccess) imageSuccessMessage else imageFailureMessage
            )
        }
    }

    fun exportArticleRss() {
        if (isExporting) return

        isShareSheetOpen = false
        isExporting = true
        context.toast(text = rssExportingMessage)

        scope.launch {
            val result: Result<Uri> = try {
                ArticleRssExporter.export(
                    context = context.applicationContext,
                    article = article,
                )
            } catch (e: CancellationException) {
                isExporting = false
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            isExporting = false
            snackbarHost.showSnackbar(
                if (result.isSuccess) rssSuccessMessage else rssFailureMessage
            )
        }
    }

    fun shareArticleLink() {
        isShareSheetOpen = false

        if (article.url != null) {
            context.shareArticle(article = article)
        } else {
            showMessage(linkUnavailableMessage)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1f),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = show,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = slideSpec) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = slideSpec) + fadeOut(),
        ) {
            val view = LocalView.current

            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = ArticleBarDefaults.FloatingToolbarBottomGap),
            ) {
                ToolbarTooltip(
                    positioning = TooltipAnchorPosition.Above,
                    message = stringResource(R.string.article_view_mark_as_read)
                ) {
                    IconButton(onClick = { onToggleRead() }) {
                        Icon(
                            if (article.read) Icons.Outlined.FiberManualRecord else Icons.Rounded.FiberManualRecord,
                            contentDescription = stringResource(R.string.article_view_mark_as_read),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                ToolbarTooltip(
                    positioning = TooltipAnchorPosition.Above,
                    message = stringResource(R.string.article_view_star)
                ) {
                    IconButton(onClick = { onToggleStar() }) {
                        Icon(
                            if (article.starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = stringResource(R.string.article_view_star),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                ToolbarTooltip(
                    positioning = TooltipAnchorPosition.Above,
                    message = stringResource(R.string.article_bottom_bar_next_article)
                ) {
                    IconButton(
                        enabled = hasNextArticle,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onSelectNext()
                        },
                    ) {
                        Icon(
                            Icons.Rounded.ExpandMore,
                            contentDescription = stringResource(R.string.article_bottom_bar_next_article),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                ToolbarTooltip(
                    positioning = TooltipAnchorPosition.Above,
                    message = stringResource(R.string.extract_full_content)
                ) {
                    IconButton(onClick = { onToggleExtractContent() }) {
                        if (article.fullContent == LOADING) {
                            FullContentLoadingIcon()
                        } else {
                            Icon(
                                painterResource(id = extractIcon(article.fullContent)),
                                contentDescription = stringResource(R.string.extract_full_content),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                ToolbarTooltip(
                    positioning = TooltipAnchorPosition.Above,
                    message = shareMessage
                ) {
                    IconButton(
                        enabled = !isExporting,
                        onClick = { isShareSheetOpen = true },
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(20.dp)
                                    .semantics { contentDescription = shareMessage },
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.Share,
                                contentDescription = shareMessage,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (isShareSheetOpen) {
        ArticleShareSheet(
            onDismissRequest = { isShareSheetOpen = false },
            onExportImage = { exportArticleImage() },
            onExportRss = { exportArticleRss() },
            onShareLink = { shareArticleLink() },
        )
    }
}

@Composable
private fun extractIcon(fullContentState: Article.FullContentState) = when (fullContentState) {
    LOADED -> R.drawable.icon_article_filled
    Article.FullContentState.ERROR -> R.drawable.icon_article_error
    else -> R.drawable.icon_article_empty
}
