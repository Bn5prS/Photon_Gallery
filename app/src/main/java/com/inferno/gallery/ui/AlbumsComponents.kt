package com.inferno.gallery.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.IconSizeTokens
import com.inferno.gallery.ui.theme.MotionTokens
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.theme.ShapeLargeIncreased
import com.inferno.gallery.ui.theme.ShapeMedium
import com.inferno.gallery.ui.theme.ShapeSmall
import com.inferno.gallery.ui.theme.SpacingTokens
import com.inferno.gallery.ui.utils.pressScale

data class UtilityItem(
    val title: String,
    @DrawableRes val iconRes: Int,
    val count: Int? = null,
    val subtitle: String? = null,
    val iconTint: Color? = null,
    val iconBgColor: Color? = null,
    val subtitleColor: Color? = null,
    val onClick: () -> Unit
)

@Composable
fun UtilityGrid(
    items: List<UtilityItem>,
    modifier: Modifier = Modifier
) {
    val rows = items.chunked(2)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { item ->
                    UtilityGridCard(
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun UtilityGridCard(
    item: UtilityItem,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = item.onClick,
        modifier = modifier
            .height(56.dp)
            .pressScale(pressedScale = 0.96f),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(item.iconRes),
                contentDescription = item.title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TrashRow(
    trashCount: Int,
    onAlbumClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onAlbumClick("Trash") },
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .pressScale(pressedScale = 0.98f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = ShapeFull,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_delete),
                        contentDescription = stringResource(R.string.album_trash),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.album_trash),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (trashCount > 0) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = "$trashCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.size(IconSizeTokens.M)
            )
        }
    }
}

// ── Shared M3 Expressive Album Card (28dp Squircle, Single Thumbnail) ──

@Composable
internal fun rememberAlbumCoverRequest(
    bucket: AlbumBucket,
    loadFailed: Boolean,
    isCompact: Boolean
): Pair<Uri, ImageRequest> {
    val context = LocalContext.current
    val effectiveUri = if (loadFailed && bucket.defaultCoverUri != Uri.EMPTY) {
        bucket.defaultCoverUri
    } else {
        bucket.coverUri
    }
    val targetPx = if (isCompact) 384 else 576
    val request = remember<ImageRequest>(effectiveUri, targetPx) {
        val cacheKey = "album_card_$effectiveUri@$targetPx"
        ImageRequest.Builder(context)
            .data(effectiveUri)
            .size(Size(targetPx, targetPx))
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }
    return effectiveUri to request
}

@Composable
internal fun AlbumCoverMedia(
    bucket: AlbumBucket,
    effectiveUri: Uri,
    request: ImageRequest,
    loadFailed: Boolean,
    onLoadFailed: () -> Unit,
    placeholderBadgeSize: Dp? = null,
    placeholderIconSize: Dp = IconSizeTokens.M
) {
    if (effectiveUri == Uri.EMPTY) {
        val icon = if (bucket.bucketName == "Favorites") {
            ImageVector.vectorResource(R.drawable.ic_ms_favorite)
        } else {
            ImageVector.vectorResource(R.drawable.ic_ms_photo_album)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            if (placeholderBadgeSize != null) {
                Surface(
                    shape = ShapeFull,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.size(placeholderBadgeSize),
                    shadowElevation = 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = bucket.bucketName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(placeholderIconSize)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = bucket.bucketName,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(placeholderIconSize)
                )
            }
        }
    } else {
        AsyncImage(
            model = request,
            contentDescription = bucket.bucketName,
            contentScale = ContentScale.Crop,
            onError = {
                if (!loadFailed && bucket.defaultCoverUri != Uri.EMPTY && bucket.defaultCoverUri != bucket.coverUri) {
                    onLoadFailed()
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlbumCard(
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
    bucket: AlbumBucket,
    modifier: Modifier = Modifier,
    sharedKey: String? = null,
    showAlbumSize: Boolean = false,
    customShape: Shape? = null,
    isCompact: Boolean = false,
    isPinned: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val cardShape = if (isCompact) ShapeLarge else ShapeLargeIncreased
    val defaultCoverShape = if (isCompact) ShapeSmall else ShapeMedium
    val tileShape = customShape ?: defaultCoverShape

    var loadFailed by remember(bucket.coverUri) { mutableStateOf(false) }
    val (effectiveUri, request) = rememberAlbumCoverRequest(bucket, loadFailed, isCompact)

    val resolvedSharedKey = sharedKey ?: "album_container_${bucket.bucketName}"
    val albumSharedModifier = if (sharedTransitionScope != null && animatedVisibilityScope != null) {
        with(sharedTransitionScope) {
            Modifier.sharedBounds(
                sharedContentState = rememberSharedContentState(key = resolvedSharedKey),
                animatedVisibilityScope = animatedVisibilityScope,
                enter = fadeIn(MotionTokens.fastEffectsSpec()),
                exit = fadeOut(MotionTokens.fastEffectsSpec()),
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                ),
                clipInOverlayDuringTransition = OverlayClip(cardShape),
                boundsTransform = { _, _ -> MotionTokens.sharedElementSpring() }
            )
        }
    } else {
        Modifier
    }

    // Outer Card Container (Enclosed card — clean tonal, single clip via Surface)
    Surface(
        modifier = modifier
            .then(albumSharedModifier)
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            ),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (isCompact) 6.dp else 8.dp,
                    top = if (isCompact) 6.dp else 8.dp,
                    end = if (isCompact) 6.dp else 8.dp,
                    bottom = if (isCompact) 8.dp else 10.dp
                ),
            horizontalAlignment = Alignment.Start
        ) {
            // Inner Media Thumbnail Container (Surface already clips to tileShape — avoid redundant path clips)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                shape = tileShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AlbumCoverMedia(
                        bucket = bucket,
                        effectiveUri = effectiveUri,
                        request = request,
                        loadFailed = loadFailed,
                        onLoadFailed = { loadFailed = true },
                        placeholderBadgeSize = if (isCompact) 32.dp else 40.dp,
                        placeholderIconSize = if (isCompact) IconSizeTokens.S else IconSizeTokens.M
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.XS))

            // Title (Outfit Bold / SemiBold)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                Text(
                    text = bucket.bucketName,
                    style = if (isCompact) {
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPinned) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                        contentDescription = stringResource(R.string.cd_pinned),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(IconSizeTokens.S)
                    )
                }
            }

            // Metadata: Count and Size (Plus Jakarta Sans)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp)
            ) {
                val countText = if (bucket.itemCount == 1) {
                    stringResource(R.string.media_count_single, 1)
                } else {
                    stringResource(R.string.media_count_multiple, bucket.itemCount)
                }

                Text(
                    text = countText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (!isCompact && showAlbumSize && bucket.totalSizeBytes > 0) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
                    Text(
                        text = Formatter.formatShortFileSize(context, bucket.totalSizeBytes),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ── Shared M3 Expressive Album List Row (Full-width list item) ──

@Composable
fun AlbumListRow(
    bucket: AlbumBucket,
    modifier: Modifier = Modifier,
    showAlbumSize: Boolean = false,
    customShape: Shape? = null,
    isPinned: Boolean = false,
    onClick: () -> Unit = {},
    onLongPress: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val tileShape = if (customShape == null || customShape == ShapeLarge) ShapeMedium else customShape

    var loadFailed by remember(bucket.coverUri) { mutableStateOf(false) }

    val effectiveUri = if (loadFailed && bucket.defaultCoverUri != Uri.EMPTY) {
        bucket.defaultCoverUri
    } else {
        bucket.coverUri
    }

    val request = remember<ImageRequest>(effectiveUri) {
        val cacheKey = "album_row_$effectiveUri@200"
        ImageRequest.Builder(context)
            .data(effectiveUri)
            .size(Size(200, 200))
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    Surface(
        shape = ShapeLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.S),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Leading square thumbnail (56x56dp)
            Surface(
                modifier = Modifier.size(56.dp),
                shape = tileShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                if (effectiveUri == Uri.EMPTY) {
                    val icon = if (bucket.bucketName == "Favorites") {
                        ImageVector.vectorResource(R.drawable.ic_ms_favorite)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_ms_photo_album)
                    }
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = icon,
                            contentDescription = bucket.bucketName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.M)
                        )
                    }
                } else {
                    AsyncImage(
                        model = request,
                        contentDescription = bucket.bucketName,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!loadFailed && bucket.defaultCoverUri != Uri.EMPTY && bucket.defaultCoverUri != bucket.coverUri) {
                                loadFailed = true
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(SpacingTokens.M))

            // Metadata text column
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    Text(
                        text = bucket.bucketName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isPinned) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_pin),
                            contentDescription = stringResource(R.string.cd_pinned),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(IconSizeTokens.S)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.XS)
                ) {
                    val countText = if (bucket.itemCount == 1) {
                        stringResource(R.string.media_count_single, 1)
                    } else {
                        stringResource(R.string.media_count_multiple, bucket.itemCount)
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )

                    if (showAlbumSize && bucket.totalSizeBytes > 0) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                        Text(
                            text = Formatter.formatShortFileSize(context, bucket.totalSizeBytes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

// ── Pinned Albums 1-Tap Horizontal Shelf ─────────────────────────────────────
