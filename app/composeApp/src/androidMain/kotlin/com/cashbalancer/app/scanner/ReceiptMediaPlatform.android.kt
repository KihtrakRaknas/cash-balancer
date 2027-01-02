package com.cashbalancer.app.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

actual fun decodeJpegToImageBitmap(jpegBytes: ByteArray): ImageBitmap? =
    runCatching { BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)?.asImageBitmap() }.getOrNull()

@Composable
actual fun rememberReceiptGalleryLauncher(
    onResult: (Result<CapturedReceiptImage>?) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentCallback by rememberUpdatedState(onResult)

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) {
            currentCallback(null)
        } else {
            scope.launch {
                val normalized = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalArgumentException("Could not read selected image.")
                        AndroidReceiptImageNormalizer.normalize(
                            rawBytes = rawBytes,
                            source = ReceiptImageSource.GALLERY,
                        ).getOrThrow()
                    }
                }
                currentCallback(normalized)
            }
        }
    }

    return remember(pickerLauncher) {
        {
            pickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
    }
}

@Composable
actual fun rememberReceiptCameraSession(enabled: Boolean): ReceiptCameraSession {
    val context = LocalContext.current
    val session = remember(context) { AndroidReceiptCameraSession(context.applicationContext) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            session.onPermissionGranted()
        } else {
            session.onPermissionDenied()
        }
    }

    LaunchedEffect(session, enabled) {
        if (!enabled) {
            session.markDisabled()
            return@LaunchedEffect
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            session.onPermissionGranted()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    session.requestPermissionCallback = {
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    DisposableEffect(session) {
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
    val androidSession = session as? AndroidReceiptCameraSession ?: return
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).also { tv ->
                androidSession.attachTextureView(tv)
            }
        },
        modifier = modifier.fillMaxSize(),
        update = { tv ->
            androidSession.attachTextureView(tv)
        },
    )
}

internal class AndroidReceiptCameraSession(
    private val appContext: Context,
) : ReceiptCameraSession {

    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager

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

    var requestPermissionCallback: (() -> Unit)? = null

    private var permissionGranted = false
    private var preferFront = false
    private var textureView: TextureView? = null

    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var sensorOrientationDegrees: Int = 90

    fun attachTextureView(tv: TextureView) {
        if (textureView === tv) return
        textureView = tv
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                if (permissionGranted) openCameraIfReady()
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                closeCameraOnly()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
        if (tv.isAvailable && permissionGranted) {
            openCameraIfReady()
        }
    }

    fun onPermissionGranted() {
        permissionGranted = true
        openCameraIfReady()
    }

    fun onPermissionDenied() {
        permissionGranted = false
        state = CameraFeedState.PERMISSION_DENIED
    }

    fun markDisabled() {
        stop()
        state = CameraFeedState.UNAVAILABLE
    }

    override fun setFlash(enabled: Boolean) {
        if (!hasFlash) {
            flashEnabled = false
            return
        }
        flashEnabled = enabled
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return
        runCatching {
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (enabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF,
            )
            session.setRepeatingRequest(builder.build(), null, bgHandler)
        }
    }

    override fun switchCamera() {
        if (!canSwitchCamera) return
        preferFront = !preferFront
        closeCameraOnly()
        openCameraIfReady()
    }

    override fun retry() {
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            onPermissionGranted()
        } else {
            requestPermissionCallback?.invoke()
        }
    }

    private fun ensureBackgroundThread() {
        if (bgThread == null) {
            val thread = HandlerThread("ReceiptCamera2").also { it.start() }
            bgThread = thread
            bgHandler = Handler(thread.looper)
        }
    }

    @SuppressLint("MissingPermission")
    private fun openCameraIfReady() {
        val tv = textureView ?: return
        if (!tv.isAvailable || cameraDevice != null) return

        val ids = runCatching { cameraManager.cameraIdList.toList() }.getOrDefault(emptyList())
        if (ids.isEmpty()) {
            state = CameraFeedState.UNAVAILABLE
            return
        }
        canSwitchCamera = ids.size > 1

        val desiredFacing = if (preferFront) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
        val chosenId = ids.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == desiredFacing
        } ?: ids.first()

        val chars = cameraManager.getCameraCharacteristics(chosenId)
        hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        if (!hasFlash) flashEnabled = false
        sensorOrientationDegrees = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        activeCameraName = if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT) {
            "Front Camera"
        } else {
            "Rear Camera"
        }

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG).orEmpty()
        val chosenSize = jpegSizes
            .filter { maxOf(it.width, it.height) <= 2048 }
            .maxByOrNull { it.width * it.height }
            ?: jpegSizes.minByOrNull { it.width * it.height }

        val captureW = chosenSize?.width ?: 1280
        val captureH = chosenSize?.height ?: 960

        ensureBackgroundThread()
        imageReader?.close()
        val reader = ImageReader.newInstance(captureW, captureH, ImageFormat.JPEG, 2)
        imageReader = reader

        runCatching {
            cameraManager.openCamera(
                chosenId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        if (bgThread == null || textureView !== tv) {
                            camera.close()
                            return
                        }
                        cameraDevice = camera
                        startPreviewSession(camera, tv, reader, captureW, captureH)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        camera.close()
                        cameraDevice = null
                        state = CameraFeedState.UNAVAILABLE
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        camera.close()
                        cameraDevice = null
                        state = CameraFeedState.UNAVAILABLE
                    }
                },
                bgHandler,
            )
        }.onFailure {
            state = CameraFeedState.UNAVAILABLE
        }
    }

    private fun startPreviewSession(
        camera: CameraDevice,
        tv: TextureView,
        reader: ImageReader,
        captureW: Int,
        captureH: Int,
    ) {
        val surfaceTexture = tv.surfaceTexture ?: return
        surfaceTexture.setDefaultBufferSize(captureW, captureH)
        val previewSurface = Surface(surfaceTexture)

        runCatching {
            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                if (hasFlash && flashEnabled) {
                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }
            }
            previewRequestBuilder = builder

            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                listOf(previewSurface, reader.surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        runCatching {
                            session.setRepeatingRequest(builder.build(), null, bgHandler)
                            state = CameraFeedState.LIVE
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        state = CameraFeedState.UNAVAILABLE
                    }
                },
                bgHandler,
            )
        }.onFailure {
            state = CameraFeedState.UNAVAILABLE
        }
    }

    override suspend fun capturePhoto(): Result<CapturedReceiptImage> {
        val camera = cameraDevice
        val session = captureSession
        val reader = imageReader
        if (state != CameraFeedState.LIVE || camera == null || session == null || reader == null) {
            return Result.failure(IllegalStateException("Camera is not active."))
        }

        val rawResult: Result<ByteArray> = suspendCancellableCoroutine { cont ->
            reader.setOnImageAvailableListener({ ir ->
                val img = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    val buffer = img.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    ir.setOnImageAvailableListener(null, null)
                    if (cont.isActive) cont.resume(Result.success(bytes))
                } finally {
                    img.close()
                }
            }, bgHandler)

            runCatching {
                val captureBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                    addTarget(reader.surface)
                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    set(CaptureRequest.JPEG_ORIENTATION, sensorOrientationDegrees)
                    if (hasFlash && flashEnabled) {
                        set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                    }
                }
                session.capture(captureBuilder.build(), null, bgHandler)
            }.onFailure { err ->
                // Virtual emulator fallback: grab rendered TextureView bitmap if still capture unsupported
                val fallbackBmp = textureView?.bitmap
                if (fallbackBmp != null) {
                    val baos = ByteArrayOutputStream()
                    fallbackBmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                    if (cont.isActive) cont.resume(Result.success(baos.toByteArray()))
                } else if (cont.isActive) {
                    cont.resume(Result.failure(err))
                }
            }
        }

        val rawBytes = rawResult.getOrElse { return Result.failure(it) }
        return withContext(Dispatchers.Default) {
            AndroidReceiptImageNormalizer.normalize(
                rawBytes = rawBytes,
                source = ReceiptImageSource.CAMERA,
            )
        }
    }

    private fun closeCameraOnly() {
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        previewRequestBuilder = null
    }

    fun stop() {
        closeCameraOnly()
        bgThread?.quitSafely()
        bgThread = null
        bgHandler = null
    }
}

internal object AndroidReceiptImageNormalizer {

    fun normalize(
        rawBytes: ByteArray,
        source: ReceiptImageSource,
    ): Result<CapturedReceiptImage> = runCatching {
        val orientation = ReceiptImageSpec.readJpegExifOrientation(rawBytes)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            throw IllegalArgumentException("Could not decode selected image.")
        }

        var sampleSize = 1
        while (maxOf(boundsOpts.outWidth / sampleSize, boundsOpts.outHeight / sampleSize) > 3200) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Could not decode selected image.")

        val upright = applyOrientation(decoded, orientation)
        if (upright !== decoded) decoded.recycle()

        try {
            val maxDims = listOf(1600, 1360, 1120, 900, 720, 600)
            val qualities = listOf(84, 74, 64, 54, 44, 35)

            for (maxDim in maxDims) {
                val target = ReceiptImageSpec.computeTargetDimensions(upright.width, upright.height, maxDim)
                val scaled = renderOpaqueWhiteBitmap(upright, target.widthPx, target.heightPx)
                try {
                    for (quality in qualities) {
                        val baos = ByteArrayOutputStream(131_072)
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                        val stripped = ReceiptImageSpec.stripJpegMetadataSegments(baos.toByteArray(), keepJfifApp0 = false)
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
                } finally {
                    if (scaled !== upright) scaled.recycle()
                }
            }
        } finally {
            upright.recycle()
        }

        throw IllegalStateException("Could not compress receipt photo under 500 KB.")
    }

    private fun applyOrientation(src: Bitmap, orientation: Int): Bitmap {
        if (orientation == 1) return src
        val matrix = Matrix()
        when (orientation) {
            2 -> matrix.postScale(-1f, 1f)
            3 -> matrix.postRotate(180f)
            4 -> matrix.postScale(1f, -1f)
            5 -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            6 -> matrix.postRotate(90f)
            7 -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            8 -> matrix.postRotate(270f)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun renderOpaqueWhiteBitmap(src: Bitmap, dstW: Int, dstH: Int): Bitmap {
        val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val destRect = android.graphics.Rect(0, 0, dstW, dstH)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, destRect, paint)
        return out
    }
}
