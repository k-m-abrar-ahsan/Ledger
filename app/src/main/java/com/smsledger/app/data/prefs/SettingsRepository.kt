package com.smsledger.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.smsledger.app.domain.BackfillRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val onboardingDone: Boolean,
    val currency: String,
    val countryCode: String,
    val defaultBackfill: BackfillRange,
)

data class SyncStatus(val lastSyncAt: Long?, val lastAdded: Int)

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val currency = stringPreferencesKey("currency")
        val country = stringPreferencesKey("country")
        val defaultBackfill = stringPreferencesKey("default_backfill")
        val importVersion = intPreferencesKey("import_version")
        val lastSyncAt = longPreferencesKey("last_sync_at")
        val lastSyncAdded = intPreferencesKey("last_sync_added")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { p ->
        AppSettings(
            onboardingDone = p[Keys.onboardingDone] ?: false,
            currency = p[Keys.currency] ?: DEFAULT_CURRENCY,
            countryCode = p[Keys.country] ?: DEFAULT_COUNTRY,
            defaultBackfill = p[Keys.defaultBackfill]
                ?.let { runCatching { BackfillRange.valueOf(it) }.getOrNull() }
                ?: BackfillRange.ALL,
        )
    }

    suspend fun setOnboardingDone(done: Boolean) {
        dataStore.edit { it[Keys.onboardingDone] = done }
    }

    suspend fun setDefaultBackfill(range: BackfillRange) {
        dataStore.edit { it[Keys.defaultBackfill] = range.name }
    }

    /** Version of the parsers/categoriser the stored SMS data was built with. */
    suspend fun importVersion(): Int = dataStore.data.first()[Keys.importVersion] ?: 0

    suspend fun setImportVersion(version: Int) {
        dataStore.edit { it[Keys.importVersion] = version }
    }

    /** When the inbox was last checked for new messages, and how many transactions that check added. */
    val syncStatus: Flow<SyncStatus> = dataStore.data.map { p -> SyncStatus(p[Keys.lastSyncAt], p[Keys.lastSyncAdded] ?: 0) }

    suspend fun recordSync(at: Long, added: Int) {
        dataStore.edit {
            it[Keys.lastSyncAt] = at
            it[Keys.lastSyncAdded] = added
        }
    }

    companion object {
        const val DEFAULT_CURRENCY = "BDT"
        const val DEFAULT_COUNTRY = "BD"
    }
}
