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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.cashbalancer.app.theme.CBColors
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
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.util.Locale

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
            .background(CBColors.CameraPreviewBg),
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
                        discoveredCameraNames = devices.map { it.displayName }
                        canSwitchCamera = devices.size > 1
                        activeCameraName = chosen.displayName
                    }
                    val streamedAny = streamFromFfmpeg(ffmpegBin, osName, chosen.spec)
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
