package com.moryjin.moriyumi.core.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import com.moryjin.moriyumi.core.model.VaelithI18n
import com.moryjin.moriyumi.core.model.VaelithLanguage
import com.moryjin.moriyumi.core.ui.i18n.LocalVaelithLanguage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.ui.R

val MoriyumiBodyFont = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

val MoriyumiDisplayFont = FontFamily(
    Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
    Font(R.font.readex_pro_bold, FontWeight.Bold),
)

@Immutable
data class MoriyumiPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceTint: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val secondarySoft: Color,
    val foreground: Color,
    val muted: Color,
    val border: Color,
    val success: Color,
    val error: Color,
    val isDark: Boolean,
    val isGlass: Boolean = false,
) {
    /** Guaranteed 100% opaque elevated surface for ModalBottomSheets & Dialogs (prevents Mori Glass bleed-through). */
    val sheetSurface: Color
        get() = if (isGlass && isDark) Color(0xFF13111E) else surface.copy(alpha = 1f)

    /** Balanced modal backdrop scrim so elevated sheets separate cleanly from underlying content. */
    val sheetScrim: Color
        get() = Color.Black.copy(alpha = if (isDark) 0.66f else 0.45f)
}

/**
 * VÆLITH Signature Glass — Obsidian Black, Midnight Blue, Royal Violet & Platinum Silver.
 * Preserves Mori Glass heritage with architectural restraint and WCAG AA contrast.
 */
private val MoriGlass = MoriyumiPalette(
    background = VaelithPrimitives.Obsidian900,
    surface = Color(0xCC171B31),
    surfaceElevated = Color(0xE0212642),
    surfaceTint = Color(0xD9231E3D),
    primary = VaelithPrimitives.Violet400,
    onPrimary = VaelithPrimitives.Obsidian900,
    secondary = VaelithPrimitives.Platinum200,
    secondarySoft = Color(0x33D9D7E2),
    foreground = VaelithPrimitives.Platinum50,
    muted = VaelithPrimitives.Platinum400,
    border = Color(0x4DD9D7E2),
    success = VaelithPrimitives.Emerald400,
    error = VaelithPrimitives.Crimson400,
    isDark = true,
    isGlass = true,
)

/**
 * VÆLITH Obsidian — Timeless solid architectural dark surface with Soft Ivory ink.
 */
private val AtelierDark = MoriyumiPalette(
    background = VaelithPrimitives.Obsidian900,
    surface = VaelithPrimitives.Midnight800,
    surfaceElevated = VaelithPrimitives.Midnight700,
    surfaceTint = Color(0xFF211C38),
    primary = VaelithPrimitives.Violet400,
    onPrimary = VaelithPrimitives.Obsidian900,
    secondary = VaelithPrimitives.Ivory100,
    secondarySoft = Color(0xFF262432),
    foreground = VaelithPrimitives.Ivory100,
    muted = VaelithPrimitives.Platinum400,
    border = Color(0xFF2A2E47),
    success = VaelithPrimitives.Emerald400,
    error = VaelithPrimitives.Crimson400,
    isDark = true,
)

/**
 * VÆLITH Midnight — Deep celestial blue-obsidian studio for long-form focus.
 */
private val ObsidianViolet = MoriyumiPalette(
    background = Color(0xFF0C1022),
    surface = VaelithPrimitives.Midnight800,
    surfaceElevated = VaelithPrimitives.Midnight700,
    surfaceTint = Color(0xFF241E42),
    primary = VaelithPrimitives.Violet300,
    onPrimary = VaelithPrimitives.Obsidian900,
    secondary = VaelithPrimitives.Platinum200,
    secondarySoft = Color(0xFF1E233C),
    foreground = VaelithPrimitives.Platinum50,
    muted = VaelithPrimitives.Platinum400,
    border = VaelithPrimitives.Midnight600,
    success = VaelithPrimitives.Emerald400,
    error = VaelithPrimitives.Crimson400,
    isDark = true,
)

/**
 * VÆLITH Ivory — Warm luxury stone & paper daylight theme (WCAG AA verified).
 */
private val PaperStudioLight = MoriyumiPalette(
    background = VaelithPrimitives.Ivory50,
    surface = Color(0xFFFCFBF8),
    surfaceElevated = VaelithPrimitives.Ivory100,
    surfaceTint = Color(0xFFEDE8FA),
    primary = VaelithPrimitives.Violet600,
    onPrimary = Color.White,
    secondary = VaelithPrimitives.Midnight800,
    secondarySoft = Color(0xFFE7E8F2),
    foreground = VaelithPrimitives.Obsidian900,
    muted = VaelithPrimitives.Platinum600,
    border = VaelithPrimitives.Ivory200,
    success = VaelithPrimitives.Emerald700,
    error = VaelithPrimitives.Crimson700,
    isDark = false,
)

/**
 * Microsoft Office Word Classic — Crisp Royal Blue ribbon (#185ABD), neutral canvas (#F3F2F1),
 * and bright white document sheet (#FFFFFF) crafted for focused long-form writing.
 */
private val OfficeWordClassic = MoriyumiPalette(
    background = Color(0xFFF3F2F1),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEBEAE8),
    surfaceTint = Color(0xFFE5EFFA),
    primary = Color(0xFF185ABD),
    onPrimary = Color.White,
    secondary = Color(0xFF2B579A),
    secondarySoft = Color(0xFFDAE6F5),
    foreground = Color(0xFF1B1A19),
    muted = Color(0xFF605E5C),
    border = Color(0xFFD2D0CE),
    success = Color(0xFF107C10),
    error = Color(0xFFA4262C),
    isDark = false,
    isGlass = false,
)

private val ObsidianAmoled = AtelierDark.copy(
    background = VaelithPrimitives.Obsidian950,
    surface = VaelithPrimitives.Obsidian900,
    surfaceElevated = VaelithPrimitives.Midnight800,
    border = Color(0xFF232538),
)

val LocalMoriyumiColors = androidx.compose.runtime.compositionLocalOf { AtelierDark }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalHapticsPreset = staticCompositionLocalOf { com.moryjin.moriyumi.core.model.VaelithHapticsPreset.SOFT }

private object NoOpHapticFeedback : androidx.compose.ui.hapticfeedback.HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) = Unit
}

object MoriyumiTheme {
    val colors: MoriyumiPalette
        @Composable get() = LocalMoriyumiColors.current

    val reduceMotion: Boolean
        @Composable get() = LocalReduceMotion.current
}

private val MoriyumiTypography = Typography(
    headlineLarge = TextStyle(fontFamily = MoriyumiDisplayFont, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 35.sp),
    headlineMedium = TextStyle(fontFamily = MoriyumiDisplayFont, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = MoriyumiDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontFamily = MoriyumiDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = MoriyumiBodyFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

@Composable
private fun animatedColor(target: Color, reduceMotion: Boolean): Color {
    if (reduceMotion) return target
    val color by animateColorAsState(targetValue = target, animationSpec = tween(durationMillis = 360), label = "themeColor")
    return color
}

@Composable
fun MoriyumiAppTheme(
    mode: MoriyumiThemeMode = MoriyumiThemeMode.MORI_GLASS,
    reduceMotion: Boolean = false,
    hapticsPreset: com.moryjin.moriyumi.core.model.VaelithHapticsPreset = com.moryjin.moriyumi.core.model.VaelithHapticsPreset.SOFT,
    languageTag: String = VaelithI18n.activeLanguageTag,
    content: @Composable () -> Unit,
) {
    val target = when (mode) {
        MoriyumiThemeMode.MORI_GLASS -> MoriGlass
        MoriyumiThemeMode.DARK -> AtelierDark
        MoriyumiThemeMode.OBSIDIAN_VIOLET -> ObsidianViolet
        MoriyumiThemeMode.LIGHT -> PaperStudioLight
        MoriyumiThemeMode.OFFICE_WORD -> OfficeWordClassic
        MoriyumiThemeMode.AMOLED -> ObsidianAmoled
    }

    val palette = MoriyumiPalette(
        background = animatedColor(target.background, reduceMotion),
        surface = animatedColor(target.surface, reduceMotion),
        surfaceElevated = animatedColor(target.surfaceElevated, reduceMotion),
        surfaceTint = animatedColor(target.surfaceTint, reduceMotion),
        primary = animatedColor(target.primary, reduceMotion),
        onPrimary = animatedColor(target.onPrimary, reduceMotion),
        secondary = animatedColor(target.secondary, reduceMotion),
        secondarySoft = animatedColor(target.secondarySoft, reduceMotion),
        foreground = animatedColor(target.foreground, reduceMotion),
        muted = animatedColor(target.muted, reduceMotion),
        border = animatedColor(target.border, reduceMotion),
        success = animatedColor(target.success, reduceMotion),
        error = animatedColor(target.error, reduceMotion),
        isDark = target.isDark,
        isGlass = target.isGlass,
    )

    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.secondary,
            onSecondary = Color(0xFF061E1A),
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.surface,
            onSurface = palette.foreground,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.error,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.secondary,
            onSecondary = Color.White,
            background = palette.background,
            onBackground = palette.foreground,
            surface = palette.surface,
            onSurface = palette.foreground,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.error,
        )
    }

    val layoutDirection = if (VaelithLanguage.isRtlTag(languageTag)) LayoutDirection.Rtl else LayoutDirection.Ltr
    val platformHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val effectiveHaptics = if (hapticsPreset == com.moryjin.moriyumi.core.model.VaelithHapticsPreset.OFF) {
        NoOpHapticFeedback
    } else {
        platformHaptics
    }

    CompositionLocalProvider(
        LocalMoriyumiColors provides palette,
        LocalReduceMotion provides reduceMotion,
        LocalHapticsPreset provides hapticsPreset,
        androidx.compose.ui.platform.LocalHapticFeedback provides effectiveHaptics,
        LocalLayoutDirection provides layoutDirection,
        LocalVaelithLanguage provides languageTag,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = MoriyumiTypography,
            content = content,
        )
    }
}

fun parseHexColor(hex: String, fallback: Color): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color(0xFF000000L or parsed)
        8 -> Color(parsed)
        else -> fallback
    }
}

/**
 * Adapts [LocalMoriyumiColors] when rendering Preview / Reading Mode on top of a custom
 * [WritingPaperTint] (e.g., white/cream paper while the app is in Dark Theme) so headings,
 * paragraphs, bullets, chips, callouts, and links always keep WCAG AA/AAA ink contrast.
 */
@Composable
fun ProvidePaperAwarePalette(
    paperBg: Color,
    paperText: Color,
    paperIsDark: Boolean,
    content: @Composable () -> Unit,
) {
    val cur = MoriyumiTheme.colors
    val adapted = if (!paperIsDark) {
        cur.copy(
            background = paperBg,
            surface = Color(0xFFF1EEF7),
            surfaceElevated = Color(0xFFE7E2F1),
            surfaceTint = Color(0xFFEBE4FA),
            primary = Color(0xFF5A37C4),
            onPrimary = Color.White,
            secondary = Color(0xFF2B2838),
            secondarySoft = Color(0xFFEAE8F2),
            foreground = paperText,
            muted = paperText.copy(alpha = 0.62f),
            border = Color(0xFFD5CFE3),
            isDark = false,
            isGlass = false,
        )
    } else {
        cur.copy(
            background = paperBg,
            surface = Color(0xFF1D1F2E),
            surfaceElevated = Color(0xFF25283C),
            surfaceTint = Color(0xFF292244),
            primary = Color(0xFFA78BFA),
            onPrimary = Color(0xFF141122),
            secondary = Color(0xFFE8D8B0),
            secondarySoft = Color(0xFF2B2838),
            foreground = paperText,
            muted = paperText.copy(alpha = 0.66f),
            border = Color(0xFF353852),
            isDark = true,
        )
    }
    CompositionLocalProvider(LocalMoriyumiColors provides adapted, content = content)
}
