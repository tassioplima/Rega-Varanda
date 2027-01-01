package com.tassiolima.regavaranda.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Esquema tonal completo em verde, para que TODOS os componentes (FAB, chips, cards
// elevados...) sigam a identidade do app em vez de cair nos roxos padrão do Material.
// Terciária = azul da água: é a cor de tudo que pede ou registra rega.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB1F1AE),
    onPrimaryContainer = Color(0xFF002204),
    secondary = Color(0xFF52634F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5E8CF),
    onSecondaryContainer = Color(0xFF101F10),
    tertiary = Color(0xFF1B6387),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFE8F7),
    onTertiaryContainer = Color(0xFF06344B),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF1F6EA),
    onBackground = Color(0xFF181D17),
    surface = Color(0xFFF1F6EA),
    onSurface = Color(0xFF181D17),
    surfaceVariant = Color(0xFFDEE5D8),
    onSurfaceVariant = Color(0xFF424940),
    outline = Color(0xFF72796F),
    outlineVariant = Color(0xFFC6CDC0),
    inverseSurface = Color(0xFF2D322B),
    inverseOnSurface = Color(0xFFEEF2E8),
    inversePrimary = Color(0xFF96D494),
    surfaceTint = Color(0xFF2E7D32),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCFEF8),
    surfaceContainer = Color(0xFFE8EFE0),
    surfaceContainerHigh = Color(0xFFE2E9DA),
    surfaceContainerHighest = Color(0xFFDCE4D4)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF96D494),
    onPrimary = Color(0xFF00390A),
    primaryContainer = Color(0xFF155321),
    onPrimaryContainer = Color(0xFFB1F1AE),
    secondary = Color(0xFFB9CCB4),
    onSecondary = Color(0xFF243424),
    secondaryContainer = Color(0xFF3A4B39),
    onSecondaryContainer = Color(0xFFD5E8CF),
    tertiary = Color(0xFF93CCEE),
    onTertiary = Color(0xFF00344B),
    tertiaryContainer = Color(0xFF124A66),
    onTertiaryContainer = Color(0xFFCFE8F7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF10140F),
    onBackground = Color(0xFFE0E4DB),
    surface = Color(0xFF10140F),
    onSurface = Color(0xFFE0E4DB),
    surfaceVariant = Color(0xFF424940),
    onSurfaceVariant = Color(0xFFC2C9BD),
    outline = Color(0xFF8C9388),
    outlineVariant = Color(0xFF424940),
    inverseSurface = Color(0xFFE0E4DB),
    inverseOnSurface = Color(0xFF2D322B),
    inversePrimary = Color(0xFF2E7D32),
    surfaceTint = Color(0xFF96D494),
    surfaceContainerLowest = Color(0xFF0B0F0A),
    surfaceContainerLow = Color(0xFF1A201A),
    surfaceContainer = Color(0xFF1E241D),
    surfaceContainerHigh = Color(0xFF282F27),
    surfaceContainerHighest = Color(0xFF333A32)
)

@Composable
fun RegaVarandaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    // Esquema verde fixo, sem Material You dynamic color: a identidade visual do app
    // não deve variar conforme o papel de parede do usuário.
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, typography = RegaVarandaTypography, content = content)
}
