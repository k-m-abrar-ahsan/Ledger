package com.smsledger.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.smsledger.app.R
import com.smsledger.app.ui.components.AppLogo

/** The in-app statement of what is read, stored and sent off-device (spec section 11). */
@Composable
fun PrivacyContent(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        AppLogo(64.dp)
        Text(
            stringResource(R.string.privacy_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        PrivacyItem(Icons.Outlined.Sms, R.string.privacy_read_title, R.string.privacy_read_body)
        PrivacyItem(Icons.Outlined.Inventory2, R.string.privacy_store_title, R.string.privacy_store_body)
        PrivacyItem(Icons.Outlined.Upload, R.string.privacy_send_title, R.string.privacy_send_body)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.privacy_no_tracking), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PrivacyItem(icon: ImageVector, title: Int, body: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.padding(end = 8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
