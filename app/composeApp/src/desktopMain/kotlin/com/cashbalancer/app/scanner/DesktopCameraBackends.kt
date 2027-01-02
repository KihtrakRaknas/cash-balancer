package com.cashbalancer.app.scanner

import java.io.File

internal data class FfmpegVideoDevice(
    val spec: String,
    val displayName: String,
)

/**
 * Compiles and runs a lightweight native macOS AVFoundation camera helper on demand so Desktop
 * preview on macOS can stream live FaceTime / Continuity Camera video with zero external dependencies.
 */
internal object MacAvFoundationHelper {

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

internal object DesktopFfmpegWebcam {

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

    fun discoverDevices(ffmpeg: String, osName: String): List<FfmpegVideoDevice> {
        return when {
            "mac" in osName || "darwin" in osName -> {
                val output = runCommandStderr(listOf(ffmpeg, "-hide_banner", "-list_devices", "true", "-f", "avfoundation", "-i", "dummy"))
                parseAvFoundationVideoDevices(output).ifEmpty { listOf(FfmpegVideoDevice("0", "Camera")) }
            }
            "linux" in osName -> {
                (0..5)
                    .map { File("/dev/video$it") }
                    .filter { it.exists() }
                    .map { FfmpegVideoDevice(spec = it.absolutePath, displayName = "Camera (${it.name})") }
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

    private fun parseAvFoundationVideoDevices(output: String): List<FfmpegVideoDevice> {
        val results = mutableListOf<FfmpegVideoDevice>()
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
                    results.add(FfmpegVideoDevice(spec = idx, displayName = name))
                }
            }
        }
        return results
    }

    private fun parseDirectShowVideoDevices(output: String): List<FfmpegVideoDevice> {
        val results = mutableListOf<FfmpegVideoDevice>()
        val regex = Regex(""""([^"]+)"\s*\(video\)""")
        for (line in output.lines()) {
            val m = regex.find(line) ?: continue
            val name = m.groupValues[1]
            results.add(FfmpegVideoDevice(spec = name, displayName = name))
        }
        return results
    }
}
