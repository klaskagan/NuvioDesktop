package com.nuvio.app.core.ui

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.pxOrElse
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/**
 * Most pixels an image may be decoded at: 40 MP (160 MB as a bitmap). The largest images the app
 * shows (TMDB originals of 2000x3000 and 3840x2160, 4K fanart, gallery originals) are 6 to 9 MP.
 */
internal const val MaxDecodedImagePixels = 40_000_000L

/** Enough of a file to hold the header of a JPEG with large metadata blocks. */
private const val HEADER_PEEK_BYTES = 256L * 1024

/** Width and height an encoded image declares, read from its header without decoding pixels. */
internal fun encodedImageSize(bytes: ByteArray): Pair<Int, Int>? = runCatching {
    Codec.makeFromData(Data.makeFromBytes(bytes)).use { codec -> codec.width to codec.height }
}.getOrNull()?.takeIf { (w, h) -> w > 0 && h > 0 }

/**
 * Reads an image's header before Coil's own decoder runs. An image within [maxPixels] goes on to that
 * decoder unchanged. A larger JPEG or WebP is decoded at a reduced size; any other larger image fails
 * instead of allocating a bitmap of the size its header claims.
 */
internal class ImageSizeBudgetDecoder(
    private val source: ImageSource,
    private val options: Options,
    private val maxPixels: Long,
) : Decoder {

    override suspend fun decode(): DecodeResult? {
        val prefix = source.source().peek().use { peek ->
            peek.request(HEADER_PEEK_BYTES)
            peek.readByteArray(minOf(peek.buffer.size, HEADER_PEEK_BYTES))
        }
        var bytes: ByteArray? = null
        val (width, height) = encodedImageSize(prefix) ?: run {
            // The whole file was read and Skia cannot read it: another decoder (SVG) may.
            if (prefix.size < HEADER_PEEK_BYTES) return null
            val all = source.source().peek().use { it.readByteArray() }
            bytes = all
            encodedImageSize(all) ?: return null
        }
        if (width.toLong() * height <= maxPixels) return null
        val all = bytes ?: source.source().peek().use { it.readByteArray() }
        return decodeReduced(all, width, height)
            ?: throw IllegalStateException("Image of ${width}x${height} is larger than the decode budget")
    }

    private fun decodeReduced(bytes: ByteArray, width: Int, height: Int): DecodeResult? {
        val codec = runCatching { Codec.makeFromData(Data.makeFromBytes(bytes)) }.getOrNull() ?: return null
        codec.use {
            // JPEG decodes at n/8 of its size without the full bitmap, WebP at any size; other formats cannot.
            if (codec.encodedImageFormat != EncodedImageFormat.JPEG && codec.encodedImageFormat != EncodedImageFormat.WEBP) {
                return null
            }
            val eighths = (7 downTo 1).firstOrNull { n -> scaled(width, n) * scaled(height, n) <= maxPixels } ?: return null
            val decoded = Bitmap()
            if (!decoded.allocPixels(ImageInfo.makeN32Premul(scaled(width, eighths).toInt(), scaled(height, eighths).toInt()))) {
                decoded.close()
                return null
            }
            if (runCatching { codec.readPixels(decoded) }.isFailure) {
                decoded.close()
                return null
            }
            return DecodeResult(image = fitToRequest(decoded).asImage(), isSampled = true)
        }
    }

    /** Scales [decoded] down to the request's size, as Coil's own decoder would; closes it when replaced. */
    private fun fitToRequest(decoded: Bitmap): Bitmap {
        val w = decoded.width
        val h = decoded.height
        val multiplier = DecodeUtils.computeSizeMultiplier(
            w,
            h,
            options.size.width.pxOrElse { w },
            options.size.height.pxOrElse { h },
            options.scale,
            options.maxBitmapSize,
        ).coerceAtMost(1.0)
        val tw = (w * multiplier).roundToInt().coerceAtLeast(1)
        val th = (h * multiplier).roundToInt().coerceAtLeast(1)
        if (tw == w && th == h) return decoded
        val target = Bitmap()
        if (!target.allocPixels(ImageInfo.makeN32Premul(tw, th))) {
            target.close()
            return decoded
        }
        Image.makeFromBitmap(decoded).use { image ->
            Canvas(target).use { canvas ->
                canvas.drawImageRect(
                    image,
                    Rect.makeWH(w.toFloat(), h.toFloat()),
                    Rect.makeWH(tw.toFloat(), th.toFloat()),
                    SamplingMode.LINEAR,
                    null,
                    true,
                )
            }
        }
        decoded.close()
        return target
    }

    class Factory(private val maxPixels: Long = MaxDecodedImagePixels) : Decoder.Factory {
        // Every source is checked by its content: a type or name saying "svg" proves nothing, and an
        // SVG has no header Skia's codec reads, so it passes on to the SVG decoders.
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder =
            ImageSizeBudgetDecoder(result.source, options, maxPixels)
    }
}

private fun scaled(dimension: Int, eighths: Int): Long = ceil(dimension * eighths / 8.0).toLong()
