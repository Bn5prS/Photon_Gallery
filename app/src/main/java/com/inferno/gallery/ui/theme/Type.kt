@file:OptIn(ExperimentalTextApi::class)

package com.inferno.gallery.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.inferno.gallery.R

/**
 * Creates a single-weight Google Sans Flex [FontFamily] tailored with exact variable axes:
 * @param weight Weight axis 'wght' (1..1000)
 * @param width Width axis 'wdth' (25..151, 100 = normal)
 * @param opticalSize Optical size axis 'opsz' (6..144)
 * @param roundness Roundness axis 'ROND' (0..100, 0 = crisp Google Sans geometric terminals)
 * @param grade Grade axis 'GRAD' (0..100, 0 = crisp default)
 * @param slant Slant axis 'slnt' (-10..0)
 */
fun googleSansFlex(
    weight: Int = 400,
    width: Float = 100f,
    opticalSize: Float = 14f,
    roundness: Float = 0f,
    grade: Float = 0f,
    slant: Float = 0f
): FontFamily {
    return FontFamily(
        Font(
            resId = R.font.google_sans_flex,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.width(width),
                FontVariation.Setting("opsz", opticalSize),
                FontVariation.Setting("ROND", roundness),
                FontVariation.Setting("GRAD", grade),
                FontVariation.slant(slant)
            )
        )
    )
}

/**
 * Multi-weight Google Sans Flex [FontFamily] tuned for optical size and theme luminance.
 *
 * Light text on dark/OLED surfaces exhibits optical halation (glow), so dark mode trims `wght`
 * slightly (-25) with `GRAD = 0` and `ROND = 0` to keep strokes slender, sharp, and refined
 * while ensuring explicit `FontWeight` overrides (Normal / Medium / SemiBold / Bold) resolve
 * to true variable-axis weights instead of synthetic faux-bold.
 */
private fun googleSansFlexFamily(
    opticalSize: Float,
    isDark: Boolean,
    roundness: Float = 0f
): FontFamily {
    val darkOffset = if (isDark) -25 else 0
    fun axisFont(targetWeight: FontWeight, baseWght: Int): Font {
        val effectiveWght = (baseWght + darkOffset).coerceIn(250, 900)
        return Font(
            resId = R.font.google_sans_flex,
            weight = targetWeight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(effectiveWght),
                FontVariation.width(100f),
                FontVariation.Setting("opsz", opticalSize),
                FontVariation.Setting("ROND", roundness),
                FontVariation.Setting("GRAD", 0f),
                FontVariation.slant(0f)
            )
        )
    }
    return FontFamily(
        axisFont(FontWeight.Light, 300),
        axisFont(FontWeight.Normal, 400),
        axisFont(FontWeight.Medium, 500),
        axisFont(FontWeight.SemiBold, 600),
        axisFont(FontWeight.Bold, 680)
    )
}

@Composable
fun mainScreenTitleStyle(): TextStyle {
    val base = MaterialTheme.typography.headlineMedium
    return remember(base) {
        base.copy(
            fontSize = (base.fontSize.value * 1.18f).sp,
            lineHeight = (base.lineHeight.value * 1.18f).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.25).sp
        )
    }
}

/**
 * Headline style configured with crisp Google Sans Flex SemiBold/Bold (650) at 28sp.
 */
val EditorialPunchyHeadline = TextStyle(
    fontFamily = googleSansFlex(weight = 650, width = 100f, opticalSize = 28f, roundness = 0f),
    fontWeight = FontWeight.SemiBold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.25).sp
)

/**
 * Timeline date group header style (Google Sans Flex Medium 15sp, crisp geometric terminals).
 */
val TimelineDateHeaderStyle = TextStyle(
    fontFamily = googleSansFlex(weight = 520, width = 100f, opticalSize = 16f, roundness = 0f),
    fontWeight = FontWeight.Medium,
    fontSize = 15.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.05.sp
)

/**
 * EXIF parameter value style (Google Sans Flex Medium 14sp).
 */
val TechnicalParamValueStyle = TextStyle(
    fontFamily = googleSansFlex(weight = 520, width = 100f, opticalSize = 14f, roundness = 0f),
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    letterSpacing = 0.1.sp
)

/**
 * EXIF parameter label style (Google Sans Flex Regular 11sp).
 */
val TechnicalParamLabelStyle = TextStyle(
    fontFamily = googleSansFlex(weight = 400, width = 100f, opticalSize = 11f, roundness = 0f),
    fontWeight = FontWeight.Normal,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.2.sp
)

/**
 * Section Header Title Style (Google Sans Flex Medium 16.5sp).
 */
val SectionHeaderTitleStyle = TextStyle(
    fontFamily = googleSansFlex(weight = 520, width = 100f, opticalSize = 17f, roundness = 0f),
    fontWeight = FontWeight.Medium,
    fontSize = 16.5.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp
)

/**
 * Sliding Navigation Pill Dock Label Style (Google Sans Flex Medium 12sp).
 */
val NavDockLabelStyle = TextStyle(
    fontFamily = googleSansFlex(weight = 500, width = 100f, opticalSize = 12f, roundness = 0f),
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.15.sp
)

fun appTypography(useSystemFont: Boolean, isDark: Boolean = false): Typography {
    if (useSystemFont) {
        return Typography(
            displayLarge = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 44.sp,
                lineHeight = 52.sp,
                letterSpacing = (-0.3).sp
            ),
            displayMedium = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 36.sp,
                lineHeight = 44.sp,
                letterSpacing = (-0.25).sp
            ),
            displaySmall = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.2).sp
            ),
            headlineLarge = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 30.sp,
                lineHeight = 38.sp,
                letterSpacing = (-0.2).sp
            ),
            headlineMedium = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
                fontSize = 26.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.15).sp
            ),
            headlineSmall = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 22.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.05).sp
            ),
            titleLarge = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 26.sp,
                letterSpacing = 0.sp
            ),
            titleMedium = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.1.sp
            ),
            titleSmall = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp
            ),
            bodyLarge = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                letterSpacing = 0.15.sp
            ),
            bodyMedium = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.2.sp
            ),
            bodySmall = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.25.sp
            ),
            labelLarge = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp
            ),
            labelMedium = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.2.sp
            ),
            labelSmall = TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                letterSpacing = 0.25.sp
            )
        )
    }

    val displayFamily = googleSansFlexFamily(opticalSize = 40f, isDark = isDark)
    val headlineFamily = googleSansFlexFamily(opticalSize = 28f, isDark = isDark)
    val titleFamily = googleSansFlexFamily(opticalSize = 18f, isDark = isDark)
    val bodyFamily = googleSansFlexFamily(opticalSize = 14f, isDark = isDark)
    val smallFamily = googleSansFlexFamily(opticalSize = 12f, isDark = isDark)

    return Typography(
        displayLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 44.sp,
            lineHeight = 52.sp,
            letterSpacing = (-0.3).sp
        ),
        displayMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 36.sp,
            lineHeight = 44.sp,
            letterSpacing = (-0.25).sp
        ),
        displaySmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.2).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = headlineFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 30.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.2).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = headlineFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.15).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = headlineFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.05).sp
        ),
        titleLarge = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = titleFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.1.sp
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.15.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.2.sp
        ),
        bodySmall = TextStyle(
            fontFamily = smallFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.25.sp
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp
        ),
        labelMedium = TextStyle(
            fontFamily = smallFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp
        ),
        labelSmall = TextStyle(
            fontFamily = smallFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.25.sp
        )
    )
}
