package alochat.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaCodec
import android.media.MediaRecorder
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.util.Size
import android.view.Surface
import java.io.File

/**
 * Minimal Camera2 video recorder: one capture session with a preview surface and a persistent
 * recorder surface, so recording can start/stop without rebuilding the session.
 */
class CameraRecorder(private val context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val thread = HandlerThread("camera").apply { start() }
    private val handler = Handler(thread.looper)

    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var recorder: MediaRecorder? = null
    private var recSurface: Surface? = null
    private var previewSurface: Surface? = null

    var size: Size = Size(1280, 720); private set
    var fps: Int = 30; private set
    var sensorOrientation = 90; private set
    var front = false; private set
    var torch = false; private set
    var hasFlash = false; private set
    var zoom = 1f; private set
    var maxZoom = 1f; private set
    private var activeArray: android.graphics.Rect? = null
    var recording = false; private set
    /** Video bitrate override (round video messages use a lower one to stay small). */
    var bitrate: Int? = null
    private var output: File? = null
    /** Incremented on every open/close; callbacks from an older open are ignored. */
    @Volatile private var gen = 0

    private fun cameraId(front: Boolean): String = manager.cameraIdList.firstOrNull {
        val f = manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING)
        f == if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK
    } ?: manager.cameraIdList.first()

    /** Chooses size/fps from what the camera supports. */
    private fun configure(id: String, want1080: Boolean, want60: Boolean) {
        val ch = manager.getCameraCharacteristics(id)
        val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
        val sizes = map.getOutputSizes(MediaRecorder::class.java).toList()
        val target = if (want1080) Size(1920, 1080) else Size(1280, 720)
        size = sizes.firstOrNull { it == target }
            ?: sizes.filter { it.width * 9 == it.height * 16 && it.width <= target.width }.maxByOrNull { it.width }
            ?: sizes.minByOrNull { kotlin.math.abs(it.width - target.width) }!!
        val ranges = ch.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
        fps = if (want60 && ranges.any { it.lower == 60 && it.upper == 60 }) 60 else 30
        sensorOrientation = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        hasFlash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        activeArray = ch.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        maxZoom = if (android.os.Build.VERSION.SDK_INT >= 30) {
            ch.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper ?: 1f
        } else {
            ch.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        }.coerceAtMost(10f)
        zoom = 1f
    }

    fun setZoom(value: Float) {
        zoom = value.coerceIn(1f, maxZoom)
        repeat(recording)
    }

    @SuppressLint("MissingPermission")
    fun open(texture: SurfaceTexture, front: Boolean, want1080: Boolean, want60: Boolean, onReady: () -> Unit, onError: (String) -> Unit) {
        close()
        val my = ++gen
        try {
            this.front = front
            torch = false
            val id = cameraId(front)
            configure(id, want1080, want60)
            texture.setDefaultBufferSize(size.width, size.height)
            previewSurface = Surface(texture)
            recSurface = MediaCodec.createPersistentInputSurface()
            // A persistent surface must be bound to a prepared recorder before the session uses it.
            prepareRecorder(File(context.cacheDir, "warmup.mp4"))
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    if (my != gen) { d.close(); return }
                    device = d
                    try {
                        @Suppress("DEPRECATION")
                        d.createCaptureSession(listOf(previewSurface!!, recSurface!!), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                if (my != gen) { runCatching { s.close() }; return }
                                session = s
                                repeat(record = false)
                                onReady()
                            }

                            override fun onConfigureFailed(s: CameraCaptureSession) {
                                if (my == gen) onError("Camera configuration failed")
                            }
                        }, handler)
                    } catch (e: Exception) {
                        if (my == gen) onError("Camera unavailable")
                    }
                }

                override fun onDisconnected(d: CameraDevice) { runCatching { d.close() } }
                override fun onError(d: CameraDevice, error: Int) {
                    runCatching { d.close() }
                    if (my == gen) onError("Camera error $error")
                }
            }, handler)
        } catch (e: Exception) {
            onError("Camera unavailable")
        }
    }

    private fun prepareRecorder(file: File) {
        recorder?.release()
        val bitrate = this.bitrate ?: if (size.width >= 1920) 4_500_000 else 3_000_000
        recorder = (if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(file.absolutePath)
            setVideoEncodingBitRate(bitrate)
            setVideoFrameRate(fps)
            setVideoSize(size.width, size.height)
            setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOrientationHint(sensorOrientation)
            setInputSurface(recSurface!!)
            prepare()
        }
    }

    private fun repeat(record: Boolean) {
        val d = device ?: return
        val s = session ?: return
        runCatching {
            val req = d.createCaptureRequest(if (record) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(previewSurface!!)
                if (record) addTarget(recSurface!!)
                set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                set(CaptureRequest.FLASH_MODE, if (torch) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF)
                if (zoom > 1f) {
                    if (android.os.Build.VERSION.SDK_INT >= 30) set(CaptureRequest.CONTROL_ZOOM_RATIO, zoom)
                    else activeArray?.let { a ->
                        val w = (a.width() / zoom).toInt()
                        val h = (a.height() / zoom).toInt()
                        val l = a.left + (a.width() - w) / 2
                        val tp = a.top + (a.height() - h) / 2
                        set(CaptureRequest.SCALER_CROP_REGION, android.graphics.Rect(l, tp, l + w, tp + h))
                    }
                }
            }
            s.setRepeatingRequest(req.build(), null, handler)
        }
    }

    fun setTorch(on: Boolean) {
        torch = on && hasFlash
        repeat(recording)
    }

    fun start(file: File) {
        if (session == null) throw IllegalStateException("Camera not ready")
        output = file
        prepareRecorder(file)
        repeat(record = true)
        recorder?.start()
        recording = true
    }

    var paused = false; private set

    fun pause() {
        if (!recording || paused) return
        runCatching { recorder?.pause() }.onSuccess { paused = true }
    }

    fun resume() {
        if (!recording || !paused) return
        runCatching { recorder?.resume() }.onSuccess { paused = false }
    }

    /** Returns the recorded file, or null if it was too short to be valid. */
    fun stop(): File? {
        if (!recording) return null
        recording = false
        paused = false
        val ok = runCatching { recorder?.stop() }.isSuccess
        repeat(record = false)
        return output?.takeIf { ok && it.length() > 0 }
    }

    fun close() {
        gen++
        if (recording) stop()
        runCatching { session?.close() }
        runCatching { device?.close() }
        runCatching { recorder?.release() }
        runCatching { recSurface?.release() }
        runCatching { previewSurface?.release() }
        session = null; device = null; recorder = null; recSurface = null; previewSurface = null
    }

    fun release() {
        close()
        thread.quitSafely()
    }
}
