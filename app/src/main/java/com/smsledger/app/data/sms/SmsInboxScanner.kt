package com.smsledger.app.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.smsledger.app.domain.SenderSummary
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the SMS inbox to list distinct senders for bank selection.
 * Nothing read here is stored; bodies are only used for an on-screen sample line.
 */
/** Read access to the SMS inbox for one sender. The inbox is the single source of truth for imports. */
interface InboxSource {
    fun hasReadPermission(): Boolean

    /** Streams messages from [sender] received at or after [sinceMillis], oldest first, in chunks. */
    suspend fun readFrom(sender: String, sinceMillis: Long, chunkSize: Int = 500, onChunk: suspend (List<RawSms>) -> Unit)
}

@Singleton
class SmsInboxScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) : InboxSource {
    override fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    suspend fun scanSenders(): List<SenderSummary> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) return@withContext emptyList()
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
        ) ?: return@withContext emptyList()

        cursor.use { c ->
            val iAddress = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val rows = generateSequence {
                if (c.moveToNext()) InboxRow(c.getString(iAddress), c.getString(iBody), c.getLong(iDate)) else null
            }
            SenderGrouping.group(rows)
        }
    }

    fun countFrom(sender: String, sinceMillis: Long): Int {
        if (!hasReadPermission()) return 0
        return context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID),
            "UPPER(${Telephony.Sms.ADDRESS}) = UPPER(?) AND ${Telephony.Sms.DATE} >= ?",
            arrayOf(sender, sinceMillis.toString()),
            null,
        )?.use { it.count } ?: 0
    }

    /**
     * Streams messages from one sender, oldest first, in chunks, so large inboxes never sit in memory at once.
     * Only the tracked sender's messages are read.
     */
    override suspend fun readFrom(sender: String, sinceMillis: Long, chunkSize: Int, onChunk: suspend (List<RawSms>) -> Unit) {
        if (!hasReadPermission()) return
        val cursor = context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "UPPER(${Telephony.Sms.ADDRESS}) = UPPER(?) AND ${Telephony.Sms.DATE} >= ?",
            arrayOf(sender, sinceMillis.toString()),
            "${Telephony.Sms.DATE} ASC",
        ) ?: return
        cursor.use { c ->
            val iAddress = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val chunk = ArrayList<RawSms>(chunkSize)
            while (c.moveToNext()) {
                chunk += RawSms(c.getString(iAddress).orEmpty(), c.getString(iBody).orEmpty(), c.getLong(iDate))
                if (chunk.size == chunkSize) {
                    onChunk(chunk.toList())
                    chunk.clear()
                }
            }
            if (chunk.isNotEmpty()) onChunk(chunk.toList())
        }
    }
}

/** A message as read from the inbox or a broadcast. Lives in memory only. */
data class RawSms(val sender: String, val body: String, val timestamp: Long)
