package com.saayu.collection.data

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.ParcelLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Reads a label with ML Kit's barcode scanner and Latin text recognizer. Both models are inside the app, so
 * nothing is downloaded and the photo never leaves the phone.
 */
class MlKitLabelReader(private val store: ParcelStore) : LabelReader {
    override suspend fun read(file: File): LabelRead = withContext(Dispatchers.Default) {
        val bitmap = store.bitmap("${ParcelStore.DIR}/${file.name}", MAX_SIDE) ?: return@withContext LabelRead(emptyList(), "")
        // Courier QR codes hold links, not dockets, so only the straight barcode kinds are looked for.
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(
                Barcode.FORMAT_CODE_128, Barcode.FORMAT_CODE_39, Barcode.FORMAT_CODE_93, Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_ITF, Barcode.FORMAT_EAN_13,
            ).build(),
        )
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            var best = LabelRead(emptyList(), "")
            var bestScore = -1
            // A label photographed sideways or upside down reads badly, so the other ways up are tried too.
            for (rotation in intArrayOf(0, 90, 270, 180)) {
                val read = scan(bitmap, rotation, scanner, recognizer)
                val facts = ParcelLabel.facts(read, emptySet())
                val score = (if (facts.barcodeValue.isNotEmpty()) 1000 else 0) + (if (facts.textValue.isNotEmpty()) 500 else 0) +
                    (if (facts.courier.isNotEmpty()) 200 else 0) + Regex("[A-Za-z]{4,}|\\d{6,}").findAll(read.text).count()
                if (score > bestScore) {
                    best = LabelRead((read.barcodes + best.barcodes).distinct(), read.text)
                    bestScore = score
                }
                if (facts.textValue.isNotEmpty() && facts.courier.isNotEmpty()) break
            }
            best
        } finally {
            scanner.close()
            recognizer.close()
            bitmap.recycle()
        }
    }

    private suspend fun scan(
        bitmap: Bitmap, rotation: Int,
        scanner: com.google.mlkit.vision.barcode.BarcodeScanner, recognizer: com.google.mlkit.vision.text.TextRecognizer,
    ): LabelRead {
        val image = InputImage.fromBitmap(bitmap, rotation)
        val codes = scanner.process(image).await().orEmpty().mapNotNull { it.rawValue }
        val text = recognizer.process(image).await()?.text.orEmpty()
        return LabelRead(codes, text)
    }

    /** The result, or null when the step failed. */
    private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resume(null) }
    }

    private companion object {
        const val MAX_SIDE = 2560
    }
}
