package com.tassiolima.regavaranda.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.tassiolima.regavaranda.R

private val Display = FontFamily(
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
    Font(R.font.bricolage_bold, FontWeight.Bold)
)

private val Body = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal),
    Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold),
    Font(R.font.figtree_bold, FontWeight.Bold)
)

private fun TextStyle.display(weight: FontWeight) = copy(fontFamily = Display, fontWeight = weight)
private fun TextStyle.body(weight: FontWeight? = fontWeight) = copy(fontFamily = Body, fontWeight = weight)

val RegaVarandaTypography = Typography().run {
    copy(
        displayLarge = displayLarge.display(FontWeight.Bold),
        displayMedium = displayMedium.display(FontWeight.Bold),
        displaySmall = displaySmall.display(FontWeight.Bold),
        headlineLarge = headlineLarge.display(FontWeight.Bold),
        headlineMedium = headlineMedium.display(FontWeight.Bold),
        headlineSmall = headlineSmall.display(FontWeight.Bold),
        titleLarge = titleLarge.display(FontWeight.SemiBold),
        titleMedium = titleMedium.body(FontWeight.SemiBold),
        titleSmall = titleSmall.body(FontWeight.SemiBold),
        bodyLarge = bodyLarge.body(),
        bodyMedium = bodyMedium.body(),
        bodySmall = bodySmall.body(),
        labelLarge = labelLarge.body(FontWeight.SemiBold),
        labelMedium = labelMedium.body(),
        labelSmall = labelSmall.body()
    )
}
