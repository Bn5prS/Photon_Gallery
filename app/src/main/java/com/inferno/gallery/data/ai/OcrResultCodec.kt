package com.inferno.gallery.data.ai

import android.graphics.Rect
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets

/**
 * Compact binary serializer for [OcrResult] line/word layout geometry persisted in Room.
 *
 * Avoids JSON parsing and per-word relational rows so cached photos restore full selectable
 * bounds and search-highlight boxes in < 1 ms without re-running PP-OCRv5 inference.
 */
object OcrResultCodec {

    private const val FORMAT_VERSION: Byte = 1
    private const val MAX_REASONABLE_LINES = 4_096
    private const val MAX_REASONABLE_WORDS = 2_048

    internal data class RawWord(
        val text: String,
        val rect: OcrRect
    )

    internal data class RawLine(
        val text: String,
        val confidence: Float,
        val rect: OcrRect,
        val words: List<RawWord>
    )

    internal fun encodeRawLines(lines: List<RawLine>): ByteArray {
        val baos = ByteArrayOutputStream(lines.size * 64 + 8)
        DataOutputStream(baos).use { out ->
            out.writeByte(FORMAT_VERSION.toInt())
            out.writeInt(lines.size)
            for (line in lines) {
                writeString(out, line.text)
                out.writeFloat(line.confidence)
                writeRect(out, line.rect)
                out.writeInt(line.words.size)
                for (word in line.words) {
                    writeString(out, word.text)
                    writeRect(out, word.rect)
                }
            }
        }
        return baos.toByteArray()
    }

    internal fun decodeRawLines(blob: ByteArray): List<RawLine>? {
        if (blob.isEmpty()) return null
        return runCatching {
            DataInputStream(ByteArrayInputStream(blob)).use { input ->
                val version = input.readByte()
                if (version != FORMAT_VERSION) return null
                val lineCount = input.readInt()
                if (lineCount < 0 || lineCount > MAX_REASONABLE_LINES) return null
                val lines = ArrayList<RawLine>(lineCount)
                for (i in 0 until lineCount) {
                    val lineText = readString(input) ?: return null
                    val confidence = input.readFloat()
                    val lineRect = readRect(input)
                    val wordCount = input.readInt()
                    if (wordCount < 0 || wordCount > MAX_REASONABLE_WORDS) return null
                    val words = ArrayList<RawWord>(wordCount)
                    for (w in 0 until wordCount) {
                        val wordText = readString(input) ?: return null
                        val wordRect = readRect(input)
                        words.add(RawWord(wordText, wordRect))
                    }
                    lines.add(RawLine(lineText, confidence, lineRect, words))
                }
                lines
            }
        }.getOrNull()
    }

    fun encodeLines(lines: List<OcrTextLine>): ByteArray {
        val raw = lines.map { line ->
            RawLine(
                text = line.text,
                confidence = line.confidence,
                rect = OcrRect(
                    left = line.boundingBox.left,
                    top = line.boundingBox.top,
                    right = line.boundingBox.right,
                    bottom = line.boundingBox.bottom
                ),
                words = line.words.map { w ->
                    RawWord(
                        text = w.text,
                        rect = OcrRect(
                            left = w.boundingBox.left,
                            top = w.boundingBox.top,
                            right = w.boundingBox.right,
                            bottom = w.boundingBox.bottom
                        )
                    )
                }
            )
        }
        return encodeRawLines(raw)
    }

    fun decodeResult(imageWidth: Int, imageHeight: Int, blob: ByteArray): OcrResult? {
        if (imageWidth <= 0 || imageHeight <= 0) return null
        val rawLines = decodeRawLines(blob) ?: return null
        val lines = rawLines.map { raw ->
            OcrTextLine(
                text = raw.text,
                confidence = raw.confidence,
                boundingBox = Rect(raw.rect.left, raw.rect.top, raw.rect.right, raw.rect.bottom),
                words = raw.words.map { w ->
                    OcrTextWord(
                        text = w.text,
                        boundingBox = Rect(w.rect.left, w.rect.top, w.rect.right, w.rect.bottom)
                    )
                }
            )
        }
        val fullText = lines.joinToString("\n") { it.text }
        return OcrResult(
            fullText = fullText,
            lines = lines,
            imageWidth = imageWidth,
            imageHeight = imageHeight
        )
    }

    private fun writeRect(out: DataOutputStream, r: OcrRect) {
        out.writeInt(r.left)
        out.writeInt(r.top)
        out.writeInt(r.right)
        out.writeInt(r.bottom)
    }

    private fun readRect(input: DataInputStream): OcrRect {
        return OcrRect(
            left = input.readInt(),
            top = input.readInt(),
            right = input.readInt(),
            bottom = input.readInt()
        )
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        out.writeInt(bytes.size)
        if (bytes.isNotEmpty()) {
            out.write(bytes)
        }
    }

    private fun readString(input: DataInputStream): String? {
        val len = input.readInt()
        if (len < 0 || len > 1_048_576) return null
        if (len == 0) return ""
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }
}
