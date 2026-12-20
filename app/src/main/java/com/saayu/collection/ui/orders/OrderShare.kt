package com.saayu.collection.ui.orders

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.saayu.collection.domain.OrderRules
import java.io.File

private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

/**
 * Opens WhatsApp with the message filled in. WhatsApp cannot send by itself, so Saayu taps send.
 * With a number the chat opens directly; without one, or with a photo, she picks the chat.
 */
fun openWhatsApp(context: Context, number: String, text: String, photo: File? = null, mimeType: String = "image/jpeg") {
    if (photo != null) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
        fun intent(pkg: String?) = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // WhatsApp opens this chat directly instead of asking which chat to use.
            val wa = OrderRules.whatsappNumber(number)
            if (wa.isNotEmpty() && pkg != null) putExtra("jid", "$wa@s.whatsapp.net")
            pkg?.let { setPackage(it) }
        }
        for (pkg in WHATSAPP_PACKAGES) {
            try {
                context.startActivity(intent(pkg))
                return
            } catch (_: ActivityNotFoundException) {
            }
        }
        context.startActivity(Intent.createChooser(intent(null), "Share"))
        return
    }
    if (OrderRules.whatsappNumber(number).isEmpty()) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share"))
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OrderRules.waLink(number, text))))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "WhatsApp is not installed", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Shares several photos with the message. WhatsApp may show only the pictures when it gets many at once,
 * so the message is also copied: if the caption is missing, paste it into the chat.
 */
fun openWhatsAppWithPhotos(context: Context, number: String, text: String, photos: List<File>) {
    if (photos.size <= 1) {
        openWhatsApp(context, number, text, photos.firstOrNull())
        return
    }
    val uris = ArrayList(photos.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    fun intent(pkg: String?) = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val wa = OrderRules.whatsappNumber(number)
        if (wa.isNotEmpty() && pkg != null) putExtra("jid", "$wa@s.whatsapp.net")
        pkg?.let { setPackage(it) }
    }
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText("Order message", text))
    Toast.makeText(context, "Message copied. Paste it in the chat if it does not appear.", Toast.LENGTH_LONG).show()
    for (pkg in WHATSAPP_PACKAGES) {
        try {
            context.startActivity(intent(pkg))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    context.startActivity(Intent.createChooser(intent(null), "Share"))
}
