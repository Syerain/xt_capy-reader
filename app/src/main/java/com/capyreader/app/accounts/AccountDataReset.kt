package com.capyreader.app.accounts

import com.capyreader.app.preferences.AppPreferences
import com.jocmp.capy.AccountManager
import com.jocmp.capy.ArticleFilter

/**
 * One-time XT2 account reset.
 *
 * The SSH-tunnel refactor intentionally drops accounts created by earlier builds instead of
 * migrating them. Global app settings (theme, translation, reading preferences) are preserved.
 * Running the reset before account-scoped Koin modules load avoids opening databases that are
 * about to be deleted.
 */
object AccountDataReset {
    const val CURRENT_GENERATION = 1

    fun runIfNeeded(
        accountManager: AccountManager,
        appPreferences: AppPreferences,
    ): Boolean {
        if (appPreferences.accountDataGeneration.get() >= CURRENT_GENERATION) {
            return false
        }

        accountManager.removeAllAccounts()
        appPreferences.accountID.set("")
        appPreferences.filter.set(ArticleFilter.default())
        appPreferences.accountDataGeneration.set(CURRENT_GENERATION)

        return true
    }
}
