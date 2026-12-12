package com.inferno.gallery.data.ai

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure JVM 2D point & integer bounding rectangle so DBNet + CTC OCR post-processing is fully
 * unit-testable without Android framework stubs.
 */
data class OcrPoint(val x: Float, val y: Float)

data class OcrRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

/**
 * Clockwise 4-corner text polygon `[tl, tr, br, bl]` in source image coordinates.
 */
data class OcrQuad(
    val tl: OcrPoint,
    val tr: OcrPoint,
    val br: OcrPoint,
    val bl: OcrPoint,
    val score: Float
) {
    val topWidth: Float get() = hypot((tr.x - tl.x).toDouble(), (tr.y - tl.y).toDouble()).toFloat()
    val bottomWidth: Float get() = hypot((br.x - bl.x).toDouble(), (br.y - bl.y).toDouble()).toFloat()
    val leftHeight: Float get() = hypot((bl.x - tl.x).toDouble(), (bl.y - tl.y).toDouble()).toFloat()
    val rightHeight: Float get() = hypot((br.x - tr.x).toDouble(), (br.y - tr.y).toDouble()).toFloat()

    val cropWidth: Int get() = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(1)
    val cropHeight: Int get() = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(1)

    fun boundingRect(imageWidth: Int, imageHeight: Int): OcrRect {
        val minX = minOf(tl.x, tr.x, br.x, bl.x).toInt().coerceIn(0, imageWidth)
        val minY = minOf(tl.y, tr.y, br.y, bl.y).toInt().coerceIn(0, imageHeight)
        val maxX = maxOf(tl.x, tr.x, br.x, bl.x).roundToInt().coerceIn(minX, imageWidth)
        val maxY = maxOf(tl.y, tr.y, br.y, bl.y).roundToInt().coerceIn(minY, imageHeight)
        return OcrRect(minX, minY, maxX, maxY)
    }

    /**
     * Maps a normalized horizontal span `[startFrac, endFrac]` (or vertical if [isVerticalRotated])
     * along this quad back into an axis-aligned [OcrRect] for exact search-term highlighting.
     */
    fun subSpanRect(
        startFrac: Float,
        endFrac: Float,
        imageWidth: Int,
        imageHeight: Int,
        isVerticalRotated: Boolean = false
    ): OcrRect {
        val t0 = startFrac.coerceIn(0f, 1f)
        val t1 = endFrac.coerceIn(t0, 1f)
        fun lerp(a: OcrPoint, b: OcrPoint, t: Float) =
            OcrPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

        val p0: OcrPoint
        val p1: OcrPoint
        val p2: OcrPoint
        val p3: OcrPoint
        if (!isVerticalRotated) {
            p0 = lerp(tl, tr, t0)
            p1 = lerp(tl, tr, t1)
            p2 = lerp(bl, br, t1)
            p3 = lerp(bl, br, t0)
        } else {
            // Vertical crops were rotated 90° clockwise before recognition, so left-to-right
            // reading order in the rotated crop corresponds to bottom-to-top along the quad.
            p0 = lerp(bl, tl, t0)
            p1 = lerp(bl, tl, t1)
            p2 = lerp(br, tr, t1)
            p3 = lerp(br, tr, t0)
        }
        val minX = minOf(p0.x, p1.x, p2.x, p3.x).toInt().coerceIn(0, imageWidth)
        val minY = minOf(p0.y, p1.y, p2.y, p3.y).toInt().coerceIn(0, imageHeight)
        val maxX = maxOf(p0.x, p1.x, p2.x, p3.x).roundToInt().coerceIn(minX, imageWidth)
        val maxY = maxOf(p0.y, p1.y, p2.y, p3.y).roundToInt().coerceIn(minY, imageHeight)
        return OcrRect(minX, minY, maxX, maxY)
    }
}

data class CtcWordSpan(
    val text: String,
    val startFraction: Float,
    val endFraction: Float
)

data class CtcDecodeResult(
    val text: String,
    val confidence: Float,
    val words: List<CtcWordSpan>
)

/**
 * Pure Kotlin DBNet detector post-processing (connected components + convex hull + minimum-area
 * oriented bounding rectangle + polygon unclipping + reading-order sorting) and PP-OCRv5 CTC
 * greedy decoding with word-level span tracking.
 */
object OcrPostProcessor {

    /**
     * Computes PaddleOCR `DetResizeForTest` dimensions (`limit_type = "max"`):
     * downscales if `max(w, h) > limitSideLen`, then rounds both sides to multiples of 32 (`>= 32`).
     */
    fun computeDetResizeDims(
        srcWidth: Int,
        srcHeight: Int,
        limitSideLen: Int = OcrModelRegistry.DET_LIMIT_SIDE_LEN
    ): Pair<Int, Int> {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val maxSide = max(safeW, safeH)
        val ratio = if (maxSide > limitSideLen) limitSideLen.toFloat() / maxSide.toFloat() else 1f
        val resizeW = ((safeW * ratio) / 32f).roundToInt().coerceAtLeast(1) * 32
        val resizeH = ((safeH * ratio) / 32f).roundToInt().coerceAtLeast(1) * 32
        return resizeW to resizeH
    }

    /**
     * Computes upright target width for a warped recognition crop directly at [recHeight] (`48px`),
     * bounded by [recMaxWidth] so wide paragraph lines do not inflate transformer attention width.
     */
    fun computeRecTargetWidth(
        rawWidth: Float,
        rawHeight: Float,
        recHeight: Int = OcrModelRegistry.REC_IMG_HEIGHT,
        recMaxWidth: Int = OcrModelRegistry.REC_MAX_WIDTH
    ): Int {
        val safeW = rawWidth.coerceAtLeast(1f)
        val safeH = rawHeight.coerceAtLeast(1f)
        val ratio = safeW / safeH
        return ceil(recHeight * ratio).toInt().coerceIn(8, recMaxWidth.coerceAtLeast(32))
    }

    /**
     * Builds the PP-OCRv5 CTC vocabulary matching RapidOCR / PaddleOCR `CTCLabelDecode`:
     * - Index `0`: `""` (CTC blank token)
     * - Indices `1..N`: characters from `ppocrv5_dict.txt` in exact order
     * - Index `N + 1`: `" "` (ASCII space, appended at the end)
     */
    fun buildVocabulary(dictLines: List<String>): List<String> {
        val vocab = ArrayList<String>(dictLines.size + 2)
        vocab.add("") // index 0 = CTC blank
        vocab.addAll(dictLines)
        vocab.add(" ") // trailing ASCII space token
        return vocab
    }

    /**
     * Extracts oriented, unclipped, reading-order-sorted text quads from a DBNet `[mapH * mapW]`
     * probability map.
     */
    fun extractTextBoxes(
        probMap: FloatArray,
        mapW: Int,
        mapH: Int,
        srcW: Int,
        srcH: Int,
        thresh: Float = OcrModelRegistry.DET_THRESH,
        boxThresh: Float = OcrModelRegistry.DET_BOX_THRESH,
        unclipRatio: Float = OcrModelRegistry.DET_UNCLIP_RATIO,
        maxCandidates: Int = OcrModelRegistry.DET_MAX_CANDIDATES
    ): List<OcrQuad> {
        val total = mapW * mapH
        if (mapW <= 0 || mapH <= 0 || probMap.size < total) return emptyList()

        val binary = ByteArray(total)
        for (i in 0 until total) {
            if (probMap[i] >= thresh) binary[i] = 1
        }

        val visited = ByteArray(total)
        val queue = IntArray(total)
        val scaleX = srcW.toFloat() / mapW.toFloat()
        val scaleY = srcH.toFloat() / mapH.toFloat()

        val candidates = ArrayList<OcrQuad>()
        val boundaryX = ArrayList<Int>(256)
        val boundaryY = ArrayList<Int>(256)

        for (startIdx in 0 until total) {
            if (binary[startIdx].toInt() == 0 || visited[startIdx].toInt() != 0) continue

            var head = 0
            var tail = 0
            queue[tail++] = startIdx
            visited[startIdx] = 1

            var count = 0
            var probSum = 0.0
            var minX = mapW
            var maxX = 0
            var minY = mapH
            var maxY = 0
            boundaryX.clear()
            boundaryY.clear()

            while (head < tail) {
                val idx = queue[head++]
                val y = idx / mapW
                val x = idx - y * mapW

                count++
                probSum += probMap[idx].toDouble()
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y

                var isBoundary = (x == 0 || x == mapW - 1 || y == 0 || y == mapH - 1)

                // 4-connected neighbors
                if (x > 0) {
                    val n = idx - 1
                    if (binary[n].toInt() != 0) {
                        if (visited[n].toInt() == 0) {
                            visited[n] = 1
                            queue[tail++] = n
                        }
                    } else isBoundary = true
                }
                if (x + 1 < mapW) {
                    val n = idx + 1
                    if (binary[n].toInt() != 0) {
                        if (visited[n].toInt() == 0) {
                            visited[n] = 1
                            queue[tail++] = n
                        }
                    } else isBoundary = true
                }
                if (y > 0) {
                    val n = idx - mapW
                    if (binary[n].toInt() != 0) {
                        if (visited[n].toInt() == 0) {
                            visited[n] = 1
                            queue[tail++] = n
                        }
                    } else isBoundary = true
                }
                if (y + 1 < mapH) {
                    val n = idx + mapW
                    if (binary[n].toInt() != 0) {
                        if (visited[n].toInt() == 0) {
                            visited[n] = 1
                            queue[tail++] = n
                        }
                    } else isBoundary = true
                }

                if (isBoundary) {
                    boundaryX.add(x)
                    boundaryY.add(y)
                }
            }

            if (count < 10) continue
            val bboxW = maxX - minX + 1
            val bboxH = maxY - minY + 1
            if (bboxW < 3 || bboxH < 3) continue

            val meanScore = (probSum / count).toFloat()
            if (meanScore < boxThresh) continue

            val boundaryPts = ArrayList<OcrPoint>(boundaryX.size)
            for (i in boundaryX.indices) {
                boundaryPts.add(OcrPoint(boundaryX[i].toFloat(), boundaryY[i].toFloat()))
            }

            val hull = convexHull(boundaryPts)
            val unclipped = if (hull.size >= 3) {
                minAreaRectUnclipped(hull, unclipRatio)
            } else {
                val area = (bboxW * bboxH).toFloat()
                val perimeter = 2f * (bboxW + bboxH)
                val offset = (area * unclipRatio / perimeter).coerceAtLeast(1f)
                arrayOf(
                    OcrPoint(minX - offset, minY - offset),
                    OcrPoint(maxX + 1f + offset, minY - offset),
                    OcrPoint(maxX + 1f + offset, maxY + 1f + offset),
                    OcrPoint(minX - offset, maxY + 1f + offset)
                )
            }

            val ordered = orderCornersClockwise(unclipped)
            val scaled = Array(4) { i ->
                OcrPoint(
                    x = (ordered[i].x * scaleX).coerceIn(0f, srcW.toFloat()),
                    y = (ordered[i].y * scaleY).coerceIn(0f, srcH.toFloat())
                )
            }
            val quad = OcrQuad(scaled[0], scaled[1], scaled[2], scaled[3], meanScore)
            if (quad.cropWidth >= 6 && quad.cropHeight >= 6) {
                candidates.add(quad)
            }
        }

        if (candidates.isEmpty()) return emptyList()

        val limited = if (candidates.size > maxCandidates) {
            candidates.sortedByDescending { it.score }.take(maxCandidates)
        } else {
            candidates
        }
        return sortReadingOrder(limited)
    }

    /**
     * Andrew's monotone chain 2D convex hull in counter-clockwise order.
     */
    internal fun convexHull(points: List<OcrPoint>): List<OcrPoint> {
        if (points.size <= 3) return points
        val sorted = points.sortedWith(compareBy<OcrPoint> { it.x }.thenBy { it.y })
        val lower = ArrayList<OcrPoint>(sorted.size)
        for (p in sorted) {
            while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
                lower.removeAt(lower.size - 1)
            }
            lower.add(p)
        }
        val upper = ArrayList<OcrPoint>(sorted.size)
        for (i in sorted.lastIndex downTo 0) {
            val p = sorted[i]
            while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
                upper.removeAt(upper.size - 1)
            }
            upper.add(p)
        }
        lower.removeAt(lower.lastIndex)
        upper.removeAt(upper.lastIndex)
        lower.addAll(upper)
        return lower
    }

    private fun cross(o: OcrPoint, a: OcrPoint, b: OcrPoint): Float {
        return (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    }

    /**
     * Computes the exact minimum-area oriented bounding rectangle of a convex hull and unclips
     * its 4 edges outward by `offset = (area * unclipRatio) / perimeter` (mathematically equivalent
     * to `pyclipper.PyclipperOffset` on the rectangle).
     */
    internal fun minAreaRectUnclipped(hull: List<OcrPoint>, unclipRatio: Float): Array<OcrPoint> {
        var bestArea = Float.MAX_VALUE
        var bestUx = 1f
        var bestUy = 0f
        var bestMinU = 0f
        var bestMaxU = 0f
        var bestMinV = 0f
        var bestMaxV = 0f

        val n = hull.size
        for (i in 0 until n) {
            val p1 = hull[i]
            val p2 = hull[(i + 1) % n]
            val ex = p2.x - p1.x
            val ey = p2.y - p1.y
            val len = hypot(ex.toDouble(), ey.toDouble()).toFloat()
            if (len < 1e-5f) continue

            val ux = ex / len
            val uy = ey / len
            val vx = -uy
            val vy = ux

            var minU = Float.MAX_VALUE
            var maxU = -Float.MAX_VALUE
            var minV = Float.MAX_VALUE
            var maxV = -Float.MAX_VALUE

            for (p in hull) {
                val u = p.x * ux + p.y * uy
                val v = p.x * vx + p.y * vy
                if (u < minU) minU = u
                if (u > maxU) maxU = u
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }

            val w = (maxU - minU) + 1f
            val h = (maxV - minV) + 1f
            val area = w * h
            if (area < bestArea) {
                bestArea = area
                bestUx = ux
                bestUy = uy
                bestMinU = minU
                bestMaxU = maxU + 1f
                bestMinV = minV
                bestMaxV = maxV + 1f
            }
        }

        val rectW = (bestMaxU - bestMinU).coerceAtLeast(1f)
        val rectH = (bestMaxV - bestMinV).coerceAtLeast(1f)
        val area = rectW * rectH
        val perimeter = 2f * (rectW + rectH)
        val offset = (area * unclipRatio / perimeter).coerceAtLeast(1f)

        val u0 = bestMinU - offset
        val u1 = bestMaxU + offset
        val v0 = bestMinV - offset
        val v1 = bestMaxV + offset

        val vx = -bestUy
        val vy = bestUx

        fun toWorld(u: Float, v: Float) = OcrPoint(
            x = u * bestUx + v * vx,
            y = u * bestUy + v * vy
        )

        return arrayOf(
            toWorld(u0, v0),
            toWorld(u1, v0),
            toWorld(u1, v1),
            toWorld(u0, v1)
        )
    }

    /**
     * Orders 4 quad corners clockwise as `[topLeft, topRight, bottomRight, bottomLeft]`.
     */
    internal fun orderCornersClockwise(pts: Array<OcrPoint>): Array<OcrPoint> {
        val xSorted = pts.sortedWith(compareBy<OcrPoint> { it.x }.thenBy { it.y })
        val leftPair = xSorted.subList(0, 2)
        val rightPair = xSorted.subList(2, 4)

        val (tl, bl) = if (leftPair[0].y <= leftPair[1].y) {
            leftPair[0] to leftPair[1]
        } else {
            leftPair[1] to leftPair[0]
        }

        val (tr, br) = if (rightPair[0].y <= rightPair[1].y) {
            rightPair[0] to rightPair[1]
        } else {
            rightPair[1] to rightPair[0]
        }
        return arrayOf(tl, tr, br, bl)
    }

    /**
     * Reading-order sort matching PaddleOCR / RapidOCR `sorted_boxes`: top-to-bottom, swapping
     * horizontally adjacent boxes on the same visual line into left-to-right order.
     */
    fun sortReadingOrder(boxes: List<OcrQuad>): List<OcrQuad> {
        if (boxes.size <= 1) return boxes
        val sorted = boxes.sortedWith(compareBy<OcrQuad> { it.tl.y }.thenBy { it.tl.x }).toMutableList()
        for (i in 0 until sorted.size - 1) {
            for (j in i downTo 0) {
                val a = sorted[j]
                val b = sorted[j + 1]
                val lineTolerance = max(10f, min(a.cropHeight, b.cropHeight) * 0.45f)
                if (abs(b.tl.y - a.tl.y) < lineTolerance && b.tl.x < a.tl.x) {
                    sorted[j] = b
                    sorted[j + 1] = a
                } else {
                    break
                }
            }
        }
        return sorted
    }

    /**
     * Greedy CTC decoder for a single recognition sequence `[timeSteps * vocabSize]` (row-major
     * softmax probabilities from PP-OCRv5_mobile_rec), collapsing consecutive duplicate indices,
     * stripping blank (`0`), and extracting word-level horizontal spans across [validWidthRatio].
     */
    fun decodeCtc(
        probs: FloatArray,
        offset: Int,
        timeSteps: Int,
        vocabSize: Int,
        vocab: List<String>,
        validWidthRatio: Float = 1f
    ): CtcDecodeResult {
        if (timeSteps <= 0 || vocabSize <= 0 || probs.size < offset + timeSteps * vocabSize) {
            return CtcDecodeResult("", 0f, emptyList())
        }

        val effectiveSteps = max(1f, timeSteps * validWidthRatio.coerceIn(0.05f, 1f))
        val maxDecodeStep = min(timeSteps, ceil(effectiveSteps).toInt() + 2)
        val sb = StringBuilder(maxDecodeStep)
        val words = ArrayList<CtcWordSpan>()
        val wordBuf = StringBuilder()
        var wordStartStep = -1
        var wordEndStep = -1

        var prevIdx = -1
        var confSum = 0.0
        var charCount = 0

        fun flushWord() {
            if (wordBuf.isNotEmpty() && wordStartStep >= 0) {
                val startFrac = (wordStartStep.toFloat() / effectiveSteps).coerceIn(0f, 1f)
                val endFrac = ((wordEndStep + 1).toFloat() / effectiveSteps).coerceIn(startFrac, 1f)
                words.add(CtcWordSpan(wordBuf.toString(), startFrac, endFrac))
                wordBuf.clear()
            }
            wordStartStep = -1
            wordEndStep = -1
        }

        for (t in 0 until maxDecodeStep) {
            val rowBase = offset + t * vocabSize
            var bestIdx = 0
            var bestProb = probs[rowBase]
            for (v in 1 until vocabSize) {
                val p = probs[rowBase + v]
                if (p > bestProb) {
                    bestProb = p
                    bestIdx = v
                }
            }

            val isDuplicate = (bestIdx == prevIdx)
            prevIdx = bestIdx

            // Index 0 is CTC blank; duplicate consecutive tokens are collapsed.
            if (bestIdx == 0 || isDuplicate) continue
            if (bestIdx >= vocab.size) continue

            val token = vocab[bestIdx]
            if (token.isEmpty()) continue

            sb.append(token)
            confSum += bestProb.toDouble()
            charCount++

            if (token.isBlank()) {
                flushWord()
            } else {
                if (wordStartStep < 0) wordStartStep = t
                wordEndStep = t
                wordBuf.append(token)
            }
        }
        flushWord()

        val text = sb.toString().trim()
        val avgConf = if (charCount > 0) (confSum / charCount).toFloat() else 0f
        return CtcDecodeResult(text = text, confidence = avgConf, words = words)
    }

    internal fun stemToken(raw: String): String {
        val norm = buildString(raw.length) {
            for (ch in raw) {
                if (ch.isLetterOrDigit()) append(ch.lowercaseChar())
            }
        }
        if (norm.length <= 2) return norm
        var s = when {
            norm.endsWith("sses") && norm.length > 4 -> norm.dropLast(2)

            norm.endsWith("ies") && norm.length > 3 -> norm.dropLast(2)

            norm.endsWith("ied") && norm.length > 3 -> norm.dropLast(2)

            norm.endsWith("ves") && norm.length > 4 -> norm.dropLast(3) + "f"

            norm.endsWith("es") && norm.length > 4 && (
                norm.endsWith("shes") || norm.endsWith("ches") ||
                    norm.endsWith("xes") || norm.endsWith("zes")
                ) -> norm.dropLast(2)

            norm.endsWith("s") && !norm.endsWith("ss") && norm.length > 3 -> norm.dropLast(1)

            else -> norm
        }
        if (s.endsWith("ing") && s.length > 5) {
            s = s.dropLast(3)
            if (s.length >= 4 && s[s.length - 1] == s[s.length - 2] && s.last() !in "lsz") {
                s = s.dropLast(1)
            }
        } else if (s.endsWith("ed") && s.length > 4) {
            s = s.dropLast(2)
            if (s.length >= 4 && s[s.length - 1] == s[s.length - 2] && s.last() !in "lsz") {
                s = s.dropLast(1)
            }
        }
        if (s.endsWith("y") && s.length > 3 && s[s.length - 2] !in "aeiou") {
            s = s.dropLast(1) + "i"
        }
        if (s.endsWith("e") && s.length > 4 && !s.endsWith("ee")) {
            s = s.dropLast(1)
        }
        return s
    }

    /**
     * Pure JVM-testable OCR highlight box matcher supporting exact phrase, word-span,
     * sliding adjacent-word CTC splits, punctuation-normalized tokens, and FTS4 Porter-stem
     * equivalents (so stemmed queries like "invoices" highlight "Invoice").
     */
    fun findMatchingHighlightBoxes(
        lines: List<Triple<String, OcrRect, List<Pair<String, OcrRect>>>>,
        query: String
    ): List<OcrRect> {
        val cleanHighlight = query.trim()
        if (cleanHighlight.isEmpty() || lines.isEmpty()) return emptyList()

        fun normAlphaNum(s: String): String = buildString(s.length) {
            for (ch in s) {
                if (ch.isLetterOrDigit()) append(ch.lowercaseChar())
            }
        }

        fun unionRect(a: OcrRect, b: OcrRect): OcrRect = OcrRect(
            left = min(a.left, b.left),
            top = min(a.top, b.top),
            right = max(a.right, b.right),
            bottom = max(a.bottom, b.bottom)
        )

        fun collectMatches(rawTokens: List<String>): List<OcrRect> {
            val normTokens = rawTokens.map(::normAlphaNum).filter { it.isNotEmpty() }
            val stemTokens = normTokens.map(::stemToken).filter { it.length >= 3 }.distinct()
            val rects = ArrayList<OcrRect>()

            for ((lineText, lineBox, words) in lines) {
                if (cleanHighlight.contains(" ") && lineText.contains(cleanHighlight, ignoreCase = true)) {
                    rects.add(lineBox)
                    continue
                }
                val matchedWords = words.filter { (wordText, _) ->
                    rawTokens.any { token -> wordText.contains(token, ignoreCase = true) }
                }
                if (matchedWords.isNotEmpty()) {
                    matchedWords.forEach { rects.add(it.second) }
                    continue
                }
                if (rawTokens.any { token -> lineText.contains(token, ignoreCase = true) }) {
                    rects.add(lineBox)
                    continue
                }

                // Normalized alphanumeric & FTS4-stem match per word
                val wordNorms = words.map { normAlphaNum(it.first) }
                val normOrStemMatches = ArrayList<OcrRect>()
                for (i in words.indices) {
                    val nw = wordNorms[i]
                    if (nw.isEmpty()) continue
                    val nwStem = if (nw.length >= 3) stemToken(nw) else ""
                    val isHit = normTokens.any { nt -> nw.contains(nt) } ||
                        (
                            nwStem.length >= 3 && stemTokens.any { st ->
                                nwStem == st || (st.length >= 4 && nwStem.startsWith(st))
                            }
                            )
                    if (isHit) {
                        normOrStemMatches.add(words[i].second)
                    }
                }
                if (normOrStemMatches.isNotEmpty()) {
                    rects.addAll(normOrStemMatches)
                    continue
                }

                // Sliding 2..4 adjacent word window (handles CTC splits like "In voice" or "2025 - 12")
                if (words.size >= 2 && normTokens.isNotEmpty()) {
                    var windowHit = false
                    for (start in words.indices) {
                        val combined = StringBuilder()
                        var accRect = words[start].second
                        val maxSpan = min(words.size - 1, start + 3)
                        for (end in start + 1..maxSpan) {
                            if (end == start + 1) combined.append(wordNorms[start])
                            combined.append(wordNorms[end])
                            accRect = unionRect(accRect, words[end].second)
                            val merged = combined.toString()
                            if (merged.length < 3) continue
                            val mergedStem = stemToken(merged)
                            if (normTokens.any { nt -> nt.length >= 3 && merged.contains(nt) } ||
                                (mergedStem.length >= 3 && stemTokens.any { st -> mergedStem == st })
                            ) {
                                rects.add(accRect)
                                windowHit = true
                                break
                            }
                        }
                        if (windowHit) break
                    }
                    if (windowHit) continue
                }

                // Whole-line normalized & stemmed token fallback (when word boxes are empty or fragmented)
                val nl = normAlphaNum(lineText)
                if (nl.isNotEmpty() && (
                        normTokens.any { nt -> nl.contains(nt) } ||
                            (
                                stemTokens.isNotEmpty() && lineText.split(Regex("[\\s_\\-\\./:;]+"))
                                    .map(::stemToken)
                                    .any { ls -> ls.length >= 3 && stemTokens.contains(ls) }
                                )
                        )
                ) {
                    rects.add(lineBox)
                }
            }
            return rects.distinct()
        }

        val wsTokens = cleanHighlight.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (wsTokens.isEmpty()) return emptyList()

        val primary = collectMatches(wsTokens)
        if (primary.isNotEmpty()) return primary

        // Fallback for hyphen/underscore/slash/dot compound search queries (matches Search tokenizer)
        val punctuationSplitTokens = cleanHighlight
            .split(Regex("[\\s_\\-\\./:;@#+]+"))
            .filter { token -> token.count { it.isLetterOrDigit() } >= 2 }
            .distinct()
        if (punctuationSplitTokens.isNotEmpty() && punctuationSplitTokens != wsTokens) {
            return collectMatches(punctuationSplitTokens)
        }
        return emptyList()
    }
}
