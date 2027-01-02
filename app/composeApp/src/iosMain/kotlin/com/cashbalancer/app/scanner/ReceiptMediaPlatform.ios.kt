@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.cashbalancer.app.scanner

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.interop.UIKitView
import kotlinx.cinterop.CValue
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusDenied
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVAuthorizationStatusRestricted
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureDevicePositionBack
import platform.AVFoundation.AVCaptureDevicePositionFront
import platform.AVFoundation.AVCaptureDevicePositionUnspecified
import platform.AVFoundation.AVCaptureDeviceTypeBuiltInWideAngleCamera
import platform.AVFoundation.AVCaptureFlashModeOff
import platform.AVFoundation.AVCaptureFlashModeOn
import platform.AVFoundation.AVCapturePhoto
import platform.AVFoundation.AVCapturePhotoCaptureDelegateProtocol
import platform.AVFoundation.AVCapturePhotoOutput
import platform.AVFoundation.AVCapturePhotoSettings
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureSessionPresetHigh
import platform.AVFoundation.AVCaptureSessionPresetPhoto
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.defaultDeviceWithDeviceType
import platform.AVFoundation.fileDataRepresentation
import platform.AVFoundation.hasFlash
import platform.AVFoundation.hasTorch
import platform.AVFoundation.requestAccessForMediaType
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRect
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.QuartzCore.CATransaction
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.posix.QOS_CLASS_USER_INITIATED
import platform.posix.memcpy
import platform.posix.size_t
import kotlin.coroutines.resume

actual fun decodeJpegToImageBitmap(jpegBytes: ByteArray): ImageBitmap? =
    runCatching { org.jetbrains.skia.Image.makeFromEncoded(jpegBytes).toComposeImageBitmap() }.getOrNull()

@Composable
actual fun rememberReceiptGalleryLauncher(
    onResult: (Result<CapturedReceiptImage>?) -> Unit,
): () -> Unit {
    val currentCallback by rememberUpdatedState(onResult)
    val delegateHolder = remember { ActivePickerDelegateHolder() }

    return remember(delegateHolder) {
        {
            val presenter = topIosViewController()
            if (presenter == null ||
                !UIImagePickerController.isSourceTypeAvailable(
                    UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
                )
            ) {
                currentCallback(Result.failure(IllegalStateException("Photo library is unavailable on this device.")))
            } else {
                val picker = UIImagePickerController()
                picker.sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
                picker.allowsEditing = false

                val delegate = IosGalleryPickerDelegate { pickedImage ->
                    delegateHolder.active = null
                    if (pickedImage == null) {
                        currentCallback(null)
                    } else {
                        val normalized = IosReceiptImageNormalizer.normalize(
                            uiImage = pickedImage,
                            source = ReceiptImageSource.GALLERY,
                        )
                        currentCallback(normalized)
                    }
                }
                delegateHolder.active = delegate
                picker.delegate = delegate
                presenter.presentViewController(picker, animated = true, completion = null)
            }
        }
    }
}

private class ActivePickerDelegateHolder {
    var active: IosGalleryPickerDelegate? = null
}

private class IosGalleryPickerDelegate(
    private val onDone: (UIImage?) -> Unit,
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true) {
            onDone(image)
        }
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true) {
            onDone(null)
        }
    }
}

@Composable
actual fun rememberReceiptCameraSession(enabled: Boolean): ReceiptCameraSession {
    val session = remember { IosReceiptCameraSession() }
    DisposableEffect(session, enabled) {
        if (enabled) {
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
    val iosSession = session as? IosReceiptCameraSession ?: return
    UIKitView(
        factory = {
            IosCameraPreviewView(iosSession.previewLayer).apply {
                backgroundColor = UIColor.blackColor
            }
        },
        modifier = modifier.fillMaxSize(),
        update = { view ->
            view.syncLayerBounds()
        },
    )
}

private class IosCameraPreviewView(
    private val previewLayer: AVCaptureVideoPreviewLayer,
) : UIView(frame = CGRectZero.readValue()) {

    init {
        previewLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
        layer.addSublayer(previewLayer)
    }

    fun syncLayerBounds() {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        previewLayer.setFrame(bounds)
        CATransaction.commit()
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        syncLayerBounds()
    }
}

internal class IosReceiptCameraSession : ReceiptCameraSession {

    val captureSession = AVCaptureSession()
    val previewLayer = AVCaptureVideoPreviewLayer(session = captureSession)
    private val photoOutput = AVCapturePhotoOutput()

    override var state by mutableStateOf(CameraFeedState.STARTING)
        private set

    override var hasFlash by mutableStateOf(false)
        private set

    override var flashEnabled by mutableStateOf(false)
        private set

    override var canSwitchCamera by mutableStateOf(false)
        private set

    override var activeCameraName by mutableStateOf<String?>(null)
        private set

    private var usingFrontCamera = false
    private var currentDevice: AVCaptureDevice? = null
    private var activePhotoDelegate: IosPhotoCaptureDelegate? = null

    override fun setFlash(enabled: Boolean) {
        if (!hasFlash) {
            flashEnabled = false
            return
        }
        flashEnabled = enabled
        val device = currentDevice ?: return
        if (device.hasTorch) {
            runCatching {
                if (device.lockForConfiguration(null)) {
                    device.torchMode = if (enabled) AVCaptureTorchModeOn else AVCaptureTorchModeOff
                    device.unlockForConfiguration()
                }
            }
        }
    }

    override fun switchCamera() {
        if (!canSwitchCamera) return
        usingFrontCamera = !usingFrontCamera
        configureSessionAndRun()
    }

    override fun retry() {
        start()
    }

    fun markDisabled() {
        stop()
        state = CameraFeedState.UNAVAILABLE
    }

    fun start() {
        state = CameraFeedState.STARTING
        when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
            AVAuthorizationStatusAuthorized -> configureSessionAndRun()
            AVAuthorizationStatusNotDetermined -> {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                    dispatch_async(dispatch_get_main_queue()) {
                        if (granted) {
                            configureSessionAndRun()
                        } else {
                            state = CameraFeedState.PERMISSION_DENIED
                        }
                    }
                }
            }
            AVAuthorizationStatusDenied, AVAuthorizationStatusRestricted -> {
                state = CameraFeedState.PERMISSION_DENIED
            }
            else -> {
                state = CameraFeedState.UNAVAILABLE
            }
        }
    }

    private fun configureSessionAndRun() {
        val backDevice = AVCaptureDevice.defaultDeviceWithDeviceType(
            deviceType = AVCaptureDeviceTypeBuiltInWideAngleCamera,
            mediaType = AVMediaTypeVideo,
            position = AVCaptureDevicePositionBack,
        )
        val frontDevice = AVCaptureDevice.defaultDeviceWithDeviceType(
            deviceType = AVCaptureDeviceTypeBuiltInWideAngleCamera,
            mediaType = AVMediaTypeVideo,
            position = AVCaptureDevicePositionFront,
        )
        val fallbackDevice = AVCaptureDevice.defaultDeviceWithDeviceType(
            deviceType = AVCaptureDeviceTypeBuiltInWideAngleCamera,
            mediaType = AVMediaTypeVideo,
            position = AVCaptureDevicePositionUnspecified,
        )

        val chosen = when {
            usingFrontCamera && frontDevice != null -> frontDevice
            backDevice != null -> backDevice
            frontDevice != null -> frontDevice
            else -> fallbackDevice
        }

        if (chosen == null) {
            state = CameraFeedState.UNAVAILABLE
            return
        }

        canSwitchCamera = backDevice != null && frontDevice != null
        val input = AVCaptureDeviceInput.deviceInputWithDevice(chosen, error = null)
        if (input == null) {
            state = CameraFeedState.UNAVAILABLE
            return
        }

        captureSession.beginConfiguration()
        for (oldInput in captureSession.inputs) {
            (oldInput as? AVCaptureDeviceInput)?.let { captureSession.removeInput(it) }
        }
        if (captureSession.canSetSessionPreset(AVCaptureSessionPresetPhoto)) {
            captureSession.sessionPreset = AVCaptureSessionPresetPhoto
        } else if (captureSession.canSetSessionPreset(AVCaptureSessionPresetHigh)) {
            captureSession.sessionPreset = AVCaptureSessionPresetHigh
        }
        if (captureSession.canAddInput(input)) {
            captureSession.addInput(input)
        } else {
            captureSession.commitConfiguration()
            state = CameraFeedState.UNAVAILABLE
            return
        }
        if (!captureSession.outputs.contains(photoOutput) && captureSession.canAddOutput(photoOutput)) {
            captureSession.addOutput(photoOutput)
        }
        captureSession.commitConfiguration()

        currentDevice = chosen
        hasFlash = chosen.hasFlash || chosen.hasTorch
        if (!hasFlash) flashEnabled = false
        activeCameraName = chosen.localizedName

        dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED.toLong(), 0u)) {
            if (!captureSession.isRunning()) {
                captureSession.startRunning()
            }
            dispatch_async(dispatch_get_main_queue()) {
                state = CameraFeedState.LIVE
            }
        }
    }

    fun stop() {
        val device = currentDevice
        if (device != null && device.hasTorch) {
            runCatching {
                if (device.lockForConfiguration(null)) {
                    device.torchMode = AVCaptureTorchModeOff
                    device.unlockForConfiguration()
                }
            }
        }
        if (captureSession.isRunning()) {
            dispatch_async(dispatch_get_global_queue(QOS_CLASS_USER_INITIATED.toLong(), 0u)) {
                captureSession.stopRunning()
            }
        }
    }

    override suspend fun capturePhoto(): Result<CapturedReceiptImage> {
        if (state != CameraFeedState.LIVE || !captureSession.isRunning()) {
            return Result.failure(IllegalStateException("Camera is not active."))
        }

        val capturedUiImageResult: Result<UIImage> = suspendCancellableCoroutine { cont ->
            dispatch_async(dispatch_get_main_queue()) {
                val settings = AVCapturePhotoSettings.photoSettings()
                if (hasFlash && currentDevice?.hasFlash == true) {
                    settings.flashMode = if (flashEnabled) AVCaptureFlashModeOn else AVCaptureFlashModeOff
                }
                val delegate = IosPhotoCaptureDelegate { result ->
                    activePhotoDelegate = null
                    if (cont.isActive) cont.resume(result)
                }
                activePhotoDelegate = delegate
                photoOutput.capturePhotoWithSettings(settings, delegate = delegate)
            }
        }

        val uiImage = capturedUiImageResult.getOrElse { return Result.failure(it) }
        return withContext(Dispatchers.Default) {
            IosReceiptImageNormalizer.normalize(
                uiImage = uiImage,
                source = ReceiptImageSource.CAMERA,
            )
        }
    }
}

private class IosPhotoCaptureDelegate(
    private val onCaptured: (Result<UIImage>) -> Unit,
) : NSObject(), AVCapturePhotoCaptureDelegateProtocol {

    override fun captureOutput(
        output: AVCapturePhotoOutput,
        didFinishProcessingPhoto: AVCapturePhoto,
        error: NSError?,
    ) {
        if (error != null) {
            onCaptured(Result.failure(IllegalStateException(error.localizedDescription)))
            return
        }
        val data = didFinishProcessingPhoto.fileDataRepresentation()
        val image = data?.let { UIImage.imageWithData(it) }
        if (image != null) {
            onCaptured(Result.success(image))
        } else {
            onCaptured(Result.failure(IllegalStateException("Could not decode captured photo.")))
        }
    }
}

internal object IosReceiptImageNormalizer {

    fun normalize(
        uiImage: UIImage,
        source: ReceiptImageSource,
    ): Result<CapturedReceiptImage> = runCatching {
        val rawDims = uiImage.size.useContents {
            val scale = uiImage.scale.coerceAtLeast(1.0)
            ImageDimensions(
                widthPx = (width * scale).toInt().coerceAtLeast(1),
                heightPx = (height * scale).toInt().coerceAtLeast(1),
            )
        }

        val maxDims = listOf(1600, 1360, 1120, 900, 720, 600)
        val qualities = listOf(0.84, 0.74, 0.64, 0.54, 0.44, 0.35)

        for (maxDim in maxDims) {
            val target = ReceiptImageSpec.computeTargetDimensions(rawDims.widthPx, rawDims.heightPx, maxDim)
            val uprightImage = renderUprightImage(uiImage, target.widthPx, target.heightPx) ?: continue
            for (quality in qualities) {
                val nsData = UIImageJPEGRepresentation(uprightImage, quality) ?: continue
                if (nsData.length.toInt() > ReceiptImageSpec.MAX_RECEIPT_JPEG_BYTES + 32_768) continue
                val stripped = ReceiptImageSpec.stripJpegMetadataSegments(nsData.toByteArray(), keepJfifApp0 = false)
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

    private fun renderUprightImage(src: UIImage, widthPx: Int, heightPx: Int): UIImage? {
        UIGraphicsBeginImageContextWithOptions(
            CGSizeMake(widthPx.toDouble(), heightPx.toDouble()),
            true,
            1.0,
        )
        return try {
            src.drawInRect(CGRectMake(0.0, 0.0, widthPx.toDouble(), heightPx.toDouble()))
            UIGraphicsGetImageFromCurrentImageContext()
        } finally {
            UIGraphicsEndImageContext()
        }
    }

    private fun NSData.toByteArray(): ByteArray {
        val len = length.toInt()
        if (len <= 0) return ByteArray(0)
        val ptr = bytes ?: return ByteArray(0)
        val out = ByteArray(len)
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), ptr, length.convert<size_t>())
        }
        return out
    }
}

private fun topIosViewController(): UIViewController? {
    val app = UIApplication.sharedApplication
    var root: UIViewController? = null
    for (scene in app.connectedScenes) {
        val windowScene = scene as? UIWindowScene ?: continue
        for (winObj in windowScene.windows) {
            val win = winObj as? UIWindow ?: continue
            if (win.isKeyWindow()) {
                root = win.rootViewController
                break
            }
            if (root == null) {
                root = win.rootViewController
            }
        }
        if (root != null) break
    }
    var current = root
    while (current?.presentedViewController != null) {
        current = current.presentedViewController
    }
    return current
}
