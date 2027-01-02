package com.cashbalancer.app.scanner

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.util.Locale
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream

actual fun decodeJpegToImageBitmap(jpegBytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(jpegBytes).toComposeImageBitmap() }.getOrNull()

@Composable
actual fun rememberReceiptGalleryLauncher(
    onResult: (Result<CapturedReceiptImage>?) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentCallback by rememberUpdatedState(onResult)

    return remember(scope) {
        {
            scope.launch {
                val pickedFile: File? = withContext(Dispatchers.IO) {
                    if (GraphicsEnvironment.isHeadless()) return@withContext null
                    val parentFrame = Frame.getFrames().firstOrNull { it.isDisplayable }
                    val dialog = FileDialog(parentFrame, "Choose Receipt Photo", FileDialog.LOAD)
                    val allowedExt = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif", "tif", "tiff")
                    dialog.setFilenameFilter { _, name ->
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        ext in allowedExt
                    }
                    dialog.isVisible = true
                    val dir = dialog.directory
                    val file = dialog.file
                    if (dir != null && file != null) File(dir, file) else null
                }

                if (pickedFile == null) {
                    currentCallback(null)
                } else {
                    val normalized = withContext(Dispatchers.IO) {
                        runCatching {
                            val rawBytes = pickedFile.readBytes()
                            DesktopReceiptImageNormalizer.normalize(
                                rawBytes = rawBytes,
                                source = ReceiptImageSource.GALLERY,
                                sourceFile = pickedFile,
                            ).getOrThrow()
                        }
                    }
                    currentCallback(normalized)
                }
            }
        }
    }
}

@Composable
actual fun rememberReceiptCameraSession(enabled: Boolean): ReceiptCameraSession {
    val scope = rememberCoroutineScope()
    val session = remember(scope) { DesktopReceiptCameraSession(scope) }

    DisposableEffect(session, enabled) {
        if (enabled && !GraphicsEnvironment.isHeadless()) {
            session.start()
        } else {
            session.markDisabled()
        }
        onDispose {
            session.stop()
        }
    }
    return session
}

@Composable
actual fun ReceiptCameraPreviewSurface(
    session: ReceiptCameraSession,
    modifier: Modifier,
) {
    val desktopSession = session as? DesktopReceiptCameraSession
    val frame = desktopSession?.currentFrame
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A140E)),
    ) {
        if (frame != null) {
            Image(
                bitmap = frame,
                contentDescription = "Live camera preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

internal class DesktopReceiptCameraSession(
    private val scope: CoroutineScope,
) : ReceiptCameraSession {

    override var state by mutableStateOf(CameraFeedState.STARTING)
        private set

    override val hasFlash: Boolean = false
    override var flashEnabled by mutableStateOf(false)
        private set

    override var canSwitchCamera by mutableStateOf(false)
        private set

    override var activeCameraName by mutableStateOf<String?>(null)
        private set

    var currentFrame by mutableStateOf<ImageBitmap?>(null)
        private set

    @Volatile
    private var latestJpegFrame: ByteArray? = null

    private var streamJob: Job? = null

    @Volatile
    private var activeProcess: Process? = null

    private var selectedDeviceIndex: Int = 0
    private var discoveredCameraNames: List<String> = emptyList()

    override fun setFlash(enabled: Boolean) {
        flashEnabled = false
    }

    override fun switchCamera() {
        if (discoveredCameraNames.size <= 1) return
        selectedDeviceIndex = (selectedDeviceIndex + 1) % discoveredCameraNames.size
        start()
    }

    override fun retry() {
        start()
    }

    fun markDisabled() {
        stop()
        state = CameraFeedState.UNAVAILABLE
    }

    fun start() {
        stop()
        state = CameraFeedState.STARTING
        currentFrame = null
        latestJpegFrame = null

        streamJob = scope.launch(Dispatchers.IO) {
            val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
            val isMac = "mac" in osName || "darwin" in osName

            // Strategy 1: Native macOS AVFoundation helper (supports built-in webcam + Continuity Camera)
            if (isMac) {
                val helper = MacAvFoundationHelper.ensureHelperBinary()
                if (helper != null) {
                    val devices = MacAvFoundationHelper.listCameras(helper)
                    if (devices.isNotEmpty()) {
                        val idx = selectedDeviceIndex.mod(devices.size)
                        val chosenName = devices[idx]
                        withContext(Dispatchers.Main) {
                            discoveredCameraNames = devices
                            canSwitchCamera = devices.size > 1
                            activeCameraName = chosenName
                        }
                    }
                    val finishedState = streamFromMacHelper(helper, selectedDeviceIndex)
                    if (!isActive) return@launch
                    if (finishedState == CameraFeedState.PERMISSION_DENIED) {
                        withContext(Dispatchers.Main) { state = CameraFeedState.PERMISSION_DENIED }
                        return@launch
                    }
                    if (finishedState == CameraFeedState.LIVE) {
                        return@launch
                    }
                }
            }

            // Strategy 2: Cross-platform FFmpeg webcam capture (macOS avfoundation, Linux v4l2, Windows dshow)
            val ffmpegBin = DesktopFfmpegWebcam.findFfmpegBinary()
            if (ffmpegBin != null) {
                val devices = DesktopFfmpegWebcam.discoverDevices(ffmpegBin, osName)
                if (devices.isNotEmpty()) {
                    val idx = selectedDeviceIndex.mod(devices.size)
                    val chosen = devices[idx]
                    withContext(Dispatchers.Main) {
                        discoveredCameraNames = devices.map { it.second }
                        canSwitchCamera = devices.size > 1
                        activeCameraName = chosen.second
                    }
                    val streamedAny = streamFromFfmpeg(ffmpegBin, osName, chosen.first)
                    if (streamedAny || !isActive) return@launch
                }
            }

            if (isActive) {
                withContext(Dispatchers.Main) {
                    state = CameraFeedState.UNAVAILABLE
                }
            }
        }
    }

    fun stop() {
        streamJob?.cancel()
        streamJob = null
        val proc = activeProcess
        activeProcess = null
        if (proc != null) {
            runCatching { proc.outputStream.close() }
            runCatching { proc.destroy() }
            runCatching {
                if (proc.isAlive) proc.destroyForcibly()
            }
        }
    }

    override suspend fun capturePhoto(): Result<CapturedReceiptImage> = withContext(Dispatchers.IO) {
        var jpeg = latestJpegFrame
        if (jpeg == null && state == CameraFeedState.STARTING) {
            repeat(16) {
                delay(50)
                jpeg = latestJpegFrame
                if (jpeg != null) return@repeat
            }
        }
        val raw = jpeg
            ?: return@withContext Result.failure(
                IllegalStateException("Camera is not ready yet. Wait a moment or import from Photos.")
            )
        DesktopReceiptImageNormalizer.normalize(
            rawBytes = raw,
            source = ReceiptImageSource.CAMERA,
        )
    }

    private suspend fun CoroutineScope.streamFromMacHelper(
        helperBinary: File,
        deviceIndex: Int,
    ): CameraFeedState {
        var receivedFrames = false
        val proc = runCatching {
            ProcessBuilder(helperBinary.absolutePath, "--stream", deviceIndex.toString())
                .start()
        }.getOrNull() ?: return CameraFeedState.UNAVAILABLE

        activeProcess = proc
        val stderrText = StringBuilder()
        val stderrReader = launch(Dispatchers.IO) {
            runCatching {
                proc.errorStream.bufferedReader().forEachLine { line ->
                    synchronized(stderrText) { stderrText.appendLine(line) }
                }
            }
        }

        try {
            val dis = DataInputStream(BufferedInputStream(proc.inputStream, 65_536))
            while (isActive) {
                val len = try {
                    dis.readInt()
                } catch (_: EOFException) {
                    break
                }
                if (len <= 0 || len > 8_000_000) break
                val frameBytes = ByteArray(len)
                dis.readFully(frameBytes)
                val bitmap = decodeJpegToImageBitmap(frameBytes) ?: continue
                latestJpegFrame = frameBytes
                receivedFrames = true
                withContext(Dispatchers.Main) {
                    currentFrame = bitmap
                    if (state != CameraFeedState.LIVE) {
                        state = CameraFeedState.LIVE
                    }
                }
            }
        } catch (_: Exception) {
            // Stream closed on dispose or camera disconnect
        } finally {
            runCatching { proc.outputStream.close() }
            runCatching { proc.waitFor() }
            stderrReader.cancel()
            if (activeProcess === proc) activeProcess = null
        }

        val errSnapshot = synchronized(stderrText) { stderrText.toString() }
        return when {
            "STATUS:DENIED" in errSnapshot || proc.exitValue() == 2 -> CameraFeedState.PERMISSION_DENIED
            receivedFrames -> CameraFeedState.LIVE
            else -> CameraFeedState.UNAVAILABLE
        }
    }

    private suspend fun CoroutineScope.streamFromFfmpeg(
        ffmpegPath: String,
        osName: String,
        deviceSpec: String,
    ): Boolean {
        val cmd = DesktopFfmpegWebcam.buildStreamCommand(ffmpegPath, osName, deviceSpec) ?: return false
        val proc = runCatching {
            ProcessBuilder(cmd).redirectErrorStream(false).start()
        }.getOrNull() ?: return false

        activeProcess = proc
        var receivedFrames = false
        try {
            val input = BufferedInputStream(proc.inputStream, 65_536)
            val frameBuf = ByteArrayOutputStream(131_072)
            val chunk = ByteArray(16_384)
            var inFrame = false
            var prevByte = -1

            while (isActive) {
                val read = input.read(chunk)
                if (read < 0) break
                for (i in 0 until read) {
                    val b = chunk[i].toInt() and 0xFF
                    if (!inFrame) {
                        if (prevByte == 0xFF && b == 0xD8) {
                            inFrame = true
                            frameBuf.reset()
                            frameBuf.write(0xFF)
                            frameBuf.write(0xD8)
                        }
                    } else {
                        frameBuf.write(b)
                        if (prevByte == 0xFF && b == 0xD9) {
                            val jpegBytes = frameBuf.toByteArray()
                            inFrame = false
                            frameBuf.reset()
                            val bitmap = decodeJpegToImageBitmap(jpegBytes)
                            if (bitmap != null) {
                                latestJpegFrame = jpegBytes
                                receivedFrames = true
                                withContext(Dispatchers.Main) {
                                    currentFrame = bitmap
                                    if (state != CameraFeedState.LIVE) {
                                        state = CameraFeedState.LIVE
                                    }
                                }
                            }
                        } else if (frameBuf.size() > 6_000_000) {
                            inFrame = false
                            frameBuf.reset()
                        }
                    }
                    prevByte = b
                }
            }
        } catch (_: Exception) {
            // Closed on dispose
        } finally {
            runCatching { proc.destroy() }
            if (activeProcess === proc) activeProcess = null
        }
        return receivedFrames
    }
}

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
            val (dstW, dstH) = ReceiptImageSpec.computeTargetDimensions(upright.width, upright.height, maxDim)
            val scaled = if (dstW == upright.width && dstH == upright.height) {
                upright
            } else {
                scaleRgbImage(upright, dstW, dstH)
            }
            for (quality in qualities) {
                val encoded = encodeJpeg(scaled, quality)
                val stripped = ReceiptImageSpec.stripJpegMetadataSegments(encoded, keepJfifApp0 = false)
                if (stripped.size <= ReceiptImageSpec.MAX_RECEIPT_JPEG_BYTES) {
                    val dims = ReceiptImageSpec.validateBackendJpeg(stripped).getOrNull()
                    if (dims != null) {
                        return@runCatching CapturedReceiptImage(
                            jpegBytes = stripped,
                            widthPx = dims.first,
                            heightPx = dims.second,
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

/**
 * Compiles and runs a lightweight native macOS AVFoundation camera helper on demand so Desktop
 * preview on macOS can stream live FaceTime / Continuity Camera video with zero external dependencies.
 */
private object MacAvFoundationHelper {

    private val helperBinaryFile = File(System.getProperty("java.io.tmpdir"), "cashbalancer-avcam-v2")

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

        val srcFile = File.createTempFile("cb-avcam-", ".m")
        return try {
            srcFile.writeText(OBJC_AVFOUNDATION_SOURCE)
            val proc = ProcessBuilder(
                clang,
                "-O2",
                "-fobjc-arc",
                "-framework", "Foundation",
                "-framework", "AVFoundation",
                "-framework", "CoreMedia",
                "-framework", "CoreVideo",
                "-framework", "CoreGraphics",
                "-framework", "CoreImage",
                "-framework", "ImageIO",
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

    fun listCameras(helper: File): List<String> = runCatching {
        val proc = ProcessBuilder(helper.absolutePath, "--list").start()
        val lines = proc.inputStream.bufferedReader().readLines()
        proc.waitFor()
        lines.mapNotNull { line ->
            val parts = line.split("|", limit = 2)
            parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }.getOrDefault(emptyList())

    private val OBJC_AVFOUNDATION_SOURCE = """
        #import <Foundation/Foundation.h>
        #import <AVFoundation/AVFoundation.h>
        #import <CoreMedia/CoreMedia.h>
        #import <CoreVideo/CoreVideo.h>
        #import <CoreGraphics/CoreGraphics.h>
        #import <CoreImage/CoreImage.h>
        #import <ImageIO/ImageIO.h>
        #include <unistd.h>
        #include <arpa/inet.h>

        static NSArray<AVCaptureDevice *> *discoverVideoDevices(void) {
            NSMutableArray<AVCaptureDeviceType> *types = [NSMutableArray arrayWithObject:AVCaptureDeviceTypeBuiltInWideAngleCamera];
            if (@available(macOS 14.0, *)) {
                [types addObject:AVCaptureDeviceTypeExternal];
                [types addObject:AVCaptureDeviceTypeContinuityCamera];
            } else {
                #pragma clang diagnostic push
                #pragma clang diagnostic ignored "-Wdeprecated-declarations"
                [types addObject:AVCaptureDeviceTypeExternalUnknown];
                #pragma clang diagnostic pop
            }
            AVCaptureDeviceDiscoverySession *session = [AVCaptureDeviceDiscoverySession
                discoverySessionWithDeviceTypes:types
                                      mediaType:AVMediaTypeVideo
                                       position:AVCaptureDevicePositionUnspecified];
            if (session.devices.count > 0) {
                return session.devices;
            }
            AVCaptureDevice *def = [AVCaptureDevice defaultDeviceWithMediaType:AVMediaTypeVideo];
            return def ? @[def] : @[];
        }

        @interface FrameStreamer : NSObject <AVCaptureVideoDataOutputSampleBufferDelegate>
        @property (nonatomic, strong) CIContext *ciContext;
        @property (nonatomic, assign) CFAbsoluteTime lastFrameTime;
        @end

        @implementation FrameStreamer
        - (instancetype)init {
            if ((self = [super init])) {
                _ciContext = [CIContext contextWithOptions:nil];
                _lastFrameTime = 0;
            }
            return self;
        }

        - (void)captureOutput:(AVCaptureOutput *)output
        didOutputSampleBuffer:(CMSampleBufferRef)sampleBuffer
               fromConnection:(AVCaptureConnection *)connection {
            CFAbsoluteTime now = CFAbsoluteTimeGetCurrent();
            if (now - self.lastFrameTime < 0.055) return;
            self.lastFrameTime = now;

            @autoreleasepool {
                CVImageBufferRef pixelBuffer = CMSampleBufferGetImageBuffer(sampleBuffer);
                if (!pixelBuffer) return;
                CIImage *ciImage = [CIImage imageWithCVPixelBuffer:pixelBuffer];
                if (!ciImage) return;
                CGRect extent = ciImage.extent;
                CGImageRef cgImage = [self.ciContext createCGImage:ciImage fromRect:extent];
                if (!cgImage) return;

                NSMutableData *jpegData = [NSMutableData data];
                CGImageDestinationRef dest = CGImageDestinationCreateWithData(
                    (__bridge CFMutableDataRef)jpegData,
                    CFSTR("public.jpeg"),
                    1,
                    NULL
                );
                if (dest) {
                    NSDictionary *props = @{ (__bridge NSString *)kCGImageDestinationLossyCompressionQuality: @(0.80) };
                    CGImageDestinationAddImage(dest, cgImage, (__bridge CFDictionaryRef)props);
                    if (CGImageDestinationFinalize(dest) && jpegData.length > 0) {
                        uint32_t netLen = htonl((uint32_t)jpegData.length);
                        @synchronized (self) {
                            fwrite(&netLen, sizeof(uint32_t), 1, stdout);
                            fwrite(jpegData.bytes, 1, jpegData.length, stdout);
                            fflush(stdout);
                        }
                    }
                    CFRelease(dest);
                }
                CGImageRelease(cgImage);
            }
        }
        @end

        int main(int argc, const char * argv[]) {
            @autoreleasepool {
                NSString *mode = argc > 1 ? [NSString stringWithUTF8String:argv[1]] : @"--stream";
                if ([mode isEqualToString:@"--list"]) {
                    NSArray<AVCaptureDevice *> *devices = discoverVideoDevices();
                    for (NSUInteger i = 0; i < devices.count; i++) {
                        printf("%lu|%s\n", (unsigned long)i, devices[i].localizedName.UTF8String);
                    }
                    return 0;
                }

                AVAuthorizationStatus status = [AVCaptureDevice authorizationStatusForMediaType:AVMediaTypeVideo];
                if (status == AVAuthorizationStatusDenied || status == AVAuthorizationStatusRestricted) {
                    fprintf(stderr, "STATUS:DENIED\n");
                    return 2;
                }
                if (status == AVAuthorizationStatusNotDetermined) {
                    __block BOOL granted = NO;
                    dispatch_semaphore_t sem = dispatch_semaphore_create(0);
                    [AVCaptureDevice requestAccessForMediaType:AVMediaTypeVideo completionHandler:^(BOOL ok) {
                        granted = ok;
                        dispatch_semaphore_signal(sem);
                    }];
                    dispatch_semaphore_wait(sem, DISPATCH_TIME_FOREVER);
                    if (!granted) {
                        fprintf(stderr, "STATUS:DENIED\n");
                        return 2;
                    }
                }

                NSArray<AVCaptureDevice *> *devices = discoverVideoDevices();
                if (devices.count == 0) {
                    fprintf(stderr, "STATUS:NO_CAMERA\n");
                    return 3;
                }

                NSInteger idx = argc > 2 ? atoi(argv[2]) : 0;
                if (idx < 0 || idx >= (NSInteger)devices.count) idx = 0;
                AVCaptureDevice *device = devices[idx];

                NSError *err = nil;
                AVCaptureDeviceInput *input = [AVCaptureDeviceInput deviceInputWithDevice:device error:&err];
                if (!input) {
                    fprintf(stderr, "STATUS:INPUT_ERR\n");
                    return 3;
                }

                AVCaptureSession *session = [[AVCaptureSession alloc] init];
                if ([session canSetSessionPreset:AVCaptureSessionPreset1280x720]) {
                    session.sessionPreset = AVCaptureSessionPreset1280x720;
                } else if ([session canSetSessionPreset:AVCaptureSessionPresetHigh]) {
                    session.sessionPreset = AVCaptureSessionPresetHigh;
                }

                if (![session canAddInput:input]) return 3;
                [session addInput:input];

                AVCaptureVideoDataOutput *output = [[AVCaptureVideoDataOutput alloc] init];
                output.alwaysDiscardsLateVideoFrames = YES;
                output.videoSettings = @{
                    (NSString *)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA)
                };
                FrameStreamer *streamer = [[FrameStreamer alloc] init];
                dispatch_queue_t videoQueue = dispatch_queue_create("cb.cam.video", DISPATCH_QUEUE_SERIAL);
                [output setSampleBufferDelegate:streamer queue:videoQueue];
                if (![session canAddOutput:output]) return 3;
                [session addOutput:output];

                [session startRunning];

                // Exit cleanly as soon as parent JVM closes stdin
                dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT, 0), ^{
                    char buf[16];
                    while (read(STDIN_FILENO, buf, sizeof(buf)) > 0) {}
                    [session stopRunning];
                    _exit(0);
                });

                [[NSRunLoop currentRunLoop] run];
            }
            return 0;
        }
    """.trimIndent()
}

private object DesktopFfmpegWebcam {

    fun findFfmpegBinary(): String? {
        val candidates = listOf(
            "/opt/homebrew/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/usr/bin/ffmpeg",
            "ffmpeg",
        )
        for (bin in candidates) {
            val ok = runCatching {
                val p = ProcessBuilder(bin, "-version").start()
                p.waitFor() == 0
            }.getOrDefault(false)
            if (ok) return bin
        }
        return null
    }

    fun discoverDevices(ffmpeg: String, osName: String): List<Pair<String, String>> {
        return when {
            "mac" in osName || "darwin" in osName -> {
                val output = runCommandStderr(listOf(ffmpeg, "-hide_banner", "-list_devices", "true", "-f", "avfoundation", "-i", "dummy"))
                parseAvFoundationVideoDevices(output).ifEmpty { listOf("0" to "Camera") }
            }
            "linux" in osName -> {
                val devs = (0..5)
                    .map { File("/dev/video$it") }
                    .filter { it.exists() }
                    .map { it.absolutePath to "Camera (${it.name})" }
                devs
            }
            "win" in osName -> {
                val output = runCommandStderr(listOf(ffmpeg, "-hide_banner", "-list_devices", "true", "-f", "dshow", "-i", "dummy"))
                parseDirectShowVideoDevices(output)
            }
            else -> emptyList()
        }
    }

    fun buildStreamCommand(ffmpeg: String, osName: String, deviceSpec: String): List<String>? = when {
        "mac" in osName || "darwin" in osName -> listOf(
            ffmpeg, "-loglevel", "error",
            "-f", "avfoundation", "-framerate", "15", "-i", "$deviceSpec:none",
            "-vf", "scale=1280:-2",
            "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "4", "-",
        )
        "linux" in osName -> listOf(
            ffmpeg, "-loglevel", "error",
            "-f", "v4l2", "-framerate", "15", "-i", deviceSpec,
            "-vf", "scale=1280:-2",
            "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "4", "-",
        )
        "win" in osName -> listOf(
            ffmpeg, "-loglevel", "error",
            "-f", "dshow", "-framerate", "15", "-i", "video=$deviceSpec",
            "-vf", "scale=1280:-2",
            "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "4", "-",
        )
        else -> null
    }

    private fun runCommandStderr(cmd: List<String>): String = runCatching {
        val p = ProcessBuilder(cmd).start()
        val err = p.errorStream.bufferedReader().readText()
        p.waitFor()
        err
    }.getOrDefault("")

    private fun parseAvFoundationVideoDevices(output: String): List<Pair<String, String>> {
        val results = mutableListOf<Pair<String, String>>()
        var inVideoSection = false
        val regex = Regex("""\[(\d+)]\s+(.+)$""")
        for (line in output.lines()) {
            if ("AVFoundation video devices" in line) {
                inVideoSection = true
                continue
            }
            if ("AVFoundation audio devices" in line) {
                break
            }
            if (inVideoSection) {
                val m = regex.find(line.trim()) ?: continue
                val idx = m.groupValues[1]
                val name = m.groupValues[2].trim()
                if (!name.contains("Capture screen", ignoreCase = true)) {
                    results.add(idx to name)
                }
            }
        }
        return results
    }

    private fun parseDirectShowVideoDevices(output: String): List<Pair<String, String>> {
        val results = mutableListOf<Pair<String, String>>()
        val regex = Regex(""""([^"]+)"\s*\(video\)""")
        for (line in output.lines()) {
            val m = regex.find(line) ?: continue
            val name = m.groupValues[1]
            results.add(name to name)
        }
        return results
    }
}
