package com.smsledger.app.di

import com.smsledger.app.data.sms.InboxSource
import com.smsledger.app.data.sms.SmsInboxScanner
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds
    abstract fun inboxSource(scanner: SmsInboxScanner): InboxSource
}
