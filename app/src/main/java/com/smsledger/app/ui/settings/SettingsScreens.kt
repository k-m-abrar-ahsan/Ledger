package com.smsledger.app.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.smsledger.app.BuildConfig
import com.smsledger.app.R
import com.smsledger.app.data.prefs.AppSettings
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.ui.components.AppCard
import com.smsledger.app.ui.components.AppLogo
import com.smsledger.app.ui.components.ScreenHeader
import com.smsledger.app.ui.onboarding.PrivacyContent
import com.smsledger.app.ui.onboarding.SenderPickerContent
import com.smsledger.app.ui.onboarding.SenderPickerViewModel
import com.smsledger.app.ui.onboarding.UntrackDialog
import com.smsledger.app.ui.onboarding.asActions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings?> = settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    onTrackedBanks: () -> Unit,
    onPrivacy: () -> Unit,
    onReview: () -> Unit,
    onCategories: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().padding(contentPadding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenHeader(stringResource(R.string.nav_settings))
        SettingsGroup(stringResource(R.string.settings_section_data)) {
            SettingsItem(Icons.Outlined.AccountBalance, R.string.settings_tracked_banks, stringResource(R.string.settings_tracked_banks_sub), onTrackedBanks)
            SettingsItem(Icons.Outlined.Category, R.string.settings_categories, stringResource(R.string.settings_categories_sub), onCategories)
            SettingsItem(Icons.Outlined.ErrorOutline, R.string.review_title, null, onReview)
            BackgroundReadingItem()
            settings?.let { s -> SettingsItem(Icons.Outlined.Language, R.string.settings_region, "${s.currency} · ${s.countryCode}", null) }
        }
        SettingsGroup(stringResource(R.string.settings_section_about)) {
            SettingsItem(Icons.Outlined.PrivacyTip, R.string.settings_privacy, stringResource(R.string.settings_privacy_sub), onPrivacy)
            UpdateItem()
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
                leadingContent = { AppLogo(24.dp) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        }
    }
}

/** Shows whether Android battery optimisation may delay background SMS checks, and asks to exempt the app. */
@SuppressLint("BatteryLife")
@Composable
private fun BackgroundReadingItem() {
    val context = LocalContext.current
    val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    // Re-check when coming back from the system dialog.
    LifecycleResumeEffect(Unit) {
        exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    SettingsItem(
        Icons.Outlined.BatteryChargingFull,
        R.string.settings_background,
        stringResource(if (exempt) R.string.settings_background_on else R.string.settings_background_off),
        if (exempt) null else {
            {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri())
                runCatching { context.startActivity(intent) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }
        },
    )
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp))
        AppCard(Modifier.fillMaxWidth()) { Column { content() } }
    }
}

@Composable
private fun SettingsItem(icon: ImageVector, title: Int, subtitle: String?, onClick: (() -> Unit)?) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
    )
}

/** Settings > Tracked banks: the same sender picker as onboarding, with keep/delete on untick. */
@Composable
fun TrackedBanksScreen(contentPadding: PaddingValues, onDone: () -> Unit, vm: SenderPickerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadIfNeeded() }
    LaunchedEffect(state.saved) { if (state.saved) onDone() }

    Column(Modifier.fillMaxSize().padding(contentPadding)) {
        SenderPickerContent(state, vm.asActions(), Modifier.weight(1f))
        Button(
            onClick = vm::save,
            enabled = !state.loading && !state.saving,
            modifier = Modifier.align(Alignment.End).padding(16.dp),
        ) { Text(stringResource(R.string.action_save)) }
    }
    if (state.pendingUntrack.isNotEmpty()) {
        UntrackDialog(
            rows = state.pendingUntrack,
            onKeep = { vm.confirmUntrack(deleteData = false) },
            onDelete = { vm.confirmUntrack(deleteData = true) },
            onDismiss = vm::dismissUntrack,
        )
    }
}

@Composable
fun PrivacyScreen(contentPadding: PaddingValues) {
    PrivacyContent(Modifier.padding(contentPadding).verticalScroll(rememberScrollState()).padding(24.dp))
}
