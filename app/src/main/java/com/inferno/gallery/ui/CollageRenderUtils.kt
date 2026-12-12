package com.inferno.gallery.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.exifinterface.media.ExifInterface
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.inferno.gallery.R
import com.inferno.gallery.data.db.CoreMediaEntity
import com.inferno.gallery.ui.components.PhotonAsyncImage
import com.inferno.gallery.ui.studios.StudioBackdropCanvas
import com.inferno.gallery.ui.studios.StudioBackdropOrientation
import com.inferno.gallery.ui.studios.StudioBackdropPaint
import com.inferno.gallery.ui.studios.localizedBackgroundLabel
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.theme.ShapeLarge
import com.inferno.gallery.ui.utils.ResponsiveLayoutHelper
import com.inferno.gallery.ui.utils.rememberScreenWidthDp
import com.inferno.gallery.workers.MediaSyncWorker
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CollageBackground.localizedLabel(): String = localizedBackgroundLabel(label)

enum class CollageEditTab(
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int
) {
    STYLE(R.string.studio_tab_style, R.drawable.ic_ms_auto_fix_high),
    LAYOUT(R.string.studio_tab_layout, R.drawable.ic_ms_grid_view),
    FRAME(R.string.studio_tab_frame, R.drawable.ic_ms_thin_tune),
    BACKGROUND(R.string.studio_tab_backdrop, R.drawable.ic_ms_thin_palette),
    RATIO(R.string.studio_tab_ratio, R.drawable.ic_ms_thin_aspect_ratio)
}

// ── Custom Slot Shapes (Compose + Android Path) ───────────────────────────────

internal fun buildSlotShape(style: CollageStyle, cornerPx: Float): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    when (style) {
        CollageStyle.ARCH -> {
            val archRadius = min(w / 2f, h * 0.45f)
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    topLeft = CornerRadius(archRadius, archRadius),
                    topRight = CornerRadius(archRadius, archRadius),
                    bottomLeft = CornerRadius(cornerPx * 0.5f, cornerPx * 0.5f),
                    bottomRight = CornerRadius(cornerPx * 0.5f, cornerPx * 0.5f)
                )
            )
        }

        CollageStyle.CAPSULE -> {
            val r = min(w, h) / 2f
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(r, r)
                )
            )
        }

        CollageStyle.DIAMOND -> {
            val cut = min(w, h) * 0.22f
            moveTo(cut, 0f)
            lineTo(w - cut, 0f)
            lineTo(w, cut)
            lineTo(w, h - cut)
            lineTo(w - cut, h)
            lineTo(cut, h)
            lineTo(0f, h - cut)
            lineTo(0f, cut)
            close()
        }

        else -> {
            addRoundRect(
                RoundRect(
                    rect = Rect(0f, 0f, w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )
        }
    }
}

internal fun buildAndroidSlotPath(style: CollageStyle, rect: RectF, cornerPx: Float): Path {
    val path = Path()
    val w = rect.width()
    val h = rect.height()
    when (style) {
        CollageStyle.ARCH -> {
            val archR = min(w / 2f, h * 0.45f)
            val botR = cornerPx * 0.5f
            val radii = floatArrayOf(archR, archR, archR, archR, botR, botR, botR, botR)
            path.addRoundRect(rect, radii, Path.Direction.CW)
        }

        CollageStyle.CAPSULE -> {
            val r = min(w, h) / 2f
            path.addRoundRect(rect, r, r, Path.Direction.CW)
        }

        CollageStyle.DIAMOND -> {
            val cut = min(w, h) * 0.22f
            path.moveTo(rect.left + cut, rect.top)
            path.lineTo(rect.right - cut, rect.top)
            path.lineTo(rect.right, rect.top + cut)
            path.lineTo(rect.right, rect.bottom - cut)
            path.lineTo(rect.right - cut, rect.bottom)
            path.lineTo(rect.left + cut, rect.bottom)
            path.lineTo(rect.left, rect.bottom - cut)
            path.lineTo(rect.left, rect.top + cut)
            path.close()
        }

        else -> {
            path.addRoundRect(rect, cornerPx, cornerPx, Path.Direction.CW)
        }
    }
    return path
}

internal fun scrapbookTiltForIndex(index: Int): Float = when (index % 5) {
    0 -> -2.4f
    1 -> 2.1f
    2 -> 1.6f
    3 -> -1.9f
    else -> 1.2f
}

// ── Layout preset builder ─────────────────────────────────────────────────────

fun getLayoutPresets(itemCount: Int): List<CollageLayout> {
    val list = mutableListOf<CollageLayout>()
    if (itemCount <= 0) return list

    if (itemCount == 1) {
        list.add(CollageLayout(R.string.layout_full, listOf(Rect(0f, 0f, 1f, 1f))))
        list.add(CollageLayout(R.string.layout_poster, listOf(Rect(0.08f, 0.06f, 0.92f, 0.88f))))
        return list
    }

    when (itemCount) {
        2 -> {
            list.add(CollageLayout(R.string.layout_split, listOf(Rect(0f, 0f, 0.5f, 1f), Rect(0.5f, 0f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_stacked, listOf(Rect(0f, 0f, 1f, 0.5f), Rect(0f, 0.5f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_golden, listOf(Rect(0f, 0f, 0.62f, 1f), Rect(0.62f, 0f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_cinema, listOf(Rect(0f, 0f, 1f, 0.64f), Rect(0f, 0.64f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_duo_offset, listOf(Rect(0.02f, 0.02f, 0.58f, 0.78f), Rect(0.42f, 0.22f, 0.98f, 0.98f))))
            list.add(CollageLayout(R.string.layout_pip_corner, listOf(Rect(0f, 0f, 1f, 1f), Rect(0.60f, 0.60f, 0.96f, 0.96f))))
        }

        3 -> {
            list.add(CollageLayout(R.string.layout_hero_left, listOf(Rect(0f, 0f, 0.56f, 1f), Rect(0.56f, 0f, 1f, 0.5f), Rect(0.56f, 0.5f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_hero_top, listOf(Rect(0f, 0f, 1f, 0.55f), Rect(0f, 0.55f, 0.5f, 1f), Rect(0.5f, 0.55f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_bento, listOf(Rect(0f, 0f, 0.6f, 0.62f), Rect(0.6f, 0f, 1f, 1f), Rect(0f, 0.62f, 0.6f, 1f))))
            list.add(CollageLayout(R.string.layout_2_top_1, listOf(Rect(0f, 0f, 0.5f, 0.45f), Rect(0.5f, 0f, 1f, 0.45f), Rect(0f, 0.45f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_triptych, listOf(Rect(0f, 0f, 0.333f, 1f), Rect(0.333f, 0f, 0.666f, 1f), Rect(0.666f, 0f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_filmstrip, listOf(Rect(0f, 0f, 1f, 0.333f), Rect(0f, 0.333f, 1f, 0.666f), Rect(0f, 0.666f, 1f, 1f))))
            list.add(CollageLayout(R.string.layout_center_stage, listOf(Rect(0f, 0.12f, 0.32f, 0.88f), Rect(0.32f, 0f, 0.68f, 1f), Rect(0.68f, 0.12f, 1f, 0.88f))))
        }

        4 -> {
            list.add(
                CollageLayout(
                    R.string.layout_2x2_grid,
                    listOf(
                        Rect(0f, 0f, 0.5f, 0.5f), Rect(0.5f, 0f, 1f, 0.5f),
                        Rect(0f, 0.5f, 0.5f, 1f), Rect(0.5f, 0.5f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_bento_box,
                    listOf(
                        Rect(0f, 0f, 0.58f, 0.62f), Rect(0.58f, 0f, 1f, 0.38f),
                        Rect(0f, 0.62f, 0.58f, 1f), Rect(0.58f, 0.38f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_pinwheel,
                    listOf(
                        Rect(0f, 0f, 0.62f, 0.38f), Rect(0.62f, 0f, 1f, 0.62f),
                        Rect(0f, 0.38f, 0.38f, 1f), Rect(0.38f, 0.62f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_hero_left,
                    listOf(
                        Rect(0f, 0f, 0.56f, 1f), Rect(0.56f, 0f, 1f, 0.333f),
                        Rect(0.56f, 0.333f, 1f, 0.666f), Rect(0.56f, 0.666f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_hero_top,
                    listOf(
                        Rect(0f, 0f, 1f, 0.56f), Rect(0f, 0.56f, 0.333f, 1f),
                        Rect(0.333f, 0.56f, 0.666f, 1f), Rect(0.666f, 0.56f, 1f, 1f)
                    )
                )
            )
            list.add(CollageLayout(R.string.layout_columns, (0 until 4).map { Rect(it * 0.25f, 0f, (it + 1) * 0.25f, 1f) }))
            list.add(CollageLayout(R.string.layout_rows, (0 until 4).map { Rect(0f, it * 0.25f, 1f, (it + 1) * 0.25f) }))
        }

        5 -> {
            list.add(
                CollageLayout(
                    R.string.layout_bento_5,
                    listOf(
                        Rect(0f, 0f, 0.6f, 0.6f), Rect(0.6f, 0f, 1f, 0.3f), Rect(0.6f, 0.3f, 1f, 0.6f),
                        Rect(0f, 0.6f, 0.5f, 1f), Rect(0.5f, 0.6f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_2_top_3,
                    listOf(
                        Rect(0f, 0f, 0.5f, 0.52f), Rect(0.5f, 0f, 1f, 0.52f),
                        Rect(0f, 0.52f, 0.333f, 1f), Rect(0.333f, 0.52f, 0.666f, 1f), Rect(0.666f, 0.52f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_hero_plus_4,
                    listOf(
                        Rect(0f, 0f, 0.52f, 1f),
                        Rect(0.52f, 0f, 0.76f, 0.5f), Rect(0.76f, 0f, 1f, 0.5f),
                        Rect(0.52f, 0.5f, 0.76f, 1f), Rect(0.76f, 0.5f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_center_focus,
                    listOf(
                        Rect(0f, 0f, 0.5f, 0.5f), Rect(0.5f, 0f, 1f, 0.5f),
                        Rect(0f, 0.5f, 0.5f, 1f), Rect(0.5f, 0.5f, 1f, 1f),
                        Rect(0.24f, 0.24f, 0.76f, 0.76f)
                    )
                )
            )
            list.add(CollageLayout(R.string.layout_columns, (0 until 5).map { Rect(it * 0.2f, 0f, (it + 1) * 0.2f, 1f) }))
            list.add(CollageLayout(R.string.layout_rows, (0 until 5).map { Rect(0f, it * 0.2f, 1f, (it + 1) * 0.2f) }))
        }

        6 -> {
            list.add(
                CollageLayout(
                    R.string.layout_2x3_grid,
                    listOf(
                        Rect(0f, 0f, 0.5f, 0.333f), Rect(0.5f, 0f, 1f, 0.333f),
                        Rect(0f, 0.333f, 0.5f, 0.666f), Rect(0.5f, 0.333f, 1f, 0.666f),
                        Rect(0f, 0.666f, 0.5f, 1f), Rect(0.5f, 0.666f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_3x2_grid,
                    listOf(
                        Rect(0f, 0f, 0.333f, 0.5f), Rect(0.333f, 0f, 0.666f, 0.5f), Rect(0.666f, 0f, 1f, 0.5f),
                        Rect(0f, 0.5f, 0.333f, 1f), Rect(0.333f, 0.5f, 0.666f, 1f), Rect(0.666f, 0.5f, 1f, 1f)
                    )
                )
            )
            list.add(
                CollageLayout(
                    R.string.layout_hero_bento,
                    listOf(
                        Rect(0f, 0f, 0.666f, 0.666f), Rect(0.666f, 0f, 1f, 0.333f), Rect(0.666f, 0.333f, 1f, 0.666f),
                        Rect(0f, 0.666f, 0.333f, 1f), Rect(0.333f, 0.666f, 0.666f, 1f), Rect(0.666f, 0.666f, 1f, 1f)
                    )
                )
            )
            list.add(CollageLayout(R.string.layout_columns, (0 until 6).map { Rect(it / 6f, 0f, (it + 1) / 6f, 1f) }))
            // Note: keeping 1-2-3 numeric label below!
        }

        else -> {
            val cols = if (itemCount <= 8) 4 else 3
            val rows = (itemCount + cols - 1) / cols
            val grid = (0 until itemCount).map { idx ->
                val c = idx % cols
                val r = idx / cols
                val rowItems = if (r == rows - 1 && itemCount % cols != 0) itemCount % cols else cols
                Rect(c.toFloat() / rowItems, r.toFloat() / rows, (c + 1).toFloat() / rowItems, (r + 1).toFloat() / rows)
            }
            list.add(CollageLayout(R.string.layout_grid, grid))

            val remaining = itemCount - 1
            val rightCols = 2
            val rightRows = (remaining + rightCols - 1) / rightCols
            val heroLeft = listOf(Rect(0f, 0f, 0.45f, 1f)) + (0 until remaining).map { idx ->
                val c = idx % rightCols
                val r = idx / rightCols
                Rect(
                    0.45f + c * (0.55f / rightCols),
                    r.toFloat() / rightRows,
                    0.45f + (c + 1) * (0.55f / rightCols),
                    (r + 1).toFloat() / rightRows
                )
            }
            list.add(CollageLayout(R.string.layout_hero_left, heroLeft))

            val topHalf = itemCount / 2
            val bottomHalf = itemCount - topHalf
            val topBounds = (0 until topHalf).map { i -> Rect(i.toFloat() / topHalf, 0f, (i + 1).toFloat() / topHalf, 0.5f) }
            val bottomBounds = (0 until bottomHalf).map { i -> Rect(i.toFloat() / bottomHalf, 0.5f, (i + 1).toFloat() / bottomHalf, 1f) }
            list.add(CollageLayout(R.string.layout_split_rows, topBounds + bottomBounds))

            list.add(
                CollageLayout(
                    R.string.layout_columns,
                    (0 until itemCount).map { idx ->
                        val w = 1f / itemCount
                        Rect(idx * w, 0f, (idx + 1) * w, 1f)
                    }
                )
            )
        }
    }
    return list
}

@Composable
internal fun CollageBackdropCanvas(
    background: CollageBackground,
    isFilmStyle: Boolean,
    modifier: Modifier = Modifier
) {
    StudioBackdropCanvas(
        paint = background.toStudioPaint(),
        isFilmStyle = isFilmStyle,
        orientation = StudioBackdropOrientation.HORIZONTAL,
        modifier = modifier
    )
}

internal fun CollageBackground.toStudioPaint(): StudioBackdropPaint = when (this) {
    is CollageBackground.Solid -> StudioBackdropPaint.Solid(color)
    is CollageBackground.Gradient -> StudioBackdropPaint.Gradient(start, end)
    is CollageBackground.Pattern -> StudioBackdropPaint.Pattern(baseColor, dotColor, isGrid)
}

@Composable
internal fun StyleMiniPreview(
    style: CollageStyle,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val fg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (style) {
            CollageStyle.MODERN -> {
                drawRoundRect(fg, Offset(2f, 2f), Size(w * 0.48f, h - 4f), CornerRadius(6f, 6f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.56f, 2f), Size(w * 0.42f, h * 0.44f), CornerRadius(6f, 6f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.56f, h * 0.54f), Size(w * 0.42f, h * 0.44f), CornerRadius(6f, 6f), style = stroke)
            }

            CollageStyle.POLAROID -> {
                drawRoundRect(fg, Offset(w * 0.14f, 2f), Size(w * 0.72f, h - 4f), CornerRadius(5f, 5f), style = stroke)
                drawRect(fg.copy(alpha = 0.35f), Offset(w * 0.22f, h * 0.14f), Size(w * 0.56f, h * 0.54f))
            }

            CollageStyle.FILM -> {
                drawRoundRect(fg, Offset(2f, 4f), Size(w - 4f, h - 8f), CornerRadius(4f, 4f), style = stroke)
                for (i in 0..3) {
                    val x = 6f + i * ((w - 16f) / 3.5f)
                    drawCircle(fg, radius = 2f, center = Offset(x, 9f))
                    drawCircle(fg, radius = 2f, center = Offset(x, h - 9f))
                }
            }

            CollageStyle.SCRAPBOOK -> {
                drawRoundRect(fg.copy(alpha = 0.6f), Offset(4f, 6f), Size(w * 0.55f, h * 0.65f), CornerRadius(5f, 5f), style = stroke)
                drawRoundRect(fg, Offset(w * 0.36f, h * 0.24f), Size(w * 0.56f, h * 0.65f), CornerRadius(5f, 5f), style = stroke)
            }

            CollageStyle.ARCH -> {
                val r = w * 0.34f
                drawRoundRect(fg, Offset(w * 0.16f, 2f), Size(w * 0.68f, h - 4f), CornerRadius(r, r), style = stroke)
            }

            CollageStyle.CAPSULE -> {
                val r = w * 0.5f
                drawCircle(fg, radius = min(w, h) * 0.28f, center = Offset(w * 0.34f, h * 0.5f), style = stroke)
                drawCircle(fg, radius = min(w, h) * 0.28f, center = Offset(w * 0.68f, h * 0.5f), style = stroke)
            }

            CollageStyle.DIAMOND -> {
                val path = ComposePath().apply {
                    moveTo(w * 0.5f, 3f)
                    lineTo(w - 3f, h * 0.5f)
                    lineTo(w * 0.5f, h - 3f)
                    lineTo(3f, h * 0.5f)
                    close()
                }
                drawPath(path, fg, style = stroke)
            }
        }
    }
}

// ── Layout Preview Icon ───────────────────────────────────────────────────────

@Composable
fun LayoutPreviewIcon(
    layout: CollageLayout,
    isSelected: Boolean
) {
    val color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        val w = size.width
        val h = size.height
        val gap = 1.5.dp.toPx()
        layout.bounds.forEach { rect ->
            val l = rect.left * w + gap / 2f
            val t = rect.top * h + gap / 2f
            val rw = ((rect.right - rect.left) * w - gap).coerceAtLeast(2f)
            val rh = ((rect.bottom - rect.top) * h - gap).coerceAtLeast(2f)
            drawRoundRect(
                color = color,
                topLeft = Offset(l, t),
                size = Size(rw, rh),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

// ── Local Gallery Chooser ─────────────────────────────────────────────────────

@Composable
fun LocalGalleryChooser(
    mediaList: List<CoreMediaEntity>,
    maxSelection: Int,
    confirmLabelPrefix: String = stringResource(R.string.action_replace),
    onDismiss: () -> Unit,
    onConfirm: (List<Uri>) -> Unit
) {
    var selectedUris by remember { mutableStateOf(emptyList<Uri>()) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(imageVector = ImageVector.vectorResource(R.drawable.ic_ms_arrow_back), contentDescription = stringResource(R.string.cd_back))
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.collage_picker_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = if (maxSelection == 1) {
                                stringResource(R.string.collage_picker_limit_one)
                            } else {
                                stringResource(R.string.collage_picker_limit_many, maxSelection)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onConfirm(selectedUris)
                    },
                    enabled = selectedUris.isNotEmpty(),
                    shape = ShapeFull,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text(
                        "$confirmLabelPrefix (${selectedUris.size})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                }
            }

            if (mediaList.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(R.string.collage_no_photos_found),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val collagePickerCols = ResponsiveLayoutHelper.adaptiveMediaGridColumns(
                    3,
                    rememberScreenWidthDp()
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(collagePickerCols),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(mediaList) { item ->
                        val uri = Uri.parse(item.uriString)
                        val isSelected = selectedUris.contains(uri)
                        val selectIndex = selectedUris.indexOf(uri)

                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(ShapeLarge)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = ShapeLarge
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isSelected) {
                                        selectedUris = selectedUris - uri
                                    } else if (selectedUris.size < maxSelection) {
                                        selectedUris = selectedUris + uri
                                    } else {
                                        Toast.makeText(context, resources.getString(R.string.collage_picker_max_toast, maxSelection), Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            PhotonAsyncImage(
                                data = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                width = 300,
                                height = 300,
                                precision = coil3.size.Precision.EXACT
                            )
                            if (isSelected) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    border = BorderStroke(1.5.dp, Color.White),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .padding(3.dp)
                                        .align(Alignment.TopEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = (selectIndex + 1).toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── High-Res Studio Export Logic ──────────────────────────────────────────────

internal fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    val height = options.outHeight
    val width = options.outWidth
    var inSampleSize = 1
    if (height > reqHeight || width > reqWidth) {
        val halfHeight = height / 2
        val halfWidth = width / 2
        while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

internal fun decodeSampledBitmap(context: Context, uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        } ?: return null

        val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val exifMatrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> exifMatrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> exifMatrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> exifMatrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> exifMatrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> exifMatrix.postScale(1f, -1f)
            else -> return raw
        }
        val oriented = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, exifMatrix, true)
        if (oriented != raw) raw.recycle()
        oriented
    } catch (e: Exception) {
        null
    }
}

internal suspend fun saveCollageToDevice(
    context: Context,
    slotStates: List<SlotState>,
    layout: CollageLayout,
    style: CollageStyle,
    ratio: Float,
    innerGapDp: Float,
    outerMarginDp: Float,
    cornerRadiusDp: Float,
    borderWidthDp: Float,
    background: CollageBackground
) = withContext(Dispatchers.IO) {
    val scaleFactor = 4f
    val baseWidth = (600 * scaleFactor).roundToInt()
    val baseHeight = (baseWidth / ratio).roundToInt()
    val innerGap = innerGapDp * scaleFactor
    val outerMargin = outerMarginDp * scaleFactor
    val cornerRadius = cornerRadiusDp * scaleFactor
    val borderWidth = borderWidthDp * scaleFactor

    val bitmap = Bitmap.createBitmap(baseWidth, baseHeight, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)

    // 1. Draw Backdrop
    when (background) {
        is CollageBackground.Solid -> canvas.drawColor(background.color.toArgb())

        is CollageBackground.Gradient -> {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, baseWidth.toFloat(), baseHeight.toFloat(),
                    background.start.toArgb(), background.end.toArgb(),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, baseWidth.toFloat(), baseHeight.toFloat(), bgPaint)
        }

        is CollageBackground.Pattern -> {
            canvas.drawColor(background.baseColor.toArgb())
            val patPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = background.dotColor.toArgb()
                strokeWidth = 1f * scaleFactor
            }
            val step = 16f * scaleFactor
            if (background.isGrid) {
                var x = step
                while (x < baseWidth) {
                    canvas.drawLine(x, 0f, x, baseHeight.toFloat(), patPaint)
                    x += step
                }
                var y = step
                while (y < baseHeight) {
                    canvas.drawLine(0f, y, baseWidth.toFloat(), y, patPaint)
                    y += step
                }
            } else {
                var x = step / 2f
                while (x < baseWidth) {
                    var y = step / 2f
                    while (y < baseHeight) {
                        canvas.drawCircle(x, y, 1.6f * scaleFactor, patPaint)
                        y += step
                    }
                    x += step
                }
            }
        }
    }

    // 2. Film sprockets if 35mm Film style
    val extraFilmPad = if (style == CollageStyle.FILM) 12f * scaleFactor else 0f
    if (style == CollageStyle.FILM) {
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(210, 255, 255, 255)
        }
        val holeW = 8f * scaleFactor
        val holeH = 5f * scaleFactor
        val stepX = 16f * scaleFactor
        val topY = 5f * scaleFactor
        val botY = baseHeight - 5f * scaleFactor - holeH
        var x = 10f * scaleFactor
        while (x + holeW < baseWidth - 6f * scaleFactor) {
            canvas.drawRoundRect(RectF(x, topY, x + holeW, topY + holeH), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
            canvas.drawRoundRect(RectF(x, botY, x + holeW, botY + holeH), 1.5f * scaleFactor, 1.5f * scaleFactor, holePaint)
            x += stepX
        }
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val contentLeft = outerMargin
    val contentTop = outerMargin + extraFilmPad
    val contentWidth = (baseWidth - outerMargin * 2f).coerceAtLeast(1f)
    val contentHeight = (baseHeight - (outerMargin + extraFilmPad) * 2f).coerceAtLeast(1f)

    layout.bounds.forEachIndexed { index, rect ->
        val slot = slotStates.getOrNull(index) ?: return@forEachIndexed
        val outerL = contentLeft + rect.left * contentWidth + innerGap / 2f
        val outerT = contentTop + rect.top * contentHeight + innerGap / 2f
        val outerR = contentLeft + rect.right * contentWidth - innerGap / 2f
        val outerB = contentTop + rect.bottom * contentHeight - innerGap / 2f
        if (outerR <= outerL || outerB <= outerT) return@forEachIndexed

        canvas.save()
        if (style == CollageStyle.SCRAPBOOK) {
            canvas.rotate(scrapbookTiltForIndex(index), (outerL + outerR) / 2f, (outerT + outerB) / 2f)
        }

        val isPolaroid = style == CollageStyle.POLAROID
        val isScrapbook = style == CollageStyle.SCRAPBOOK
        val photoRect = if (isPolaroid || isScrapbook) {
            val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                setShadowLayer(4f * scaleFactor, 0f, 2f * scaleFactor, android.graphics.Color.argb(65, 0, 0, 0))
            }
            canvas.drawRoundRect(RectF(outerL, outerT, outerR, outerB), cornerRadius, cornerRadius, framePaint)
            val pad = borderWidth.coerceAtLeast(3f * scaleFactor)
            val botPad = if (isPolaroid) borderWidth.coerceAtLeast(4f * scaleFactor) * 2.8f else pad
            RectF(outerL + pad, outerT + pad, outerR - pad, outerB - botPad)
        } else {
            RectF(outerL, outerT, outerR, outerB)
        }

        val w = photoRect.width()
        val h = photoRect.height()
        if (w <= 0f || h <= 0f) {
            canvas.restore()
            return@forEachIndexed
        }

        val slotPath = buildAndroidSlotPath(style, photoRect, cornerRadius)
        canvas.save()
        canvas.clipPath(slotPath)

        val decoded = decodeSampledBitmap(context, slot.uri, w.roundToInt(), h.roundToInt())
        if (decoded != null) {
            val matrix = Matrix()
            val flipX = if (slot.flipHorizontal) -1f else 1f
            val flipY = if (slot.flipVertical) -1f else 1f
            matrix.postScale(flipX, flipY, decoded.width / 2f, decoded.height / 2f)
            matrix.postRotate(slot.rotation.toFloat(), decoded.width / 2f, decoded.height / 2f)

            val transformed = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            val srcW = transformed.width.toFloat()
            val srcH = transformed.height.toFloat()
            val scale = if (slot.isCropFill) maxOf(w / srcW, h / srcH) else minOf(w / srcW, h / srcH)
            val dx = (w - srcW * scale) / 2f
            val dy = (h - srcH * scale) / 2f
            val drawMatrix = Matrix()
            drawMatrix.postScale(scale, scale)
            drawMatrix.postTranslate(dx, dy)
            drawMatrix.postScale(slot.scale, slot.scale, w / 2f, h / 2f)
            drawMatrix.postTranslate(slot.offsetX * w, slot.offsetY * h)
            drawMatrix.postTranslate(photoRect.left, photoRect.top)
            canvas.drawBitmap(transformed, drawMatrix, paint)
            if (transformed != decoded) transformed.recycle()
            decoded.recycle()
        }
        canvas.restore()

        if (!isPolaroid && !isScrapbook && borderWidth > 0.5f) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = borderWidth
                color = android.graphics.Color.WHITE
            }
            canvas.drawPath(slotPath, strokePaint)
        }
        canvas.restore()
    }

    val filename = "collage_${System.currentTimeMillis()}.jpg"
    val values = android.content.ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/PhotonGallery_Collages")
    }
    val resolver = context.contentResolver
    val outputUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw Exception("Failed to create MediaStore entry")
    resolver.openOutputStream(outputUri)?.use { stream ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
            throw Exception("Failed to compress bitmap to output stream")
        }
    } ?: throw Exception("Failed to open output stream")
    bitmap.recycle()

    val syncWorkRequest = OneTimeWorkRequestBuilder<MediaSyncWorker>().build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        "MediaSyncWorker",
        ExistingWorkPolicy.REPLACE,
        syncWorkRequest
    )
}
