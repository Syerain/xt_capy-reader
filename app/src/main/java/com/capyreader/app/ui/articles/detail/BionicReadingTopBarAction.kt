package com.capyreader.app.ui.articles.detail

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.ui.components.ToolbarTooltip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BionicReadingTopBarAction(
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val label = stringResource(
        if (enabled) {
            R.string.reader_bionic_reading_disable
        } else {
            R.string.reader_bionic_reading_enable
        }
    )

    ToolbarTooltip(message = label) {
        IconButton(onClick = onToggle) {
            Icon(
                imageVector = Icons.Rounded.FormatBold,
                contentDescription = label,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    LocalContentColor.current
                },
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
