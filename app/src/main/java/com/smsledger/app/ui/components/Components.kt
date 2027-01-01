package com.smsledger.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.LocalAtm
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smsledger.app.R
import com.smsledger.app.data.db.TransactionListRow
import com.smsledger.app.domain.Money
import com.smsledger.app.domain.TransactionSource
import com.smsledger.app.domain.TransactionType
import com.smsledger.app.parser.TxnKind
import com.smsledger.app.ui.theme.AmountStyle
import com.smsledger.app.ui.theme.incomeColor
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a")
private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM")

@Composable
fun AppLogo(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = modifier.size(size))
}

/** Screen title used by the tab screens (they draw their own header instead of a top bar). */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}

/** Big amount with smaller decimals, e.g. ৳12,340.50. */
@Composable
fun BigAmount(minor: Long, currency: String, color: Color, modifier: Modifier = Modifier) {
    // Whole amounts drop ".00"; paisa, when present, are drawn smaller. Never wraps.
    val full = Money.formatCompact(minor, currency)
    val dot = full.lastIndexOf('.')
    val text = buildAnnotatedString {
        if (dot < 0) {
            append(full)
        } else {
            append(full.substring(0, dot))
            withStyle(SpanStyle(fontSize = 22.sp)) { append(full.substring(dot)) }
        }
    }
    Text(text, style = MaterialTheme.typography.displaySmall, color = color, maxLines = 1, softWrap = false, modifier = modifier)
}

/** Gradient hero card with a label, a big figure and a row of small stats underneath. */
@Composable
fun HeroCard(
    label: String,
    amountMinor: Long,
    currency: String,
    brush: Brush,
    modifier: Modifier = Modifier,
    stats: List<Pair<String, String>> = emptyList(),
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(brush)
            .padding(24.dp),
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(6.dp))
            BigAmount(amountMinor, currency, Color.White)
            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    stats.forEach { (name, value) ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(name, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                            Text(value, style = AmountStyle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        action()
    }
}

@Composable
fun ColorDot(argb: Int, modifier: Modifier = Modifier, size: Dp = 16.dp) = ColorDot(Color(argb), modifier, size)

@Composable
fun ColorDot(color: Color, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Box(modifier.size(size).background(color, CircleShape))
}

/** Card for the content blocks between sections. */
@Composable
fun AppCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

fun dayLabel(epochMillis: Long, today: LocalDate = LocalDate.now(), todayLabel: String, yesterdayLabel: String): String {
    val day = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (day) {
        today -> todayLabel
        today.minusDays(1) -> yesterdayLabel
        else -> day.format(dayFormat)
    }
}

/** "SAMPLE CAFE DHAKA" -> "Sample Cafe Dhaka"; short all-letter words (EBL, MFS, QR) stay upper case. */
fun displayMerchant(raw: String?): String? = raw?.split(' ')?.filter { it.isNotBlank() }?.joinToString(" ") { word ->
    if (word.length <= 3 && word.all { it.isLetter() }) word.uppercase()
    else word.lowercase().split('-').joinToString("-") { p -> p.replaceFirstChar { it.titlecase() } }
}

private fun kindIcon(row: TransactionListRow): ImageVector = when {
    row.type == TransactionType.TRANSFER || row.needsReview -> Icons.Outlined.SwapHoriz
    row.source == TransactionSource.MANUAL -> Icons.Outlined.EditNote
    row.kind == TxnKind.CARD_PURCHASE -> Icons.Outlined.ShoppingBag
    row.kind == TxnKind.QR_PAYMENT -> Icons.Outlined.QrCode2
    row.kind == TxnKind.CASH_WITHDRAWAL -> Icons.Outlined.LocalAtm
    row.type == TransactionType.INCOME -> Icons.Outlined.ArrowDownward
    else -> Icons.Outlined.ArrowUpward
}

@Composable
fun kindLabel(kind: TxnKind?): String = stringResource(
    when (kind) {
        TxnKind.CARD_PURCHASE -> R.string.kind_card
        TxnKind.QR_PAYMENT -> R.string.kind_qr
        TxnKind.CASH_WITHDRAWAL -> R.string.kind_cash
        TxnKind.ACCOUNT_CREDIT -> R.string.kind_credit
        TxnKind.ACCOUNT_DEBIT -> R.string.kind_debit
        null -> R.string.kind_manual
    },
)

/** Display name for a transaction: the cleaned merchant, else the kind of transaction. */
@Composable
fun rowTitle(row: TransactionListRow): String = displayMerchant(row.merchantClean ?: row.merchantRaw) ?: kindLabel(row.kind)

/** Signed, coloured amount text: +income, −spending, plain for own-account transfers. */
@Composable
fun signedAmount(type: TransactionType, minor: Long, currency: String): Pair<String, Color> = when (type) {
    TransactionType.INCOME -> "+" + Money.formatCompact(minor, currency) to incomeColor()
    TransactionType.EXPENSE -> "−" + Money.formatCompact(minor, currency) to MaterialTheme.colorScheme.onSurface
    TransactionType.TRANSFER -> Money.formatCompact(minor, currency) to MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun TransactionRowItem(row: TransactionListRow, showBank: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val time = Instant.ofEpochMilli(row.timestamp).atZone(ZoneId.systemDefault()).format(timeFormat)
    val tint = Color(row.categoryColor ?: row.bankColor)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(kindIcon(row), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(rowTitle(row), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                add(row.categoryName ?: stringResource(R.string.dash_uncategorised))
                if (showBank) add(row.bankName)
                add(time)
            }.joinToString(" · ")
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            val (text, color) = signedAmount(row.type, row.amountMinor, row.currency)
            Text(text, style = AmountStyle, color = color)
            if (row.needsReview) {
                Text(stringResource(R.string.tx_transfer_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            if (row.isSafe) {
                Text(stringResource(R.string.safe_note), style = MaterialTheme.typography.labelSmall, color = incomeColor())
            }
        }
    }
}

/** Transactions grouped by day under small headers, inside one card per day. */
@Composable
fun DayGroupedTransactions(rows: List<TransactionListRow>, showBank: Boolean, onClick: ((TransactionListRow) -> Unit)? = null) {
    val todayLabel = stringResource(R.string.day_today)
    val yesterdayLabel = stringResource(R.string.day_yesterday)
    val groups = rows.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).toLocalDate() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { (_, dayRows) ->
            Text(
                dayLabel(dayRows.first().timestamp, todayLabel = todayLabel, yesterdayLabel = yesterdayLabel),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
            AppCard {
                Column { dayRows.forEach { row -> TransactionRowItem(row, showBank, onClick = onClick?.let { { it(row) } }) } }
            }
        }
    }
}

/** Space at the end of scrolling lists so the last item can scroll clear of the round Add button. */
val FabClearance = 64.dp
