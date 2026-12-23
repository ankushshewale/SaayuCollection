package com.saayu.collection.ui.settings

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Opens the QR scanner, the only place that knows which one is used. This is Google Play services' code scanner,
 * as Money SpendOptic uses: it needs no camera permission.
 */
fun scanQr(context: Context, onRead: (String) -> Unit, onFailed: () -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { onRead(it.rawValue.orEmpty()) }
        .addOnFailureListener { onFailed() }
}
