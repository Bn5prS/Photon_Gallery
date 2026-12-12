package com.inferno.gallery.data

/**
 * Disjoint-set (Union-Find) structure over integer indices `0 until size`
 * using path halving for near-constant amortized lookup and union.
 */
internal class IntUnionFind(size: Int) {
    private val parent = IntArray(size) { it }

    fun find(x: Int): Int {
        var r = x
        while (parent[r] != r) {
            parent[r] = parent[parent[r]]
            r = parent[r]
        }
        return r
    }

    fun union(a: Int, b: Int) {
        val ra = find(a)
        val rb = find(b)
        if (ra != rb) parent[ra] = rb
    }
}
