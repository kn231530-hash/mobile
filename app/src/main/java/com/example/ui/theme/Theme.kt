package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SemanticFinanceColors(
    val creditText: Color,
    val creditContainer: Color,
    val debtText: Color,
    val debtContainer: Color,
    val subtleBorder: Color,
    val elevatedCard: Color
)

val LocalFinanceColors = staticCompositionLocalOf {
    SemanticFinanceColors(
        creditText = EmeraldCredit,
        creditContainer = EmeraldCreditBg,
        debtText = RoseDebt,
        debtContainer = RoseDebtBg,
        subtleBorder = HairlineWarm,
        elevatedCard = PureCard
    )
}

private val LightColorScheme = lightColorScheme(
    primary = ForestTeal,
    onPrimary = Color.White,
    primaryContainer = ForestTealContainer,
    onPrimaryContainer = ForestTealOnContainer,
    secondary = Terracotta,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = TerracottaOnContainer,
    tertiary = AmberGold,
    onTertiary = Color.White,
    tertiaryContainer = AmberGoldContainer,
    onTertiaryContainer = AmberGoldOnContainer,
    background = WarmAlabaster,
    onBackground = CharcoalInk,
    surface = WarmAlabaster,
    onSurface = CharcoalInk,
    surfaceVariant = CrispLinen,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLow = PureCard,
    surfaceContainer = CrispLinen,
    surfaceContainerHigh = Color(0xFFECE6DA),
    outline = HairlineWarm,
    outlineVariant = Color(0xFFD6CFC0),
    error = RoseDebt,
    onError = Color.White,
    errorContainer = RoseDebtBg,
    onErrorContainer = Color(0xFF4C0519)
)

private val DarkColorScheme = darkColorScheme(
    primary = MintTeal,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = MintTealContainer,
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = PeachTerracotta,
    onSecondary = Color(0xFF431407),
    secondaryContainer = PeachTerracottaContainer,
    onSecondaryContainer = Color(0xFFFFEDD5),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = DarkCanvas,
    onBackground = SoftCreamInk,
    surface = DarkCanvas,
    onSurface = SoftCreamInk,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = SoftMutedInk,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = Color(0xFF283935),
    outline = DarkHairline,
    outlineVariant = Color(0xFF394E49),
    error = DarkRoseDebt,
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF881337),
    onErrorContainer = Color(0xFFFFE4E6)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SplitWayTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val financeColors = if (darkTheme) {
        SemanticFinanceColors(
            creditText = DarkEmeraldCredit,
            creditContainer = Color(0xFF113834),
            debtText = DarkRoseDebt,
            debtContainer = Color(0xFF3F1320),
            subtleBorder = DarkHairline,
            elevatedCard = DarkSurface
        )
    } else {
        SemanticFinanceColors(
            creditText = EmeraldCredit,
            creditContainer = EmeraldCreditBg,
            debtText = RoseDebt,
            debtContainer = RoseDebtBg,
            subtleBorder = HairlineWarm,
            elevatedCard = PureCard
        )
    }

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
