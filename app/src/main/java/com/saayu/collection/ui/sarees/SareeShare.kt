package com.saayu.collection.ui.sarees

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * Opens WhatsApp with the saree photos ready to post. WhatsApp cannot be told to post to Status
 * by itself, so Saayu picks "My status" on the screen that opens. The caption has the saree name,
 * code and colors, never the price. WhatsApp often drops text sent with several photos, so the
 * caption is also copied to the clipboard to paste into the caption box.
 */
fun shareToWhatsAppStatus(context: Context, photos: List<File>, caption: String) {
    if (photos.isEmpty()) {
        Toast.makeText(context, "Add photos or videos to this saree first", Toast.LENGTH_SHORT).show()
        return
    }
    val uris = ArrayList(photos.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    fun intent(pkg: String?) = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        val allVideo = photos.all { it.extension.lowercase() != "jpg" }
        type = if (photos.all { it.extension.lowercase() == "jpg" }) "image/jpeg" else if (allVideo) "video/*" else "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        putExtra(Intent.EXTRA_TEXT, caption)
        clipData = ClipData.newRawUri("", uris.first()).also { cd -> uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        pkg?.let { setPackage(it) }
    }
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Saree details", caption))
    Toast.makeText(context, "Details copied. Paste them as the caption", Toast.LENGTH_LONG).show()
    for (pkg in WHATSAPP_PACKAGES) {
        try {
            context.startActivity(intent(pkg))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    context.startActivity(Intent.createChooser(intent(null), "Share saree"))
}

fun copyMessage(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Customer message", text))
    Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
}
