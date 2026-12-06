package com.smsledger.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.smsledger.app.data.prefs.SettingsRepository
import com.smsledger.app.data.repo.BankRepository
import com.smsledger.app.data.repo.SenderSelection
import com.smsledger.app.data.sms.SenderGrouping
import com.smsledger.app.data.sms.SmsInboxScanner
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.SenderSummary
import com.smsledger.app.ui.theme.BankPalette
import com.smsledger.app.worker.ImportScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SenderRow(
    val senderId: String,
    /** Null when the sender has no messages in the inbox (manual bank, or messages deleted). */
    val messageCount: Int?,
    val sampleLine: String?,
    val checked: Boolean,
    val displayName: String,
    val colorArgb: Int,
    val bankId: Long?,
    val wasTracked: Boolean,
) {
    val isManual: Boolean get() = senderId.startsWith(BankRepository.MANUAL_PREFIX)
    val isPersonalNumber: Boolean get() = SenderGrouping.isLikelyPersonalNumber(senderId)
}

data class PickerUiState(
    val loading: Boolean = true,
    val hasSmsPermission: Boolean = false,
    val rows: List<SenderRow> = emptyList(),
    val showPhoneNumbers: Boolean = false,
    val backfill: BackfillRange = BackfillRange.ALL,
    /** Previously tracked banks the user unticked; non-empty shows the keep/delete dialog. */
    val pendingUntrack: List<SenderRow> = emptyList(),
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    val visibleRows: List<SenderRow>
        get() = if (showPhoneNumbers) rows else rows.filter { !it.isPersonalNumber || it.checked || it.wasTracked }
    val selectedCount: Int get() = rows.count { it.checked }
}

@HiltViewModel
class SenderPickerViewModel @Inject constructor(
    private val scanner: SmsInboxScanner,
    private val banks: BankRepository,
    private val settings: SettingsRepository,
    private val importScheduler: ImportScheduler,
) : ViewModel() {
    private val _state = MutableStateFlow(PickerUiState())
    val state: StateFlow<PickerUiState> = _state.asStateFlow()

    private var loadedWithPermission: Boolean? = null

    /** Loads (or reloads, if SMS permission changed since the last load) the sender list. */
    fun loadIfNeeded() {
        val permission = scanner.hasReadPermission()
        if (loadedWithPermission == permission) return
        loadedWithPermission = permission
        viewModelScope.launch {
            _state.update { it.copy(loading = true, hasSmsPermission = permission) }
            val backfill = settings.settings.first().defaultBackfill
            val rows = buildRows(scanner.scanSenders(), banks.getAll())
            _state.update { it.copy(loading = false, rows = rows, backfill = backfill) }
        }
    }

    fun toggle(senderId: String) = updateRow(senderId) { it.copy(checked = !it.checked) }

    fun rename(senderId: String, name: String) = updateRow(senderId) { it.copy(displayName = name) }

    fun setColor(senderId: String, argb: Int) = updateRow(senderId) { it.copy(colorArgb = argb) }

    fun setShowPhoneNumbers(show: Boolean) = _state.update { it.copy(showPhoneNumbers = show) }

    fun setBackfill(range: BackfillRange) = _state.update { it.copy(backfill = range) }

    fun addManual(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val id = BankRepository.MANUAL_PREFIX + clean
        _state.update { s ->
            if (s.rows.any { it.senderId == id }) {
                s.copy(rows = s.rows.map { if (it.senderId == id) it.copy(checked = true) else it })
            } else {
                val color = BankPalette[s.rows.size % BankPalette.size]
                s.copy(rows = listOf(SenderRow(id, null, null, true, clean, color, null, false)) + s.rows)
            }
        }
    }

    fun save() {
        val toUntrack = _state.value.rows.filter { it.wasTracked && !it.checked }
        if (toUntrack.isNotEmpty()) {
            _state.update { it.copy(pendingUntrack = toUntrack) }
        } else {
            commit(deleteUntrackedData = false)
        }
    }

    fun confirmUntrack(deleteData: Boolean) = commit(deleteData)

    fun dismissUntrack() = _state.update { it.copy(pendingUntrack = emptyList()) }

    private fun commit(deleteUntrackedData: Boolean) {
        val s = _state.value
        _state.update { it.copy(saving = true, pendingUntrack = emptyList()) }
        viewModelScope.launch {
            val newlyTracked = banks.track(
                s.rows.filter { it.checked }.map { SenderSelection(it.senderId, it.displayName, it.colorArgb) },
                s.backfill,
            )
            s.rows.filter { it.wasTracked && !it.checked }.forEach { row ->
                row.bankId?.let { banks.untrack(it, deleteUntrackedData) }
            }
            settings.setDefaultBackfill(s.backfill)
            newlyTracked.forEach { importScheduler.enqueueBackfill(it) }
            _state.update { it.copy(saving = false, saved = true) }
        }
    }

    private fun updateRow(senderId: String, transform: (SenderRow) -> SenderRow) =
        _state.update { s -> s.copy(rows = s.rows.map { if (it.senderId == senderId) transform(it) else it }) }

    companion object {
        /** Merges inbox senders with known banks. Tracked banks come first, then by message count. */
        fun buildRows(senders: List<SenderSummary>, known: List<Bank>): List<SenderRow> {
            val bySender = known.associateBy { it.senderId.uppercase() }
            val fromInbox = senders.map { s ->
                val bank = bySender[s.address.uppercase()]
                SenderRow(
                    senderId = bank?.senderId ?: s.address,
                    messageCount = s.messageCount,
                    sampleLine = s.sampleLine,
                    checked = bank?.isTracked == true,
                    displayName = bank?.displayName ?: s.address,
                    colorArgb = bank?.colorArgb ?: 0,
                    bankId = bank?.id,
                    wasTracked = bank?.isTracked == true,
                )
            }
            val inboxIds = senders.map { it.address.uppercase() }.toSet()
            val knownOnly = known.filter { it.senderId.uppercase() !in inboxIds }.map { b ->
                SenderRow(b.senderId, null, null, b.isTracked, b.displayName, b.colorArgb, b.id, b.isTracked)
            }
            val merged = (knownOnly + fromInbox).sortedByDescending { it.wasTracked }
            var paletteIndex = known.size
            return merged.map { row ->
                if (row.bankId != null) row else row.copy(colorArgb = BankPalette[paletteIndex++ % BankPalette.size])
            }
        }
    }
}
