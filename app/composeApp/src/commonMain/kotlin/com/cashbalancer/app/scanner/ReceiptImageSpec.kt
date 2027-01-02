package com.cashbalancer.app.scanner

import com.cashbalancer.app.model.ApiError

enum class ReceiptImageSource {
    CAMERA,
    GALLERY,
    SAMPLE,
}

/**
 * Pixel dimensions `(widthPx, heightPx)` returned by JPEG header parsing and resizing helpers.
 */
data class ImageDimensions(
    val widthPx: Int,
    val heightPx: Int,
)

/**
 * Normalized, upright, metadata-stripped JPEG ready for on-device preview/OCR and
 * `PUT /api/v1/groups/{groupId}/transactions/{transactionId}/image` upload.
 */
data class CapturedReceiptImage(
    val jpegBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int,
    val source: ReceiptImageSource,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CapturedReceiptImage) return false
        return widthPx == other.widthPx &&
            heightPx == other.heightPx &&
            source == other.source &&
            jpegBytes.contentEquals(other.jpegBytes)
    }

    override fun hashCode(): Int {
        var result = jpegBytes.contentHashCode()
        result = 31 * result + widthPx
        result = 31 * result + heightPx
        result = 31 * result + source.hashCode()
        return result
    }
}

/**
 * Enforces the backend (`ImageService.java`) and OpenAPI v0.2.0 (`ImageUpload`) JPEG rules:
 * - Maximum size: strictly `500,000` bytes (`413 IMAGE_TOO_LARGE` if exceeded).
 * - Valid JPEG header (`0xFF 0xD8`), readable `SOFn` dimensions, and exact trailing `EOI` marker
 *   (`0xFF 0xD9`) (`422 VALIDATION_ERROR` otherwise).
 * - Because backend `ImageService.MetadataRemover` strips all `APPn` (including EXIF orientation)
 *   and `COM` segments without rotating pixels, platform normalizers MUST bake EXIF orientation
 *   into upright pixels before encoding JPEG.
 */
object ReceiptImageSpec {

    const val MAX_RECEIPT_JPEG_BYTES: Int = 500_000
    const val TARGET_MAX_DIMENSION_PX: Int = 1600
    const val MIN_DIMENSION_PX: Int = 640

    /**
     * Validates that [bytes] satisfy the backend's `ImageService.sanitizeJpeg` / `validateJpeg` contract.
     * Returns [ImageDimensions] on success, or the matching [ApiError] (`413` or `422`) on failure.
     */
    fun validateBackendJpeg(bytes: ByteArray): Result<ImageDimensions> {
        if (bytes.size > MAX_RECEIPT_JPEG_BYTES) {
            return Result.failure(ApiError(413, "IMAGE_TOO_LARGE", "Image exceeds 500000 bytes"))
        }
        if (bytes.size < 4 ||
            (bytes[0].toInt() and 0xFF) != 0xFF ||
            (bytes[1].toInt() and 0xFF) != 0xD8 ||
            (bytes[bytes.size - 2].toInt() and 0xFF) != 0xFF ||
            (bytes[bytes.size - 1].toInt() and 0xFF) != 0xD9
        ) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Invalid JPEG image"))
        }
        val dims = readJpegDimensions(bytes)
        if (dims == null || dims.widthPx <= 0 || dims.heightPx <= 0) {
            return Result.failure(ApiError(422, "VALIDATION_ERROR", "Invalid JPEG image"))
        }
        return Result.success(dims)
    }

    /**
     * Removes JPEG `APPn` (`0xFFE0..0xFFEF`) and `COM` (`0xFFFE`) header segments before the first
     * `SOS` (`0xFFDA`) scan segment without re-encoding pixels, matching `ImageService.MetadataRemover`.
     * When [keepJfifApp0] is true, `APP0` (`0xFFE0`) is kept while EXIF/XMP/GPS (`APP1..APP15`) and
     * comments (`COM`) are stripped on-device before upload.
     */
    fun stripJpegMetadataSegments(jpeg: ByteArray, keepJfifApp0: Boolean = false): ByteArray {
        if (jpeg.size < 4 ||
            (jpeg[0].toInt() and 0xFF) != 0xFF ||
            (jpeg[1].toInt() and 0xFF) != 0xD8
        ) {
            return jpeg
        }

        val out = ByteArray(jpeg.size)
        out[0] = 0xFF.toByte()
        out[1] = 0xD8.toByte()
        var writePos = 2
        var pos = 2

        while (pos < jpeg.size) {
            if ((jpeg[pos].toInt() and 0xFF) != 0xFF) {
                // Unexpected non-marker byte; copy remainder verbatim to avoid corrupting stream
                val rem = jpeg.size - pos
                jpeg.copyInto(out, destinationOffset = writePos, startIndex = pos, endIndex = jpeg.size)
                writePos += rem
                break
            }

            val markerStart = pos
            while (pos < jpeg.size && (jpeg[pos].toInt() and 0xFF) == 0xFF) {
                pos++
            }
            if (pos >= jpeg.size) {
                val rem = jpeg.size - markerStart
                jpeg.copyInto(out, destinationOffset = writePos, startIndex = markerStart, endIndex = jpeg.size)
                writePos += rem
                break
            }

            val marker = jpeg[pos].toInt() and 0xFF
            pos++

            // Standalone markers without a 2-byte length field
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) {
                out[writePos++] = 0xFF.toByte()
                out[writePos++] = marker.toByte()
                continue
            }

            // EOI or SOS: copy from markerStart through the end of the file verbatim
            if (marker == 0xD9 || marker == 0xDA) {
                val rem = jpeg.size - markerStart
                jpeg.copyInto(out, destinationOffset = writePos, startIndex = markerStart, endIndex = jpeg.size)
                writePos += rem
                break
            }

            if (pos + 2 > jpeg.size) {
                // Truncated segment header; return original so validator rejects cleanly
                return jpeg
            }
            val segLen = ((jpeg[pos].toInt() and 0xFF) shl 8) or (jpeg[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > jpeg.size) {
                return jpeg
            }

            val isAppSegment = marker in 0xE0..0xEF
            val isComment = marker == 0xFE
            val shouldDrop = (isAppSegment && !(keepJfifApp0 && marker == 0xE0)) || isComment
            if (!shouldDrop) {
                out[writePos++] = 0xFF.toByte()
                out[writePos++] = marker.toByte()
                jpeg.copyInto(out, destinationOffset = writePos, startIndex = pos, endIndex = pos + segLen)
                writePos += segLen
            }
            pos += segLen
        }

        return if (writePos == out.size) out else out.copyOf(writePos)
    }

    /**
     * Reads [ImageDimensions] from the JPEG Start-Of-Frame (`SOFn`) segment without decoding pixels.
     */
    fun readJpegDimensions(bytes: ByteArray): ImageDimensions? {
        if (bytes.size < 4 ||
            (bytes[0].toInt() and 0xFF) != 0xFF ||
            (bytes[1].toInt() and 0xFF) != 0xD8
        ) {
            return null
        }
        var pos = 2
        while (pos < bytes.size) {
            if ((bytes[pos].toInt() and 0xFF) != 0xFF) return null
            while (pos < bytes.size && (bytes[pos].toInt() and 0xFF) == 0xFF) pos++
            if (pos >= bytes.size) return null
            val marker = bytes[pos].toInt() and 0xFF
            pos++

            if (marker == 0xD9 || marker == 0xDA) return null
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) continue
            if (pos + 2 > bytes.size) return null

            val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > bytes.size) return null

            val isSof = marker in 0xC0..0xC3 ||
                marker in 0xC5..0xC7 ||
                marker in 0xC9..0xCB ||
                marker in 0xCD..0xCF
            if (isSof) {
                if (segLen < 7) return null
                val height = ((bytes[pos + 3].toInt() and 0xFF) shl 8) or (bytes[pos + 4].toInt() and 0xFF)
                val width = ((bytes[pos + 5].toInt() and 0xFF) shl 8) or (bytes[pos + 6].toInt() and 0xFF)
                return ImageDimensions(widthPx = width, heightPx = height)
            }
            pos += segLen
        }
        return null
    }

    /**
     * Parses EXIF TIFF IFD0 tag `0x0112` (Orientation `1..8`) from raw JPEG bytes, returning `1` when absent.
     */
    fun readJpegExifOrientation(bytes: ByteArray): Int {
        if (bytes.size < 14 ||
            (bytes[0].toInt() and 0xFF) != 0xFF ||
            (bytes[1].toInt() and 0xFF) != 0xD8
        ) {
            return 1
        }
        var pos = 2
        while (pos + 4 <= bytes.size) {
            if ((bytes[pos].toInt() and 0xFF) != 0xFF) return 1
            while (pos < bytes.size && (bytes[pos].toInt() and 0xFF) == 0xFF) pos++
            if (pos >= bytes.size) return 1
            val marker = bytes[pos].toInt() and 0xFF
            pos++

            if (marker == 0xD9 || marker == 0xDA) return 1
            if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) continue
            if (pos + 2 > bytes.size) return 1

            val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > bytes.size) return 1

            // APP1 ("Exif\0\0")
            if (marker == 0xE1 && segLen >= 16) {
                val exifStart = pos + 2
                val isExifHeader =
                    bytes[exifStart] == 'E'.code.toByte() &&
                        bytes[exifStart + 1] == 'x'.code.toByte() &&
                        bytes[exifStart + 2] == 'i'.code.toByte() &&
                        bytes[exifStart + 3] == 'f'.code.toByte() &&
                        bytes[exifStart + 4] == 0.toByte() &&
                        bytes[exifStart + 5] == 0.toByte()
                if (isExifHeader) {
                    val tiffStart = exifStart + 6
                    val tiffEnd = pos + segLen
                    if (tiffStart + 8 <= tiffEnd) {
                        val littleEndian = when {
                            bytes[tiffStart] == 'I'.code.toByte() && bytes[tiffStart + 1] == 'I'.code.toByte() -> true
                            bytes[tiffStart] == 'M'.code.toByte() && bytes[tiffStart + 1] == 'M'.code.toByte() -> false
                            else -> return 1
                        }
                        if (readU16(bytes, tiffStart + 2, littleEndian) != 0x002A) return 1
                        val ifdOffset = readInt32(bytes, tiffStart + 4, littleEndian)
                        if (ifdOffset < 8) return 1
                        val ifdStart = tiffStart + ifdOffset
                        if (ifdStart + 2 > tiffEnd) return 1
                        val entryCount = readU16(bytes, ifdStart, littleEndian)
                        for (i in 0 until entryCount) {
                            val entryPos = ifdStart + 2 + i * 12
                            if (entryPos + 12 > tiffEnd) break
                            val tag = readU16(bytes, entryPos, littleEndian)
                            if (tag == 0x0112) {
                                val orientation = readU16(bytes, entryPos + 8, littleEndian)
                                return if (orientation in 1..8) orientation else 1
                            }
                        }
                    }
                }
            }
            pos += segLen
        }
        return 1
    }

    fun computeTargetDimensions(srcWidth: Int, srcHeight: Int, maxDimension: Int): ImageDimensions {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val longest = maxOf(safeW, safeH)
        if (longest <= maxDimension) return ImageDimensions(widthPx = safeW, heightPx = safeH)
        val scale = maxDimension.toDouble() / longest.toDouble()
        val dstW = (safeW * scale).toInt().coerceAtLeast(1)
        val dstH = (safeH * scale).toInt().coerceAtLeast(1)
        return ImageDimensions(widthPx = dstW, heightPx = dstH)
    }

    fun formatByteSize(bytes: Int): String = when {
        bytes >= 1_000_000 -> "${(bytes / 100_000) / 10.0} MB"
        bytes >= 1_000 -> "${(bytes + 500) / 1_000} KB"
        else -> "$bytes B"
    }

    private fun readU16(bytes: ByteArray, offset: Int, littleEndian: Boolean): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
    }

    private fun readInt32(bytes: ByteArray, offset: Int, littleEndian: Boolean): Int {
        val b0 = bytes[offset].toInt() and 0xFF
        val b1 = bytes[offset + 1].toInt() and 0xFF
        val b2 = bytes[offset + 2].toInt() and 0xFF
        val b3 = bytes[offset + 3].toInt() and 0xFF
        return if (littleEndian) {
            (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
        } else {
            (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        }
    }
}
