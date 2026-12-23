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
 * Opens WhatsApp with these files in one share, ready to post. Photos and videos are sent separately. WhatsApp drops any text sent
 * with several files (it then opens its text composer and loses the media), so the caption is copied to the
 * clipboard instead: long-press the caption box and Paste. With several sarees the captions are joined.
 */
fun shareToWhatsAppStatus(context: Context, items: List<Pair<File, String>>) {
    if (items.isEmpty()) {
        Toast.makeText(context, "Add photos or videos to this saree first", Toast.LENGTH_SHORT).show()
        return
    }
    val files = items.map { it.first }
    val caption = items.map { it.second }.distinct().joinToString("\n\n\u2014\u2014\u2014\n\n")
    val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    val allPhotos = files.all { it.extension.lowercase() == "jpg" }
    val allVideos = files.none { it.extension.lowercase() == "jpg" }
    fun intent(pkg: String?) = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = if (allPhotos) "image/jpeg" else if (allVideos) "video/*" else "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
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

/**
 * Shares label cards to WhatsApp. With a number the chat opens directly, otherwise Saayu picks the chat.
 * Text sent with several images makes WhatsApp lose the images, so [text] is copied to the clipboard
 * to paste as the last message. A single card carries the text as its caption as well.
 */
fun shareCardsToWhatsApp(context: Context, cards: List<File>, text: String, number: String = "", copiedToast: String) {
    if (cards.isEmpty()) {
        Toast.makeText(context, "No photos to share", Toast.LENGTH_SHORT).show()
        return
    }
    val uris = ArrayList(cards.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    val wa = com.saayu.collection.domain.OrderRules.whatsappNumber(number)
    fun intent(pkg: String?) = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        if (uris.size == 1) {
            putExtra(Intent.EXTRA_STREAM, uris.first())
            if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
        } else {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        clipData = ClipData.newRawUri("", uris.first()).also { cd -> uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (wa.isNotEmpty() && pkg != null) putExtra("jid", "$wa@s.whatsapp.net")
        pkg?.let { setPackage(it) }
    }
    if (text.isNotBlank()) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Saree message", text))
        Toast.makeText(context, copiedToast, Toast.LENGTH_LONG).show()
    }
    for (pkg in WHATSAPP_PACKAGES) {
        try {
            context.startActivity(intent(pkg))
            return
        } catch (_: ActivityNotFoundException) {
        }
    }
    context.startActivity(Intent.createChooser(intent(null), "Share saree"))
}

fun copyMessage(context: Context, text: String, toast: String = "Message copied") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Customer message", text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}
