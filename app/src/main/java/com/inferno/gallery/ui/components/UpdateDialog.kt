@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.inferno.gallery.ui.components

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import com.inferno.gallery.ui.theme.WavyProgressTokens
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.toPath
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.OfficialM3Shapes
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeExtraLargeIncreased
import com.inferno.gallery.ui.theme.ShapeExtraSmall
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.pressScale
import com.inferno.gallery.update.UpdateManager
import com.inferno.gallery.update.UpdateState

data class ChangelogSection(
    val title: String,
    val iconRes: Int,
    val shape: Shape = OfficialM3Shapes.Clover4Leaf,
    val items: List<String>
)

private val EMOJI_AND_SYMBOLS_REGEX = Regex(
    """[\p{So}\p{Sk}\uFE0F\u200D\u20E3]|[\uD83C-\uDBFF\uDC00-\uDFFF]|[\u2600-\u27BF]"""
)

internal fun stripEmojis(text: String): String {
    return text.replace(EMOJI_AND_SYMBOLS_REGEX, "")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

internal fun resolveSectionIconAndShape(title: String): Pair<Int, Shape> {
    val t = title.lowercase()
    return when {
        t.contains("people") || t.contains("face") || t.contains("person") ->
            R.drawable.ic_ms_person to OfficialM3Shapes.Cookie12Sided

        t.contains("edit") || t.contains("markup") || t.contains("paint") || t.contains("draw") || t.contains("annotation") ->
            R.drawable.ic_ms_edit to OfficialM3Shapes.Burst

        t.contains("notification") || t.contains("alert") || t.contains("schedule") ->
            R.drawable.ic_ms_schedule to OfficialM3Shapes.Sunny

        t.contains("fix") || t.contains("bug") || t.contains("crash") || t.contains("stability") || t.contains("issue") ->
            R.drawable.ic_ms_bug_report to OfficialM3Shapes.Cookie7Sided

        t.contains("privacy") || t.contains("vault") || t.contains("secure") || t.contains("safety") || t.contains("lock") ->
            R.drawable.ic_ms_shield_lock to OfficialM3Shapes.Clover4Leaf

        t.contains("perf") || t.contains("speed") || t.contains("fast") || t.contains("search") || t.contains("index") ->
            R.drawable.ic_ms_bolt to OfficialM3Shapes.Boom

        t.contains("album") || t.contains("pin") || t.contains("folder") ->
            R.drawable.ic_ms_photo_album to OfficialM3Shapes.Cookie9Sided

        t.contains("view") || t.contains("fullscreen") || t.contains("player") ->
            R.drawable.ic_ms_visibility to OfficialM3Shapes.SoftBurst

        t.contains("font") || t.contains("type") ->
            R.drawable.ic_ms_text_fields to OfficialM3Shapes.SoftBoom

        t.contains("layout") || t.contains("grid") || t.contains("mosaic") ->
            R.drawable.ic_ms_grid_view to OfficialM3Shapes.PuffyDiamond

        t.contains("favorite") ->
            R.drawable.ic_ms_favorite_filled to OfficialM3Shapes.Heart

        else ->
            R.drawable.ic_ms_auto_fix_high to OfficialM3Shapes.Clover8Leaf
    }
}

internal fun parseChangelog(raw: String): List<ChangelogSection> {
    if (raw.isBlank()) return emptyList()

    val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    val hasSectionHeaders = lines.any { it.startsWith("#") || it.startsWith("**Features") || it.startsWith("**Bug Fixes") }

    if (hasSectionHeaders) {
        val sections = mutableListOf<ChangelogSection>()
        var currentTitle: String? = null
        val currentItems = mutableListOf<String>()

        fun flushSection() {
            val title = currentTitle ?: return
            val lowerTitle = title.lowercase()
            // Ignore APK downloads, checksums, and assets sections in update notes
            if (lowerTitle.contains("apk") || lowerTitle.contains("download") || lowerTitle.contains("checksum") || lowerTitle.contains("asset")) {
                currentItems.clear()
                return
            }
            if (currentItems.isNotEmpty()) {
                val (iconRes, shape) = resolveSectionIconAndShape(title)
                sections.add(ChangelogSection(title, iconRes, shape, currentItems.toList()))
                currentItems.clear()
            }
        }

        for (line in lines) {
            val isHeader = line.startsWith("#") || (line.startsWith("**") && line.endsWith("**") && line.length < 50)
            if (isHeader) {
                flushSection()
                val rawTitle = line.trim('#', '*', ' ').replace("**", "").trim()
                currentTitle = stripEmojis(rawTitle)
            } else {
                val cleaned = cleanChangelogItem(line)
                if (cleaned.isNotBlank() && !isIgnoredLine(cleaned)) {
                    currentItems.add(cleaned)
                }
            }
        }
        flushSection()
        val isGenericTitle = { t: String ->
            val lower = t.lowercase()
            lower.contains("what's changed") || lower.contains("whats changed") || lower.contains("release note") ||
                lower.contains("changelog") || lower.contains("highlights") || lower.contains("what’s new") || lower.contains("whats new")
        }
        if (sections.isNotEmpty() && !sections.all { isGenericTitle(it.title) }) {
            return sections
        }
    }

    val features = mutableListOf<String>()
    val fixes = mutableListOf<String>()
    val other = mutableListOf<String>()

    for (line in lines) {
        if (line.startsWith("#") || (line.startsWith("**") && line.endsWith("**") && line.length < 50)) continue
        val cleaned = cleanChangelogItem(line)
        if (cleaned.isBlank() || isIgnoredLine(cleaned)) continue

        val lower = cleaned.lowercase()
        when {
            lower.startsWith("fix") || lower.contains("bug") || lower.contains("crash") ||
            lower.contains("resolve") || lower.contains("issue") || lower.contains("error") -> {
                fixes.add(cleaned)
            }
            lower.startsWith("feat") || lower.startsWith("add") || lower.startsWith("new") ||
            lower.contains("redesign") || lower.contains("support") || lower.contains("implement") -> {
                features.add(cleaned)
            }
            else -> {
                other.add(cleaned)
            }
        }
    }

    val result = mutableListOf<ChangelogSection>()
    if (features.isNotEmpty()) {
        result.add(
            ChangelogSection(
                title = "Features & Enhancements",
                iconRes = R.drawable.ic_ms_auto_fix_high,
                shape = OfficialM3Shapes.Clover8Leaf,
                items = features
            )
        )
    }
    if (fixes.isNotEmpty()) {
        result.add(
            ChangelogSection(
                title = "Fixes & Improvements",
                iconRes = R.drawable.ic_ms_bug_report,
                shape = OfficialM3Shapes.Cookie7Sided,
                items = fixes
            )
        )
    }
    if (other.isNotEmpty()) {
        val title = if (result.isEmpty()) "What's New" else "Other Changes"
        val icon = if (result.isEmpty()) R.drawable.ic_ms_auto_fix_high else R.drawable.ic_ms_description
        val shape = if (result.isEmpty()) OfficialM3Shapes.Clover8Leaf else OfficialM3Shapes.Clover4Leaf
        result.add(ChangelogSection(title, icon, shape, other))
    }

    return result
}

internal fun cleanChangelogItem(line: String): String {
    var s = line.trim()
    s = s.replace(Regex("""^[\*\-\+•]\s*"""), "")
    s = s.replace("**", "")
    s = stripEmojis(s)
    s = s.replace(Regex("""\s+by\s+@[\w\-]+(\s+in\s+#\d+)?""", RegexOption.IGNORE_CASE), "")
    return s.trim()
}

internal fun isIgnoredLine(line: String): Boolean {
    val l = line.trim().lowercase()
    if (l.isEmpty() || l.all { it == '-' || it == '=' || it == '*' || it == '_' }) return true
    return l.contains("full changelog") ||
        l.contains("/compare/") ||
        l.startsWith("https://github.com/") ||
        l.startsWith("http://") ||
        l.contains(".apk") ||
        l.contains("apk download") ||
        l.contains("checksum") ||
        l.contains("sha256") ||
        l.contains("recommended for") ||
        l.contains("standalone build") ||
        l.contains("legacy support") ||
        l.contains("emulators and devices")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateDialog(
    featurePreview: (@Composable () -> Unit)? = null
) {
    val updateState by UpdateManager.state.collectAsState()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()

    if (updateState is UpdateState.Idle) return
    if (updateState is UpdateState.Checking && !(updateState as UpdateState.Checking).manual) return

    BasicAlertDialog(
        onDismissRequest = {
            if (updateState !is UpdateState.Downloading) {
                UpdateManager.dismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val isUpdateAvailable = updateState is UpdateState.UpdateAvailable
        val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        val innerTileColor = if (isLightTheme) {
            lerp(Color.White, MaterialTheme.colorScheme.surfaceContainerLow, 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }

        Surface(
            modifier = if (isUpdateAvailable) {
                Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(28.dp))
            } else {
                Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .clip(ShapeExtraLarge)
            },
            shape = if (isUpdateAvailable) RoundedCornerShape(28.dp) else ShapeExtraLarge,
            color = if (isUpdateAvailable) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            border = if (isUpdateAvailable) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
            tonalElevation = if (isUpdateAvailable) 4.dp else 6.dp
        ) {
            Column(
                modifier = (if (isUpdateAvailable) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 620.dp)
                        .padding(6.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.XL, vertical = SpacingTokens.XL)
                }).animateContentSize(MotionTokens.gentleSpring()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isUpdateAvailable) Arrangement.spacedBy(6.dp) else Arrangement.Top
            ) {
                when (val state = updateState) {
                    is UpdateState.Checking -> {
                        Surface(
                            shape = OfficialM3Shapes.Clover4Leaf,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                ContainedLoadingIndicator(
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        Text(
                            text = stringResource(R.string.update_dialog_checking),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                        Text(
                            text = stringResource(R.string.update_dialog_connecting),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    is UpdateState.UpdateAvailable -> {
                        val info = state.info
                        val sections = remember(info.changelog) { parseChangelog(info.changelog) }
                        val changelogItems = remember(sections) { sections.flatMap { it.items } }
                        val hasChangelog = changelogItems.isNotEmpty()

                        // Top Segment: Split editorial release metadata + 1A layered tonal device artwork
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 22.dp,
                                topEnd = 22.dp,
                                bottomStart = 10.dp,
                                bottomEnd = 10.dp
                            ),
                            color = innerTileColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .defaultMinSize(minHeight = 152.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(0.54f)
                                        .align(Alignment.CenterVertically)
                                        .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    @OptIn(ExperimentalLayoutApi::class)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = ShapeFull,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = info.latestVersion,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (info.apkSizeBytes > 0) {
                                            Surface(
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                border = BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                                                )
                                            ) {
                                                Text(
                                                    text = Formatter.formatShortFileSize(context, info.apkSizeBytes),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = stringResource(R.string.update_dialog_available),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontSize = 18.sp,
                                            lineHeight = 22.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${info.currentVersion} → ${info.latestVersion}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (info.releasePageUrl.isNotBlank()) {
                                            Surface(
                                                onClick = { uriHandler.openUri(info.releasePageUrl) },
                                                shape = ShapeFull,
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .pressScale()
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.fillMaxSize()
                                                ) {
                                                    Icon(
                                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_open_in_new),
                                                        contentDescription = stringResource(R.string.update_dialog_open_release_cd),
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                UpdateAvailableHeroArtwork(
                                    isLightTheme = isLightTheme,
                                    modifier = Modifier
                                        .weight(0.46f)
                                        .fillMaxHeight()
                                )
                            }
                        }

                        // Optional Compose-animated feature spotlight segment
                        AnimatedVisibility(
                            visible = featurePreview != null,
                            enter = fadeIn(MotionTokens.fastEffectsSpec()) + expandVertically(MotionTokens.gentleSpring()),
                            exit = fadeOut(MotionTokens.fastEffectsSpec()) + shrinkVertically(MotionTokens.gentleSpring())
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = innerTileColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    featurePreview?.invoke()
                                }
                            }
                        }

                        // Middle Segment: Scrollable "What's New" bulleted changelog
                        if (hasChangelog) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = innerTileColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.update_dialog_whats_new),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 260.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(changelogItems) { item ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = "•",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = item,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Segment: Split pill actions
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 10.dp,
                                topEnd = 10.dp,
                                bottomStart = 22.dp,
                                bottomEnd = 22.dp
                            ),
                            color = innerTileColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { UpdateManager.dismiss() },
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .height(46.dp)
                                        .pressScale(),
                                    shape = ShapeFull,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Text(
                                        text = stringResource(R.string.update_dialog_later),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }

                                Button(
                                    onClick = {
                                        UpdateManager.downloadAndInstall(context, info, coroutineScope)
                                    },
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(46.dp)
                                        .pressScale(),
                                    shape = ShapeFull,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                        contentDescription = null,
                                        modifier = Modifier.size(IconSizeTokens.S)
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.XS))
                                    Text(
                                        text = stringResource(R.string.update_dialog_update_now),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }
                    }

                    is UpdateState.Downloading -> {
                        val animatedProgress by animateFloatAsState(
                            targetValue = state.progress,
                            animationSpec = MotionTokens.snappySpring(),
                            label = "download_progress"
                        )

                        val infiniteTransition = rememberInfiniteTransition(label = "download_pulse")
                        val pulseScale by infiniteTransition.animateFloat(
                            initialValue = 0.96f,
                            targetValue = 1.04f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(2400, easing = MotionTokens.StandardEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "pulse_scale"
                        )

                        Surface(
                            shape = OfficialM3Shapes.Clover4Leaf,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .size(64.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(IconSizeTokens.XL)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        Text(
                            text = stringResource(R.string.update_dialog_downloading),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                        ) {
                            Text(
                                text = "${(state.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${Formatter.formatShortFileSize(context, state.downloadedBytes)} / ${Formatter.formatShortFileSize(context, state.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(SpacingTokens.L))

                        LinearWavyProgressIndicator(
                            progress = { animatedProgress },
                            wavelength = WavyProgressTokens.LinearWavelength,
                            waveSpeed = WavyProgressTokens.CalmWaveSpeed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )

                        Spacer(modifier = Modifier.height(SpacingTokens.L))

                        TextButton(
                            onClick = { UpdateManager.dismiss() },
                            modifier = Modifier.pressScale(),
                            shape = ShapeFull
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        Surface(
                            shape = OfficialM3Shapes.Cookie9Sided,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check_circle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(IconSizeTokens.XL)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        Text(
                            text = stringResource(R.string.update_dialog_ready),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                        Text(
                            text = stringResource(R.string.update_dialog_ready_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.L))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.S)
                        ) {
                            TextButton(
                                onClick = { UpdateManager.dismiss() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pressScale(),
                                shape = ShapeFull
                            ) {
                                Text(
                                    text = stringResource(R.string.update_dialog_later),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Button(
                                onClick = { UpdateManager.installApk(context, state.apkFile) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .pressScale(),
                                shape = ShapeFull,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(IconSizeTokens.M)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.XS))
                                Text(
                                    text = stringResource(R.string.update_dialog_install_now),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }

                    is UpdateState.UpToDate -> {
                        Surface(
                            shape = OfficialM3Shapes.Clover4Leaf,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_check_circle),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(IconSizeTokens.XL)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        Text(
                            text = stringResource(R.string.update_dialog_uptodate_title),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                        Text(
                            text = stringResource(R.string.update_dialog_uptodate_sub, state.currentVersion),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = SpacingTokens.S)
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        FilledTonalButton(
                            onClick = { UpdateManager.dismiss() },
                            shape = ShapeFull,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .pressScale()
                        ) {
                            Text(
                                text = stringResource(R.string.update_dialog_ok),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    is UpdateState.Error -> {
                        Surface(
                            shape = OfficialM3Shapes.Cookie9Sided,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_info),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(IconSizeTokens.XL)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        Text(
                            text = stringResource(R.string.update_dialog_error_title),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.XS))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = SpacingTokens.S)
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.L))
                        FilledTonalButton(
                            onClick = { UpdateManager.dismiss() },
                            shape = ShapeFull,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .pressScale()
                        ) {
                            Text(
                                text = stringResource(R.string.update_dialog_dismiss),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    else -> {}
                }
            }
        }
    }
}

/**
 * Right-anchored Material 3 Expressive artwork (Design 1A) for [UpdateState.UpdateAvailable]:
 * two solid tonal contour layers behind an angled device preview and a scalloped upgrade seal.
 */
@Composable
private fun UpdateAvailableHeroArtwork(
    isLightTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val contourOuterColor = if (isLightTheme) {
        colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
    } else {
        colorScheme.surfaceContainerHighest.copy(alpha = 0.78f)
    }
    val contourInnerColor = colorScheme.primaryContainer.copy(alpha = if (isLightTheme) 0.56f else 0.52f)
    val chassisFillColor = colorScheme.surfaceContainerLowest
    val chassisBorderColor = colorScheme.outlineVariant.copy(alpha = if (isLightTheme) 0.45f else 0.34f)
    val screenFillColor = if (isLightTheme) colorScheme.surfaceContainerLow else colorScheme.surfaceContainerHighest
    val speakerColor = colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
    val heroPhotoBg = colorScheme.primaryContainer
    val heroSunColor = lerp(colorScheme.tertiary, Color(0xFFE4C58F), 0.55f)
    val heroMountainColor = colorScheme.primary.copy(alpha = 0.86f)
    val subTileLeftColor = colorScheme.surfaceContainerHigh
    val subTileLeftAccent = colorScheme.tertiary.copy(alpha = 0.72f)
    val subTileRightColor = colorScheme.tertiaryContainer
    val subTileRightAccent = colorScheme.tertiary.copy(alpha = 0.78f)
    val badgeFillColor = colorScheme.primary
    val badgeIconColor = colorScheme.onPrimary

    val rawCookiePath = remember { MaterialShapes.Cookie9Sided.toPath() }

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1A Layered tonal contour steps (solid fills, zero strokes/rings)
        val contour1 = Path().apply {
            moveTo(w * 0.06f, h)
            cubicTo(w * 0.22f, h * 0.58f, w * 0.52f, h * 0.34f, w * 0.86f, h * 0.12f)
            lineTo(w, h * 0.04f)
            lineTo(w, h)
            close()
        }
        drawPath(path = contour1, color = contourOuterColor)

        val contour2 = Path().apply {
            moveTo(w * 0.30f, h)
            cubicTo(w * 0.46f, h * 0.66f, w * 0.70f, h * 0.46f, w, h * 0.28f)
            lineTo(w, h)
            close()
        }
        drawPath(path = contour2, color = contourInnerColor)

        // Angled phone chassis framing miniature Photon bento preview
        val phoneW = (w * 0.56f).coerceIn(72.dp.toPx(), 92.dp.toPx())
        val phoneH = phoneW * 1.66f
        val phoneX = w * 0.25f
        val phoneY = h * 0.18f

        rotate(degrees = 8f, pivot = Offset(phoneX, phoneY)) {
            val outerCorner = CornerRadius(16.dp.toPx())

            // Ambient elevation shadow layers
            drawRoundRect(
                color = Color.Black.copy(alpha = if (isLightTheme) 0.07f else 0.18f),
                topLeft = Offset(phoneX + 1.dp.toPx(), phoneY + 7.dp.toPx()),
                size = Size(phoneW + 2.dp.toPx(), phoneH + 2.dp.toPx()),
                cornerRadius = outerCorner
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = if (isLightTheme) 0.11f else 0.26f),
                topLeft = Offset(phoneX + 1.dp.toPx(), phoneY + 4.dp.toPx()),
                size = Size(phoneW, phoneH),
                cornerRadius = outerCorner
            )

            // Outer bezel + crisp hairline rim
            drawRoundRect(
                color = chassisFillColor,
                topLeft = Offset(phoneX, phoneY),
                size = Size(phoneW, phoneH),
                cornerRadius = outerCorner
            )
            drawRoundRect(
                color = chassisBorderColor,
                topLeft = Offset(phoneX, phoneY),
                size = Size(phoneW, phoneH),
                cornerRadius = outerCorner,
                style = Stroke(width = 1.3.dp.toPx())
            )

            // Inner display surface
            val bezel = 4.5.dp.toPx()
            val screenX = phoneX + bezel
            val screenY = phoneY + bezel
            val screenW = phoneW - bezel * 2f
            val screenH = phoneH - bezel * 2f
            drawRoundRect(
                color = screenFillColor,
                topLeft = Offset(screenX, screenY),
                size = Size(screenW, screenH),
                cornerRadius = CornerRadius(12.dp.toPx())
            )

            // Top speaker pill
            val pillW = phoneW * 0.32f
            val pillH = 3.2.dp.toPx()
            drawRoundRect(
                color = speakerColor,
                topLeft = Offset(phoneX + (phoneW - pillW) * 0.5f, screenY + 4.5.dp.toPx()),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH * 0.5f)
            )

            // Featured hero photo tile inside phone screen
            val contentPad = 5.dp.toPx()
            val photoX = screenX + contentPad
            val photoY = screenY + 13.dp.toPx()
            val photoW = screenW - contentPad * 2f
            val photoH = phoneW * 0.44f
            val photoRadius = 8.dp.toPx()
            val heroClip = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = photoX,
                        top = photoY,
                        right = photoX + photoW,
                        bottom = photoY + photoH,
                        cornerRadius = CornerRadius(photoRadius)
                    )
                )
            }

            clipPath(heroClip) {
                drawRect(
                    color = heroPhotoBg,
                    topLeft = Offset(photoX, photoY),
                    size = Size(photoW, photoH)
                )
                drawCircle(
                    color = heroSunColor,
                    radius = photoH * 0.155f,
                    center = Offset(photoX + photoW * 0.75f, photoY + photoH * 0.30f)
                )
                val peaks = Path().apply {
                    moveTo(photoX, photoY + photoH)
                    lineTo(photoX + photoW * 0.28f, photoY + photoH * 0.50f)
                    lineTo(photoX + photoW * 0.52f, photoY + photoH * 0.78f)
                    lineTo(photoX + photoW * 0.72f, photoY + photoH * 0.56f)
                    lineTo(photoX + photoW, photoY + photoH)
                    close()
                }
                drawPath(path = peaks, color = heroMountainColor)
            }

            // Bottom 2-column thumbnail bento tiles
            val tileGap = 3.5.dp.toPx()
            val tileY = photoY + photoH + tileGap
            val tileSize = (photoW - tileGap) * 0.5f
            val tileCorner = 6.dp.toPx()

            drawRoundRect(
                color = subTileLeftColor,
                topLeft = Offset(photoX, tileY),
                size = Size(tileSize, tileSize),
                cornerRadius = CornerRadius(tileCorner)
            )
            drawCircle(
                color = subTileLeftAccent,
                radius = tileSize * 0.21f,
                center = Offset(photoX + tileSize * 0.5f, tileY + tileSize * 0.44f)
            )

            val rightTileX = photoX + tileSize + tileGap
            val rightTileClip = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = rightTileX,
                        top = tileY,
                        right = rightTileX + tileSize,
                        bottom = tileY + tileSize,
                        cornerRadius = CornerRadius(tileCorner)
                    )
                )
            }
            clipPath(rightTileClip) {
                drawRect(
                    color = subTileRightColor,
                    topLeft = Offset(rightTileX, tileY),
                    size = Size(tileSize, tileSize)
                )
                val hill = Path().apply {
                    moveTo(rightTileX + tileSize * 0.10f, tileY + tileSize)
                    cubicTo(
                        rightTileX + tileSize * 0.28f, tileY + tileSize * 0.48f,
                        rightTileX + tileSize * 0.72f, tileY + tileSize * 0.48f,
                        rightTileX + tileSize * 0.90f, tileY + tileSize
                    )
                    close()
                }
                drawPath(path = hill, color = subTileRightAccent)
            }
        }

        // Scalloped Material 3 Expressive Cookie9Sided upgrade seal drawn directly in Canvas
        // (avoids onSizeChanged re-layout feedback loops inside IntrinsicSize.Min Rows).
        val badgePx = 44.dp.toPx()
        val badgeX = (w * 0.25f - badgePx * 0.54f).coerceAtLeast(0f)
        val badgeY = (h * 0.18f - badgePx * 0.28f).coerceAtLeast(4.dp.toPx())
        val bounds = android.graphics.RectF()
        val scaledAndroidPath = android.graphics.Path(rawCookiePath)
        scaledAndroidPath.computeBounds(bounds, true)
        val matrix = android.graphics.Matrix().apply {
            postTranslate(-bounds.left, -bounds.top)
            val sx = if (bounds.width() > 0f) badgePx / bounds.width() else 1f
            val sy = if (bounds.height() > 0f) badgePx / bounds.height() else 1f
            postScale(sx, sy)
            postTranslate(badgeX, badgeY)
        }
        scaledAndroidPath.transform(matrix)

        val shadowAndroidPath = android.graphics.Path(scaledAndroidPath)
        shadowAndroidPath.offset(0f, 3.dp.toPx())
        drawPath(
            path = shadowAndroidPath.asComposePath(),
            color = Color.Black.copy(alpha = if (isLightTheme) 0.14f else 0.30f)
        )
        drawPath(
            path = scaledAndroidPath.asComposePath(),
            color = badgeFillColor
        )

        val iconSize = 20.dp.toPx()
        val iconLeft = badgeX + (badgePx - iconSize) * 0.5f
        val iconTop = badgeY + (badgePx - iconSize) * 0.5f
        val cx = iconLeft + iconSize * 0.5f
        val topY = iconTop + iconSize * 0.16f
        val bottomY = iconTop + iconSize * 0.84f
        val wing = iconSize * 0.27f
        val arrowStroke = Stroke(
            width = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        drawLine(
            color = badgeIconColor,
            start = Offset(cx, bottomY),
            end = Offset(cx, topY),
            strokeWidth = arrowStroke.width,
            cap = StrokeCap.Round
        )
        val chevron = Path().apply {
            moveTo(cx - wing, topY + wing)
            lineTo(cx, topY)
            lineTo(cx + wing, topY + wing)
        }
        drawPath(path = chevron, color = badgeIconColor, style = arrowStroke)
    }
}
