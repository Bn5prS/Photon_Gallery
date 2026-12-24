package com.inferno.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.inferno.gallery.R
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/**
 * Material 3 Curated Preset Theme Palettes for Photon Gallery.
 *
 * Each preset provides:
 * - A unique identifier and user-facing name.
 * - Primary seed color generating an authentic 13-tone Material 3 Expressive palette via material-kolor.
 * - Exactly 4 quadrant colors for circular M3 swatches:
 *   [0] Top-Left: Primary / Main Accent
 *   [1] Top-Right: Secondary / Complementary Mist
 *   [2] Bottom-Left: Tertiary / Harmonious Accent
 *   [3] Bottom-Right: Primary Container / Deep Anchor Tone
 * - Full 5-tier surface container elevation hierarchy compliant with M3 Expressive.
 */
data class PresetThemePalette(
    val id: String,
    val name: String,
    @param:StringRes val nameRes: Int,
    val quadrantColors: List<Color>,
    val lightColorScheme: ColorScheme,
    val darkColorScheme: ColorScheme,
    val seedColor: Color = quadrantColors[0],
) {
    init {
        require(quadrantColors.size == 4) { "Palette $id must have exactly 4 quadrant colors" }
    }

    fun getScheme(darkTheme: Boolean, useAmoledBlack: Boolean): ColorScheme {
        val baseScheme = if (darkTheme) darkColorScheme else lightColorScheme
        return if (darkTheme && useAmoledBlack) {
            baseScheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceBright = baseScheme.surfaceBright,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = baseScheme.surfaceContainerLow,
                surfaceContainer = baseScheme.surfaceContainer,
                surfaceContainerHigh = baseScheme.surfaceContainerHigh,
                surfaceContainerHighest = baseScheme.surfaceContainerHighest,
                surfaceVariant = baseScheme.surfaceVariant,
            )
        } else {
            baseScheme.copy(
                background = baseScheme.surface,
            )
        }
    }
}

/**
 * Factory helper generating authentic 13-tone Material 3 Expressive palettes from a single seed color.
 */
private fun createPresetPalette(
    id: String,
    name: String,
    @StringRes nameRes: Int,
    seedColor: Color,
    quadrantColors: List<Color>,
): PresetThemePalette {
    val light = dynamicColorScheme(
        seedColor = seedColor,
        isDark = false,
        style = PaletteStyle.TonalSpot,
    ).let { it.copy(background = it.surface) }

    val dark = dynamicColorScheme(
        seedColor = seedColor,
        isDark = true,
        style = PaletteStyle.TonalSpot,
    ).let { it.copy(background = it.surface) }

    return PresetThemePalette(
        id = id,
        name = name,
        nameRes = nameRes,
        quadrantColors = quadrantColors,
        lightColorScheme = light,
        darkColorScheme = dark,
        seedColor = seedColor,
    )
}

object ThemePalettes {

    // ── Row 1 ──
    val DefaultPhotonBlue = createPresetPalette(
        id = "default_blue",
        name = "Photon Blue",
        nameRes = R.string.palette_photon_blue,
        seedColor = Color(0xFF0066FF),
        quadrantColors = listOf(
            Color(0xFF82B1FF), // Bright Royal Blue
            Color(0xFFADC6FF), // Ice Periwinkle
            Color(0xFF2979FF), // Vivid Cobalt
            Color(0xFF003D99), // Deep Royal Navy
        ),
    )

    val PrussianCyanotype = createPresetPalette(
        id = "prussian_cyanotype",
        name = "Prussian Cyanotype",
        nameRes = R.string.palette_prussian_cyanotype,
        seedColor = Color(0xFF2C5E7A),
        quadrantColors = listOf(
            Color(0xFF79AEC4), // Cyanotype Mist
            Color(0xFFF3EFE4), // Cotton Parchment
            Color(0xFFB8986E), // Antique Brass
            Color(0xFF193A4F), // Deep Blueprint Indigo
        ),
    )

    val ObsidianSaffron = createPresetPalette(
        id = "obsidian_saffron",
        name = "Obsidian Saffron",
        nameRes = R.string.palette_obsidian_saffron,
        seedColor = Color(0xFFC8922D),
        quadrantColors = listOf(
            Color(0xFFE2B154), // Burnished Saffron
            Color(0xFFF5F0E4), // Warm Alabaster
            Color(0xFFC88A28), // Ochre Gold
            Color(0xFF2B3036), // Matte Volcanic Slate
        ),
    )

    val FigSage = createPresetPalette(
        id = "fig_sage",
        name = "Fig & Sage",
        nameRes = R.string.palette_fig_sage,
        seedColor = Color(0xFF74475E),
        quadrantColors = listOf(
            Color(0xFFB68BA3), // Ripe Fig Mist
            Color(0xFFF4EEF1), // Soft Linen
            Color(0xFF8BA88E), // Eucalyptus Sage
            Color(0xFF4A2B3D), // Deep Aubergine
        ),
    )

    // ── Row 2 ──
    val RichGold = createPresetPalette(
        id = "rich_gold",
        name = "Rich Gold",
        nameRes = R.string.palette_rich_gold,
        seedColor = Color(0xFFD4AF37),
        quadrantColors = listOf(
            Color(0xFFFFE082), // Shimmering Gold
            Color(0xFFFFF8E1), // Pale Gold Mist
            Color(0xFFFFD54F), // Imperial Pure Gold
            Color(0xFF7F6000), // Deep Burnished Bronze
        ),
    )

    val SeaGlassMist = createPresetPalette(
        id = "glacier_seaglass",
        name = "Sea-Glass Mist",
        nameRes = R.string.palette_glacier_seaglass,
        seedColor = Color(0xFF4F8C84),
        quadrantColors = listOf(
            Color(0xFF89C2B8), // Frosted Celadon
            Color(0xFFEFF5F3), // Seafoam Mist
            Color(0xFFD9B29C), // Driftwood Sand
            Color(0xFF254E48), // Deep Tidewater
        ),
    )

    val CrimsonRuby = createPresetPalette(
        id = "crimson_ruby",
        name = "Crimson Ruby",
        nameRes = R.string.palette_crimson_ruby,
        seedColor = Color(0xFFD32F2F),
        quadrantColors = listOf(
            Color(0xFFFF5252), // Bright Ruby Coral
            Color(0xFFFFCDD2), // Pale Rose Mist
            Color(0xFFFF1744), // Vivid Scarlet
            Color(0xFF7F0000), // Deep Cabernet Wine
        ),
    )

    val VeronaClay = createPresetPalette(
        id = "verona_terracotta",
        name = "Verona Clay",
        nameRes = R.string.palette_verona_terracotta,
        seedColor = Color(0xFFB5533C),
        quadrantColors = listOf(
            Color(0xFFDF8A74), // Sunlit Terracotta
            Color(0xFFF7EFEA), // Warm Plaster
            Color(0xFF5C7880), // Mineral Slate Teal
            Color(0xFF6B2E21), // Deep Brick Clay
        ),
    )

    // ── Row 3 ──
    val RoyalAmethyst = createPresetPalette(
        id = "royal_amethyst",
        name = "Royal Amethyst",
        nameRes = R.string.palette_royal_amethyst,
        seedColor = Color(0xFF7C4DFF),
        quadrantColors = listOf(
            Color(0xFFB388FF), // Electric Lavender
            Color(0xFFEDE7F6), // Soft Lilac Mist
            Color(0xFF7C4DFF), // Regal Purple
            Color(0xFF311B92), // Midnight Velvet
        ),
    )

    val AquaTurquoise = createPresetPalette(
        id = "aqua_turquoise",
        name = "Aqua Turquoise",
        nameRes = R.string.palette_aqua_turquoise,
        seedColor = Color(0xFF00B4D8),
        quadrantColors = listOf(
            Color(0xFF84FFFF), // Seafoam Aqua
            Color(0xFFE0F7FA), // Glacier Mist
            Color(0xFF00E5FF), // Tropical Turquoise
            Color(0xFF006064), // Deep Teal Lagoon
        ),
    )

    val MatchaPersimmon = createPresetPalette(
        id = "matcha_persimmon",
        name = "Matcha Persimmon",
        nameRes = R.string.palette_matcha_persimmon,
        seedColor = Color(0xFF5A7D56),
        quadrantColors = listOf(
            Color(0xFF8DB584), // Ceremonial Matcha
            Color(0xFFF4EFE2), // Rice Paper Cream
            Color(0xFFD9724B), // Warm Persimmon
            Color(0xFF2D472D), // Deep Tea Leaf
        ),
    )

    val BubblegumPink = createPresetPalette(
        id = "bubblegum_pink",
        name = "Bubblegum Pink",
        nameRes = R.string.palette_bubblegum_pink,
        seedColor = Color(0xFFF06292),
        quadrantColors = listOf(
            Color(0xFFFF80AB), // Cotton Candy
            Color(0xFFFCE4EC), // Sakura Blossom
            Color(0xFFF06292), // Sweet Rose Pink
            Color(0xFF880E4F), // Deep Plum
        ),
    )

    // ── Row 4 ──
    val DesertPeach = createPresetPalette(
        id = "desert_peach",
        name = "Desert Peach",
        nameRes = R.string.palette_desert_peach,
        seedColor = Color(0xFFE07A5F),
        quadrantColors = listOf(
            Color(0xFFFFB4A8), // Warm Coral Peach
            Color(0xFFFBE9E7), // Blush Sand
            Color(0xFFE07A5F), // Terracotta Clay
            Color(0xFF642823), // Deep Rust
        ),
    )

    val SageForest = createPresetPalette(
        id = "sage_forest",
        name = "Sage Forest",
        nameRes = R.string.palette_sage_forest,
        seedColor = Color(0xFF3B693E),
        quadrantColors = listOf(
            Color(0xFFA2D59E), // Fresh Sage Green
            Color(0xFFE8F5E9), // Earthy Mist
            Color(0xFF4CAF50), // Spring Green
            Color(0xFF1B5E20), // Evergreen Pine
        ),
    )

    val MidnightIndigo = createPresetPalette(
        id = "midnight_indigo",
        name = "Midnight Indigo",
        nameRes = R.string.palette_midnight_indigo,
        seedColor = Color(0xFF3949AB),
        quadrantColors = listOf(
            Color(0xFF9FA8DA), // Twilight Blue
            Color(0xFFE8EAF6), // Star Ice
            Color(0xFF5C6BC0), // Cosmic Indigo
            Color(0xFF1A237E), // Deep Space Navy
        ),
    )

    val SilverSlate = createPresetPalette(
        id = "silver_slate",
        name = "Silver Slate",
        nameRes = R.string.palette_silver_slate,
        seedColor = Color(0xFF78909C),
        quadrantColors = listOf(
            Color(0xFFECEFF1), // Silver Frost
            Color(0xFFCFD8DC), // Cool Platinum
            Color(0xFF78909C), // Titanium Slate
            Color(0xFF263238), // Deep Carbon Noir
        ),
    )

    val allPalettes: List<PresetThemePalette> = listOf(
        DefaultPhotonBlue,
        PrussianCyanotype,
        ObsidianSaffron,
        FigSage,
        RichGold,
        SeaGlassMist,
        CrimsonRuby,
        VeronaClay,
        RoyalAmethyst,
        AquaTurquoise,
        MatchaPersimmon,
        BubblegumPink,
        DesertPeach,
        SageForest,
        MidnightIndigo,
        SilverSlate,
    )

    private val paletteMap: Map<String, PresetThemePalette> = allPalettes.associateBy { it.id }

    fun getById(id: String): PresetThemePalette {
        return paletteMap[id] ?: when (id) {
            "sky_blue", "ocean_periwinkle", "electric_cyan" -> PrussianCyanotype
            "sunny_yellow", "sunlit_ochre", "warm_amber" -> ObsidianSaffron
            "purple_pink", "lavender_plum" -> FigSage
            "emerald_mint" -> SeaGlassMist
            "sunset_orange" -> VeronaClay
            "electric_lime", "citrus_olive" -> MatchaPersimmon
            "flamingo_terracotta" -> DesertPeach
            "dusty_rose" -> BubblegumPink
            "twilight_iris" -> RoyalAmethyst
            "aqua_marine" -> AquaTurquoise
            else -> DefaultPhotonBlue
        }
    }
}
