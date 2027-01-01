package com.smsledger.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.update.AppRelease
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.TxnKind
import com.smsledger.app.ui.components.TransactionRowItem
import com.smsledger.app.ui.recent.RecentContent
import com.smsledger.app.ui.settings.UpdateRow
import com.smsledger.app.ui.settings.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class RecentScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun row(id: Long, merchant: String, safe: Boolean = false) = TransactionListRow(
        id = id, bankId = 1, type = TransactionType.EXPENSE, amountMinor = 10_000, currency = "BDT", timestamp = id * 1_000,
        merchantClean = merchant, merchantRaw = merchant, kind = TxnKind.CARD_PURCHASE, needsReview = false, isRefund = false,
        accountSuffix = null, notes = null, bankName = "EBL", bankColor = 0, categoryId = null, categoryName = null, categoryColor = null,
        isSafe = safe,
    )

    @Test fun `ticking marks one safe, tapping opens it, and mark all asks first`() {
        var rows by mutableStateOf(listOf(row(2, "SAMPLE CAFE"), row(1, "SAMPLE SHOP")))
        val opened = mutableListOf<Long>()
        val all = mutableListOf<Int>()
        compose.setContent {
            RecentContent(rows, onSafe = { r -> rows = rows - r }, onAllSafe = { all += it.size; rows = emptyList() }, onTransaction = { opened += it.id })
        }
        compose.onNodeWithText("Sample Shop").performClick()
        assertEquals(listOf(1L), opened)

        compose.onNodeWithContentDescription("Mark Sample Cafe as safe").performClick()
        compose.onNodeWithText("Sample Cafe").assertDoesNotExist()
        compose.onNodeWithText("Sample Shop").assertIsDisplayed()

        compose.onNodeWithText("Mark all safe").performClick()
        assertEquals(emptyList<Int>(), all)
        compose.onAllNodesWithText("Mark all safe").onLast().performClick()
        assertEquals(listOf(1), all)
        compose.onNodeWithText("Nothing to check.", substring = true).assertIsDisplayed()
    }

    @Test fun `safe transactions carry a note in bank lists`() {
        var current by mutableStateOf(row(1, "SAMPLE SHOP"))
        compose.setContent { TransactionRowItem(current, showBank = false) }
        compose.onNodeWithText("Safe").assertDoesNotExist()
        current = row(1, "SAMPLE SHOP", safe = true)
        compose.onNodeWithText("Safe").assertIsDisplayed()
    }

    @Test fun `update row goes from check to download to install`() {
        val release = AppRelease("9.9.9", "https://example.com", 1, null)
        val calls = mutableListOf<String>()
        var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        compose.setContent { UpdateRow(state, { calls += "check" }, { calls += "download ${it.version}" }, { calls += "install" }) }
        listOf(UpdateState.Idle, UpdateState.Available(release), UpdateState.Downloading(50), UpdateState.Ready(File("a.apk"))).forEach {
            state = it
            compose.onNodeWithText("App updates").performClick()
        }
        assertEquals(listOf("check", "download 9.9.9", "install"), calls)
    }
}
