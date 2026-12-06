package com.smsledger.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.turbine.test
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.domain.BackfillRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** In-memory DataStore: file-backed DataStore's atomic rename is unreliable on Windows JVMs. */
private class FakePreferencesStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(state.value).also { state.value = it }
}

class SettingsRepositoryTest {
    @Test fun `defaults to Bangladesh and BDT, then persists onboarding and backfill`() = runTest {
        val repo = SettingsRepository(FakePreferencesStore())

        repo.settings.test {
            val initial = awaitItem()
            assertFalse(initial.onboardingDone)
            assertEquals("BDT", initial.currency)
            assertEquals("BD", initial.countryCode)
            assertEquals(BackfillRange.ALL, initial.defaultBackfill)

            repo.setOnboardingDone(true)
            assertTrue(awaitItem().onboardingDone)

            repo.setDefaultBackfill(BackfillRange.MONTHS_12)
            assertEquals(BackfillRange.MONTHS_12, awaitItem().defaultBackfill)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
