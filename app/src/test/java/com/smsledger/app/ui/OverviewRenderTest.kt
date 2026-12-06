package com.smsledger.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import com.smsledger.app.data.db.CategorySpendRow
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.data.repo.MonthPoint
import com.smsledger.app.domain.BackfillRange
import com.smsledger.app.domain.Bank
import com.smsledger.app.domain.MonthTotals
import com.smsledger.app.domain.Period
import com.smsledger.app.domain.SpendGroup
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.TxnKind
import com.smsledger.app.ui.home.BankMonth
import com.smsledger.app.ui.home.OverviewContent
import com.smsledger.app.ui.home.OverviewUiState
import com.smsledger.app.ui.theme.SmsLedgerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Renders the dashboard with sample data. Checks key content and, when the
 * `render.out` system property is set, writes a PNG for visual review.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h2400dp-xxhdpi")
class OverviewRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val month = YearMonth.of(2026, 11)

    private fun row(id: Long, merchant: String, amount: Long, type: TransactionType, kind: TxnKind, category: String?, color: Int?, day: Int, review: Boolean = false) =
        TransactionListRow(
            id = id, bankId = 1, type = type, amountMinor = amount, currency = "BDT",
            timestamp = LocalDateTime.of(2026, 11, day, 19, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            merchantClean = merchant, merchantRaw = merchant, kind = kind, needsReview = review, isRefund = false,
            accountSuffix = "4567", notes = null, bankName = "EBL", bankColor = 0xFFF59E0B.toInt(),
            categoryId = color?.toLong(), categoryName = category, categoryColor = color,
        )

    private val state = OverviewUiState(
        loading = false,
        period = Period.Month(month),
        overall = MonthTotals(incomeMinor = 1_500_000, expenseMinor = 1_099_300, transferMinor = 0),
        banks = listOf(
            BankMonth(Bank(1, "EBL", "EBL", 0xFFF59E0B.toInt(), true, BackfillRange.ALL), MonthTotals(1_500_000, 1_099_300, 0)),
            BankMonth(Bank(2, "TallyPay", "TallyPay", 0xFFEF4444.toInt(), true, BackfillRange.ALL), MonthTotals(5_100, 0, 0)),
        ),
        categories = listOf(
            CategorySpendRow(1, "Food & Dining", 0xFFE57373.toInt(), true, false, 420_000, 9),
            CategorySpendRow(2, "Shopping", 0xFFBA68C8.toInt(), false, false, 340_000, 3),
            CategorySpendRow(3, "Transfers", 0xFF78909C.toInt(), false, false, 180_000, 4),
            CategorySpendRow(4, "Health", 0xFF4DB6AC.toInt(), false, false, 60_000, 2),
            CategorySpendRow(5, "Savings & Investments", 0xFF3B82F6.toInt(), false, true, 500_000, 1),
            CategorySpendRow(null, null, null, null, null, 99_300, 2),
        ),
        trend = (0..5).map { i -> MonthPoint(month.minusMonths((5 - i).toLong()), 0, listOf(0L, 0L, 0L, 0L, 1_250_000L, 1_099_300L)[i]) },
        recent = listOf(
            row(1, "MANHA FOODS", 24_000, TransactionType.EXPENSE, TxnKind.CARD_PURCHASE, "Food & Dining", 0xFFE57373.toInt(), 17),
            row(2, "SHIMA PHARMACY", 14_000, TransactionType.EXPENSE, TxnKind.CARD_PURCHASE, "Health", 0xFF4DB6AC.toInt(), 17),
            row(3, "EBL ACCOUNT TRANSFER", 100_000, TransactionType.INCOME, TxnKind.ACCOUNT_CREDIT, "Transfers", 0xFF78909C.toInt(), 16, review = true),
        ),
        reviewCount = 5,
    )

    @Test fun `custom range shows its dates and range hero label`() {
        val range = state.copy(period = Period.Range(java.time.LocalDate.of(2026, 9, 1), java.time.LocalDate.of(2026, 11, 19)))
        compose.setContent {
            SmsLedgerTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    OverviewContent(range, PaddingValues(), {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.onNodeWithText("1 Sep – 19 Nov 2026").assertExists()
        compose.onNodeWithText("Spent · 1 Sep – 19 Nov 2026").assertExists()
        System.getProperty("render.out")?.let { save(it.replace(".png", "-range.png")) }
    }

    @Test fun `dashboard renders categories, split, trend and activity`() {
        compose.setContent {
            SmsLedgerTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier) {
                    OverviewContent(state, PaddingValues(), {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.onNodeWithText("Where your money went").assertExists()
        compose.onNodeWithText("Food & Dining").assertExists()
        compose.onAllNodesWithText("Uncategorised").onFirst().assertExists()
        compose.onNodeWithText("5 items need your review").assertExists()

        System.getProperty("render.out")?.let { save(it) }
    }

    @Test fun `spend groups expand into their categories and can be moved`() {
        val moved = mutableListOf<Pair<Long, SpendGroup>>()
        compose.setContent {
            SmsLedgerTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    OverviewContent(state, PaddingValues(), {}, {}, {}, {}, {}, {}, onSetGroup = { id, g -> moved += id to g })
                }
            }
        }
        compose.onNodeWithContentDescription("Show breakdown").assertExists()
        compose.onNodeWithText("Essentials, luxury and savings").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Hide breakdown").assertExists()
        // Each category now appears twice: in the main list and in its group breakdown.
        compose.onAllNodesWithText("Food & Dining").assertCountEquals(2)
        compose.onAllNodesWithText("Shopping").assertCountEquals(2)
        compose.onNodeWithContentDescription("Move Food & Dining to another group").performClick()
        compose.onNodeWithText("Move to Savings & investments").performClick()
        compose.onNodeWithContentDescription("Move Shopping to another group").performClick()
        compose.onNodeWithText("Move to Luxury").performClick()
        org.junit.Assert.assertEquals(listOf(1L to SpendGroup.SAVINGS, 2L to SpendGroup.LUXURY), moved)
        compose.onNodeWithText("Edit categories").assertExists()
        System.getProperty("render.out")?.let { save(it.replace(".png", "-luxury.png")) }
    }

    private fun save(out: String) {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        File(out).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
