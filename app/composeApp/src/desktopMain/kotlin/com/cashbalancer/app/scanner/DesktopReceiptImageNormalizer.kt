package com.cashbalancer.app.scanner

import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream

/**
 * Normalizes any Desktop image (JPEG, PNG, WebP, BMP, GIF, TIFF, plus macOS HEIC via `/usr/bin/sips`)
 * into an upright, metadata-stripped baseline RGB JPEG strictly `<= 500,000` bytes.
 */
internal object DesktopReceiptImageNormalizer {

    fun normalize(
        rawBytes: ByteArray,
        source: ReceiptImageSource,
        sourceFile: File? = null,
    ): Result<CapturedReceiptImage> = runCatching {
        var workingBytes = rawBytes
        var orientation = ReceiptImageSpec.readJpegExifOrientation(workingBytes)

        var decoded: BufferedImage? = decodeBufferedImage(workingBytes)
        if (decoded == null && sourceFile != null && isMacOs()) {
            val sipsConverted = convertWithMacSips(sourceFile)
            if (sipsConverted != null) {
                workingBytes = sipsConverted
                orientation = ReceiptImageSpec.readJpegExifOrientation(workingBytes)
                decoded = decodeBufferedImage(workingBytes)
            }
        }

        val srcImage = decoded
            ?: throw IllegalArgumentException("Unsupported image format. Choose a JPEG, PNG, HEIC, or WebP photo.")

        val upright = applyExifOrientation(srcImage, orientation)
        val maxDims = listOf(1600, 1360, 1120, 900, 720, 600)
        val qualities = listOf(0.84f, 0.74f, 0.64f, 0.54f, 0.44f, 0.35f)

        for (maxDim in maxDims) {
            val target = ReceiptImageSpec.computeTargetDimensions(upright.width, upright.height, maxDim)
            val scaled = if (target.widthPx == upright.width && target.heightPx == upright.height) {
                upright
            } else {
                scaleRgbImage(upright, target.widthPx, target.heightPx)
            }
            for (quality in qualities) {
                val encoded = encodeJpeg(scaled, quality)
                val stripped = ReceiptImageSpec.stripJpegMetadataSegments(encoded, keepJfifApp0 = false)
                if (stripped.size <= ReceiptImageSpec.MAX_RECEIPT_JPEG_BYTES) {
                    val dims = ReceiptImageSpec.validateBackendJpeg(stripped).getOrNull()
                    if (dims != null) {
                        return@runCatching CapturedReceiptImage(
                            jpegBytes = stripped,
                            widthPx = dims.widthPx,
                            heightPx = dims.heightPx,
                            source = source,
                        )
                    }
                }
            }
        }

        throw IllegalStateException("Could not compress receipt photo under 500 KB.")
    }

    private fun decodeBufferedImage(bytes: ByteArray): BufferedImage? {
        val viaImageIo = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()
        if (viaImageIo != null) return viaImageIo

        // Skia fallback handles WebP and progressive variants that ImageIO may miss
        val skiaImg = runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes) }.getOrNull() ?: return null
        val pngData = skiaImg.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG) ?: return null
        return runCatching { ImageIO.read(ByteArrayInputStream(pngData.bytes)) }.getOrNull()
    }

    private fun applyExifOrientation(src: BufferedImage, orientation: Int): BufferedImage {
        val srcW = src.width.coerceAtLeast(1)
        val srcH = src.height.coerceAtLeast(1)
        val swapAxes = orientation in 5..8
        val dstW = if (swapAxes) srcH else srcW
        val dstH = if (swapAxes) srcW else srcH

        val dst = BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB)
        val g = dst.createGraphics()
        try {
            g.color = java.awt.Color.WHITE
            g.fillRect(0, 0, dstW, dstH)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            val tx = AffineTransform()
            when (orientation) {
                2 -> {
                    tx.scale(-1.0, 1.0)
                    tx.translate(-srcW.toDouble(), 0.0)
                }
                3 -> {
                    tx.translate(srcW.toDouble(), srcH.toDouble())
                    tx.rotate(Math.PI)
                }
                4 -> {
                    tx.scale(1.0, -1.0)
                    tx.translate(0.0, -srcH.toDouble())
                }
                5 -> {
                    tx.rotate(Math.PI / 2.0)
                    tx.scale(1.0, -1.0)
                }
                6 -> {
                    tx.translate(srcH.toDouble(), 0.0)
                    tx.rotate(Math.PI / 2.0)
                }
                7 -> {
                    tx.scale(-1.0, 1.0)
                    tx.translate(-srcH.toDouble(), 0.0)
                    tx.translate(0.0, srcW.toDouble())
                    tx.rotate(3.0 * Math.PI / 2.0)
                }
                8 -> {
                    tx.translate(0.0, srcW.toDouble())
                    tx.rotate(3.0 * Math.PI / 2.0)
                }
            }
            g.drawImage(src, tx, null)
        } finally {
            g.dispose()
        }
        return dst
    }

    private fun scaleRgbImage(src: BufferedImage, dstW: Int, dstH: Int): BufferedImage {
        val dst = BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB)
        val g = dst.createGraphics()
        try {
            g.color = java.awt.Color.WHITE
            g.fillRect(0, 0, dstW, dstH)
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.drawImage(src, 0, 0, dstW, dstH, null)
        } finally {
            g.dispose()
        }
        return dst
    }

    private fun encodeJpeg(rgbImage: BufferedImage, quality: Float): ByteArray {
        val out = ByteArrayOutputStream(131_072)
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        try {
            val param = writer.defaultWriteParam
            if (param.canWriteCompressed()) {
                param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                param.compressionQuality = quality.coerceIn(0.1f, 0.95f)
            }
            MemoryCacheImageOutputStream(out).use { ios ->
                writer.output = ios
                writer.write(null, IIOImage(rgbImage, null, null), param)
                ios.flush()
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }

    private fun isMacOs(): Boolean {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        return "mac" in os || "darwin" in os
    }

    private fun convertWithMacSips(inputFile: File): ByteArray? {
        val sips = File("/usr/bin/sips")
        if (!sips.canExecute()) return null
        val tempOut = File.createTempFile("cb-sips-", ".jpg")
        return try {
            val proc = ProcessBuilder(
                sips.absolutePath,
                "-s",
                "format",
                "jpeg",
                inputFile.absolutePath,
                "--out",
                tempOut.absolutePath,
            ).start()
            val code = proc.waitFor()
            if (code == 0 && tempOut.exists() && tempOut.length() > 0L) tempOut.readBytes() else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { tempOut.delete() }
        }
    }
}
