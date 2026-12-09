package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object QrCodeUtils {

    private val decodeHints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    private val threadReader = object : ThreadLocal<MultiFormatReader>() {
        override fun initialValue(): MultiFormatReader =
            MultiFormatReader().apply { setHints(decodeHints) }
    }

    fun encodeQrMatrix(content: String, size: Int = 64): BitMatrix? = runCatching {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    }.getOrNull()

    private const val MAX_PIXELS = 16_000_000L

    suspend fun decodeFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
            val maxDim = maxOf(opts.outWidth, opts.outHeight)
            var sample = 1
            while (maxDim / sample > 1400) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching null

            try {
                decodeBitmap(bitmap)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }.getOrNull()
    }

    fun decodeBitmap(bitmap: Bitmap): String? = runCatching {
        if (bitmap.isRecycled) return@runCatching null
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0 || w.toLong() * h.toLong() > MAX_PIXELS) return@runCatching null
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        decodeLuminance(source, tryInverted = true)
    }.getOrNull()

    /**
     * Stride-safe CameraX YUV_420_888 luminance extraction & multi-pass ZXing QR decoding.
     *
     * Modern Camera2 devices (including Pixel 7+) align `rowStride` above `width` while leaving the
     * last row unpadded, so `buffer.remaining()` is `(height - 1) * rowStride + width` — passing
     * `rowStride` straight into `PlanarYUVLuminanceSource` throws `IllegalArgumentException`.
     * Tightly packing the Y plane avoids that bug across all devices and supports inverted
     * (dark-mode) QR codes as well as low-contrast monitor screens.
     */
    fun decodeImageProxy(image: ImageProxy): String? = runCatching {
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0 || width.toLong() * height.toLong() > MAX_PIXELS) return@runCatching null
        val yPlane = image.planes.firstOrNull() ?: return@runCatching null
        val buffer = yPlane.buffer.duplicate().apply { rewind() }
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val limit = buffer.limit()
        if (rowStride <= 0 || pixelStride <= 0 || limit <= 0) return@runCatching null

        val yData = ByteArray(width * height)
        if (pixelStride == 1 && rowStride == width && limit >= yData.size) {
            buffer.get(yData, 0, yData.size)
        } else if (pixelStride == 1) {
            for (row in 0 until height) {
                val srcOffset = row * rowStride
                if (srcOffset >= limit) break
                val copyLen = minOf(width, limit - srcOffset)
                if (copyLen <= 0) break
                buffer.position(srcOffset)
                buffer.get(yData, row * width, copyLen)
            }
        } else {
            for (row in 0 until height) {
                val rowStart = row * rowStride
                val dstStart = row * width
                for (col in 0 until width) {
                    val idx = rowStart + col * pixelStride
                    if (idx >= limit) break
                    yData[dstStart + col] = buffer.get(idx)
                }
            }
        }

        val fullSource = PlanarYUVLuminanceSource(
            yData,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        decodeLuminance(fullSource, tryInverted = true)
    }.getOrNull()

    private fun decodeLuminance(source: LuminanceSource, tryInverted: Boolean): String? {
        val reader = threadReader.get() ?: MultiFormatReader().apply { setHints(decodeHints) }
        try {
            runCatching {
                reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }

            reader.reset()
            runCatching {
                reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }

            if (tryInverted) {
                reader.reset()
                runCatching {
                    reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))).text
                }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
            }
            return null
        } finally {
            reader.reset()
        }
    }
}
