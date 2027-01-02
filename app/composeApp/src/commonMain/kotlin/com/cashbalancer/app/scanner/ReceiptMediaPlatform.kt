package com.cashbalancer.app.scanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap

enum class CameraFeedState {
    STARTING,
    LIVE,
    PERMISSION_DENIED,
    UNAVAILABLE,
}

object ReceiptScannerConfig {
    /**
     * Controls whether mounting the receipt capture screen opens hardware cameras.
     * Kept `true` for normal app runs across Desktop, iOS, and Android; set `false` in
     * headless snapshot tests (`LiveScreenSnapshotTest`) so unit tests stay deterministic.
     */
    var enableHardwareCamera: Boolean = true
}

@Stable
interface ReceiptCameraSession {
    val state: CameraFeedState
    val hasFlash: Boolean
    val flashEnabled: Boolean
    val canSwitchCamera: Boolean
    val activeCameraName: String?

    fun setFlash(enabled: Boolean)
    fun switchCamera()
    fun retry()
    suspend fun capturePhoto(): Result<CapturedReceiptImage>
}

/**
 * Opens and manages a live hardware camera session while mounted in composition,
 * releasing the camera device as soon as the screen leaves composition.
 */
@Composable
expect fun rememberReceiptCameraSession(
    enabled: Boolean = ReceiptScannerConfig.enableHardwareCamera,
): ReceiptCameraSession

/**
 * Renders the live camera viewfinder for [session].
 */
@Composable
expect fun ReceiptCameraPreviewSurface(
    session: ReceiptCameraSession,
    modifier: Modifier = Modifier,
)

/**
 * Remembers a native gallery / photo picker launcher.
 * Invoking the returned lambda opens the OS photo picker; [onResult] receives:
 * - `null` when the user cancels without selecting a photo
 * - `Result.success(CapturedReceiptImage)` with an upright, `<= 500,000`-byte JPEG
 * - `Result.failure(Throwable)` if decoding or compression fails
 */
@Composable
expect fun rememberReceiptGalleryLauncher(
    onResult: (Result<CapturedReceiptImage>?) -> Unit,
): () -> Unit

/**
 * Decodes a validated JPEG byte array into a Compose [ImageBitmap] for UI preview.
 */
expect fun decodeJpegToImageBitmap(jpegBytes: ByteArray): ImageBitmap?
