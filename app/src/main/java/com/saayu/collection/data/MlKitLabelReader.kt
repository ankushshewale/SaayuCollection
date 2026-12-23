package com.saayu.collection.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.LabelRegion
import com.saayu.collection.domain.ParcelLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reads a label with ML Kit's barcode scanner and Latin text recognizer. Both models are inside the app, so
 * nothing is downloaded and the photo never leaves the phone.
 */
class MlKitLabelReader(private val store: ParcelStore) : LabelReader {
    private class Pass(val barcodes: List<String>, val text: String, val beside: List<String>) {
        val words = Regex("[A-Za-z]{4,}|\\d{6,}").findAll(text).count()
    }

    override suspend fun read(file: File, region: LabelRegion?): LabelRead = withContext(Dispatchers.Default) {
        val path = "${ParcelStore.DIR}/${file.name}"
        val whole = store.bitmap(path, if (region == null) MAX_SIDE else MAX_SIDE_REGION) ?: return@withContext LabelRead(emptyList(), "")
        val picture = if (region == null) whole else crop(whole, region.withMargin()).also { if (it !== whole) whole.recycle() }
        // Courier QR codes hold links, not dockets, so only the straight barcode kinds are looked for.
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(
                Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_ITF, Barcode.FORMAT_EAN_13,
            ).enableAllPotentialBarcodes().build(),
        )
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val made = mutableListOf<Bitmap>()
        try {
            val passes = mutableListOf<Pass>()
            // A chosen part is small, so it is also tried enlarged; both are tried with more contrast.
            val variants: List<() -> Bitmap> = buildList {
                add { picture }
                if (region != null && max(picture.width, picture.height) < ENLARGE_BELOW) add {
                    val k = min(3f, ENLARGE_BELOW.toFloat() / max(picture.width, picture.height))
                    Bitmap.createScaledBitmap(picture, (picture.width * k).roundToInt(), (picture.height * k).roundToInt(), true).also { made += it }
                }
                add { contrast(picture).also { made += it } }
            }
            var done = false
            for (variant in variants) {
                if (done) break
                // With the whole photo, the other pictures are only worth it when no barcode was decoded.
                if (region == null && passes.any { it.barcodes.isNotEmpty() }) break
                val bitmap = variant()
                // A label photographed sideways or upside down reads badly, so the other ways up are tried too.
                for (rotation in intArrayOf(0, 90, 270, 180)) {
                    passes += scan(bitmap, rotation, scanner, recognizer)
                    val facts = ParcelLabel.facts(combine(passes), emptySet())
                    if (facts.docket.isNotEmpty() && facts.textValue == facts.docket && facts.courier.isNotEmpty()) {
                        done = true
                        break
                    }
                }
            }
            combine(passes)
        } finally {
            scanner.close()
            recognizer.close()
            made.forEach { it.recycle() }
            picture.recycle()
        }
    }

    /** Every pass's reads together. Text from a way up that made far less sense than the best one is noise. */
    private fun combine(passes: List<Pass>): LabelRead {
        val best = passes.maxOfOrNull { it.words } ?: 0
        val sensible = passes.filter { it.words * 2 >= best }.sortedByDescending { it.words }
        return LabelRead(
            passes.flatMap { it.barcodes }.distinct(),
            sensible.map { it.text }.filter { it.isNotBlank() }.distinct().joinToString("\n"),
            sensible.flatMap { it.beside }.distinct(),
        )
    }

    private suspend fun scan(bitmap: Bitmap, rotation: Int, scanner: BarcodeScanner, recognizer: TextRecognizer): Pass {
        val image = InputImage.fromBitmap(bitmap, rotation)
        val codes = scanner.process(image).await().orEmpty()
        val text = recognizer.process(image).await()
        // Barcodes that were seen, decoded or not, mark where the docket is printed.
        val around = codes.mapNotNull { it.boundingBox }.map { box ->
            val grow = min(box.width(), box.height())
            Rect(box.left - grow, box.top - grow, box.right + grow, box.bottom + grow)
        }
        val beside = text?.textBlocks.orEmpty().flatMap { it.lines }
            .filter { line -> line.boundingBox?.let { b -> around.any { it.contains(b.centerX(), b.centerY()) } } == true }
            .map { it.text }
        return Pass(codes.mapNotNull { it.rawValue?.takeIf(String::isNotBlank) }, text?.text.orEmpty(), beside)
    }

    private fun crop(source: Bitmap, r: LabelRegion): Bitmap {
        val left = (r.left * source.width).toInt().coerceIn(0, source.width - 1)
        val top = (r.top * source.height).toInt().coerceIn(0, source.height - 1)
        val width = ((r.right - r.left) * source.width).roundToInt().coerceIn(1, source.width - left)
        val height = ((r.bottom - r.top) * source.height).roundToInt().coerceIn(1, source.height - top)
        return Bitmap.createBitmap(source, left, top, width, height)
    }

    private fun contrast(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val k = 1.6f
        val t = 128f * (1 - k)
        val grey = ColorMatrix().apply { setSaturation(0f) }
        grey.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        Canvas(out).drawBitmap(source, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(grey) })
        return out
    }

    /** The result, or null when the step failed. */
    private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resume(null) }
    }

    private companion object {
        const val MAX_SIDE = 2560
        const val MAX_SIDE_REGION = 6000
        const val ENLARGE_BELOW = 2000
    }
}
