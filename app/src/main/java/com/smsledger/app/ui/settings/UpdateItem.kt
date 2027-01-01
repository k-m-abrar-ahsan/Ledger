package com.smsledger.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.R
import com.smsledger.app.data.update.AppRelease
import com.smsledger.app.data.update.UpdateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data class Ready(val apk: File) : UpdateState
    data object CheckFailed : UpdateState
    data class DownloadFailed(val release: AppRelease) : UpdateState
}

@HiltViewModel
class UpdateViewModel @Inject constructor(private val updates: UpdateRepository) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    fun check() {
        if (_state.value == UpdateState.Checking) return
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            _state.value = try {
                updates.check()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateState.CheckFailed
            }
        }
    }

    fun download(release: AppRelease) {
        if (_state.value is UpdateState.Downloading) return
        _state.value = UpdateState.Downloading(0)
        viewModelScope.launch {
            _state.value = try {
                UpdateState.Ready(updates.download(release) { _state.value = UpdateState.Downloading((it * 100).toInt()) })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                UpdateState.DownloadFailed(release)
            }
        }
    }
}

/** Settings row that checks GitHub for a new version, downloads it and opens Android's installer. */
@Composable
fun UpdateItem(vm: UpdateViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    UpdateRow(state, onCheck = vm::check, onDownload = vm::download, onInstall = { installApk(context, it) })
}

@Composable
fun UpdateRow(state: UpdateState, onCheck: () -> Unit, onDownload: (AppRelease) -> Unit, onInstall: (File) -> Unit) {
    val text = when (state) {
        UpdateState.Idle -> stringResource(R.string.update_idle)
        UpdateState.Checking -> stringResource(R.string.update_checking)
        UpdateState.UpToDate -> stringResource(R.string.update_none)
        is UpdateState.Available -> stringResource(R.string.update_available, state.release.version)
        is UpdateState.Downloading -> stringResource(R.string.update_downloading, state.percent)
        is UpdateState.Ready -> stringResource(R.string.update_ready)
        UpdateState.CheckFailed -> stringResource(R.string.update_check_failed)
        is UpdateState.DownloadFailed -> stringResource(R.string.update_download_failed)
    }
    val action: (() -> Unit)? = when (state) {
        UpdateState.Checking, is UpdateState.Downloading -> null
        is UpdateState.Available -> { { onDownload(state.release) } }
        is UpdateState.DownloadFailed -> { { onDownload(state.release) } }
        is UpdateState.Ready -> { { onInstall(state.apk) } }
        else -> onCheck
    }
    ListItem(
        headlineContent = { Text(stringResource(R.string.update_title)) },
        supportingContent = { Text(text) },
        leadingContent = { Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = if (action != null) Modifier.clickable(onClick = action) else Modifier,
    )
}

/** Hands the APK to Android's installer, which asks the user to confirm (and to allow this app as a source once). */
private fun installApk(context: Context, apk: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}
