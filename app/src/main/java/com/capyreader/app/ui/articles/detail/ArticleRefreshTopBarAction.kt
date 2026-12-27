package com.capyreader.app.ui.articles.detail

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.ui.components.ToolbarTooltip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleRefreshTopBarAction(
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val label = stringResource(
        if (refreshing) {
            R.string.article_refreshing
        } else {
            R.string.article_refresh_action
        }
    )

    ToolbarTooltip(message = label) {
        IconButton(
            onClick = onRefresh,
            enabled = !refreshing,
        ) {
            if (refreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = label,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
