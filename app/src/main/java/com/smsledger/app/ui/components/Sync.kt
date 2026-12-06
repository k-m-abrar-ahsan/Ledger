package com.smsledger.app.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.prefs.SyncStatus
import com.smsledger.app.data.sms.SyncRunner
import com.smsledger.app.worker.ImportScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val runner: SyncRunner,
    scheduler: ImportScheduler,
    settings: SettingsRepository,
) : ViewModel() {
    /** Spinner shows for in-app checks and for background worker checks. */
    val refreshing: StateFlow<Boolean> = combine(runner.running, scheduler.observeSyncing()) { a, b -> a || b }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val status: StateFlow<SyncStatus?> = settings.syncStatus.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refresh() {
        runner.requestSync()
    }
}

/** Pull down anywhere on a screen to check the inbox for new bank messages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(modifier: Modifier = Modifier, vm: SyncViewModel = hiltViewModel(), content: @Composable BoxScope.() -> Unit) {
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = vm::refresh, modifier = modifier, content = content)
}

/** "Updated 3 minutes ago · 2 new" with a refresh button. Re-renders every 30 s so the time stays current. */
@Composable
fun SyncStatusLine(modifier: Modifier = Modifier, vm: SyncViewModel = hiltViewModel()) {
    val status by vm.status.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    LaunchedEffect(status) { now = System.currentTimeMillis() }

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val text = when {
            refreshing -> stringResource(R.string.sync_checking)
            status?.lastSyncAt == null -> stringResource(R.string.sync_never)
            else -> {
                val at = status!!.lastSyncAt!!
                val ago = if (now - at < DateUtils.MINUTE_IN_MILLIS) {
                    stringResource(R.string.sync_just_now)
                } else {
                    DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
                }
                val added = status!!.lastAdded
                val base = stringResource(R.string.sync_updated, ago)
                if (added > 0) base + " · " + pluralStringResource(R.plurals.sync_new, added, added) else base
            }
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (refreshing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = vm::refresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.sync_refresh))
                }
            }
        }
    }
}
