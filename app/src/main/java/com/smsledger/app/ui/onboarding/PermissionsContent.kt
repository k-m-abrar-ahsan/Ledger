package com.smsledger.app.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.smsledger.app.R

private val smsPermissions = arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)

fun Context.hasPermission(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Explains each permission before asking for it. Every permission is optional. */
@Composable
fun PermissionsContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var smsGranted by remember { mutableStateOf(smsPermissions.all { context.hasPermission(it) }) }
    var smsAsked by remember { mutableStateOf(false) }
    var notifGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 || context.hasPermission(Manifest.permission.POST_NOTIFICATIONS))
    }
    var notifAsked by remember { mutableStateOf(false) }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        smsAsked = true
        smsGranted = result.values.all { it }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifAsked = true
        notifGranted = granted
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.perm_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.perm_intro), style = MaterialTheme.typography.bodyMedium)
        PermissionCard(
            title = stringResource(R.string.perm_sms_title),
            body = stringResource(R.string.perm_sms_body),
            granted = smsGranted,
            showDenied = smsAsked && !smsGranted,
            onRequest = { smsLauncher.launch(smsPermissions) },
        )
        if (Build.VERSION.SDK_INT >= 33) {
            PermissionCard(
                title = stringResource(R.string.perm_notif_title),
                body = stringResource(R.string.perm_notif_body),
                granted = notifGranted,
                showDenied = notifAsked && !notifGranted,
                onRequest = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            )
        }
        PermissionCard(
            title = stringResource(R.string.perm_internet_title),
            body = stringResource(R.string.perm_internet_body),
            granted = true,
            showDenied = false,
            onRequest = null,
        )
    }
}

@Composable
private fun PermissionCard(title: String, body: String, granted: Boolean, showDenied: Boolean, onRequest: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.perm_allowed), style = MaterialTheme.typography.labelLarge)
                }
            } else if (onRequest != null) {
                if (showDenied) {
                    Text(stringResource(R.string.perm_denied_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                FilledTonalButton(onClick = onRequest) { Text(stringResource(R.string.perm_allow)) }
            }
        }
    }
}
