package com.saayu.collection.web

import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.RestoreManager
import com.saayu.collection.data.RestoreState
import com.saayu.collection.domain.share.MessageField
import com.saayu.collection.domain.share.MessageFields
import com.saayu.collection.domain.share.MessageKind
import com.saayu.collection.domain.share.Templates
import com.saayu.collection.data.SettingsService
import com.saayu.collection.domain.CustomerMessage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Settings, the message texts, clean-up, and backup and restore.
 * A backup is built into a file on the phone and downloaded in parts; a restore is uploaded in parts, so a big file never sits in memory.
 * A restore is checked first; the safety backup is made on the phone; only then can it be confirmed here.
 * [onRestored] runs after that: the app must restart to put the new data in place.
 */
class SettingsApi(
    private val service: SettingsService,
    private val backup: BackupManager,
    private val workDir: File,
    private val restore: RestoreManager,
    /** The laptop is waiting for the person to choose a place on the phone. */
    private val askPhone: () -> Unit,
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
            m == "PUT" && p == "/api/settings/template" -> service.saveTemplate(text(request))?.let { err(400, it) } ?: ok()
            m == "GET" && p == "/api/messages" -> messages()
            m == "POST" && p == "/api/messages/preview" -> previewMessage(request)
            m == "PUT" && p == "/api/messages" -> {
                val kind = messageKind(body(request).optString("key"))
                service.saveMessage(kind, body(request).optString("text"))?.let { err(400, it) } ?: ok()
            }
            m == "POST" && p == "/api/messages/reset" -> { service.resetMessage(messageKind(body(request).optString("key"))); ok() }
            m == "POST" && p == "/api/template-preview" -> preview(request)
            m == "POST" && p == "/api/backup/prepare" -> prepare()
            m == "GET" && p == "/api/backup/part" -> part(request)
            m == "DELETE" && p == "/api/backup" -> { backupFile.delete(); ok() }
            m == "POST" && p == "/api/backup/done" -> downloaded(request)
            m == "POST" && p == "/api/restore/part" -> restorePart(request)
            m == "POST" && p == "/api/restore/inspect" -> inspect(request)
            m == "GET" && p == "/api/restore/status" -> status()
            m == "POST" && p == "/api/restore/safety" -> safety(request)
            m == "POST" && p == "/api/restore/confirm" -> confirm(request)
            m == "DELETE" && p == "/api/restore" -> { restoreFile.delete(); nextPart = 0; restore.cancel(); ok() }
            else -> null
        }
    }

    private suspend fun view(): HttpResponse {
        val v = service.view()
        val backups = JSONArray()
        v.backups.forEach {
            backups.put(JSONObject().put("time", it.time).put("name", it.fileName).put("size", it.sizeBytes).put("sarees", it.sarees).put("photos", it.photos)
                .put("wholesalers", it.wholesalers).put("customers", it.customers).put("orders", it.orders).put("payments", it.payments)
                .put("status", it.status()).put("videos", it.videoLine()).put("safety", it.safety))
        }
        return json(JSONObject().put("terms", v.terms).put("template", v.template).put("ownerMobile", v.ownerMobile)
            .put("includeVideos", v.includeVideos).put("lastBackup", v.lastBackup).put("lastLaptopDownload", v.lastLaptopDownload).put("photos", v.photos).put("bytes", v.bytes)
            .put("backups", backups).put("reminderDays", service.reminderDays))
    }

    private fun options(request: HttpRequest): HttpResponse {
        val b = body(request)
        if (b.has("ownerMobile")) service.setOwnerMobile(b.getString("ownerMobile"))
        if (b.has("includeVideos")) service.setIncludeVideos(b.getBoolean("includeVideos"))
        if (b.has("reminderDays")) service.setReminderDays(b.getInt("reminderDays"))
        return ok()
    }

    private fun text(request: HttpRequest): String = body(request).getString("text").also {
        if (it.length > MAX_TEXT) throw ApiError(400, "This text is too long")
    }

    /** The customer message for a made-up saree, so the editor can show what the customer will see. */
    private suspend fun preview(request: HttpRequest): HttpResponse {
        val t = body(request).optString("template", CustomerMessage.DEFAULT_TEMPLATE)
        if (t.length > MAX_TEXT) throw ApiError(400, "This text is too long")
        return json(
            JSONObject().put("preview", CustomerMessage.render(t, "Soft Georgette saree", "AB1234", 950, listOf("Navy Blue"), service.terms(), "Pure georgette\nWith blouse piece"))
                .put("problem", com.saayu.collection.domain.share.Templates.problem(t, CustomerMessage.placeholders) ?: ""),
        )
    }

    /** The laptop says it received every part. It is noted apart: the phone cannot check the laptop's copy. */
    private fun downloaded(request: HttpRequest): HttpResponse {
        val size = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" }).optLong("size", -1)
        if (!backupFile.isFile || size != backupFile.length()) return err(409, "The download was not complete.")
        service.laptopDownloaded(System.currentTimeMillis())
        return ok()
    }

    private suspend fun prepare(): HttpResponse {
        backupFile.delete()
        backup.backupToFile(backupFile)?.let { return err(500, it) }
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

    private fun fields(list: List<MessageField>) = JSONArray().also { out ->
        list.forEach { out.put(JSONObject().put("token", it.token).put("name", it.name).put("example", it.example).put("condition", it.condition)) }
    }

    private fun messageKind(key: String) = MessageKind.of(key) ?: throw ApiError(400, "Bad request")

    private suspend fun messages(): HttpResponse {
        val rows = JSONArray()
        MessageKind.entries.forEach { k ->
            val (text, edited) = service.message(k)
            rows.put(JSONObject().put("key", k.compose.key).put("title", k.title).put("supplier", k.supplier).put("text", text)
                .put("edited", edited).put("default", k.default).put("fields", fields(MessageFields.list(k))).put("notes", JSONArray(Templates.notes(k, text))))
        }
        return json(
            JSONObject().put("messages", rows).put("price", JSONObject().put("fields", fields(MessageFields.price())).put("default", CustomerMessage.DEFAULT_TEMPLATE))
                .put("help", MessageFields.HELP).put("ticks", MessageFields.TICKS),
        )
    }

    private suspend fun previewMessage(request: HttpRequest): HttpResponse {
        val b = body(request)
        val kind = messageKind(b.optString("key"))
        val text = b.optString("text")
        if (text.length > 20_000) throw ApiError(400, "This text is too long")
        return json(JSONObject().put("preview", service.previewMessage(kind, text)).put("problem", Templates.problem(kind, text) ?: "").put("notes", JSONArray(Templates.notes(kind, text))))
    }

    private suspend fun inspect(request: HttpRequest): HttpResponse {
        val size = body(request).optLong("size", -1)
        val f = restoreFile
        if (!f.exists() || f.length() != size) return err(409, "The file did not arrive completely. Try again.")
        val result = restore.inspect(fromLaptop = true) { f.inputStream() }
        f.delete(); nextPart = 0
        if (result is RestoreState.Failed) return err(400, result.message)
        return status()
    }

    private fun safety(request: HttpRequest): HttpResponse {
        val s = restore.state.value as? RestoreState.Preview ?: return err(409, "Choose the backup file again.")
        val confirmed = body(request).optBoolean("missingConfirmed")
        if (s.preview.missingNow.isNotEmpty() && !confirmed) return err(400, "Confirm the missing files first.")
        restore.askPhone(confirmed)
        askPhone()
        return status()
    }

    private suspend fun confirm(request: HttpRequest): HttpResponse {
        val b = body(request)
        if (!b.optBoolean("replace")) return err(400, "Confirm that everything is to be replaced.")
        // Refused unless the phone has made and checked the safety backup.
        if (restore.state.value !is RestoreState.SafetyReady) return err(409, "The safety backup has not been made and checked on the phone.")
        val result = restore.commit(b.optBoolean("settings", true))
        if (result is RestoreState.Failed) return err(400, result.message)
        if (result !is RestoreState.Restarting) return err(409, "The restore could not be started.")
        onRestored()
        return ok()
    }

    private fun status(): HttpResponse {
        val o = JSONObject()
        fun preview(p: com.saayu.collection.data.RestorePreview) {
            fun counts(c: com.saayu.collection.data.Counts) = JSONObject().put("sarees", c.sarees).put("photos", c.photos).put("suppliers", c.suppliers)
                .put("customers", c.customers).put("orders", c.orders).put("payments", c.payments).put("newestOrder", c.newestOrder)
            o.put("preview", JSONObject().put("created", p.created).put("videosInBackup", p.videosInBackup).put("photosInFile", p.photosInFile)
                .put("videosMatched", p.videosMatched).put("videosMissing", p.videosMissing).put("missingAfter", p.missingAfter)
                .put("conflicting", p.conflicting).put("backup", counts(p.backup)).put("phone", counts(p.phone))
                .put("loss", com.saayu.collection.ui.settings.lossText(p) ?: "").put("hasSettings", p.hasSettings)
                .put("missingNow", JSONArray(p.missingNow.map { it.label })))
        }
        when (val s = restore.state.value) {
            is RestoreState.Idle -> o.put("state", "idle")
            is RestoreState.Working -> o.put("state", "working").put("message", s.message)
            is RestoreState.Preview -> { o.put("state", "preview").put("awaitingPhone", s.awaitingPhone).put("error", s.error ?: ""); preview(s.preview) }
            is RestoreState.SafetyReady -> { o.put("state", "safety").put("fileName", s.fileName).put("files", s.files); preview(s.preview) }
            is RestoreState.Restarting -> o.put("state", "restarting")
            is RestoreState.Failed -> o.put("state", "failed").put("message", s.message)
            is RestoreState.Password -> o.put("state", "idle")
        }
        return json(o)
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
