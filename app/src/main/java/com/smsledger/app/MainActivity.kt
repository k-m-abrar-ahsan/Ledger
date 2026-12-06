package com.smsledger.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.smsledger.app.ui.nav.AppRoot
import com.smsledger.app.ui.theme.SmsLedgerTheme
import com.smsledger.app.data.sms.SyncRunner
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var syncRunner: SyncRunner

    override fun onStart() {
        super.onStart()
        // Every time the app comes to the front, check the inbox for anything new, straight away.
        syncRunner.requestSync()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SmsLedgerTheme { AppRoot() } }
    }
}
