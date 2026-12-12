package com.inferno.gallery.ui.components

import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

internal class GridSpacingItemDecoration(
    private val spacingPx: Int,
    private val spanCountProvider: () -> Int
) : RecyclerView.ItemDecoration() {
    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State
    ) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return

        val adapter = parent.adapter ?: return
        val viewType = adapter.getItemViewType(position)
        if (viewType == VIEW_TYPE_HEADER || viewType == VIEW_TYPE_COMPOSE_HEADER) {
            outRect.set(0, 0, 0, 0)
            return
        }

        val spanCount = spanCountProvider().coerceAtLeast(1)
        val lp = view.layoutParams as? GridLayoutManager.LayoutParams
        if (lp != null) {
            val spanIndex = lp.spanIndex
            outRect.left = spanIndex * spacingPx / spanCount
            outRect.right = spacingPx - (spanIndex + 1) * spacingPx / spanCount
            outRect.top = spacingPx
            outRect.bottom = 0
        } else {
            outRect.set(0, spacingPx, 0, 0)
        }
    }
}
