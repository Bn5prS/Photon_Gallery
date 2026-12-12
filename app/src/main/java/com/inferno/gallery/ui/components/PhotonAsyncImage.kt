package com.inferno.gallery.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision

/**
 * Small AsyncImage wrapper that remembers its request.
 *
 * Grids and sheets rebuild often; allocating a fresh ImageRequest on every
 * recomposition forces Coil to re-resolve size and cache keys even when the
 * inputs did not change.
 */
@Composable
fun PhotonAsyncImage(
    data: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    size: Int? = null,
    width: Int? = null,
    height: Int? = null,
    crossfade: Boolean = false,
    precision: Precision = Precision.INEXACT,
    memoryCachePolicy: CachePolicy = CachePolicy.ENABLED,
    diskCachePolicy: CachePolicy = CachePolicy.ENABLED,
    cacheKey: String? = null
) {
    val context = LocalContext.current
    val request = remember(
        data,
        size,
        width,
        height,
        crossfade,
        precision,
        memoryCachePolicy,
        diskCachePolicy,
        cacheKey
    ) {
        ImageRequest.Builder(context)
            .data(data)
            .apply {
                when {
                    width != null && height != null -> size(width, height)
                    size != null -> this.size(size)
                }
                precision(precision)
                this.crossfade(crossfade)
                memoryCachePolicy(memoryCachePolicy)
                diskCachePolicy(diskCachePolicy)
                if (cacheKey != null) {
                    memoryCacheKey(cacheKey)
                    diskCacheKey(cacheKey)
                }
            }
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}
