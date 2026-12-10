package com.akshi.app.scan

import android.graphics.Rect
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.akshi.app.domain.PackageText
import com.akshi.app.domain.TextLine
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** Where the package sits in the camera view, turned into a spoken hint. */
enum class Framing { NOTHING, OK, MOVE_LEFT, MOVE_RIGHT, MOVE_UP, MOVE_DOWN, CLOSER, FARTHER, PARTIAL }

enum class ScanMode { PACKAGE, PAUSED }

/** Everything read from one camera frame. */
data class PackageFrame(
    val text: String,
    val lines: List<TextLine>,
    val barcode: String?,
    val framing: Framing,
)

interface ScanListener {
    fun onPackageFrame(frame: PackageFrame)
    fun onBrightness(dark: Boolean)
}

/**
 * Runs on camera frames, entirely on the phone. For each analysed frame it reads the printed
 * text on the package (Latin, and Devanagari when there is little Latin text), finds the
 * package to guide aiming, and notes a barcode if one happens to be visible.
 */
class ScanAnalyzer(private val listener: ScanListener) : ImageAnalysis.Analyzer {
    val mode = AtomicReference(ScanMode.PACKAGE)

    private val barcodes: BarcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .build()
    )
    private val objects: ObjectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder().setDetectorMode(ObjectDetectorOptions.STREAM_MODE).build()
    )
    private val latinText: TextRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagariText: TextRecognizer =
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    private var frame = 0L
    private var darkFrames = 0

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val media = proxy.image
        if (media == null || mode.get() == ScanMode.PAUSED) {
            proxy.close(); return
        }
        frame++
        try {
            if (frame % 15 == 0L) checkBrightness(proxy)
            if (frame % 2 != 0L) return
            val rotation = proxy.imageInfo.rotationDegrees
            val image = InputImage.fromMediaImage(media, rotation)
            val rotated = rotation == 90 || rotation == 270
            val w = if (rotated) proxy.height else proxy.width
            val h = if (rotated) proxy.width else proxy.height

            val code = runCatching { Tasks.await(barcodes.process(image)) }.getOrNull()
                ?.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
            val detected = runCatching { Tasks.await(objects.process(image)) }.getOrNull()
            val box = detected?.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.boundingBox

            var result: Text = Tasks.await(latinText.process(image))
            if (PackageText.letters(result.text) < 15) {
                val dev = runCatching { Tasks.await(devanagariText.process(image)) }.getOrNull()
                if (dev != null && PackageText.letters(dev.text) > PackageText.letters(result.text)) result = dev
            }
            val lines = result.textBlocks.flatMap { b -> b.lines }.map { l ->
                val r = l.boundingBox
                TextLine(l.text, r?.height() ?: 0, r?.top ?: 0)
            }
            // When text fills the view, the text itself shows where the package is.
            val framing = framingFor(box ?: textBox(result), w, h)
            if (mode.get() == ScanMode.PACKAGE) listener.onPackageFrame(PackageFrame(result.text, lines, code, framing))
        } catch (_: Exception) {
            // A failed frame is skipped; the next one will try again.
        } finally {
            proxy.close()
        }
    }

    private fun textBox(t: Text): Rect? {
        val boxes = t.textBlocks.mapNotNull { it.boundingBox }
        if (boxes.isEmpty()) return null
        return Rect(boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })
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
