package com.inferno.gallery.data

import androidx.annotation.StringRes
import com.inferno.gallery.R

/**
 * Filter mode applied when browsing media inside an album.
 */
enum class AlbumMediaFilter(val label: String, @param:StringRes val labelRes: Int) {
    ALL("All", R.string.filter_all),
    PHOTOS("Photos", R.string.nav_photos),
    VIDEOS("Videos", R.string.album_videos),
    FAVORITES("Favorites", R.string.album_favorites)
}

