package com.smsledger.app.data.sms

import android.util.Log
import com.smsledger.app.data.prefs.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs inbox checks one at a time and records when they happened.
 * User-initiated checks (pull-to-refresh, app open) call [requestSync] and start immediately in-process,
 * instead of waiting for WorkManager, which may defer them. Background triggers use the worker,
 * which calls [syncNow] so both paths share the same lock and status.
 */
@Singleton
class SyncRunner @Inject constructor(
    private val sync: SmsSync,
    private val settings: SettingsRepository,
) {
    private companion object {
        const val TAG = "LedgerSync"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Starts a check now unless one is already running; returns immediately. */
    fun requestSync(): Job = scope.launch { syncNow(skipIfRunning = true) }

    /** Runs a check and waits for it. With [skipIfRunning], a check already in progress counts as this one. */
    suspend fun syncNow(skipIfRunning: Boolean = false): IngestStats {
        if (skipIfRunning && lock.isLocked) return IngestStats()
        return lock.withLock {
            _running.value = true
            try {
                val startedAt = System.currentTimeMillis()
                sync.syncAll(startedAt).also {
                    settings.recordSync(startedAt, it.added)
                    Log.d(TAG, "inbox check: ${System.currentTimeMillis() - startedAt} ms, ${it.added} new")
                }
            } finally {
                _running.value = false
            }
        }
    }
}
