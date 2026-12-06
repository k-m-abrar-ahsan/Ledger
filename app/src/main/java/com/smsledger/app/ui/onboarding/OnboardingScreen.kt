package com.smsledger.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.smsledger.app.R

private const val PAGE_PRIVACY = 0
private const val PAGE_PERMISSIONS = 1
private const val PAGE_BANKS = 2

/** First run: privacy statement, then permissions, then bank selection. */
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(PAGE_PRIVACY) }
    val pickerVm: SenderPickerViewModel = hiltViewModel()
    val pickerState by pickerVm.state.collectAsStateWithLifecycle()

    BackHandler(enabled = page > PAGE_PRIVACY) { page-- }

    LaunchedEffect(page) { if (page == PAGE_BANKS) pickerVm.loadIfNeeded() }
    LaunchedEffect(pickerState.saved) { if (pickerState.saved) onFinished() }

    Scaffold(
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
            ) {
                if (page > PAGE_PRIVACY) TextButton(onClick = { page-- }) { Text(stringResource(R.string.action_back)) }
                Box(Modifier.weight(1f))
                if (page < PAGE_BANKS) {
                    Button(onClick = { page++ }) { Text(stringResource(R.string.action_continue)) }
                } else {
                    Button(onClick = pickerVm::save, enabled = !pickerState.loading && !pickerState.saving) {
                        Text(stringResource(R.string.action_finish))
                    }
                }
            }
        },
    ) { padding ->
        val pageModifier = Modifier.padding(padding).statusBarsPadding()
        when (page) {
            PAGE_PRIVACY -> PrivacyContent(pageModifier.verticalScroll(rememberScrollState()).padding(24.dp))
            PAGE_PERMISSIONS -> PermissionsContent(pageModifier.verticalScroll(rememberScrollState()).padding(24.dp))
            else -> SenderPickerContent(pickerState, pickerVm.asActions(), pageModifier)
        }
    }
}
