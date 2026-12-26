package com.capyreader.app.ui.articles.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.capyreader.app.R
import com.capyreader.app.ui.articles.reader.LocalTranslationSession
import com.capyreader.app.ui.components.ToolbarTooltip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationTopBarAction() {
    val session = LocalTranslationSession.current ?: return
    var menuExpanded by remember { mutableStateOf(false) }
    val menuAvailable = session.active || session.translating
    val buttonLabel = if (session.translating) {
        stringResource(R.string.translation_reader_translating)
    } else {
        stringResource(R.string.translation_reader_button)
    }

    Box {
        ToolbarTooltip(message = buttonLabel) {
            IconButton(
                onClick = {
                    if (menuAvailable) {
                        menuExpanded = true
                    } else {
                        session.show()
                    }
                },
            ) {
                if (session.translating) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .semantics { contentDescription = buttonLabel },
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = buttonLabel,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(
                            if (session.active) {
                                R.string.translation_reader_hide
                            } else {
                                R.string.translation_reader_show
                            }
                        )
                    )
                },
                onClick = {
                    menuExpanded = false
                    if (session.active) {
                        session.hide()
                    } else {
                        session.show()
                    }
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(
                            if (session.allCollapsed) {
                                R.string.translation_reader_expand_all
                            } else {
                                R.string.translation_reader_collapse_all
                            }
                        )
                    )
                },
                onClick = {
                    menuExpanded = false
                    session.toggleAllCollapsed()
                },
                enabled = session.hasRenderableTranslations,
            )
            DropdownMenuItem(
                text = {
                    Text(text = stringResource(R.string.translation_reader_retranslate))
                },
                onClick = {
                    menuExpanded = false
                    session.retranslateAll()
                },
            )
        }
    }
}
