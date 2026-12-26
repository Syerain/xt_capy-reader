package com.capyreader.app.ui.settings.panels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.capyreader.app.R
import com.capyreader.app.common.RowItem
import com.capyreader.app.transfers.HistoryExporter
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@Composable
fun HistoryExportRow() {
    val viewModel: AccountSettingsViewModel = koinViewModel()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/rss+xml")
    ) { uri ->
        coroutineScope.launch {
            HistoryExporter(context).export(account = viewModel.account, target = uri)
        }
    }

    RowItem {
        Button(
            onClick = { exporter.launch(HistoryExporter.DEFAULT_FILE_NAME) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.history_export_button_text))
        }
    }
}
