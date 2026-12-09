package com.akshi.app.scan

import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** Where the package sits in the camera view, turned into a spoken hint. */
enum class Framing { NOTHING, OK, MOVE_LEFT, MOVE_RIGHT, MOVE_UP, MOVE_DOWN, CLOSER, FARTHER, PARTIAL }

enum class ScanMode { BARCODE, LABEL, PAUSED }

interface ScanListener {
    fun onBarcode(value: String)
    fun onFraming(framing: Framing)
    fun onLabelText(text: String, lineCount: Int)
    fun onBrightness(dark: Boolean)
}

/**
 * Runs on every camera frame, entirely on the phone:
 * - BARCODE mode: reads EAN/UPC barcodes, and every few frames finds the package to guide aiming.
 * - LABEL mode: reads printed text (Latin and Devanagari) for products without a known barcode.
 */
class ScanAnalyzer(private val listener: ScanListener) : ImageAnalysis.Analyzer {
    val mode = AtomicReference(ScanMode.BARCODE)

    private val barcodes: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .build()
    )
    private val objects: ObjectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .build()
    )
    private val latinText: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagariText: TextRecognizer =
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    private var frame = 0L
    private var lastBarcode: String? = null
    private var sameBarcodeCount = 0
    private var darkFrames = 0

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        val current = mode.get()
        if (media == null || current == ScanMode.PAUSED) {
            proxy.close(); return
        }
        frame++
        try {
            if (frame % 15 == 0L) checkBrightness(proxy)
            val rotation = proxy.imageInfo.rotationDegrees
            val image = InputImage.fromMediaImage(media, rotation)
            val rotated = rotation == 90 || rotation == 270
            val w = if (rotated) proxy.height else proxy.width
            val h = if (rotated) proxy.width else proxy.height
            when (current) {
                ScanMode.BARCODE -> analyseBarcode(image, w, h)
                ScanMode.LABEL -> if (frame % 6 == 0L) analyseLabel(image)
                else -> {}
            }
        } catch (_: Exception) {
            // A failed frame is skipped; the next one will try again.
        } finally {
            proxy.close()
        }
    }

    private fun analyseBarcode(image: InputImage, w: Int, h: Int) {
        val found = Tasks.await(barcodes.process(image))
        val code = found.firstOrNull { !it.rawValue.isNullOrBlank() }
        if (code != null) {
            val value = code.rawValue!!
            // Two matching reads in a row before acting, to avoid misreads.
            sameBarcodeCount = if (value == lastBarcode) sameBarcodeCount + 1 else 1
            lastBarcode = value
            if (sameBarcodeCount >= 2 && mode.get() == ScanMode.BARCODE) {
                sameBarcodeCount = 0
                listener.onBarcode(value)
            }
            return
        }
        if (frame % 4 == 0L) {
            val detected = Tasks.await(objects.process(image))
            val box = detected.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox
            listener.onFraming(framingFor(box, w, h))
        }
    }

    private fun analyseLabel(image: InputImage) {
        val latin = Tasks.await(latinText.process(image))
        var text = latin.text
        var lines = latin.textBlocks.sumOf { it.lines.size }
        if (lines < 3) {
            val dev = Tasks.await(devanagariText.process(image))
            val devLines = dev.textBlocks.sumOf { it.lines.size }
            if (devLines > lines) { text = dev.text; lines = devLines }
        }
        listener.onLabelText(text, lines)
    }

    private fun checkBrightness(proxy: ImageProxy) {
        val plane = proxy.planes.firstOrNull() ?: return
        val buffer = plane.buffer
        val size = buffer.remaining()
        if (size == 0) return
        var sum = 0L
        var n = 0
        var i = 0
        val step = maxOf(1, size / 2000)
        while (i < size) {
            sum += (buffer.get(i).toInt() and 0xFF); n++; i += step
        }
        val avg = sum / maxOf(1, n)
        darkFrames = if (avg < 45) darkFrames + 1 else 0
        listener.onBrightness(darkFrames >= 3)
    }

    fun close() {
        barcodes.close(); objects.close(); latinText.close(); devanagariText.close()
    }

    companion object {
        /** Turns the package's box into which way to move the phone. */
        fun framingFor(box: Rect?, w: Int, h: Int): Framing {
            if (box == null || w <= 0 || h <= 0) return Framing.NOTHING
            val margin = 0.03f
            val left = box.left <= w * margin
            val right = box.right >= w * (1 - margin)
            val top = box.top <= h * margin
            val bottom = box.bottom >= h * (1 - margin)
            val edges = listOf(left, right, top, bottom).count { it }
            val area = (box.width().toFloat() * box.height()) / (w.toFloat() * h)
            if (edges >= 3 || area > 0.85f) return Framing.FARTHER
            if (area < 0.08f) return Framing.CLOSER
            val cx = box.exactCenterX() / w - 0.5f
            val cy = box.exactCenterY() / h - 0.5f
            if (edges >= 1 || abs(cx) > 0.18f || abs(cy) > 0.18f) {
                // Move the phone towards where the package is sticking out or sitting.
                return if (abs(cx) >= abs(cy)) {
                    if (cx < 0 || left) Framing.MOVE_LEFT else Framing.MOVE_RIGHT
                } else {
                    if (cy < 0 || top) Framing.MOVE_UP else Framing.MOVE_DOWN
                }.let { if (edges >= 1 && abs(cx) < 0.1f && abs(cy) < 0.1f) Framing.PARTIAL else it }
            }
            return Framing.OK
        }
    }
}
