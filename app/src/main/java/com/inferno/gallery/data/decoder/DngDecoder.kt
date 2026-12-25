package com.inferno.gallery.data.decoder

import android.content.Context
import android.net.Uri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.ContentMetadata
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import java.io.IOException

/**
 * Coil 3 decoder for DNG files. Shows the embedded JPEG preview instead of developing sensor data.
 * Output is always a software ARGB_8888 bitmap, so it also satisfies allowHardware(false) requests.
 */
class DngDecoder(
    private val source: ImageSource,
    private val options: Options,
    private val context: Context
) : Decoder {

    override suspend fun decode(): DecodeResult {
        val uri = (source.metadata as? ContentMetadata)?.let { Uri.parse(it.uri.toString()) }
            ?: Uri.fromFile(source.file().toFile())
        val targetDim = RawImageHelper.targetDim(options.size)
        // Throw rather than return null: null hands the RAW stream to Coil's default decoder.
        // Developing a RAW file takes long: stop when the viewer no longer wants it (e.g. swiped past).
        val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        val bitmap = RawImageHelper.decodeDngBitmap(context, uri, targetDim) { job?.isActive == false }
            ?: throw IOException("No decodable preview in DNG")
        bitmap.prepareToDraw()
        return DecodeResult(
            image = bitmap.asImage(),
            isSampled = maxOf(bitmap.width, bitmap.height) >= targetDim
        )
    }

    class Factory(private val context: Context) : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val name = result.source.fileOrNull()?.name
                ?: (result.source.metadata as? ContentMetadata)?.uri?.toString()
            if (!RawImageHelper.isDng(result.mimeType, name)) return null
            return DngDecoder(result.source, options, context)
        }
    }
}
