package com.saayu.collection.web

import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.SettingsService
import com.saayu.collection.domain.CustomerMessage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Settings, the message texts, clean-up, and backup and restore.
 * A backup is built into a file on the phone and downloaded in parts; a restore is uploaded in parts, so a big file never sits in memory.
 * [onRestored] runs after a successful restore: the app must restart to open the new data.
 */
class SettingsApi(
    private val service: SettingsService,
    private val backup: BackupManager,
    private val workDir: File,
    private val onRestored: () -> Unit,
) : ApiHandler {
    private val backupFile get() = File(workDir, "web_backup.zip")
    private val restoreFile get() = File(workDir, "web_restore.zip")
    private var nextPart = 0

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val p = request.path
        val m = request.method
        return when {
            m == "GET" && p == "/api/settings" -> view()
            m == "PUT" && p == "/api/settings" -> options(request)
            m == "PUT" && p == "/api/settings/terms" -> { service.saveTerms(text(request)); ok() }
            m == "PUT" && p == "/api/settings/template" -> { service.saveTemplate(text(request)); ok() }
            m == "POST" && p == "/api/settings/clean" -> json(JSONObject().put("cleaned", service.cleanNow()))
            m == "POST" && p == "/api/template-preview" -> preview(request)
            m == "POST" && p == "/api/backup/prepare" -> prepare()
            m == "GET" && p == "/api/backup/part" -> part(request)
            m == "DELETE" && p == "/api/backup" -> { backupFile.delete(); ok() }
            m == "POST" && p == "/api/restore/part" -> restorePart(request)
            m == "POST" && p == "/api/restore/finish" -> restoreFinish(request)
            m == "DELETE" && p == "/api/restore" -> { restoreFile.delete(); nextPart = 0; ok() }
            else -> null
        }
    }

    private suspend fun view(): HttpResponse {
        val v = service.view()
        val backups = JSONArray()
        v.backups.forEach { backups.put(JSONObject().put("time", it.time).put("name", it.fileName).put("size", it.sizeBytes).put("sarees", it.sarees).put("photos", it.photos).put("wholesalers", it.wholesalers).put("customers", it.customers).put("orders", it.orders).put("payments", it.payments)) }
        return json(JSONObject().put("terms", v.terms).put("template", v.template).put("ownerMobile", v.ownerMobile).put("autoClean", v.autoClean)
            .put("includeVideos", v.includeVideos).put("lastBackup", v.lastBackup).put("photos", v.photos).put("bytes", v.bytes)
            .put("cleanableSarees", v.cleanableSarees).put("backups", backups))
    }

    private fun options(request: HttpRequest): HttpResponse {
        val b = body(request)
        if (b.has("ownerMobile")) service.setOwnerMobile(b.getString("ownerMobile"))
        if (b.has("autoClean")) service.setAutoClean(b.getBoolean("autoClean"))
        if (b.has("includeVideos")) service.setIncludeVideos(b.getBoolean("includeVideos"))
        return ok()
    }

    private fun text(request: HttpRequest): String = body(request).getString("text").also {
        if (it.length > MAX_TEXT) throw ApiError(400, "This text is too long")
    }

    /** The customer message for a made-up saree, so the editor can show what the customer will see. */
    private fun preview(request: HttpRequest): HttpResponse {
        val t = body(request).optString("template", CustomerMessage.DEFAULT_TEMPLATE)
        return json(JSONObject().put("preview", CustomerMessage.render(t, "Soft Georgette saree", "AB1234", 950, listOf("Navy Blue"), "", "Pure georgette\nWith blouse piece")))
    }

    private suspend fun prepare(): HttpResponse {
        backupFile.delete()
        backup.backupToFile(backupFile)?.let { return err(500, it) }
        service.backedUp(System.currentTimeMillis())
        val size = backupFile.length()
        val parts = ((size + PART - 1) / PART).toInt().coerceAtLeast(1)
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.US).format(java.util.Date())
        return json(JSONObject().put("size", size).put("parts", parts).put("partSize", PART).put("name", "saayu-backup-$stamp.zip"))
    }

    private fun part(request: HttpRequest): HttpResponse {
        val n = request.query["n"]?.toIntOrNull() ?: return err(400, "Missing part")
        val f = backupFile
        if (!f.exists() || n < 0 || n.toLong() * PART >= maxOf(f.length(), 1)) return err(404, "No such part")
        val len = minOf(PART.toLong(), f.length() - n.toLong() * PART).toInt()
        val bytes = ByteArray(len)
        java.io.RandomAccessFile(f, "r").use { it.seek(n.toLong() * PART); it.readFully(bytes) }
        return HttpResponse(200, "application/octet-stream", bytes)
    }

    private fun restorePart(request: HttpRequest): HttpResponse {
        val n = request.query["n"]?.toIntOrNull() ?: return err(400, "Missing part")
        if (n == 0) { restoreFile.delete(); nextPart = 0 }
        if (n != nextPart) return err(409, "The upload got out of order. Start again.")
        if (request.body.isEmpty()) return err(400, "Empty part")
        restoreFile.appendBytes(request.body)
        nextPart++
        return ok()
    }

    private suspend fun restoreFinish(request: HttpRequest): HttpResponse {
        val size = body(request).optLong("size", -1)
        val f = restoreFile
        if (!f.exists() || f.length() != size) return err(409, "The file did not arrive completely. Try again.")
        val error = backup.restoreFile(f)
        f.delete(); nextPart = 0
        if (error != null) return err(400, error)
        onRestored()
        return ok()
    }

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())

    companion object {
        const val PART = 8 * 1024 * 1024
        const val MAX_PART = PART + 1024
        private const val MAX_TEXT = 20_000
    }
}
