package com.inferno.gallery.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.inferno.gallery.ui.components.thumbnailMemoryKey

@Composable
internal fun DetailBlurBackdrop(
    item: GalleryItem,
    context: Context,
    isDarkTheme: Boolean,
    bgAlpha: Float,
    baseCanvasColor: Color,
    placeholderSizePx: Int
) {
    val blurRequest = remember(item.uri, item.id, item.dateModified, placeholderSizePx) {
        ImageRequest.Builder(context)
            .data(item.uri)
            .size(96, 96)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .placeholderMemoryCacheKey(thumbnailMemoryKey(item.id, placeholderSizePx, item.dateModified))
            .crossfade(true)
            .build()
    }
    val centerScrimAlpha = if (isDarkTheme) 0.44f else 0.52f
    val topScrimAlpha = if (isDarkTheme) 0.62f else 0.68f
    val bottomScrimAlpha = if (isDarkTheme) 0.64f else 0.70f
    val imageAlpha = (if (isDarkTheme) 0.90f else 0.88f) * bgAlpha
    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = blurRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.28f
                    scaleY = 1.28f
                }
                .blur(72.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                .alpha(imageAlpha)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to baseCanvasColor.copy(alpha = topScrimAlpha * bgAlpha),
                        0.28f to baseCanvasColor.copy(alpha = centerScrimAlpha * bgAlpha),
                        0.72f to baseCanvasColor.copy(alpha = centerScrimAlpha * bgAlpha),
                        1f to baseCanvasColor.copy(alpha = bottomScrimAlpha * bgAlpha)
                    )
                )
        )
    }
}
