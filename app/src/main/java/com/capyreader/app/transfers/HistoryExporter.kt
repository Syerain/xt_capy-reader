package com.capyreader.app.transfers

import android.content.Context
import android.net.Uri
import com.capyreader.app.R
import com.capyreader.app.common.toast
import com.jocmp.capy.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

class HistoryExporter(
    private val context: Context,
) {
    suspend fun export(account: Account, target: Uri?) {
        target ?: return

        val result = runCatching {
            withContext(Dispatchers.IO) {
                val source = account.readHistoryRssDocument().toByteArray(Charsets.UTF_8)

                val descriptor = context.contentResolver.openFileDescriptor(target, "w")
                    ?: error("Unable to open the selected file")

                descriptor.use {
                    FileOutputStream(it.fileDescriptor).use { output ->
                        output.write(source)
                    }
                }
            }
        }

        val messageRes = result.fold(
            onSuccess = { R.string.history_exporter_success },
            onFailure = { R.string.history_exporter_failure }
        )

        context.toast(messageRes)
    }

    companion object {
        const val DEFAULT_FILE_NAME = "capy-xt-read-history.rss"
    }
}
