package com.capyreader.app.ui.articles.detail.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleShareSheet(
    onDismissRequest: () -> Unit,
    onExportImage: () -> Unit,
    onExportRss: () -> Unit,
    onShareLink: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.capy_xt_share_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
            )
            ShareArticleOption(
                icon = Icons.Rounded.Image,
                title = stringResource(R.string.capy_xt_share_image_title),
                summary = stringResource(R.string.capy_xt_share_image_summary),
                onClick = onExportImage,
            )
            ShareArticleOption(
                icon = Icons.Rounded.RssFeed,
                title = stringResource(R.string.capy_xt_share_rss_title),
                summary = stringResource(R.string.capy_xt_share_rss_summary),
                onClick = onExportRss,
            )
            ShareArticleOption(
                icon = Icons.Rounded.Link,
                title = stringResource(R.string.capy_xt_share_link_title),
                summary = stringResource(R.string.capy_xt_share_link_summary),
                onClick = onShareLink,
            )
        }
    }
}

@Composable
private fun ShareArticleOption(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
