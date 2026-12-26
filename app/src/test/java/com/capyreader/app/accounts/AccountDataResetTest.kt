package com.capyreader.app.accounts

import com.capyreader.app.preferences.AppPreferences
import com.jocmp.capy.AccountManager
import com.jocmp.capy.ArticleFilter
import io.mockk.clearAllMocks
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AccountDataResetTest {
    private lateinit var preferences: AppPreferences

    @Before
    fun setUp() {
        preferences = AppPreferences(RuntimeEnvironment.getApplication()).also { it.clearAll() }
    }

    @After
    fun tearDown() {
        preferences.clearAll()
        clearAllMocks()
        stopKoin()
    }

    @Test
    fun `removes legacy accounts once and resets the selected account`() {
        val accountManager = mockk<AccountManager>(relaxed = true)
        preferences.accountID.set("legacy-account")
        preferences.filter.set(ArticleFilter.default())

        assertTrue(
            AccountDataReset.runIfNeeded(
                accountManager = accountManager,
                appPreferences = preferences,
            )
        )
        verify(exactly = 1) { accountManager.removeAllAccounts() }
        assertEquals("", preferences.accountID.get())
        assertEquals(AccountDataReset.CURRENT_GENERATION, preferences.accountDataGeneration.get())
        assertEquals(ArticleFilter.default(), preferences.filter.get())

        assertFalse(
            AccountDataReset.runIfNeeded(
                accountManager = accountManager,
                appPreferences = preferences,
            )
        )
        verify(exactly = 1) { accountManager.removeAllAccounts() }
    }
}
