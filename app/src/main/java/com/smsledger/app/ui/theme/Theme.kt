package com.smsledger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Brand palette: deep emerald with a taka-gold accent. Fixed so the app looks the same on every phone. */
object Brand {
    val Emerald900 = Color(0xFF053B2F)
    val Emerald800 = Color(0xFF065F46)
    val Emerald700 = Color(0xFF047857)
    val Emerald500 = Color(0xFF10B981)
    val Emerald300 = Color(0xFF6EE7B7)
    val Gold = Color(0xFFF6C445)
    val GoldDeep = Color(0xFFD99A1E)

    val heroGradient = Brush.linearGradient(listOf(Emerald900, Emerald700, Color(0xFF0E9F75)))

    /** A bank-tinted hero: deep base blended toward the bank's colour. */
    fun bankGradient(bank: Color) = Brush.linearGradient(listOf(Color(0xFF101614), bank.copy(alpha = 0.85f)))
}

private val LightColors = lightColorScheme(
    primary = Brand.Emerald700,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF022C22),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = Brand.GoldDeep,
    background = Color(0xFFF5F7F6),
    onBackground = Color(0xFF0F1A16),
    surface = Color(0xFFF5F7F6),
    onSurface = Color(0xFF0F1A16),
    surfaceVariant = Color(0xFFE7ECEA),
    onSurfaceVariant = Color(0xFF55625D),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEFF3F1),
    surfaceContainerHighest = Color(0xFFE7ECEA),
    outline = Color(0xFFC5CFCB),
    outlineVariant = Color(0xFFE1E7E4),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Brand.Emerald300,
    onPrimary = Color(0xFF022C22),
    primaryContainer = Brand.Emerald800,
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFB6C2BE),
    onSecondary = Color(0xFF1B2421),
    secondaryContainer = Color(0xFF26312D),
    onSecondaryContainer = Color(0xFFE2E8E5),
    tertiary = Brand.Gold,
    background = Color(0xFF0A0F0D),
    onBackground = Color(0xFFE6ECE9),
    surface = Color(0xFF0A0F0D),
    onSurface = Color(0xFFE6ECE9),
    surfaceVariant = Color(0xFF1C2522),
    onSurfaceVariant = Color(0xFF9BA8A3),
    surfaceContainerLowest = Color(0xFF070B0A),
    surfaceContainerLow = Color(0xFF121916),
    surfaceContainer = Color(0xFF141C19),
    surfaceContainerHigh = Color(0xFF1A2320),
    surfaceContainerHighest = Color(0xFF222C29),
    outline = Color(0xFF3A4743),
    outlineVariant = Color(0xFF26302D),
    error = Color(0xFFF2B8B5),
)

private val base = Typography()

/** Tabular figures keep amounts aligned in lists. */
private const val TNUM = "tnum"

val AppTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, fontSize = 38.sp, letterSpacing = (-0.5).sp, fontFeatureSettings = TNUM),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge,
    bodyMedium = base.bodyMedium,
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Medium),
)

/** Amount style for list rows. */
val AmountStyle = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, fontFeatureSettings = TNUM)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

/** Colours offered for banks. Stored as ARGB ints. */
val BankPalette: List<Int> = listOf(
    0xFFF59E0B, 0xFF3B82F6, 0xFFEC4899, 0xFF10B981,
    0xFF8B5CF6, 0xFF06B6D4, 0xFFEF4444, 0xFF64748B,
).map { it.toInt() }

@Composable
fun SmsLedgerTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

@Composable
fun incomeColor(): Color = if (isSystemInDarkTheme()) Color(0xFF6EE7B7) else Color(0xFF047857)

@Composable
fun expenseColor(): Color = if (isSystemInDarkTheme()) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
