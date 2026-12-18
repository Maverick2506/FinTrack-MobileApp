package com.example.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppThemePreset

data class FinTrackPalette(
    val isLight: Boolean,
    val bg950: Color,
    val bg925: Color,
    val surface900: Color,
    val surface850: Color,
    val surface800: Color,
    val surface700: Color,
    val text500: Color,
    val text400: Color,
    val text300: Color,
    val text200: Color,
    val text100: Color,
    val glassSurface: Color,
    val glassCard: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val emerald400: Color,
    val emerald500: Color,
    val emeraldSurface: Color,
    val emeraldBorder: Color,
    val rose400: Color,
    val rose500: Color,
    val roseSurface: Color,
    val roseBorder: Color,
    val amber400: Color,
    val amber300: Color,
    val amberSurface: Color,
    val amberBorder: Color,
    val sky300: Color,
    val sky400: Color,
    val skySurface: Color,
    val violet300: Color,
    val violet400: Color,
    val violetSurface: Color,
    val pink300: Color,
    val pinkSurface: Color,
    val cyan300: Color,
    val cyanSurface: Color,
    val fuchsia300: Color,
    val fuchsiaSurface: Color,
    val teal300: Color,
    val tealSurface: Color,
    val orange300: Color,
    val orangeSurface: Color,
    val indigo300: Color,
    val indigoSurface: Color
)

object FinTrackPalettes {

    // 1. Wealthsimple Classic Light — Warm Porcelain/Alabaster, Pure White cards, Deep Charcoal Ink, Sage-Forest Green
    val WealthsimpleLight = FinTrackPalette(
        isLight = true,
        bg950 = Color(0xFFFAF9F6),
        bg925 = Color(0xFFF4F2EC),
        surface900 = Color(0xFFFFFFFF),
        surface850 = Color(0xFFF3F1EC),
        surface800 = Color(0xFFE7E4DC),
        surface700 = Color(0xFFD5D1C7),
        text500 = Color(0xFF78756C),
        text400 = Color(0xFF5D5A52),
        text300 = Color(0xFF3E3C36),
        text200 = Color(0xFF2B2A26),
        text100 = Color(0xFF1A1917),
        glassSurface = Color(0xF5FFFFFF),
        glassCard = Color(0xFFFFFFFF),
        borderSubtle = Color(0xFFE8E5DE),
        borderStrong = Color(0xFFD6D2C8),
        emerald400 = Color(0xFF0E7A55),
        emerald500 = Color(0xFF0A6646),
        emeraldSurface = Color(0x180E7A55),
        emeraldBorder = Color(0x420E7A55),
        rose400 = Color(0xFFC83A3A),
        rose500 = Color(0xFFB32E2E),
        roseSurface = Color(0x16C83A3A),
        roseBorder = Color(0x3DC83A3A),
        amber400 = Color(0xFFB47409),
        amber300 = Color(0xFF9C6206),
        amberSurface = Color(0x18B47409),
        amberBorder = Color(0x3DB47409),
        sky300 = Color(0xFF0369A1),
        sky400 = Color(0xFF0284C7),
        skySurface = Color(0x160284C7),
        violet300 = Color(0xFF6D28D9),
        violet400 = Color(0xFF7C3AED),
        violetSurface = Color(0x157C3AED),
        pink300 = Color(0xFFBE185D),
        pinkSurface = Color(0x14BE185D),
        cyan300 = Color(0xFF0E7490),
        cyanSurface = Color(0x140E7490),
        fuchsia300 = Color(0xFFA21CAF),
        fuchsiaSurface = Color(0x14A21CAF),
        teal300 = Color(0xFF0F766E),
        tealSurface = Color(0x150F766E),
        orange300 = Color(0xFFC2410C),
        orangeSurface = Color(0x15C2410C),
        indigo300 = Color(0xFF4338CA),
        indigoSurface = Color(0x154338CA)
    )

    // 2. Wealthsimple Noir — Matte Dune Charcoal, Warm Espresso Slate cards, Soft Cream Ink, Mint-Emerald
    val WealthsimpleDark = FinTrackPalette(
        isLight = false,
        bg950 = Color(0xFF121210),
        bg925 = Color(0xFF171614),
        surface900 = Color(0xFF1C1B18),
        surface850 = Color(0xFF24231F),
        surface800 = Color(0xFF302E29),
        surface700 = Color(0xFF47443D),
        text500 = Color(0xFF8C887E),
        text400 = Color(0xFFB0ACA2),
        text300 = Color(0xFFD8D4CA),
        text200 = Color(0xFFE9E6DF),
        text100 = Color(0xFFF6F4EE),
        glassSurface = Color(0xD81C1B18),
        glassCard = Color(0xFF1E1D1A),
        borderSubtle = Color(0xFF2C2A25),
        borderStrong = Color(0xFF3D3A33),
        emerald400 = Color(0xFF2EC486),
        emerald500 = Color(0xFF1FA971),
        emeraldSurface = Color(0x202EC486),
        emeraldBorder = Color(0x452EC486),
        rose400 = Color(0xFFF06A6A),
        rose500 = Color(0xFFE05252),
        roseSurface = Color(0x20F06A6A),
        roseBorder = Color(0x45F06A6A),
        amber400 = Color(0xFFEBB442),
        amber300 = Color(0xFFF4C96A),
        amberSurface = Color(0x1FEBB442),
        amberBorder = Color(0x42EBB442),
        sky300 = Color(0xFF7CC4FA),
        sky400 = Color(0xFF47A3F3),
        skySurface = Color(0x1F47A3F3),
        violet300 = Color(0xFFC4B5FD),
        violet400 = Color(0xFFA78BFA),
        violetSurface = Color(0x1F8B5CF6),
        pink300 = Color(0xFFF9A8D4),
        pinkSurface = Color(0x1FEC4899),
        cyan300 = Color(0xFF67E8F9),
        cyanSurface = Color(0x1F06B6D4),
        fuchsia300 = Color(0xFFF0ABFC),
        fuchsiaSurface = Color(0x1FD946EF),
        teal300 = Color(0xFF5EEAD4),
        tealSurface = Color(0x1F14B8A6),
        orange300 = Color(0xFFFDBA74),
        orangeSurface = Color(0x1FF97316),
        indigo300 = Color(0xFFA5B4FC),
        indigoSurface = Color(0x1F6366F1)
    )

    // 3. Obsidian — FinTrack Signature Zinc-950 Dark Glass
    val Obsidian = FinTrackPalette(
        isLight = false,
        bg950 = Color(0xFF09090B),
        bg925 = Color(0xFF0E0E12),
        surface900 = Color(0xFF141418),
        surface850 = Color(0xFF1A1A20),
        surface800 = Color(0xFF27272A),
        surface700 = Color(0xFF3F3F46),
        text500 = Color(0xFF71717A),
        text400 = Color(0xFFA1A1AA),
        text300 = Color(0xFFD4D4D8),
        text200 = Color(0xFFE4E4E7),
        text100 = Color(0xFFF4F4F5),
        glassSurface = Color(0xCC141418),
        glassCard = Color(0xFF16161B),
        borderSubtle = Color(0x14FFFFFF),
        borderStrong = Color(0x24FFFFFF),
        emerald400 = Color(0xFF34D399),
        emerald500 = Color(0xFF10B981),
        emeraldSurface = Color(0x1F10B981),
        emeraldBorder = Color(0x3D10B981),
        rose400 = Color(0xFFFB7185),
        rose500 = Color(0xFFF43F5E),
        roseSurface = Color(0x1FF43F5E),
        roseBorder = Color(0x3DF43F5E),
        amber400 = Color(0xFFFBBF24),
        amber300 = Color(0xFFFCD34D),
        amberSurface = Color(0x1FF59E0B),
        amberBorder = Color(0x3DF59E0B),
        sky300 = Color(0xFF7DD3FC),
        sky400 = Color(0xFF38BDF8),
        skySurface = Color(0x1F0EA5E9),
        violet300 = Color(0xFFC4B5FD),
        violet400 = Color(0xFFA78BFA),
        violetSurface = Color(0x1F8B5CF6),
        pink300 = Color(0xFFF9A8D4),
        pinkSurface = Color(0x1FEC4899),
        cyan300 = Color(0xFF67E8F9),
        cyanSurface = Color(0x1F06B6D4),
        fuchsia300 = Color(0xFFF0ABFC),
        fuchsiaSurface = Color(0x1FD946EF),
        teal300 = Color(0xFF5EEAD4),
        tealSurface = Color(0x1F14B8A6),
        orange300 = Color(0xFFFDBA74),
        orangeSurface = Color(0x1FF97316),
        indigo300 = Color(0xFFA5B4FC),
        indigoSurface = Color(0x1F6366F1)
    )

    // 4. Nordic Mint — Cool Scandinavian Daylight Banking
    val NordicLight = FinTrackPalette(
        isLight = true,
        bg950 = Color(0xFFF3F7F6),
        bg925 = Color(0xFFEAF1F0),
        surface900 = Color(0xFFFFFFFF),
        surface850 = Color(0xFFEEF4F3),
        surface800 = Color(0xFFDCE7E5),
        surface700 = Color(0xFFC4D6D3),
        text500 = Color(0xFF5F7573),
        text400 = Color(0xFF475E5C),
        text300 = Color(0xFF2B4240),
        text200 = Color(0xFF1A312F),
        text100 = Color(0xFF0E2321),
        glassSurface = Color(0xF5FFFFFF),
        glassCard = Color(0xFFFFFFFF),
        borderSubtle = Color(0xFFDDE8E6),
        borderStrong = Color(0xFFC5D8D5),
        emerald400 = Color(0xFF0D9488),
        emerald500 = Color(0xFF0F766E),
        emeraldSurface = Color(0x180D9488),
        emeraldBorder = Color(0x420D9488),
        rose400 = Color(0xFFE11D48),
        rose500 = Color(0xFFBE123C),
        roseSurface = Color(0x15E11D48),
        roseBorder = Color(0x3DE11D48),
        amber400 = Color(0xFFD97706),
        amber300 = Color(0xFFB45309),
        amberSurface = Color(0x18D97706),
        amberBorder = Color(0x3DD97706),
        sky300 = Color(0xFF0284C7),
        sky400 = Color(0xFF0369A1),
        skySurface = Color(0x160284C7),
        violet300 = Color(0xFF6D28D9),
        violet400 = Color(0xFF7C3AED),
        violetSurface = Color(0x157C3AED),
        pink300 = Color(0xFFBE185D),
        pinkSurface = Color(0x14BE185D),
        cyan300 = Color(0xFF0E7490),
        cyanSurface = Color(0x140E7490),
        fuchsia300 = Color(0xFFA21CAF),
        fuchsiaSurface = Color(0x14A21CAF),
        teal300 = Color(0xFF0F766E),
        tealSurface = Color(0x150F766E),
        orange300 = Color(0xFFC2410C),
        orangeSurface = Color(0x15C2410C),
        indigo300 = Color(0xFF4338CA),
        indigoSurface = Color(0x154338CA)
    )

    // 5. Midnight Indigo — Private-Banking Deep Navy & Cyan-Mint
    val MidnightIndigo = FinTrackPalette(
        isLight = false,
        bg950 = Color(0xFF0A0F1E),
        bg925 = Color(0xFF0F162A),
        surface900 = Color(0xFF131C33),
        surface850 = Color(0xFF1A2542),
        surface800 = Color(0xFF253459),
        surface700 = Color(0xFF394C7A),
        text500 = Color(0xFF7F90B8),
        text400 = Color(0xFFA4B3D6),
        text300 = Color(0xFFCDD8F0),
        text200 = Color(0xFFE2E9FA),
        text100 = Color(0xFFF2F6FF),
        glassSurface = Color(0xD8131C33),
        glassCard = Color(0xFF16203A),
        borderSubtle = Color(0xFF223052),
        borderStrong = Color(0xFF324570),
        emerald400 = Color(0xFF2DD4BF),
        emerald500 = Color(0xFF14B8A6),
        emeraldSurface = Color(0x202DD4BF),
        emeraldBorder = Color(0x452DD4BF),
        rose400 = Color(0xFFFB7185),
        rose500 = Color(0xFFF43F5E),
        roseSurface = Color(0x20FB7185),
        roseBorder = Color(0x45FB7185),
        amber400 = Color(0xFFFBBF24),
        amber300 = Color(0xFFFDE047),
        amberSurface = Color(0x1FFBBF24),
        amberBorder = Color(0x42FBBF24),
        sky300 = Color(0xFF7DD3FC),
        sky400 = Color(0xFF38BDF8),
        skySurface = Color(0x1F38BDF8),
        violet300 = Color(0xFFC4B5FD),
        violet400 = Color(0xFFA78BFA),
        violetSurface = Color(0x1F8B5CF6),
        pink300 = Color(0xFFF9A8D4),
        pinkSurface = Color(0x1FEC4899),
        cyan300 = Color(0xFF67E8F9),
        cyanSurface = Color(0x1F06B6D4),
        fuchsia300 = Color(0xFFF0ABFC),
        fuchsiaSurface = Color(0x1FD946EF),
        teal300 = Color(0xFF5EEAD4),
        tealSurface = Color(0x1F14B8A6),
        orange300 = Color(0xFFFDBA74),
        orangeSurface = Color(0x1FF97316),
        indigo300 = Color(0xFFA5B4FC),
        indigoSurface = Color(0x1F6366F1)
    )

    fun forPreset(preset: AppThemePreset): FinTrackPalette = when (preset) {
        AppThemePreset.WEALTHSIMPLE_LIGHT -> WealthsimpleLight
        AppThemePreset.WEALTHSIMPLE_DARK -> WealthsimpleDark
        AppThemePreset.OBSIDIAN -> Obsidian
        AppThemePreset.NORDIC_LIGHT -> NordicLight
        AppThemePreset.MIDNIGHT_INDIGO -> MidnightIndigo
    }
}

object AppThemeState {
    var currentPreset by mutableStateOf(AppThemePreset.WEALTHSIMPLE_LIGHT)
        private set

    var palette by mutableStateOf(FinTrackPalettes.WealthsimpleLight)
        private set

    fun apply(preset: AppThemePreset) {
        if (currentPreset != preset) {
            currentPreset = preset
            palette = FinTrackPalettes.forPreset(preset)
        }
    }
}

// Reactive Theme Tokens — automatically trigger Compose recomposition & Canvas redraw on theme switch
val IsLightTheme: Boolean get() = AppThemeState.palette.isLight

val Zinc950: Color get() = AppThemeState.palette.bg950
val Zinc925: Color get() = AppThemeState.palette.bg925
val Zinc900: Color get() = AppThemeState.palette.surface900
val Zinc850: Color get() = AppThemeState.palette.surface850
val Zinc800: Color get() = AppThemeState.palette.surface800
val Zinc700: Color get() = AppThemeState.palette.surface700
val Zinc500: Color get() = AppThemeState.palette.text500
val Zinc400: Color get() = AppThemeState.palette.text400
val Zinc300: Color get() = AppThemeState.palette.text300
val Zinc200: Color get() = AppThemeState.palette.text200
val Zinc100: Color get() = AppThemeState.palette.text100

val GlassSurface: Color get() = AppThemeState.palette.glassSurface
val GlassCard: Color get() = AppThemeState.palette.glassCard
val GlassBorder: Color get() = AppThemeState.palette.borderSubtle
val GlassBorderStrong: Color get() = AppThemeState.palette.borderStrong

val Emerald400: Color get() = AppThemeState.palette.emerald400
val Emerald500: Color get() = AppThemeState.palette.emerald500
val EmeraldSurface: Color get() = AppThemeState.palette.emeraldSurface
val EmeraldBorder: Color get() = AppThemeState.palette.emeraldBorder

val Rose400: Color get() = AppThemeState.palette.rose400
val Rose500: Color get() = AppThemeState.palette.rose500
val RoseSurface: Color get() = AppThemeState.palette.roseSurface
val RoseBorder: Color get() = AppThemeState.palette.roseBorder

val Amber400: Color get() = AppThemeState.palette.amber400
val Amber300: Color get() = AppThemeState.palette.amber300
val AmberSurface: Color get() = AppThemeState.palette.amberSurface
val AmberBorder: Color get() = AppThemeState.palette.amberBorder

val Sky300: Color get() = AppThemeState.palette.sky300
val Sky400: Color get() = AppThemeState.palette.sky400
val SkySurface: Color get() = AppThemeState.palette.skySurface

val Violet300: Color get() = AppThemeState.palette.violet300
val Violet400: Color get() = AppThemeState.palette.violet400
val VioletSurface: Color get() = AppThemeState.palette.violetSurface

val Pink300: Color get() = AppThemeState.palette.pink300
val PinkSurface: Color get() = AppThemeState.palette.pinkSurface

val Cyan300: Color get() = AppThemeState.palette.cyan300
val CyanSurface: Color get() = AppThemeState.palette.cyanSurface

val Fuchsia300: Color get() = AppThemeState.palette.fuchsia300
val FuchsiaSurface: Color get() = AppThemeState.palette.fuchsiaSurface

val Teal300: Color get() = AppThemeState.palette.teal300
val TealSurface: Color get() = AppThemeState.palette.tealSurface

val Orange300: Color get() = AppThemeState.palette.orange300
val OrangeSurface: Color get() = AppThemeState.palette.orangeSurface

val Indigo300: Color get() = AppThemeState.palette.indigo300
val IndigoSurface: Color get() = AppThemeState.palette.indigoSurface
