package com.inferno.gallery.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.inferno.gallery.BuildConfig
import com.inferno.gallery.R
import com.inferno.gallery.data.network.UpdateInfo
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeExtraLarge
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import kotlinx.coroutines.delay

// ── Update Log Data (newest first; keep in sync with each release) ─────────────

data class UpdateLogEntry(
    val versionName: String,
    val buildCode: Int,
    val date: String,
    val changes: List<String>,
    val isBeta: Boolean = false
)

val UpdateLogEntries = listOf(
    UpdateLogEntry(
        versionName = "4.4.5",
        buildCode = 23,
        date = "Dec 24, 2026",
        changes = listOf(
            "Subject Cutout: Press and hold any photo to lift the main subject with Copy, Save, and Share pills",
            "Automatic QR & Barcode Link Detection: Floating pill near detected codes with Open and Copy actions",
            "App Icon Switcher: Choose between 5 home screen icon styles in Settings → Look & Feel",
            "Separate Same-Name Albums & Merge Toggle: Folders sharing a name show separately with parent labels and a merge toggle",
            "Keep Screen Awake During Video Playback: Prevented screen timeout while watching, trimming, or extracting frames",
            "Trash Ordered by Deletion Time, accurate Move/Copy destinations, preserved People links on move, and search deletion fixes",
            "Indexing improvements: Automatic rescan of edited photos and instant pause updates — thanks @skhahehe (#115)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.4.4",
        buildCode = 22,
        date = "Dec 12, 2026",
        changes = listOf(
            "Select an entire day (#98): One-tap day toggle in selection mode",
            "Expandable navigation dock with Active Label mode and live preview (#95)",
            "Full 0–16 dp thumbnail corner radius range (#94) and tablet layout polish (#93)",
            "Fixed HyperOS & Motion Photo v2 playback (#96) and excluded sub-folder sync (#92)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.4.3",
        buildCode = 21,
        date = "Dec 10, 2026",
        changes = listOf(
            "Folder & sub-folder exclusions (#92), Video Editor (#90), and adaptive tablet layouts (#87)",
            "Timeline year chips when scrubbing the fast-scroll thumb",
            "Fixed Private Space previews/restore (#84, #89) and viewer memory stability (#91)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.4.2",
        buildCode = 20,
        date = "Dec 7, 2026",
        changes = listOf(
            "Sharper 2–4 column grid thumbnails (#78) and timeline sort responsiveness fix",
            "Chunked Private Space encryption (#77) and Trash visibility fix (#81)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.4.1",
        buildCode = 19,
        date = "Dec 5, 2026",
        changes = listOf(
            "People & faces now scans photos only by default so item counts stay consistent (#79)",
            "Added an opt-in Scan videos (≤15m) toggle under People & faces",
            "Fixed Smart Search and People progress counters staying stale after pausing or changing settings"
        )
    ),
    UpdateLogEntry(
        versionName = "4.4.0",
        buildCode = 18,
        date = "Dec 4, 2026",
        changes = listOf(
            "Replaced Google ML Kit with PaddleOCR v5 for live viewer text selection (#55)",
            "Search match spotlight briefly dims the image to highlight matched words",
            "Upgraded face detection to YuNet with group-shot tiling & video scanning",
            "One-tap Empty Trash button with confirmation (#70)",
            "Updated People and Places from carousels to cleaner cards",
            "Simplified & Traditional Chinese translations, Italian updates (#67), and search folder clarity (#68)",
            "Fixed video playback & long-screenshot zoom crashes (#58, #72, #73)",
            "Fixed Vault & excluded folder leaks, Trash expiry timing, and worker stability (#71, #74, #75)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.3.1",
        buildCode = 17,
        date = "Nov 24, 2026",
        changes = listOf(
            "Simplified viewer Photo Stack bar with menu actions",
            "Fixed KDE Connect & system share compatibility (#61)",
            "Fixed Photo Stack multi-photo deletion and RAW/DNG orientation"
        )
    ),
    UpdateLogEntry(
        versionName = "4.3.0",
        buildCode = 16,
        date = "Nov 23, 2026",
        changes = listOf(
            "Video Trimmer & Frame Extractor in media viewer (#52)",
            "Photo Stacks grouping and Smart Clean Up duplicate cleaner (#51)",
            "Combined Timeline Search & metadata filter bar (#53)"
        )
    ),
    UpdateLogEntry(
        versionName = "4.2.0",
        buildCode = 14,
        date = "Nov 18, 2026",
        changes = listOf(
            "Redesigned Photo Map with 3-stop sheet, circular pins, search, place chips & map styles (#48)",
            "Per-feature AI indexing folder include/exclude controls & automatic index cleanup (#46)",
            "Settings JSON backup & restore and configurable default startup tab",
            "Upgraded Stories carousel to taller portrait cards with indicator pills (#47)",
            "Upgraded Editorial Mosaic to pure-square Date-Grid Hero layout",
            "Improved Smart Search noise rejection and Face Recognition clustering accuracy"
        )
    ),
    UpdateLogEntry(
        versionName = "4.1.0",
        buildCode = 13,
        date = "Nov 17, 2026",
        changes = listOf(
            "App Lock with Fingerprint / Biometrics and 4-digit PIN protection (#42)",
            "Persistent Private Space storage (.PhotonPrivateSpace) across data resets & reinstalls",
            "Private Space timeline pinch-to-zoom, date headers, drag-to-select & paging viewer",
            "Redesigned smooth ambient viewer blur background (#45) and Mosaic hero transitions",
            "Fixed viewer horizontal swipe stalling on first photo in Photos & Albums (#44)",
            "Unified Settings category navigation, predictive back, and Layered Tool Pills"
        )
    ),
    UpdateLogEntry(
        versionName = "4.0.0",
        buildCode = 12,
        date = "Nov 16, 2026",
        changes = listOf(
            "Dedicated Collections tab with People, Places, Documents, and Utilities",
            "Customizable viewer & multi-select toolbars with layered concentric pills",
            "Day, Month, and Year timeline grouping, Pinned Albums shelf, and album deletion",
            "Ultra HDR display, Motion Photos & frame extraction, and in-vault Private Space viewer",
            "Collage & Stitch Studio presets, frames, backdrops, and pitch-black studio theme",
            "Smart Search upgraded to MobileCLIP2-S2 with Spanish & Italian translations"
        )
    ),
    UpdateLogEntry(
        versionName = "3.0.0",
        buildCode = 11,
        date = "Oct 31, 2026",
        changes = listOf(
            "Offline People & Face Grouping with automatic clustering and merge suggestions",
            "Documents smart classification hub across 7 document categories",
            "Photo Editor markup paint, blur redaction, text annotations, and crop overhaul",
            "Byte-level EXIF/XMP/IPTC metadata sanitization and orientation normalization",
            "Viewer filmstrip pinch-to-overview gesture and adaptive themed icon"
        )
    ),
    UpdateLogEntry(
        versionName = "2.1.3",
        buildCode = 10,
        date = "Oct 23, 2026",
        changes = listOf(
            "Google Lens visual search button in the viewer action dock",
            "Direct share entrypoint for Google Lens",
            "Standardized album section header accent bar and layout",
            "Release build signing guard for CI"
        )
    ),
    UpdateLogEntry(
        versionName = "2.1.2",
        buildCode = 9,
        date = "Oct 22, 2026",
        changes = listOf(
            "Optional Videos tab in the navigation dock",
            "Smart capture-mode filters: Night, Portrait, Macro, Time-lapse, Panorama & Spheres",
            "Redesigned viewer toolbars and video playback controls",
            "Photo spheres differentiated from panoramas via XMP metadata"
        )
    ),
    UpdateLogEntry(
        versionName = "2.1.1",
        buildCode = 8,
        date = "Oct 22, 2026",
        changes = listOf(
            "Refined the in-app update card and delivery flow"
        )
    ),
    UpdateLogEntry(
        versionName = "2.1.0",
        buildCode = 7,
        date = "Oct 22, 2026",
        changes = listOf(
            "Editorial Mosaic layout for the photo feed",
            "Unified MediaStore favorites across the gallery",
            "Modernized update dialog with expressive shapes and wavy progress",
            "Dynamic wallpaper color enabled by default, with update onboarding"
        )
    ),
    UpdateLogEntry(
        versionName = "2.0.0",
        buildCode = 6,
        date = "Oct 22, 2026",
        changes = listOf(
            "Full Material 3 Expressive design overhaul",
            "Deep zoom up to 25X in the viewer",
            "Memories reel fixes and smart fallback highlights",
            "Major performance optimizations across the grid"
        )
    ),
    UpdateLogEntry(
        versionName = "1.0.1",
        buildCode = 2,
        date = "Aug 21, 2026",
        isBeta = true,
        changes = listOf(
            "Scroll position preserved when returning from the viewer",
            "Room schema migration and database stability fixes",
            "Exact MIME types and permissions for media sharing",
            "Feed top bar and grid typography polish"
        )
    ),
    UpdateLogEntry(
        versionName = "1.0.0",
        buildCode = 1,
        date = "Aug 19, 2026",
        isBeta = true,
        changes = listOf(
            "First public beta: photos, albums, search, and full image editor",
            "Collage, stitch, and duplicate cleaner tools",
            "Private Space vault with biometric lock",
            "Photo map with automatic places clustering"
        )
    )
)

// ── Update Log Timeline Screen ─────────────────────────────────────────────────

/**
 * Material 3 Expressive update timeline: gradient hero header with the installed
 * build, then a release timeline (version, build code, date, changelog bullets)
 * with staggered entrance motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UpdateLogContent(
    pendingUpdate: UpdateInfo? = null,
    modifier: Modifier = Modifier
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDark = (surfaceColor.red * 0.299f + surfaceColor.green * 0.587f + surfaceColor.blue * 0.114f) < 0.5f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ── Hero Header ────────────────────────────────────────────────────────
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = ShapeExtraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.65f else 0.85f),
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_ms_history),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.about_update_log),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.update_log_header_sub),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        shape = ShapeFull,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(
                            text = stringResource(R.string.update_log_installed_badge, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // ── Release Timeline ───────────────────────────────────────────────────
        // Show releases up to the installed build; fetch live GitHub releases
        // automatically so new versions appear without manual list edits, with
        // UpdateLogEntries as the instant offline fallback.
        var remoteNotes by remember {
            mutableStateOf<List<com.inferno.gallery.data.network.RemoteReleaseNote>?>(null)
        }
        LaunchedEffect(Unit) {
            val fetched = com.inferno.gallery.data.network.UpdateChecker.fetchReleaseHistory()
            if (!fetched.isNullOrEmpty()) {
                remoteNotes = fetched
            }
        }

        val installedEntries = remember(remoteNotes) {
            val fallbackByVersion = UpdateLogEntries.associateBy { it.versionName }
            val merged = if (!remoteNotes.isNullOrEmpty()) {
                val remoteMapped = remoteNotes!!.map { remote ->
                    val fallback = fallbackByVersion[remote.versionName]
                    UpdateLogEntry(
                        versionName = remote.versionName,
                        buildCode = fallback?.buildCode ?: 0,
                        date = remote.date.ifBlank { fallback?.date.orEmpty() },
                        changes = remote.changes,
                        isBeta = remote.isBeta
                    )
                }
                val remoteVersions = remoteMapped.mapTo(HashSet()) { it.versionName }
                remoteMapped + UpdateLogEntries.filter { it.versionName !in remoteVersions }
            } else {
                UpdateLogEntries
            }
            merged.filter { entry ->
                !com.inferno.gallery.data.network.UpdateChecker.isNewerVersion(
                    BuildConfig.VERSION_NAME,
                    entry.versionName
                )
            }
        }

        pendingUpdate?.let { info ->
            PendingUpdateTimelineItem(info = info, index = 0)
        }

        installedEntries.forEachIndexed { index, entry ->
            val isCurrent = entry.versionName == BuildConfig.VERSION_NAME ||
                (entry.buildCode > 0 && entry.buildCode == BuildConfig.VERSION_CODE)
            UpdateLogTimelineItem(
                entry = entry,
                isCurrent = isCurrent,
                index = index + (if (pendingUpdate != null) 1 else 0)
            )
        }

        Text(
            text = stringResource(R.string.update_log_releases_count, installedEntries.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun UpdateLogTimelineItem(
    entry: UpdateLogEntry,
    isCurrent: Boolean,
    index: Int
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 60L)
        appeared = true
    }

    AnimatedVisibility(
        visible = appeared,
        enter = fadeIn(animationSpec = MotionTokens.snappySpring()) +
                slideInVertically(
                    animationSpec = MotionTokens.snappySpring(),
                    initialOffsetY = { it / 6 }
                )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(IntrinsicSize.Min)
        ) {
            // Timeline rail: node + connector line
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(20.dp)
            ) {
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(
                            if (isCurrent) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Release card
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 4.dp),
                shape = ShapeLarge,
                color = if (isCurrent) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Version row: name + build badge + status tag
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "v${entry.versionName}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.update_log_build_badge, entry.buildCode),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (isCurrent) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.update_log_badge_latest),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        } else if (entry.isBeta) {
                            Surface(
                                shape = ShapeFull,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.update_log_badge_beta),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Date row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_calendar_month),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = entry.date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Changelog bullets
                    entry.changes.forEach { change ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            )
                            Text(
                                text = change,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── Pending Update Card (newer than the installed build) ───────────────────────

@Composable
private fun PendingUpdateTimelineItem(
    info: UpdateInfo,
    index: Int
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index * 60L)
        appeared = true
    }

    val changes = remember(info) {
        info.changelog.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line -> line.removePrefix("- ").removePrefix("* ").trim() }
            .take(10)
    }

    AnimatedVisibility(
        visible = appeared,
        enter = fadeIn(animationSpec = MotionTokens.snappySpring()) +
                slideInVertically(
                    animationSpec = MotionTokens.snappySpring(),
                    initialOffsetY = { it / 6 }
                )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(IntrinsicSize.Min)
        ) {
            // Timeline rail: node + connector line
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(20.dp)
            ) {
                Spacer(modifier = Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 4.dp),
                shape = ShapeLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "v${info.latestVersion}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Surface(
                            shape = ShapeFull,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.update_log_badge_available),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_download),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.update_log_ready_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    changes.forEach { change ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary)
                            )
                            Text(
                                text = change,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
