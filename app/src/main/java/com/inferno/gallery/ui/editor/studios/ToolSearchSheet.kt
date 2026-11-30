package com.inferno.gallery.ui.editor.studios

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.ui.editor.model.EditorTab

/**
 * Representation of an individual tool in the editor tool catalog.
 */
data class EditorToolItem(
    val id: String,
    val name: String,
    val description: String,
    @param:DrawableRes val iconRes: Int,
    val tab: EditorTab,
    val keywords: List<String> = emptyList()
)

/**
 * Catalog of all editing tools available in Photo Editor with rich search indexing.
 */
object ToolSearchCatalog {
    val ALL_TOOLS: List<EditorToolItem> = listOf(
        // ── Auto Suggestions ──
        EditorToolItem(
            id = "auto_enhance",
            name = "Enhance",
            description = "Automatic image-adaptive exposure, contrast and color correction",
            iconRes = R.drawable.ic_ms_thin_auto_fix_high,
            tab = EditorTab.AUTO,
            keywords = listOf("auto", "enhance", "fix", "magic", "smart", "one-tap", "automatic")
        ),
        EditorToolItem(
            id = "auto_dynamic",
            name = "Dynamic",
            description = "Boost shadow details, vibrance and local dynamic tone",
            iconRes = R.drawable.ic_ms_thin_auto_fix_high,
            tab = EditorTab.AUTO,
            keywords = listOf("dynamic", "hdr", "vibrance", "shadow boost", "punch")
        ),

        // ── Crop Studio Tools ──
        EditorToolItem(
            id = "crop_aspect",
            name = "Crop & Aspect Ratio",
            description = "Freeform, square, and standard aspect ratio cropping",
            iconRes = R.drawable.ic_ms_thin_crop,
            tab = EditorTab.CROP,
            keywords = listOf("crop", "aspect", "ratio", "framing", "cut", "resize", "square", "16:9", "4:3")
        ),
        EditorToolItem(
            id = "straighten",
            name = "Straighten",
            description = "Level horizon and adjust tilt angle (-45° to +45°)",
            iconRes = R.drawable.ic_ms_thin_straighten,
            tab = EditorTab.CROP,
            keywords = listOf("straighten", "level", "horizon", "angle", "tilt", "ruler", "framing")
        ),
        EditorToolItem(
            id = "rotate",
            name = "Rotate",
            description = "Rotate image 90 degrees counter-clockwise",
            iconRes = R.drawable.ic_ms_thin_rotate_90_degrees_ccw,
            tab = EditorTab.CROP,
            keywords = listOf("rotate", "turn", "orientation", "ccw", "spin")
        ),
        EditorToolItem(
            id = "mirror",
            name = "Mirror",
            description = "Flip image horizontally",
            iconRes = R.drawable.ic_ms_thin_flip,
            tab = EditorTab.CROP,
            keywords = listOf("mirror", "flip", "invert", "horizontal flip", "reverse")
        ),
        EditorToolItem(
            id = "perspective",
            name = "Perspective",
            description = "Correct vertical and horizontal keystone perspective",
            iconRes = R.drawable.ic_ms_thin_perspective,
            tab = EditorTab.CROP,
            keywords = listOf("perspective", "keystone", "tilt", "skew", "geometry", "vertical", "horizontal")
        ),
        EditorToolItem(
            id = "reset_crop",
            name = "Reset crop",
            description = "Reset crop boundaries, rotation and straighten",
            iconRes = R.drawable.ic_ms_thin_refresh,
            tab = EditorTab.CROP,
            keywords = listOf("reset", "clear", "revert", "original", "undo crop")
        ),

        // ── Adjust Studio Tools (13) ──
        EditorToolItem(
            id = "brightness",
            name = "Brightness",
            description = "Adjust the overall lightness or darkness",
            iconRes = R.drawable.ic_ms_thin_light_mode,
            tab = EditorTab.ADJUST,
            keywords = listOf("brightness", "light", "dark", "exposure", "illumination")
        ),
        EditorToolItem(
            id = "contrast",
            name = "Contrast",
            description = "Adjust the difference between light and dark areas",
            iconRes = R.drawable.ic_ms_thin_contrast,
            tab = EditorTab.ADJUST,
            keywords = listOf("contrast", "punch", "pop", "range", "dynamics")
        ),
        EditorToolItem(
            id = "tone",
            name = "Tone HDR",
            description = "Enhance dynamic range and local contrast",
            iconRes = R.drawable.ic_ms_thin_auto_fix_high,
            tab = EditorTab.ADJUST,
            keywords = listOf("tone", "hdr", "dynamic range", "local contrast", "clarity", "details")
        ),
        EditorToolItem(
            id = "white_point",
            name = "White point",
            description = "Adjust the brightest parts of the image",
            iconRes = R.drawable.ic_ms_thin_circle,
            tab = EditorTab.ADJUST,
            keywords = listOf("white point", "white", "peak brightness", "blown out", "clipping")
        ),
        EditorToolItem(
            id = "highlights",
            name = "Highlights",
            description = "Recover or boost bright details",
            iconRes = R.drawable.ic_ms_thin_brightness_medium,
            tab = EditorTab.ADJUST,
            keywords = listOf("highlights", "bright details", "sky", "recover", "glare")
        ),
        EditorToolItem(
            id = "shadows",
            name = "Shadows",
            description = "Lighten or deepen dark details",
            iconRes = R.drawable.ic_ms_thin_brightness_low,
            tab = EditorTab.ADJUST,
            keywords = listOf("shadows", "dark details", "lift shadows", "underexposed")
        ),
        EditorToolItem(
            id = "black_point",
            name = "Black point",
            description = "Adjust the darkest parts of the image",
            iconRes = R.drawable.ic_ms_thin_circle,
            tab = EditorTab.ADJUST,
            keywords = listOf("black point", "black", "pure black", "shadow floor", "crush")
        ),
        EditorToolItem(
            id = "saturation",
            name = "Saturation",
            description = "Make colors more or less vibrant",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.ADJUST,
            keywords = listOf("saturation", "vibrancy", "color intensity", "vivid", "colorful")
        ),
        EditorToolItem(
            id = "warmth",
            name = "Warmth",
            description = "Make the image appear warmer or cooler",
            iconRes = R.drawable.ic_ms_thin_wb_twilight,
            tab = EditorTab.ADJUST,
            keywords = listOf("warmth", "temperature", "cool", "kelvin", "golden", "amber", "blue")
        ),
        EditorToolItem(
            id = "tint",
            name = "Tint",
            description = "Adjust color balance between magenta and green",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.ADJUST,
            keywords = listOf("tint", "green", "magenta", "color balance", "white balance")
        ),
        EditorToolItem(
            id = "skin_tone",
            name = "Skin tone",
            description = "Adjust warmth and exposure specifically for skin tones",
            iconRes = R.drawable.ic_ms_thin_person,
            tab = EditorTab.ADJUST,
            keywords = listOf("skin tone", "skin", "portrait", "face", "complexion")
        ),
        EditorToolItem(
            id = "blue_tone",
            name = "Blue tone",
            description = "Make skies and blues more vivid or softened",
            iconRes = R.drawable.ic_ms_thin_cloud,
            tab = EditorTab.ADJUST,
            keywords = listOf("blue tone", "sky", "water", "ocean", "blue", "cyan")
        ),
        EditorToolItem(
            id = "vignette",
            name = "Vignette",
            description = "Darken the edges of the image",
            iconRes = R.drawable.ic_ms_thin_center_focus_strong,
            tab = EditorTab.ADJUST,
            keywords = listOf("vignette", "edges", "border", "radial", "fade", "corner darkening")
        ),

        // ── Filter Presets ──
        EditorToolItem(
            id = "filters_overview",
            name = "Filters",
            description = "Apply color grading presets with adjustable strength",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("filters", "presets", "styles", "color grade", "lut")
        ),
        EditorToolItem(
            id = "filter_original",
            name = "Original",
            description = "Unfiltered natural photo",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("original", "none", "natural", "reset filter")
        ),
        EditorToolItem(
            id = "filter_lite",
            name = "Lite",
            description = "Subtle exposure lift, slight desaturation, clean film look",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("lite", "film", "clean", "subtle", "soft")
        ),
        EditorToolItem(
            id = "filter_playa",
            name = "Playa",
            description = "Warm golden hour warmth, amber highlights, gentle fade",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("playa", "warm", "golden hour", "amber", "beach")
        ),
        EditorToolItem(
            id = "filter_honey",
            name = "Honey",
            description = "Rich warm tones, deep contrast, honey-tinted midtones",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("honey", "warm", "rich", "golden", "contrast")
        ),
        EditorToolItem(
            id = "filter_isla",
            name = "Isla",
            description = "Vibrant tropical blues, crisp contrast, saturated greens",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("isla", "tropical", "vibrant", "blue", "green", "vacation")
        ),
        EditorToolItem(
            id = "filter_desert",
            name = "Desert",
            description = "Muted greens, boosted ochre/sand tones, matte shadows",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("desert", "sand", "ochre", "muted", "matte")
        ),
        EditorToolItem(
            id = "filter_clay",
            name = "Clay",
            description = "Earthy terracotta reds, softened highlights",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("clay", "terracotta", "red", "earthy")
        ),
        EditorToolItem(
            id = "filter_palma",
            name = "Palma",
            description = "Clean Mediterranean light, balanced contrast, vivid cyan sky",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("palma", "mediterranean", "cyan", "sky", "clean")
        ),
        EditorToolItem(
            id = "filter_metro",
            name = "Metro",
            description = "Urban cool tones, blue cast in shadows, punchy contrast",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("metro", "urban", "cool", "city", "blue shadows")
        ),
        EditorToolItem(
            id = "filter_eiffel",
            name = "Eiffel",
            description = "Classic moody French film, gentle magenta/sepia warmth",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("eiffel", "film", "sepia", "paris", "vintage", "moody")
        ),
        EditorToolItem(
            id = "filter_modena",
            name = "Modena",
            description = "High contrast, deep blacks, saturated primaries",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("modena", "high contrast", "deep blacks", "saturated", "bold")
        ),
        EditorToolItem(
            id = "filter_breeze",
            name = "Breeze",
            description = "Airy pastel tones, lifted shadows, soft highlight glow",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("breeze", "pastel", "airy", "soft", "glow")
        ),
        EditorToolItem(
            id = "filter_vogue",
            name = "Vogue",
            description = "Monochrome B&W high fashion contrast, pure whites",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("vogue", "black and white", "monochrome", "bw", "fashion", "grayscale")
        ),
        EditorToolItem(
            id = "filter_onyx",
            name = "Onyx",
            description = "Deep cinematic B&W, heavy shadows, film grain feel",
            iconRes = R.drawable.ic_ms_thin_palette,
            tab = EditorTab.FILTERS,
            keywords = listOf("onyx", "black and white", "cinematic", "bw", "dark", "grayscale")
        ),

        // ── Markup Tools ──
        EditorToolItem(
            id = "markup_pen",
            name = "Pen",
            description = "Draw freehand strokes with customizable color and width",
            iconRes = R.drawable.ic_ms_thin_edit,
            tab = EditorTab.MARKUP,
            keywords = listOf("pen", "draw", "stroke", "freehand", "doodle", "sketch", "pencil")
        ),
        EditorToolItem(
            id = "markup_highlighter",
            name = "Highlighter",
            description = "Highlight details with semi-transparent broad strokes",
            iconRes = R.drawable.ic_ms_thin_edit_note,
            tab = EditorTab.MARKUP,
            keywords = listOf("highlighter", "highlight", "marker", "semi-transparent", "accent")
        ),
        EditorToolItem(
            id = "markup_arrow",
            name = "Arrow",
            description = "Draw directional arrows to point out details",
            iconRes = R.drawable.ic_ms_thin_north_west,
            tab = EditorTab.MARKUP,
            keywords = listOf("arrow", "pointer", "point", "direction", "callout", "annotate")
        ),
        EditorToolItem(
            id = "markup_eraser",
            name = "Eraser",
            description = "Erase drawn markup strokes or clear all annotations",
            iconRes = R.drawable.ic_ms_thin_ink_eraser,
            tab = EditorTab.MARKUP,
            keywords = listOf("eraser", "erase", "rub", "delete", "clear", "remove", "stroke", "draw", "brush", "cleanup")
        ),
        EditorToolItem(
            id = "markup_redact",
            name = "Redact",
            description = "Privacy mosaic pixelation or blackout redaction",
            iconRes = R.drawable.ic_ms_thin_shield,
            tab = EditorTab.MARKUP,
            keywords = listOf("redact", "mosaic", "pixelate", "blur", "blackout", "privacy", "hide", "censor")
        ),
        EditorToolItem(
            id = "markup_text",
            name = "Text",
            description = "Add text captions and labels over the image",
            iconRes = R.drawable.ic_ms_thin_text_fields,
            tab = EditorTab.MARKUP,
            keywords = listOf("text", "font", "caption", "label", "write", "type", "title")
        )
    )

    /**
     * Filters the catalog according to user query with intelligent multi-term matching and relevance scoring.
     */
    fun filterTools(
        query: String,
        tools: List<EditorToolItem> = ALL_TOOLS
    ): List<EditorToolItem> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return tools

        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return tools

        return tools.filter { tool ->
            val nameLower = tool.name.lowercase()
            val descLower = tool.description.lowercase()
            val tabLower = tool.tab.label.lowercase()
            val keywordsLower = tool.keywords.map { it.lowercase() }

            tokens.all { token ->
                nameLower.contains(token) ||
                descLower.contains(token) ||
                tabLower.contains(token) ||
                keywordsLower.any { it.contains(token) }
            }
        }.sortedByDescending { tool ->
            var score = 0
            val nameLower = tool.name.lowercase()
            if (nameLower == trimmed) score += 100
            else if (nameLower.startsWith(trimmed)) score += 50
            else if (nameLower.contains(trimmed)) score += 25

            if (tool.keywords.any { it.equals(trimmed, ignoreCase = true) }) score += 40
            else if (tool.keywords.any { it.contains(trimmed, ignoreCase = true) }) score += 20

            if (tool.description.contains(trimmed, ignoreCase = true)) score += 10
            if (tool.tab.label.contains(trimmed, ignoreCase = true)) score += 5
            score
        }
    }
}

/**
 * Full-screen "Search editing tools" sheet.
 *
 * Provides instant real-time searching through all editor tools, preset filters,
 * crop actions, and markup capabilities, switching directly to the focused tool.
 */
@Composable
fun ToolSearchSheet(
    onSelectTool: (EditorTab, String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val localizedCatalog = ToolSearchCatalog.ALL_TOOLS.map { tool ->
        Triple(
            tool,
            localizedToolName(tool) to localizedToolDescription(tool),
            localizedTabLabel(tool.tab)
        )
    }
    val filteredTools = remember(searchQuery, localizedCatalog) {
        val trimmed = searchQuery.trim().lowercase()
        if (trimmed.isEmpty()) {
            ToolSearchCatalog.ALL_TOOLS
        } else {
            val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) {
                ToolSearchCatalog.ALL_TOOLS
            } else {
                val baseMatches = ToolSearchCatalog.filterTools(searchQuery).map { it.id }.toSet()
                localizedCatalog.filter { (tool, nameDesc, tabLabel) ->
                    tool.id in baseMatches || tokens.all { token ->
                        nameDesc.first.lowercase().contains(token) ||
                            nameDesc.second.lowercase().contains(token) ||
                            tabLabel.lowercase().contains(token) ||
                            tool.name.lowercase().contains(token) ||
                            tool.description.lowercase().contains(token) ||
                            tool.tab.label.lowercase().contains(token) ||
                            tool.keywords.any { it.lowercase().contains(token) }
                    }
                }.sortedByDescending { (tool, nameDesc, tabLabel) ->
                    var score = 0
                    val locName = nameDesc.first.lowercase()
                    val engName = tool.name.lowercase()
                    if (locName == trimmed || engName == trimmed) score += 100
                    else if (locName.startsWith(trimmed) || engName.startsWith(trimmed)) score += 50
                    else if (locName.contains(trimmed) || engName.contains(trimmed)) score += 25
                    if (tool.keywords.any { it.equals(trimmed, ignoreCase = true) }) score += 40
                    else if (tool.keywords.any { it.contains(trimmed, ignoreCase = true) }) score += 20
                    if (nameDesc.second.contains(trimmed, ignoreCase = true) || tool.description.contains(trimmed, ignoreCase = true)) score += 10
                    if (tabLabel.contains(trimmed, ignoreCase = true) || tool.tab.label.contains(trimmed, ignoreCase = true)) score += 5
                    score
                }.map { it.first }
            }
        }
    }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ── Top Header Search Bar ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ms_thin_arrow_back),
                        contentDescription = stringResource(R.string.tool_search_close_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.tool_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ms_thin_search),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = searchQuery.isNotEmpty(),
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_ms_thin_close),
                                    contentDescription = stringResource(R.string.cd_clear_search),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { keyboardController?.hide() }
                    ),
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // ── Tool List or Empty State ──
            if (filteredTools.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_ms_thin_search),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.tool_search_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = stringResource(R.string.tool_search_empty_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = filteredTools,
                        key = { it.id }
                    ) { tool ->
                        ToolListItem(
                            tool = tool,
                            onClick = {
                                onSelectTool(tool.tab, tool.id)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Overload accepting [onToolSelected] callback matching alternative plan invocation signatures.
 */
@Composable
fun ToolSearchSheet(
    onToolSelected: (EditorTab, Any?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") marker: Unit = Unit
) = ToolSearchSheet(
    onSelectTool = { tab, id -> onToolSelected(tab, id) },
    onDismiss = onDismiss,
    modifier = modifier
)

@Composable
private fun ToolListItem(
    tool: EditorToolItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val toolName = localizedToolName(tool)
    val toolDescription = localizedToolDescription(tool)
    val tabLabel = localizedTabLabel(tool.tab)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Squircle icon container
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(id = tool.iconRes),
                        contentDescription = toolName,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Tool label and description
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = toolName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = toolDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Category Tab Badge
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.clip(CircleShape)
            ) {
                Text(
                    text = tabLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun localizedTabLabel(tab: EditorTab): String = when (tab) {
    EditorTab.AUTO -> stringResource(R.string.editor_tab_suggestions)
    EditorTab.CROP -> stringResource(R.string.editor_tab_crop)
    EditorTab.ADJUST -> stringResource(R.string.editor_tab_adjust)
    EditorTab.FILTERS -> stringResource(R.string.editor_tab_filters)
    EditorTab.MARKUP -> stringResource(R.string.editor_tab_markup)
    EditorTab.MORE -> stringResource(R.string.editor_tab_more)
}

@Composable
private fun localizedToolName(tool: EditorToolItem): String {
    @StringRes val res = when (tool.id) {
        "auto_enhance" -> R.string.preset_enhance
        "auto_dynamic" -> R.string.preset_dynamic
        "crop_aspect" -> R.string.tool_name_crop_aspect
        "straighten" -> R.string.editor_crop_straighten
        "rotate" -> R.string.editor_crop_rotate
        "mirror" -> R.string.editor_crop_mirror
        "perspective" -> R.string.editor_perspective
        "reset_crop" -> R.string.tool_name_reset_crop
        "brightness" -> R.string.editor_adjust_brightness
        "contrast" -> R.string.editor_adjust_contrast
        "tone" -> R.string.editor_adjust_tone_hdr
        "white_point" -> R.string.editor_adjust_white_point
        "highlights" -> R.string.editor_adjust_highlights
        "shadows" -> R.string.editor_adjust_shadows
        "black_point" -> R.string.editor_adjust_black_point
        "saturation" -> R.string.editor_adjust_saturation
        "warmth" -> R.string.editor_adjust_warmth
        "tint" -> R.string.editor_adjust_tint
        "skin_tone" -> R.string.editor_adjust_skin_tone
        "blue_tone" -> R.string.editor_adjust_deep_blue
        "vignette" -> R.string.editor_adjust_vignette
        "filters_overview" -> R.string.editor_tab_filters
        "filter_original" -> R.string.editor_action_original
        "filter_lite" -> R.string.filter_lite
        "filter_playa" -> R.string.filter_playa
        "filter_honey" -> R.string.filter_honey
        "filter_isla" -> R.string.filter_isla
        "filter_desert" -> R.string.filter_desert
        "filter_clay" -> R.string.filter_clay
        "filter_palma" -> R.string.filter_palma
        "filter_metro" -> R.string.filter_metro
        "filter_eiffel" -> R.string.filter_eiffel
        "filter_modena" -> R.string.filter_modena
        "filter_breeze" -> R.string.filter_breeze
        "filter_vogue" -> R.string.filter_vogue
        "filter_onyx" -> R.string.filter_onyx
        "markup_pen" -> R.string.editor_markup_pen
        "markup_highlighter" -> R.string.editor_markup_highlighter
        "markup_arrow" -> R.string.editor_markup_arrow
        "markup_eraser" -> R.string.editor_markup_eraser
        "markup_redact" -> R.string.editor_markup_redact
        "markup_text" -> R.string.editor_markup_text
        else -> null
    }
    return if (res != null) stringResource(res) else tool.name
}

@Composable
private fun localizedToolDescription(tool: EditorToolItem): String {
    @StringRes val res = when (tool.id) {
        "auto_enhance" -> R.string.tool_desc_auto_enhance
        "auto_dynamic" -> R.string.tool_desc_auto_dynamic
        "crop_aspect" -> R.string.tool_desc_crop_aspect
        "straighten" -> R.string.tool_desc_straighten
        "rotate" -> R.string.tool_desc_rotate
        "mirror" -> R.string.tool_desc_mirror
        "perspective" -> R.string.tool_desc_perspective
        "reset_crop" -> R.string.tool_desc_reset_crop
        "brightness" -> R.string.tool_desc_brightness
        "contrast" -> R.string.tool_desc_contrast
        "tone" -> R.string.tool_desc_tone
        "white_point" -> R.string.tool_desc_white_point
        "highlights" -> R.string.tool_desc_highlights
        "shadows" -> R.string.tool_desc_shadows
        "black_point" -> R.string.tool_desc_black_point
        "saturation" -> R.string.tool_desc_saturation
        "warmth" -> R.string.tool_desc_warmth
        "tint" -> R.string.tool_desc_tint
        "skin_tone" -> R.string.tool_desc_skin_tone
        "blue_tone" -> R.string.tool_desc_blue_tone
        "vignette" -> R.string.tool_desc_vignette
        "filters_overview" -> R.string.tool_desc_filters_overview
        "filter_original" -> R.string.tool_desc_filter_original
        "filter_lite" -> R.string.tool_desc_filter_lite
        "filter_playa" -> R.string.tool_desc_filter_playa
        "filter_honey" -> R.string.tool_desc_filter_honey
        "filter_isla" -> R.string.tool_desc_filter_isla
        "filter_desert" -> R.string.tool_desc_filter_desert
        "filter_clay" -> R.string.tool_desc_filter_clay
        "filter_palma" -> R.string.tool_desc_filter_palma
        "filter_metro" -> R.string.tool_desc_filter_metro
        "filter_eiffel" -> R.string.tool_desc_filter_eiffel
        "filter_modena" -> R.string.tool_desc_filter_modena
        "filter_breeze" -> R.string.tool_desc_filter_breeze
        "filter_vogue" -> R.string.tool_desc_filter_vogue
        "filter_onyx" -> R.string.tool_desc_filter_onyx
        "markup_pen" -> R.string.tool_desc_markup_pen
        "markup_highlighter" -> R.string.tool_desc_markup_highlighter
        "markup_arrow" -> R.string.tool_desc_markup_arrow
        "markup_eraser" -> R.string.tool_desc_markup_eraser
        "markup_redact" -> R.string.tool_desc_markup_redact
        "markup_text" -> R.string.tool_desc_markup_text
        else -> null
    }
    return if (res != null) stringResource(res) else tool.description
}
