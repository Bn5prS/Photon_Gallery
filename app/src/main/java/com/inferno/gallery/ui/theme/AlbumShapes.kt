@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.inferno.gallery.ui.theme

import androidx.annotation.StringRes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.ui.graphics.Shape
import com.inferno.gallery.R

/**
 * Material 3 Expressive shapes selectable for individual albums.
 */
data class AlbumShapeItem(
    val id: String,
    val displayName: String,
    @param:StringRes val nameRes: Int,
    val shape: Shape
)

object AlbumShapes {
    const val DEFAULT_ID = "default"

    val items: List<AlbumShapeItem> by lazy {
        listOf(
            AlbumShapeItem(
                id = DEFAULT_ID,
                displayName = "Squircle",
                nameRes = R.string.shape_squircle,
                shape = ShapeLarge
            ),
            AlbumShapeItem(
                id = "cookie_12",
                displayName = "Cookie (12)",
                nameRes = R.string.shape_cookie_12,
                shape = ExpressivePolygonShape(MaterialShapes.Cookie12Sided)
            ),
            AlbumShapeItem(
                id = "cookie_9",
                displayName = "Cookie (9)",
                nameRes = R.string.shape_cookie_9,
                shape = ExpressivePolygonShape(MaterialShapes.Cookie9Sided)
            ),
            AlbumShapeItem(
                id = "cookie_7",
                displayName = "Cookie (7)",
                nameRes = R.string.shape_cookie_7,
                shape = ExpressivePolygonShape(MaterialShapes.Cookie7Sided)
            ),
            AlbumShapeItem(
                id = "cookie_6",
                displayName = "Cookie (6)",
                nameRes = R.string.shape_cookie_6,
                shape = ExpressivePolygonShape(MaterialShapes.Cookie6Sided)
            ),
            AlbumShapeItem(
                id = "cookie_4",
                displayName = "Cookie (4)",
                nameRes = R.string.shape_cookie_4,
                shape = ExpressivePolygonShape(MaterialShapes.Cookie4Sided)
            ),
            AlbumShapeItem(
                id = "clover_8",
                displayName = "Clover (8)",
                nameRes = R.string.shape_clover_8,
                shape = ExpressivePolygonShape(MaterialShapes.Clover8Leaf)
            ),
            AlbumShapeItem(
                id = "clover_4",
                displayName = "Clover (4)",
                nameRes = R.string.shape_clover_4,
                shape = ExpressivePolygonShape(MaterialShapes.Clover4Leaf)
            ),
            AlbumShapeItem(
                id = "sunny",
                displayName = "Sunny",
                nameRes = R.string.shape_sunny,
                shape = ExpressivePolygonShape(MaterialShapes.Sunny)
            ),
            AlbumShapeItem(
                id = "very_sunny",
                displayName = "Very Sunny",
                nameRes = R.string.shape_very_sunny,
                shape = ExpressivePolygonShape(MaterialShapes.VerySunny)
            ),
            AlbumShapeItem(
                id = "soft_burst",
                displayName = "Soft Burst",
                nameRes = R.string.shape_soft_burst,
                shape = ExpressivePolygonShape(MaterialShapes.SoftBurst)
            ),
            AlbumShapeItem(
                id = "burst",
                displayName = "Burst",
                nameRes = R.string.shape_burst,
                shape = ExpressivePolygonShape(MaterialShapes.Burst)
            ),
            AlbumShapeItem(
                id = "boom",
                displayName = "Boom",
                nameRes = R.string.shape_boom,
                shape = ExpressivePolygonShape(MaterialShapes.Boom)
            ),
            AlbumShapeItem(
                id = "soft_boom",
                displayName = "Soft Boom",
                nameRes = R.string.shape_soft_boom,
                shape = ExpressivePolygonShape(MaterialShapes.SoftBoom)
            ),
            AlbumShapeItem(
                id = "flower",
                displayName = "Flower",
                nameRes = R.string.shape_flower,
                shape = ExpressivePolygonShape(MaterialShapes.Flower)
            ),
            AlbumShapeItem(
                id = "puffy",
                displayName = "Puffy",
                nameRes = R.string.shape_puffy,
                shape = ExpressivePolygonShape(MaterialShapes.Puffy)
            ),
            AlbumShapeItem(
                id = "puffy_diamond",
                displayName = "Puffy Diamond",
                nameRes = R.string.shape_puffy_diamond,
                shape = ExpressivePolygonShape(MaterialShapes.PuffyDiamond)
            ),
            AlbumShapeItem(
                id = "pixel_circle",
                displayName = "Pixel Circle",
                nameRes = R.string.shape_pixel_circle,
                shape = ExpressivePolygonShape(MaterialShapes.PixelCircle)
            ),
            AlbumShapeItem(
                id = "pixel_triangle",
                displayName = "Pixel Triangle",
                nameRes = R.string.shape_pixel_triangle,
                shape = ExpressivePolygonShape(MaterialShapes.PixelTriangle)
            ),
            AlbumShapeItem(
                id = "bun",
                displayName = "Bun",
                nameRes = R.string.shape_bun,
                shape = ExpressivePolygonShape(MaterialShapes.Bun)
            ),
            AlbumShapeItem(
                id = "heart",
                displayName = "Heart",
                nameRes = R.string.shape_heart,
                shape = ExpressivePolygonShape(MaterialShapes.Heart)
            ),
            AlbumShapeItem(
                id = "fan",
                displayName = "Fan",
                nameRes = R.string.shape_fan,
                shape = ExpressivePolygonShape(MaterialShapes.Fan)
            ),
            AlbumShapeItem(
                id = "arch",
                displayName = "Arch",
                nameRes = R.string.shape_arch,
                shape = ExpressivePolygonShape(MaterialShapes.Arch)
            ),
            AlbumShapeItem(
                id = "slanted",
                displayName = "Slanted",
                nameRes = R.string.shape_slanted,
                shape = ExpressivePolygonShape(MaterialShapes.Slanted)
            ),
            AlbumShapeItem(
                id = "gem",
                displayName = "Gem",
                nameRes = R.string.shape_gem,
                shape = ExpressivePolygonShape(MaterialShapes.Gem)
            ),
            AlbumShapeItem(
                id = "clam_shell",
                displayName = "Clam Shell",
                nameRes = R.string.shape_clam_shell,
                shape = ExpressivePolygonShape(MaterialShapes.ClamShell)
            ),
            AlbumShapeItem(
                id = "pentagon",
                displayName = "Pentagon",
                nameRes = R.string.shape_pentagon,
                shape = ExpressivePolygonShape(MaterialShapes.Pentagon)
            ),
            AlbumShapeItem(
                id = "diamond",
                displayName = "Diamond",
                nameRes = R.string.shape_diamond,
                shape = ExpressivePolygonShape(MaterialShapes.Diamond)
            ),
            AlbumShapeItem(
                id = "diamond_4_point",
                displayName = "Diamond (4-Pt)",
                nameRes = R.string.shape_diamond_4pt,
                shape = ExpressiveShapes.Diamond4Point
            ),
            AlbumShapeItem(
                id = "triangle",
                displayName = "Triangle",
                nameRes = R.string.shape_triangle,
                shape = ExpressivePolygonShape(MaterialShapes.Triangle)
            ),
            AlbumShapeItem(
                id = "arrow",
                displayName = "Arrow",
                nameRes = R.string.shape_arrow,
                shape = ExpressivePolygonShape(MaterialShapes.Arrow)
            ),
            AlbumShapeItem(
                id = "ghostish",
                displayName = "Ghostish",
                nameRes = R.string.shape_ghostish,
                shape = ExpressivePolygonShape(MaterialShapes.Ghostish)
            ),
            AlbumShapeItem(
                id = "semi_circle",
                displayName = "Semi Circle",
                nameRes = R.string.shape_semi_circle,
                shape = ExpressivePolygonShape(MaterialShapes.SemiCircle)
            ),
            AlbumShapeItem(
                id = "oval",
                displayName = "Oval",
                nameRes = R.string.shape_oval,
                shape = ExpressivePolygonShape(MaterialShapes.Oval)
            ),
            AlbumShapeItem(
                id = "pill",
                displayName = "Pill",
                nameRes = R.string.shape_pill,
                shape = ExpressivePolygonShape(MaterialShapes.Pill)
            ),
            AlbumShapeItem(
                id = "square",
                displayName = "Square",
                nameRes = R.string.shape_square,
                shape = ExpressivePolygonShape(MaterialShapes.Square)
            ),
            AlbumShapeItem(
                id = "hexalobe",
                displayName = "Hexalobe",
                nameRes = R.string.shape_hexalobe,
                shape = ExpressiveShapes.Hexalobe
            ),
            AlbumShapeItem(
                id = "scallop",
                displayName = "Scallop",
                nameRes = R.string.shape_scallop,
                shape = ExpressiveShapes.Scallop
            ),
            AlbumShapeItem(
                id = "circle",
                displayName = "Circle",
                nameRes = R.string.shape_circle,
                shape = CircleShape
            )
        )
    }

    private val shapeMap: Map<String, Shape> by lazy {
        items.associate { it.id to it.shape }
    }

    fun getShape(id: String?): Shape {
        if (id == null || id == DEFAULT_ID) return ShapeLarge
        return shapeMap[id] ?: ShapeLarge
    }
}
