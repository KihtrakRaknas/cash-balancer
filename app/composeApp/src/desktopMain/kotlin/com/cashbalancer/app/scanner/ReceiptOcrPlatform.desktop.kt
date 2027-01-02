package com.cashbalancer.app.scanner

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min

actual fun platformOcrEngineName(): String {
    val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
    return when {
        "mac" in os || "darwin" in os -> "Apple Vision"
        TesseractCliOcr.findBinary() != null -> "Tesseract"
        else -> "Manual fallback"
    }
}

actual suspend fun recognizeTextOnPage(
    jpegBytes: ByteArray,
    pageIndex: Int,
): Result<List<OcrWordToken>> = withContext(Dispatchers.IO) {
    val tempImg = File.createTempFile("cb-ocr-page-", ".jpg")
    try {
        tempImg.writeBytes(jpegBytes)
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)

        // Primary on macOS: local Apple Vision (`VNRecognizeTextRequest`, accurate, language correction off)
        if ("mac" in os || "darwin" in os) {
            val helper = MacVisionOcrHelper.ensureHelperBinary()
            if (helper != null) {
                val visionResult = MacVisionOcrHelper.recognizeFile(helper, tempImg, pageIndex)
                if (visionResult.isSuccess) return@withContext visionResult
            }
        }

        // Cross-platform fallback: local `tesseract` CLI (Linux / Windows / headless)
        val tessBin = TesseractCliOcr.findBinary()
        if (tessBin != null) {
            val tessResult = TesseractCliOcr.recognizeFile(tessBin, tempImg, pageIndex)
            if (tessResult.isSuccess) return@withContext tessResult
        }

        Result.failure(IllegalStateException("no_local_ocr_engine"))
    } finally {
        runCatching { tempImg.delete() }
    }
}

actual fun extractRowCropBitmap(
    jpegBytes: ByteArray,
    region: BoundingRegion,
): ImageBitmap? = runCatching {
    val src = ImageIO.read(ByteArrayInputStream(jpegBytes)) ?: return null
    val h = src.height
    val w = src.width
    if (w <= 0 || h <= 0) return null

    val padY = max(0.008, region.height * 0.45)
    val y0 = max(0, ((region.y - padY) * h).toInt())
    val y1 = min(h, ((region.y + region.height + padY) * h).toInt())
    val safeY0 = if (y1 <= y0 + 4) max(0, (region.y * h).toInt() - 10) else y0
    val safeY1 = if (y1 <= y0 + 4) min(h, safeY0 + 24) else y1
    val cropH = (safeY1 - safeY0).coerceIn(1, h - safeY0)

    val cropped = src.getSubimage(0, safeY0, w, cropH)
    val baos = ByteArrayOutputStream()
    ImageIO.write(cropped, "png", baos)
    org.jetbrains.skia.Image.makeFromEncoded(baos.toByteArray()).toComposeImageBitmap()
}.getOrNull()

/**
 * Compiles and invokes a lightweight local macOS Objective-C Vision OCR helper on demand.
 * Runs 100% on-device with zero network traffic and zero bundled ML weights.
 */
internal object MacVisionOcrHelper {

    private val helperBinaryFile = File(System.getProperty("java.io.tmpdir"), "cashbalancer-vision-ocr-v1")

    @Synchronized
    fun ensureHelperBinary(): File? {
        if (helperBinaryFile.canExecute() && helperBinaryFile.length() > 4096L) {
            return helperBinaryFile
        }
        val clang = listOf(
            "/usr/bin/clang",
            "/Library/Developer/CommandLineTools/usr/bin/clang",
            "/Applications/Xcode.app/Contents/Developer/Toolchains/XcodeDefault.xctoolchain/usr/bin/clang",
        ).firstOrNull { File(it).canExecute() } ?: return null

        val srcFile = File.createTempFile("cb-vision-ocr-", ".m")
        return try {
            srcFile.writeText(OBJC_VISION_OCR_SOURCE)
            val proc = ProcessBuilder(
                clang,
                "-O2",
                "-fobjc-arc",
                "-framework", "Foundation",
                "-framework", "Vision",
                "-framework", "ImageIO",
                "-framework", "CoreGraphics",
                srcFile.absolutePath,
                "-o",
                helperBinaryFile.absolutePath,
            ).start()
            val exit = proc.waitFor()
            if (exit == 0 && helperBinaryFile.exists()) {
                helperBinaryFile.setExecutable(true)
                helperBinaryFile
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { srcFile.delete() }
        }
    }

    fun recognizeFile(helper: File, imageFile: File, pageIndex: Int): Result<List<OcrWordToken>> = runCatching {
        val proc = ProcessBuilder(helper.absolutePath, imageFile.absolutePath).start()
        val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val stderr = proc.errorStream.bufferedReader(Charsets.UTF_8).readText()
        val code = proc.waitFor()
        if (code != 0) {
            throw IllegalStateException("Vision OCR exited $code: ${stderr.trim()}")
        }
        val decoder = Base64.getDecoder()
        val tokens = mutableListOf<OcrWordToken>()
        for (line in stdout.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 14) continue
            val conf = parts[0].toDoubleOrNull() ?: continue
            val x = (parts[1].toDoubleOrNull() ?: continue).coerceIn(0.0, 1.0)
            val y = (parts[2].toDoubleOrNull() ?: continue).coerceIn(0.0, 1.0)
            val w = (parts[3].toDoubleOrNull() ?: continue).coerceAtLeast(1e-4)
            val h = (parts[4].toDoubleOrNull() ?: continue).coerceAtLeast(1e-4)
            val poly = listOf(
                NormalizedPoint(parts[5].toDouble(), parts[6].toDouble()),
                NormalizedPoint(parts[7].toDouble(), parts[8].toDouble()),
                NormalizedPoint(parts[9].toDouble(), parts[10].toDouble()),
                NormalizedPoint(parts[11].toDouble(), parts[12].toDouble()),
            )
            val candidates = parts.drop(13).mapNotNull { b64 ->
                if (b64.isEmpty()) null
                else runCatching { String(decoder.decode(b64), Charsets.UTF_8).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
            val primary = candidates.firstOrNull() ?: continue
            tokens.add(
                OcrWordToken(
                    text = primary,
                    confidence = conf.coerceIn(0.0, 1.0),
                    polygon = poly,
                    bbox = BoundingRegion(
                        pageIndex = pageIndex,
                        x = x,
                        y = y,
                        width = w,
                        height = h,
                    ),
                    topCandidates = candidates,
                )
            )
        }
        tokens
    }

    private val OBJC_VISION_OCR_SOURCE = """
        #import <Foundation/Foundation.h>
        #import <Vision/Vision.h>
        #import <ImageIO/ImageIO.h>
        #import <CoreGraphics/CoreGraphics.h>

        static NSString *b64Encode(NSString *str) {
            NSData *data = [str dataUsingEncoding:NSUTF8StringEncoding];
            return data ? [data base64EncodedStringWithOptions:0] : @"";
        }

        int main(int argc, const char * argv[]) {
            @autoreleasepool {
                if (argc < 2) {
                    fprintf(stderr, "Usage: vision-ocr <image-path>\n");
                    return 1;
                }
                NSString *path = [NSString stringWithUTF8String:argv[1]];
                NSURL *url = [NSURL fileURLWithPath:path];
                CGImageSourceRef src = CGImageSourceCreateWithURL((__bridge CFURLRef)url, NULL);
                if (!src) {
                    fprintf(stderr, "Failed to open image\n");
                    return 2;
                }
                CGImageRef cgImage = CGImageSourceCreateImageAtIndex(src, 0, NULL);
                CFRelease(src);
                if (!cgImage) {
                    fprintf(stderr, "Failed to decode image\n");
                    return 3;
                }

                VNRecognizeTextRequest *request = [[VNRecognizeTextRequest alloc] init];
                request.recognitionLevel = VNRequestTextRecognitionLevelAccurate;
                request.usesLanguageCorrection = NO;
                request.minimumTextHeight = 0.008f;

                VNImageRequestHandler *handler = [[VNImageRequestHandler alloc]
                    initWithCGImage:cgImage
                    orientation:kCGImagePropertyOrientationUp
                    options:@{}];
                NSError *err = nil;
                BOOL ok = [handler performRequests:@[request] error:&err];
                CGImageRelease(cgImage);
                if (!ok) {
                    fprintf(stderr, "Vision request failed: %s\n", err.localizedDescription.UTF8String);
                    return 4;
                }

                for (VNRecognizedTextObservation *obs in request.results) {
                    NSArray<VNRecognizedText *> *cands = [obs topCandidates:3];
                    if (cands.count == 0) continue;
                    VNRecognizedText *top = cands.firstObject;

                    // Convert Vision bottom-left normalized coords -> top-left normalized coords
                    CGRect bb = obs.boundingBox;
                    double x = bb.origin.x;
                    double y = 1.0 - (bb.origin.y + bb.size.height);
                    double w = bb.size.width;
                    double h = bb.size.height;

                    CGPoint tl = obs.topLeft;
                    CGPoint tr = obs.topRight;
                    CGPoint br = obs.bottomRight;
                    CGPoint bl = obs.bottomLeft;

                    NSMutableString *line = [NSMutableString stringWithFormat:
                        @"%.4f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f",
                        top.confidence,
                        x, y, w, h,
                        tl.x, 1.0 - tl.y,
                        tr.x, 1.0 - tr.y,
                        br.x, 1.0 - br.y,
                        bl.x, 1.0 - bl.y
                    ];
                    for (VNRecognizedText *cand in cands) {
                        [line appendFormat:@"\t%@", b64Encode(cand.string ?: @"")];
                    }
                    printf("%s\n", line.UTF8String);
                }
            }
            return 0;
        }
    """.trimIndent()
}

private object TesseractCliOcr {

    fun findBinary(): String? {
        val candidates = listOf(
            "/opt/homebrew/bin/tesseract",
            "/usr/local/bin/tesseract",
            "/usr/bin/tesseract",
            "tesseract",
        )
        for (bin in candidates) {
            val ok = runCatching {
                val p = ProcessBuilder(bin, "--version").start()
                p.waitFor() == 0
            }.getOrDefault(false)
            if (ok) return bin
        }
        return null
    }

    fun recognizeFile(binary: String, imageFile: File, pageIndex: Int): Result<List<OcrWordToken>> = runCatching {
        val img = ImageIO.read(imageFile) ?: throw IllegalStateException("Cannot decode image")
        val imgW = img.width.coerceAtLeast(1).toDouble()
        val imgH = img.height.coerceAtLeast(1).toDouble()

        val proc = ProcessBuilder(binary, imageFile.absolutePath, "stdout", "--psm", "6", "tsv").start()
        val tsv = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        proc.waitFor()

        val tokens = mutableListOf<OcrWordToken>()
        for (line in tsv.lineSequence().drop(1)) {
            val cols = line.split('\t')
            if (cols.size < 12) continue
            val level = cols[0].toIntOrNull() ?: continue
            if (level != 5) continue // word-level tokens
            val left = cols[6].toDoubleOrNull() ?: continue
            val top = cols[7].toDoubleOrNull() ?: continue
            val width = cols[8].toDoubleOrNull() ?: continue
            val height = cols[9].toDoubleOrNull() ?: continue
            val confRaw = cols[10].toDoubleOrNull() ?: -1.0
            val word = cols[11].trim()
            if (word.isEmpty() || confRaw < 0.0) continue

            val nx = (left / imgW).coerceIn(0.0, 1.0)
            val ny = (top / imgH).coerceIn(0.0, 1.0)
            val nw = (width / imgW).coerceAtLeast(1e-4)
            val nh = (height / imgH).coerceAtLeast(1e-4)
            val poly = listOf(
                NormalizedPoint(nx, ny),
                NormalizedPoint(nx + nw, ny),
                NormalizedPoint(nx + nw, ny + nh),
                NormalizedPoint(nx, ny + nh),
            )
            tokens.add(
                OcrWordToken(
                    text = word,
                    confidence = (confRaw / 100.0).coerceIn(0.0, 1.0),
                    polygon = poly,
                    bbox = BoundingRegion(pageIndex, nx, ny, nw, nh),
                    topCandidates = listOf(word),
                )
            )
        }
        tokens
    }
}
