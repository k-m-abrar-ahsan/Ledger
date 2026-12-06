package com.smsledger.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.SenderSummary
import com.smsledger.app.ui.onboarding.PickerActions
import com.smsledger.app.ui.onboarding.PickerUiState
import com.smsledger.app.ui.onboarding.SenderPickerContent
import com.smsledger.app.ui.onboarding.SenderPickerViewModel
import com.smsledger.app.ui.theme.BankPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class SenderPickerTest {
    @get:Rule val compose = createComposeRule()

    private val senders = listOf(
        SenderSummary("BANK A", 40, "Sample line from bank A", 300),
        SenderSummary("+8801712345678", 12, "personal message", 200),
        SenderSummary("WALLET", 5, "Sample line from wallet", 100),
    )

    @Test fun `buildRows merges inbox senders with known banks, tracked first`() {
        val known = listOf(
            Bank(7, "WALLET", "My wallet", 123, isTracked = true, backfillRange = BackfillRange.ALL),
            Bank(8, "manual:Cash card", "Cash card", 456, isTracked = false, backfillRange = BackfillRange.ALL),
        )
        val rows = SenderPickerViewModel.buildRows(senders, known)

        assertEquals("WALLET", rows.first().senderId)
        val wallet = rows.first()
        assertTrue(wallet.checked && wallet.wasTracked)
        assertEquals("My wallet", wallet.displayName)
        assertEquals(123, wallet.colorArgb)

        val manual = rows.first { it.senderId == "manual:Cash card" }
        assertTrue(manual.isManual)
        assertNull(manual.messageCount)
        assertFalse(manual.checked)

        val bankA = rows.first { it.senderId == "BANK A" }
        assertFalse(bankA.checked)
        assertTrue(bankA.colorArgb in BankPalette)
        assertTrue(rows.first { it.senderId.startsWith("+880") }.isPersonalNumber)
    }

    @Test fun `phone numbers are hidden until the switch is on, and ticking a row reveals the name field`() {
        var state by mutableStateOf(
            PickerUiState(loading = false, hasSmsPermission = true, rows = SenderPickerViewModel.buildRows(senders, emptyList())),
        )
        val actions = object : PickerActions {
            override fun toggle(senderId: String) {
                state = state.copy(rows = state.rows.map { if (it.senderId == senderId) it.copy(checked = !it.checked) else it })
            }
            override fun rename(senderId: String, name: String) {}
            override fun setColor(senderId: String, argb: Int) {}
            override fun setShowPhoneNumbers(show: Boolean) { state = state.copy(showPhoneNumbers = show) }
            override fun setBackfill(range: BackfillRange) {}
            override fun addManual(name: String) {}
        }
        compose.setContent { SenderPickerContent(state, actions) }

        compose.onNodeWithText("BANK A").assertExists()
        compose.onNodeWithText("40 messages").assertExists()
        compose.onNodeWithText("+8801712345678").assertDoesNotExist()

        compose.onNodeWithText("Show phone numbers").assertExists()
        actions.setShowPhoneNumbers(true)
        compose.waitForIdle()
        compose.onNodeWithText("+8801712345678").assertExists()

        compose.onNodeWithText("Display name").assertDoesNotExist()
        compose.onNodeWithText("BANK A").performClick()
        compose.waitForIdle()
        assertTrue(state.rows.first { it.senderId == "BANK A" }.checked)
        compose.onNodeWithText("Display name").assertExists()
        compose.onNodeWithText("1 selected").assertExists()
    }
}
