package com.smsledger.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.smsledger.app.data.repo.MonthPoint
import com.smsledger.app.domain.Money
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class Slice(val value: Long, val color: Color)

/** Ring chart. Slices are drawn clockwise from 12 o'clock with a small gap between them. */
@Composable
fun DonutChart(
    slices: List<Slice>,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    thickness: Dp = 18.dp,
    description: String = "",
    center: @Composable () -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = thickness.toPx()
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            val gap = if (slices.size > 1) 2f else 0f
            var start = -90f
            slices.filter { it.value > 0 }.forEach { s ->
                val sweep = 360f * s.value / total
                drawArc(s.color, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        center()
    }
}

private val monthShort = DateTimeFormatter.ofPattern("MMM")

/** Spending per month as bars; the selected month is highlighted and each bar is tappable. */
@Composable
fun TrendBars(
    points: List<MonthPoint>,
    isSelected: (YearMonth) -> Boolean,
    currency: String,
    onSelect: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 120.dp,
) {
    val max = points.maxOfOrNull { it.expenseMinor }?.coerceAtLeast(1) ?: 1
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        points.forEach { p ->
            val isSel = isSelected(p.month)
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(p.month) }
                    .semantics { contentDescription = "${p.month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))}: ${Money.formatCompact(p.expenseMinor, currency)}" }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (isSel) compactK(p.expenseMinor) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.height(chartHeight).width(22.dp), contentAlignment = Alignment.BottomCenter) {
                    val fraction = (p.expenseMinor.toFloat() / max).coerceIn(0.02f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (isSel) accent else muted),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    p.month.format(monthShort),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 12,345.00 taka -> "12.3k"; small amounts stay whole. */
fun compactK(minor: Long): String {
    val taka = minor / 100.0
    return when {
        taka >= 100_000 -> "%.1fL".format(taka / 100_000)
        taka >= 1_000 -> "%.1fk".format(taka / 1_000)
        else -> "%.0f".format(taka)
    }
}

/** Horizontal stacked bar for a few parts of a whole (e.g. essentials vs luxury). */
@Composable
fun SplitBar(parts: List<Slice>, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    val total = parts.sumOf { it.value }
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (total > 0) {
            parts.filter { it.value > 0 }.forEach { p ->
                Box(Modifier.weight(p.value.toFloat() / total).fillMaxHeight().background(p.color))
            }
        }
    }
}

/** Thin proportional bar under a category row. */
@Composable
fun ProportionBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}
