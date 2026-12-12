@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.inferno.gallery.ui

import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.R
import com.inferno.gallery.data.db.BucketInfo
import com.inferno.gallery.data.db.PersonEntity
import com.inferno.gallery.ui.components.PhotonAsyncImage
import java.io.File

@Composable
internal fun CollectionsPeopleMosaicCard(
    people: List<PersonEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val topPeople = remember(people) { people.take(4) }
    val cardShape = RoundedCornerShape(26.dp)
    val subtitle = when (people.size) {
        0 -> stringResource(R.string.collections_people_empty_sub)
        1 -> stringResource(R.string.collections_people_count_one)
        else -> stringResource(R.string.collections_people_count_many, people.size)
    }

    val placesInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .collectionsSmoothPressScale(placesInteraction)
            .clip(cardShape)
            .clickable(
                interactionSource = placesInteraction,
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(4.dp)
            ) {
                when (topPeople.size) {
                    0 -> {
                        CollectionsPeoplePreviewTile(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }

                    1 -> {
                        PersonMosaicAvatarTile(
                            person = topPeople[0],
                            shape = CircleShape,
                            fallbackIconSize = 40.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                        )
                    }

                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PersonMosaicAvatarTile(
                                person = topPeople[0],
                                shape = CircleShape,
                                fallbackIconSize = 24.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            PersonMosaicAvatarTile(
                                person = topPeople[1],
                                shape = CircleShape,
                                fallbackIconSize = 24.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }

                    3 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PersonMosaicAvatarTile(
                                person = topPeople[0],
                                shape = CircleShape,
                                fallbackIconSize = 26.dp,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PersonMosaicAvatarTile(
                                    person = topPeople[1],
                                    shape = CircleShape,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                PersonMosaicAvatarTile(
                                    person = topPeople[2],
                                    shape = CircleShape,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (rowIndex in 0..1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (colIndex in 0..1) {
                                        val person = topPeople[rowIndex * 2 + colIndex]
                                        PersonMosaicAvatarTile(
                                            person = person,
                                            shape = CircleShape,
                                            fallbackIconSize = 22.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CollectionsMosaicCardFooter(
                title = stringResource(R.string.people_title),
                subtitle = subtitle
            )
        }
    }
}

@Composable
internal fun PersonMosaicAvatarTile(
    person: PersonEntity,
    shape: Shape,
    fallbackIconSize: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coverFile = remember(person.coverCropPath) {
        person.coverCropPath?.let { File(it) }?.takeIf { it.exists() }
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        if (coverFile != null) {
            PhotonAsyncImage(
                data = coverFile,
                contentDescription = person.name ?: stringResource(R.string.person_fallback),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                size = 280,
                crossfade = true,
            )
        } else if (!person.name.isNullOrBlank()) {
            Text(
                text = person.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_person),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}

@Composable
internal fun CollectionsPlacesMosaicCard(
    placesClusters: List<BucketInfo>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topPlaces = remember(placesClusters) { placesClusters.take(4) }
    val cardShape = RoundedCornerShape(26.dp)
    val thumbShape = RoundedCornerShape(16.dp)
    val subtitle = when (placesClusters.size) {
        0 -> stringResource(R.string.explore_map)
        1 -> stringResource(R.string.collections_places_count_one)
        else -> stringResource(R.string.collections_places_count_many, placesClusters.size)
    }

    val placesInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 0.dp,
        modifier = modifier
            .collectionsSmoothPressScale(placesInteraction)
            .clip(cardShape)
            .clickable(
                interactionSource = placesInteraction,
                indication = ripple(),
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(4.dp)
            ) {
                when (topPlaces.size) {
                    0 -> {
                        CollectionsMapPreviewTile(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }

                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1.65f)
                                    .fillMaxHeight()
                            )
                            CollectionsMapMiniStripTile(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(thumbShape)
                            )
                        }
                    }

                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[1],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }

                    3 -> {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            PlaceMosaicThumbnail(
                                cluster = topPlaces[0],
                                shape = thumbShape,
                                modifier = Modifier
                                    .weight(1.15f)
                                    .fillMaxHeight()
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PlaceMosaicThumbnail(
                                    cluster = topPlaces[1],
                                    shape = thumbShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                PlaceMosaicThumbnail(
                                    cluster = topPlaces[2],
                                    shape = thumbShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (rowIndex in 0..1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    for (colIndex in 0..1) {
                                        val cluster = topPlaces[rowIndex * 2 + colIndex]
                                        PlaceMosaicThumbnail(
                                            cluster = cluster,
                                            shape = thumbShape,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            CollectionsMosaicCardFooter(
                title = stringResource(R.string.section_places),
                subtitle = subtitle
            )
        }
    }
}

@Composable
internal fun PlaceMosaicThumbnail(
    cluster: BucketInfo,
    shape: Shape,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(cluster.representativeUri))
                .size(280)
                .crossfade(true)
                .build(),
            contentDescription = cluster.bucketName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
internal fun CollectionsMosaicCardFooter(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

internal fun buildScaledM3ShapePath(
    polygon: RoundedPolygon,
    center: Offset,
    sizePx: Float
): Path {
    val androidPath = polygon.toPath()
    val bounds = RectF()
    androidPath.computeBounds(bounds, true)
    val maxDim = maxOf(bounds.width(), bounds.height()).coerceAtLeast(1e-4f)
    val ox = (maxDim - bounds.width()) / 2f
    val oy = (maxDim - bounds.height()) / 2f
    val scale = sizePx / maxDim
    val matrix = Matrix().apply {
        postTranslate(-bounds.left + ox, -bounds.top + oy)
        postScale(scale, scale)
        postTranslate(center.x - sizePx / 2f, center.y - sizePx / 2f)
    }
    androidPath.transform(matrix)
    return androidPath.asComposePath()
}

@Composable
internal fun CollectionsPeoplePreviewTile(
    modifier: Modifier = Modifier
) {
    val bgColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val accentTopColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val waveColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.56f)
    val miniLeftColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val miniLeftDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
    val miniRightColor = MaterialTheme.colorScheme.primaryContainer
    val miniRightDotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val heroColor = MaterialTheme.colorScheme.primary
    val portraitBgColor = MaterialTheme.colorScheme.onPrimary

    Spacer(
        modifier = modifier
            .background(bgColor)
            .drawWithCache {
                val s = minOf(size.width, size.height) / 160f
                val ox = (size.width - 160f * s) / 2f
                val oy = (size.height - 160f * s) / 2f
                fun px(x: Float) = ox + x * s
                fun py(y: Float) = oy + y * s

                val topAccentPath = Path().apply {
                    moveTo(px(86f), py(-8f))
                    lineTo(px(168f), py(-8f))
                    lineTo(px(168f), py(52f))
                    quadraticTo(px(146f), py(58f), px(124f), py(48f))
                    quadraticTo(px(92f), py(34f), px(86f), py(-8f))
                    close()
                }
                val bottomWavePath = Path().apply {
                    moveTo(px(-10f), py(120f))
                    quadraticTo(px(46f), py(98f), px(102f), py(116f))
                    quadraticTo(px(136f), py(128f), px(170f), py(102f))
                    lineTo(px(170f), py(170f))
                    lineTo(px(-10f), py(170f))
                    close()
                }
                val miniLeftCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie4Sided,
                    center = Offset(px(34f), py(46f)),
                    sizePx = 26f * s
                )
                val miniRightCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie6Sided,
                    center = Offset(px(127f), py(110f)),
                    sizePx = 28f * s
                )
                val heroCookie = buildScaledM3ShapePath(
                    polygon = MaterialShapes.Cookie9Sided,
                    center = Offset(px(80f), py(77f)),
                    sizePx = 84f * s
                )
                val portraitCenter = Offset(px(80f), py(77f))
                val portraitRadius = 23.5f * s
                val portraitClip = Path().apply {
                    addOval(Rect(center = portraitCenter, radius = portraitRadius))
                }
                val shouldersPath = Path().apply {
                    moveTo(px(59f), py(103f))
                    cubicTo(px(59f), py(87f), px(68f), py(81.5f), px(80f), py(81.5f))
                    cubicTo(px(92f), py(81.5f), px(101f), py(87f), px(101f), py(103f))
                    close()
                }

                onDrawBehind {
                    drawPath(path = topAccentPath, color = accentTopColor)
                    drawPath(path = bottomWavePath, color = waveColor)

                    drawPath(path = miniLeftCookie, color = miniLeftColor)
                    drawCircle(
                        color = miniLeftDotColor,
                        radius = 2.8f * s,
                        center = Offset(px(34f), py(45.5f))
                    )

                    drawPath(path = miniRightCookie, color = miniRightColor)
                    drawCircle(
                        color = miniRightDotColor,
                        radius = 3.0f * s,
                        center = Offset(px(127f), py(109.5f))
                    )

                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(px(60f), py(120f)),
                        size = Size(40f * s, 10f * s)
                    )

                    drawPath(path = heroCookie, color = heroColor)
                    drawCircle(
                        color = portraitBgColor,
                        radius = portraitRadius,
                        center = portraitCenter
                    )

                    clipPath(portraitClip) {
                        drawCircle(
                            color = heroColor,
                            radius = 8.5f * s,
                            center = Offset(px(80f), py(70f))
                        )
                        drawPath(path = shouldersPath, color = heroColor)
                    }
                }
            }
    )
}

@Composable
internal fun CollectionsMapPreviewTile(
    modifier: Modifier = Modifier
) {
    val mapBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mapPark = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val mapWater = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val pinColor = MaterialTheme.colorScheme.primary
    val pinInner = MaterialTheme.colorScheme.onPrimary

    Spacer(
        modifier = modifier
            .background(mapBg)
            .drawWithCache {
                val s = minOf(size.width, size.height) / 160f
                val ox = (size.width - 160f * s) / 2f
                val oy = (size.height - 160f * s) / 2f
                fun px(x: Float) = ox + x * s
                fun py(y: Float) = oy + y * s

                val parkPath = Path().apply {
                    moveTo(px(-8f), py(-8f))
                    lineTo(px(76f), py(-8f))
                    quadraticTo(px(68f), py(38f), px(30f), py(52f))
                    quadraticTo(px(8f), py(60f), px(-8f), py(54f))
                    close()
                }
                val riverPath = Path().apply {
                    moveTo(px(-10f), py(124f))
                    quadraticTo(px(42f), py(96f), px(86f), py(112f))
                    quadraticTo(px(126f), py(126f), px(170f), py(86f))
                    lineTo(px(170f), py(112f))
                    quadraticTo(px(124f), py(148f), px(82f), py(132f))
                    quadraticTo(px(40f), py(116f), px(-10f), py(144f))
                    close()
                }
                val pinPath = Path().apply {
                    moveTo(px(80f), py(117f))
                    cubicTo(px(80f), py(117f), px(48f), py(85.5f), px(48f), py(61f))
                    arcTo(
                        rect = Rect(px(48f), py(29f), px(112f), py(93f)),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false
                    )
                    cubicTo(px(112f), py(85.5f), px(80f), py(117f), px(80f), py(117f))
                    close()
                }
                val mountainPath = Path().apply {
                    moveTo(px(66.5f), py(69f))
                    lineTo(px(75f), py(57.5f))
                    lineTo(px(81.5f), py(65f))
                    lineTo(px(86f), py(60.5f))
                    lineTo(px(93.5f), py(69f))
                    close()
                }

                onDrawBehind {
                    drawPath(path = parkPath, color = mapPark)
                    drawPath(path = riverPath, color = mapWater)
                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(px(62f), py(113.5f)),
                        size = Size(36f * s, 11f * s)
                    )
                    drawPath(path = pinPath, color = pinColor)
                    drawRoundRect(
                        color = pinInner,
                        topLeft = Offset(px(62f), py(44f)),
                        size = Size(36f * s, 30f * s),
                        cornerRadius = CornerRadius(7f * s, 7f * s)
                    )
                    drawCircle(
                        color = pinColor,
                        radius = 3.2f * s,
                        center = Offset(px(88.5f), py(53f))
                    )
                    drawPath(path = mountainPath, color = pinColor)
                }
            }
    )
}

@Composable
internal fun CollectionsMapMiniStripTile(
    modifier: Modifier = Modifier
) {
    val mapBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val mapPark = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
    val mapWater = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val contourColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val shadowColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val pinColor = MaterialTheme.colorScheme.primary
    val pinInner = MaterialTheme.colorScheme.surface

    Spacer(
        modifier = modifier
            .background(mapBg)
            .drawWithCache {
                val sx = size.width / 80f
                val sy = size.height / 160f
                val u = minOf(sx, sy)
                fun px(x: Float) = x * sx
                fun py(y: Float) = y * sy

                val parkPath = Path().apply {
                    moveTo(px(-4f), py(-4f))
                    lineTo(px(54f), py(-4f))
                    quadraticTo(px(48f), py(34f), px(20f), py(48f))
                    quadraticTo(px(4f), py(55f), px(-4f), py(50f))
                    close()
                }
                val riverPath = Path().apply {
                    moveTo(px(-6f), py(120f))
                    quadraticTo(px(28f), py(96f), px(58f), py(112f))
                    lineTo(px(86f), py(92f))
                    lineTo(px(86f), py(116f))
                    quadraticTo(px(56f), py(138f), px(26f), py(122f))
                    lineTo(px(-6f), py(142f))
                    close()
                }
                val contourTop = Path().apply {
                    moveTo(px(6f), py(22f))
                    quadraticTo(px(40f), py(42f), px(74f), py(24f))
                }
                val contourMid = Path().apply {
                    moveTo(px(4f), py(66f))
                    quadraticTo(px(44f), py(54f), px(78f), py(72f))
                }
                val pinCx = px(40f)
                val pinCy = py(62f)
                val pinR = 16f * u
                val pinTipY = py(96f)
                val pinPath = Path().apply {
                    moveTo(pinCx, pinTipY)
                    cubicTo(pinCx, pinTipY, pinCx - pinR, py(77f), pinCx - pinR, pinCy)
                    arcTo(
                        rect = Rect(pinCx - pinR, pinCy - pinR, pinCx + pinR, pinCy + pinR),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false
                    )
                    cubicTo(pinCx + pinR, py(77f), pinCx, pinTipY, pinCx, pinTipY)
                    close()
                }

                onDrawBehind {
                    drawPath(path = parkPath, color = mapPark)
                    drawPath(path = riverPath, color = mapWater)
                    drawPath(path = contourTop, color = contourColor, style = Stroke(width = 1f * u))
                    drawPath(path = contourMid, color = contourColor, style = Stroke(width = 1f * u))
                    drawOval(
                        color = shadowColor,
                        topLeft = Offset(pinCx - 11f * u, py(95f)),
                        size = Size(22f * u, 7f * u)
                    )
                    drawPath(path = pinPath, color = pinColor)
                    drawCircle(
                        color = pinInner,
                        radius = 6.2f * u,
                        center = Offset(pinCx, pinCy)
                    )
                }
            }
    )
}

@Composable
internal fun Modifier.collectionsSmoothPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "collectionsPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
