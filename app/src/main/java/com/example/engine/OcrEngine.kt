package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class OcrTextElement(
    val text: String,
    val bounds: Rect
)

data class OcrScreenResult(
    val containers: List<OfferTextContainer>,
    val elements: List<OcrTextElement>,
    val fullText: String,
    val processingTimeMs: Long
) {
    fun findBestButtonBounds(
        keywords: List<String>,
        preferredContainerBounds: Rect?
    ): Pair<String, Rect>? {
        val matches = elements.filter { el ->
            keywords.any { kw ->
                kw.isNotBlank() && el.text.contains(kw.trim(), ignoreCase = true)
            }
        }
        if (matches.isEmpty()) return null
        val best = if (preferredContainerBounds != null) {
            matches.minByOrNull { el ->
                val dx = el.bounds.centerX() - preferredContainerBounds.centerX()
                val dy = el.bounds.centerY() - preferredContainerBounds.centerY()
                dx * dx + dy * dy
            }
        } else {
            matches.firstOrNull()
        }
        return best?.let { it.text to it.bounds }
    }
}

class OcrEngine(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private var captureWidth = 720
    private var captureHeight = 1600
    private var scaleFactorX = 1f
    private var scaleFactorY = 1f

    private val _isProjectionActive = MutableStateFlow(false)
    val isProjectionActive: StateFlow<Boolean> = _isProjectionActive.asStateFlow()

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            releaseProjection()
            AutomationCoordinator.onPermissionRevoked("MediaProjection screen capture stopped")
        }
    }

    fun hasActiveProjection(): Boolean = mediaProjection != null && imageReader != null && _isProjectionActive.value

    fun attachMediaProjection(projection: MediaProjection) {
        releaseProjection()
        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)

        val realW = metrics.widthPixels.coerceAtLeast(720)
        val realH = metrics.heightPixels.coerceAtLeast(1280)
        // Downscale capture by 50% for fast ML Kit OCR & low RAM on OPPO Reno 11 Pro / Realme 8 5G
        captureWidth = (realW / 2).coerceAtLeast(360)
        captureHeight = (realH / 2).coerceAtLeast(640)
        scaleFactorX = realW.toFloat() / captureWidth.toFloat()
        scaleFactorY = realH.toFloat() / captureHeight.toFloat()

        imageReader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection.createVirtualDisplay(
            "SonicOcrCapture",
            captureWidth,
            captureHeight,
            (metrics.densityDpi / 2).coerceAtLeast(160),
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            mainHandler
        )
        _isProjectionActive.value = true
    }

    fun releaseProjection() {
        _isProjectionActive.value = false
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    suspend fun captureAndRecognize(): OcrScreenResult? {
        val reader = imageReader ?: return null
        val startNs = SystemClock.elapsedRealtimeNanos()
        var image: Image? = null
        var bitmap: Bitmap? = null

        try {
            image = reader.acquireLatestImage() ?: return null
            bitmap = imageToBitmap(image) ?: return null
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { image?.close() }
        }

        return try {
            val result = recognizeBitmapInternal(bitmap, startNs)
            result
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun recognizeBitmapSample(bitmap: Bitmap): OcrScreenResult? {
        val startNs = SystemClock.elapsedRealtimeNanos()
        scaleFactorX = 1f
        scaleFactorY = 1f
        return recognizeBitmapInternal(bitmap, startNs)
    }

    private suspend fun recognizeBitmapInternal(bitmap: Bitmap, startNs: Long): OcrScreenResult? {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val deferred = CompletableDeferred<Text?>()

        recognizer.process(inputImage)
            .addOnSuccessListener { text -> deferred.complete(text) }
            .addOnFailureListener { deferred.complete(null) }

        val mlText = withTimeoutOrNull(2500L) { deferred.await() } ?: return null
        val elapsedMs = ((SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L).coerceAtLeast(1L)

        val elements = mutableListOf<OcrTextElement>()
        val blockInfos = mutableListOf<Pair<String, Rect>>()

        for (block in mlText.textBlocks) {
            val box = block.boundingBox ?: continue
            val scaledBox = Rect(
                (box.left * scaleFactorX).toInt(),
                (box.top * scaleFactorY).toInt(),
                (box.right * scaleFactorX).toInt(),
                (box.bottom * scaleFactorY).toInt()
            )
            blockInfos += block.text to scaledBox
            for (line in block.lines) {
                val lBox = line.boundingBox ?: continue
                elements += OcrTextElement(
                    text = line.text,
                    bounds = Rect(
                        (lBox.left * scaleFactorX).toInt(),
                        (lBox.top * scaleFactorY).toInt(),
                        (lBox.right * scaleFactorX).toInt(),
                        (lBox.bottom * scaleFactorY).toInt()
                    )
                )
            }
        }

        // Cluster nearby OCR blocks vertically into same-offer containers
        val containers = clusterIntoOfferContainers(blockInfos, elements)
        return OcrScreenResult(
            containers = containers,
            elements = elements,
            fullText = mlText.text,
            processingTimeMs = elapsedMs
        )
    }

    private fun clusterIntoOfferContainers(
        blocks: List<Pair<String, Rect>>,
        elements: List<OcrTextElement>
    ): List<OfferTextContainer> {
        if (blocks.isEmpty()) return emptyList()
        val sorted = blocks.sortedBy { it.second.top }
        val clusters = mutableListOf<MutableList<Pair<String, Rect>>>()

        for (item in sorted) {
            val existing = clusters.lastOrNull()
            if (existing == null) {
                clusters += mutableListOf(item)
            } else {
                val prevBottom = existing.maxOf { it.second.bottom }
                val verticalGap = item.second.top - prevBottom
                // Group blocks within 140px vertical proximity into the same ride card container
                if (verticalGap <= (140 * scaleFactorY).toInt()) {
                    existing += item
                } else {
                    clusters += mutableListOf(item)
                }
            }
        }

        return clusters.mapIndexed { idx, cluster ->
            val bounds = Rect(
                cluster.minOf { it.second.left },
                cluster.minOf { it.second.top },
                cluster.maxOf { it.second.right },
                cluster.maxOf { it.second.bottom }
            )
            val lines = cluster.flatMap { it.first.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
            val insideButtons = elements
                .filter { Rect.intersects(bounds, it.bounds) }
                .map { AccessibilityButtonCandidate(it.text, it.bounds, null) }

            OfferTextContainer(
                id = "ocr_card_$idx",
                texts = lines,
                combinedText = lines.joinToString("\n"),
                bounds = bounds,
                clickableNodes = insideButtons
            )
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        val rawBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        rawBitmap.copyPixelsFromBuffer(buffer)
        return if (paddedWidth == image.width) {
            rawBitmap
        } else {
            val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
            rawBitmap.recycle()
            cropped
        }
    }
}
