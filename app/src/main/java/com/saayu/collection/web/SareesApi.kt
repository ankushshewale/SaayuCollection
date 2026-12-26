package com.saayu.collection.web

import com.saayu.collection.domain.SharePhotos
import com.saayu.collection.data.ColorDraft
import com.saayu.collection.data.ColorSource
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SareeCard
import com.saayu.collection.data.SareeDraft
import com.saayu.collection.data.SareeFull
import com.saayu.collection.data.SareeService
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.data.SaveResult
import com.saayu.collection.data.WholesalerDao
import com.saayu.collection.data.VideoDraft
import com.saayu.collection.data.VideoStore
import com.saayu.collection.data.WebUploads
import com.saayu.collection.domain.CatalogueFilter
import com.saayu.collection.domain.ColorChoice
import com.saayu.collection.domain.SareeColors
import com.saayu.collection.domain.WhatsAppParser
import org.json.JSONArray
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.domain.LogoChoice
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The saree pages' API: list, detail, save, delete, photos, colors and the WhatsApp message reader. */
class SareesApi(
    private val service: SareeService,
    private val photos: PhotoStore,
    private val wholesalers: WholesalerDao,
    private val uploads: WebUploads?,
    private val videos: VideoStore? = null,
    private val cacheDir: java.io.File? = null,
    private val compose: com.saayu.collection.data.ComposeService,
    private val logo: LogoStamp? = null,
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val path = request.path
        val m = request.method
        return when {
            m == "GET" && path == "/photo" -> photo(request)
            m == "GET" && path == "/video" -> video(request)
            m == "GET" && path == "/video-thumb" -> videoThumb(request)
            m == "POST" && path == "/api/upload/video-part" -> videoPart(request)
            m == "POST" && path == "/api/upload/video-finish" -> videoFinish(request)
            m == "POST" && path == "/api/upload/video-abort" -> videoAbort(request)
            m == "GET" && path == "/api/wholesalers" -> wholesalerList()
            m == "GET" && path == "/api/colors" -> colorNames()
            m == "GET" && path == "/api/sarees" -> list(request)
            m == "POST" && path == "/api/sarees" -> save(0, request)
            m == "POST" && path == "/api/sarees/mark-sold" -> markSold(request)
            m == "POST" && path == "/api/parse" -> parse(request)
            m == "POST" && path == "/api/markup" -> markup(request)
            m == "POST" && path == "/api/upload/photo" -> upload(request)
            m == "POST" && path == "/api/upload/discard" -> discard(request)
            m == "GET" && path == "/api/photo-colors" -> photoColors(request)
            m == "GET" && path == "/api/status-zip" -> statusZip(request)
            path.startsWith("/api/sarees/") -> one(request)
            else -> null
        }
    }

    // ----- one saree: /api/sarees/{id}[/status|/copy] -----
    private suspend fun one(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/sarees/").split('/')
        val id = parts[0].toLongOrNull() ?: return null
        return when {
            parts.size == 1 && request.method == "GET" -> detail(id)
            parts.size == 1 && request.method == "PUT" -> save(id, request)
            parts.size == 1 && request.method == "DELETE" -> if (service.delete(id)) ok() else err(404, "Saree not found")
            parts.size == 2 && parts[1] == "status" && request.method == "POST" -> {
                val status = runCatching { SareeStatus.valueOf(body(request).getString("status")) }.getOrNull() ?: return err(400, "Unknown status")
                if (service.full(id) == null) err(404, "Saree not found") else { service.setStatus(id, status); ok() }
            }
            parts.size == 2 && parts[1] == "copy" && request.method == "POST" -> copy(id, request)
            parts.size == 2 && parts[1] == "posted" && request.method == "POST" -> {
                if (service.full(id) == null) err(404, "Saree not found") else { service.logPosted(setOf(id)); json(JSONObject().put("ok", true).put("posts", postsJson(id))) }
            }
            parts.size == 3 && parts[1] == "posts" && request.method == "DELETE" -> {
                val pid = parts[2].toLongOrNull() ?: return err(400, "Bad entry")
                if (service.removePost(id, pid)) json(JSONObject().put("ok", true).put("posts", postsJson(id))) else err(404, "Entry not found")
            }
            else -> null
        }
    }

    private suspend fun wholesalerList(): HttpResponse {
        val arr = JSONArray()
        wholesalers.getActive().forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("defaultMargin", it.defaultMargin)) }
        return json(JSONObject().put("wholesalers", arr))
    }

    private fun colorNames(): HttpResponse {
        val arr = JSONArray()
        SareeColors.all.forEach { arr.put(JSONObject().put("name", it.name).put("hex", SareeColors.hexString(it.hex))) }
        return json(JSONObject().put("colors", arr))
    }

    private suspend fun list(request: HttpRequest): HttpResponse {
        val w = request.query["w"]?.toLongOrNull() ?: 0L
        val arr = JSONArray()
        service.cards(w).forEach { arr.put(card(it)) }
        return json(JSONObject().put("sarees", arr).put("basicColors", JSONArray(CatalogueFilter.basicColors)).put("allTypes", JSONArray(CatalogueFilter.allTypes)))
    }

    private fun card(c: SareeCard): JSONObject = sareeJson(c.saree)
        .put("cover", c.coverPath ?: JSONObject.NULL)
        .put("photoCount", c.photoCount)
        .put("colors", JSONArray(c.colorNames))
        .put("types", JSONArray(CatalogueFilter.types(c.saree.name)))
        .put("colorKeys", JSONArray(CatalogueFilter.colorKeys(c.colorNames)))

    private suspend fun postsJson(id: Long): JSONArray = JSONArray().also { arr -> service.posts(id).forEach { arr.put(JSONObject().put("id", it.id).put("at", it.postedAt)) } }

    private fun sareeJson(s: com.saayu.collection.data.Saree) = JSONObject()
        .put("id", s.id).put("wholesalerId", s.wholesalerId).put("name", s.name).put("code", s.code)
        .put("wholesalePrice", s.wholesalePrice).put("margin", s.margin).put("price", s.sellingPrice)
        .put("status", s.status.name).put("notes", s.notes).put("createdAt", s.createdAt)

    private suspend fun detail(id: Long): HttpResponse {
        val f = service.full(id) ?: return err(404, "Saree not found")
        return json(fullJson(f))
    }

    private suspend fun fullJson(f: SareeFull): JSONObject {
        val colors = JSONArray()
        f.colors.forEach { colors.put(JSONObject().put("name", it.colorName).put("hex", it.colorHex).put("source", it.source.name).put("photoPath", it.photoPath)) }
        val ph = JSONArray()
        f.photos.forEach { ph.put(it.filePath) }
        return sareeJson(f.saree)
            .put("wholesalerName", f.wholesalerName)
            .put("archived", wholesalers.get(f.saree.wholesalerId)?.isArchived == true)
            .put("photos", ph)
            .put("posts", postsJson(f.saree.id))
            .put("videoCount", f.videos.size)
            .put("inOrders", service.inOrders(f.saree.id))
            .put("videos", JSONArray().also { arr -> f.videos.forEach { arr.put(videoJson(it.filePath, it.thumbPath, it.durationMs, it.sizeBytes).put("onPhone", videos?.isStored(it.filePath) == true)) } })
            .put("colors", colors)
            .put("rev", f.rev)
            .put("message", service.customerMessage(f))
            .put("terms", service.terms())
            .put("caption", service.statusCaption(f))
            .put("details", service.detailsText(f))
    }

    // ----- save -----
    private suspend fun save(id: Long, request: HttpRequest): HttpResponse {
        val b = body(request)
        val colors = b.optJSONArray("colors") ?: JSONArray()
        val paths = b.optJSONArray("photos") ?: JSONArray()
        val draft = SareeDraft(
            id = id,
            wholesalerId = b.optLong("wholesalerId", 0),
            name = b.optString("name", ""),
            code = b.optString("code", ""),
            price = if (b.isNull("price") || !b.has("price")) null else b.optInt("price", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE },
            margin = b.optInt("margin", 0),
            status = runCatching { SareeStatus.valueOf(b.optString("status", "NOT_POSTED")) }.getOrDefault(SareeStatus.NOT_POSTED),
            notes = b.optString("notes", ""),
            photoPaths = (0 until paths.length()).map { paths.getString(it) },
            replaced = b.optJSONObject("replaced")?.let { r -> r.keys().asSequence().associateWith { r.getString(it) } }.orEmpty(),
            colors = (0 until colors.length()).map {
                val c = colors.getJSONObject(it)
                val typed = c.getString("name").trim()
                val known = SareeColors.byName(typed)
                ColorDraft(known?.name ?: typed, c.optString("hex", "").ifEmpty { known?.let { k -> SareeColors.hexString(k.hex) }.orEmpty() }, runCatching { ColorSource.valueOf(c.optString("source", "TYPED")) }.getOrDefault(ColorSource.TYPED), c.optString("photoPath", ""))
            }.filter { it.name.isNotEmpty() },
            videos = b.optJSONArray("videos")?.let { arr ->
                (0 until arr.length()).map {
                    val v = arr.getJSONObject(it)
                    VideoDraft(v.getString("path"), v.optString("thumbPath", ""), v.optLong("durationMs", 0), v.optLong("sizeBytes", 0))
                }
            },
        )
        val rev = if (id == 0L) null else b.optString("rev", "").ifEmpty { return err(400, "Missing version. Reload the page.") }
        return when (val r = service.save(draft, rev)) {
            is SaveResult.Saved -> json(JSONObject().put("id", r.id).put("ok", true))
            is SaveResult.Invalid -> err(400, r.message)
            SaveResult.Conflict -> err(409, "This saree was changed on the phone or another laptop. Reload to see the latest.")
        }
    }

    private suspend fun markSold(request: HttpRequest): HttpResponse {
        val ids = body(request).getJSONArray("ids")
        val n = service.markSold((0 until ids.length()).map { ids.getLong(it) }.toSet())
        return json(JSONObject().put("changed", n))
    }

    private suspend fun copy(id: Long, request: HttpRequest): HttpResponse {
        val b = body(request)
        val (newId, error) = service.copyTo(id, b.optLong("wholesalerId", 0), b.optString("code", ""), b.optInt("price", 0), b.optInt("margin", 0), if (b.has("name")) b.getString("name") else null)
        return if (newId == null) err(400, error ?: "Could not copy") else json(JSONObject().put("id", newId))
    }

    private fun parse(request: HttpRequest): HttpResponse {
        val p = WhatsAppParser.parse(body(request).optString("text", ""))
        return json(
            JSONObject().put("code", p.code ?: JSONObject.NULL).put("name", p.name ?: JSONObject.NULL).put("price", p.price ?: JSONObject.NULL)
                .put("freeShipping", p.freeShipping ?: JSONObject.NULL).put("inStock", p.inStock ?: JSONObject.NULL).put("notes", p.notes),
        )
    }

    /** The WhatsApp style toolbar. The editing rules are the phone's (WhatsAppMarkup), so both behave the same. */
    private fun markup(request: HttpRequest): HttpResponse {
        val b = body(request)
        val text = b.optString("text", "")
        val action = b.optString("action", "")
        if (action == "parse") {
            val parsed = com.saayu.collection.domain.WhatsAppMarkup.parse(text)
            val spans = JSONArray()
            parsed.spans.forEach { spans.put(JSONObject().put("start", it.start).put("end", it.end).put("kind", it.kind.name)) }
            return json(JSONObject().put("text", parsed.text).put("spans", spans))
        }
        val start = b.optInt("start", 0)
        val end = b.optInt("end", start)
        val wm = com.saayu.collection.domain.WhatsAppMarkup
        val edit = when (action) {
            "bold" -> wm.toggleInline(text, start, end, wm.BOLD)
            "italic" -> wm.toggleInline(text, start, end, wm.ITALIC)
            "strike" -> wm.toggleInline(text, start, end, wm.STRIKE)
            "mono" -> wm.toggleInline(text, start, end, wm.MONO)
            "bullet" -> wm.toggleLinePrefix(text, start, end, com.saayu.collection.domain.WhatsAppMarkup.LinePrefix.BULLET)
            "number" -> wm.toggleLinePrefix(text, start, end, com.saayu.collection.domain.WhatsAppMarkup.LinePrefix.NUMBER)
            "quote" -> wm.toggleLinePrefix(text, start, end, com.saayu.collection.domain.WhatsAppMarkup.LinePrefix.QUOTE)
            else -> return err(400, "Unknown action")
        }
        return json(JSONObject().put("text", edit.text).put("selStart", edit.selStart).put("selEnd", edit.selEnd))
    }

    // ----- photos -----
    private suspend fun upload(request: HttpRequest): HttpResponse {
        if (request.body.isEmpty()) return err(400, "No photo received")
        val path = photos.importBytes(request.body) ?: return err(400, "This photo could not be read. Try a JPEG or PNG.")
        uploads?.add(path)
        return json(JSONObject().put("path", path).put("colors", colorsOf(path)))
    }

    private suspend fun colorsOf(path: String): JSONArray {
        val arr = JSONArray()
        photos.colorShares(path).forEachIndexed { i, s ->
            arr.put(
                JSONObject().put("name", s.color.name).put("hex", SareeColors.hexString(s.color.hex)).put("share", s.share.toDouble())
                    .put("chosen", ColorChoice.startsChosen(i, s.share)),
            )
        }
        return arr
    }

    private suspend fun photoColors(request: HttpRequest): HttpResponse {
        val p = request.query["p"].orEmpty()
        if (!photos.isStored(p)) return err(404, "Photo not found")
        return json(JSONObject().put("colors", colorsOf(p)))
    }

    private suspend fun discard(request: HttpRequest): HttpResponse {
        service.discardUpload(body(request).optString("path", ""))
        return ok()
    }

    private suspend fun photo(request: HttpRequest): HttpResponse {
        val p = request.query["p"].orEmpty()
        if (!photos.isStored(p)) return HttpResponse.text(404, "Not found")
        val w = request.query["w"]?.toIntOrNull()?.coerceIn(60, 1600)
        val bytes = (if (w == null) photos.file(p).readBytes() else photos.thumbnail(p, w)) ?: return HttpResponse.text(404, "Not found")
        // The file name is a random id and never changes, so the browser may keep it.
        return HttpResponse(200, "image/jpeg", bytes, mapOf("Cache-Control" to "private, max-age=31536000, immutable"))
    }

    /** A zip with the photos of the chosen sarees plus captions.txt, for posting to WhatsApp Status from the laptop. */
    private suspend fun statusZip(request: HttpRequest): HttpResponse {
        val ids = request.query["ids"].orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.distinct().take(20)
        if (ids.isEmpty()) return err(400, "Choose at least one saree")
        val saved = com.saayu.collection.domain.share.TickMemory.decode(request.query["ticks"])
        // The colors ticked on the laptop, for one saree only. Without them every photo goes, as before.
        val picked = request.query["colors"]?.takeIf { ids.size == 1 }?.let { json ->
            runCatching { JSONArray(json).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }.getOrNull() ?: return err(400, "Bad request")
        }
        // Asked for only when the logo is on; the photos on the phone are never changed.
        val mark = LogoChoice.fromJson(request.query["logo"])
        val out = ByteArrayOutputStream()
        val captions = StringBuilder()
        var files = 0
        ZipOutputStream(out).use { zip ->
            for (id in ids) {
                val f = service.full(id)?.takeIf { wholesalers.get(it.saree.wholesalerId)?.isArchived == false } ?: continue
                val base = (f.saree.code.ifBlank { f.saree.name }).replace(Regex("[^A-Za-z0-9_-]"), "_")
                captions.append(ComposeApi.caption(compose, id, saved, picked)).append("\n\n----------\n\n")
                val paths = f.photos.map { it.filePath }
                val wanted = picked?.let { c -> SharePhotos.choose(paths, f.colors, c).map { it.first }.toSet() }
                paths.forEachIndexed { i, path ->
                    if (files >= 60 || !photos.isStored(path) || wanted?.contains(path) == false) return@forEachIndexed
                    zip.putNextEntry(ZipEntry("$base-${i + 1}.jpg"))
                    val source = photos.file(path)
                    zip.write((if (mark.on) logo?.bytes(source, mark, path) else null) ?: source.readBytes())
                    zip.closeEntry()
                    files++
                }
            }
            zip.putNextEntry(ZipEntry("captions.txt"))
            zip.write(captions.toString().toByteArray())
            zip.closeEntry()
        }
        return HttpResponse(200, "application/zip", out.toByteArray(), mapOf("Content-Disposition" to "attachment; filename=\"status-photos.zip\""))
    }

    // ----- videos: sent in 8 MB parts into a file on the phone, then taken into the saree folder -----
    private fun videoJson(path: String, thumb: String, durationMs: Long, size: Long) =
        JSONObject().put("path", path).put("thumbPath", thumb).put("durationMs", durationMs).put("sizeBytes", size)

    private fun partFile(id: String): java.io.File? {
        if (!UPLOAD_ID.matches(id) || cacheDir == null) return null
        return java.io.File(cacheDir, "web_video_$id.part")
    }

    private fun videoPart(request: HttpRequest): HttpResponse {
        val file = partFile(request.query["id"].orEmpty()) ?: return err(400, "Bad upload")
        val n = request.query["n"]?.toIntOrNull() ?: return err(400, "Missing part")
        if (request.body.isEmpty()) return err(400, "Empty part")
        if (n == 0) {
            // A new upload starts: clear leftovers of any upload that was abandoned over an hour ago.
            cacheDir?.listFiles { f -> f.name.startsWith("web_video_") && System.currentTimeMillis() - f.lastModified() > 3_600_000 }?.forEach { it.delete() }
            file.delete()
        } else if (!file.exists() || file.length() != n.toLong() * PART) return err(409, "The upload got out of order. Add the video again.")
        if (n > 0 && request.body.size.toLong() > PART) return err(400, "Part too large")
        if (file.length() + request.body.size > MAX_VIDEO) return err(400, "This video is too big (over 500 MB)")
        file.appendBytes(request.body)
        return ok()
    }

    private suspend fun videoFinish(request: HttpRequest): HttpResponse {
        val b = body(request)
        val file = partFile(b.optString("id", "")) ?: return err(400, "Bad upload")
        val store = videos ?: return err(400, "Videos are not available")
        if (!file.exists() || file.length() != b.optLong("size", -1)) return err(409, "The video did not arrive completely. Try again.")
        val saved = store.importFile(file, b.optString("ext", "mp4")) ?: run { file.delete(); return err(400, "This video could not be read. Try an MP4 or MOV file.") }
        uploads?.add(saved.path)
        return json(videoJson(saved.path, saved.thumbPath, saved.durationMs, saved.sizeBytes))
    }

    private fun videoAbort(request: HttpRequest): HttpResponse {
        partFile(body(request).optString("id", ""))?.delete()
        return ok()
    }

    /** Plays a saree video. The browser asks for ranges, so it can skip ahead without loading the whole file. */
    private fun video(request: HttpRequest): HttpResponse {
        val store = videos ?: return HttpResponse.text(404, "Not found")
        val p = request.query["p"].orEmpty()
        if (!store.isStored(p)) return HttpResponse.text(404, "Not found")
        val f = store.file(p)
        val total = f.length()
        val type = when (p.substringAfterLast('.')) { "webm" -> "video/webm"; "mov" -> "video/quicktime"; "3gp" -> "video/3gpp"; "mkv" -> "video/x-matroska"; else -> "video/mp4" }
        val m = Regex("bytes=(\\d*)-(\\d*)").matchEntire(request.headers["range"].orEmpty().trim())
        var start = 0L
        var end = minOf(total - 1, CHUNK - 1)
        var status = 200
        if (m != null) {
            val s = m.groupValues[1]; val e = m.groupValues[2]
            if (s.isEmpty()) { start = maxOf(0, total - (e.toLongOrNull() ?: 0)); end = total - 1 }
            else { start = s.toLong(); end = if (e.isEmpty()) minOf(total - 1, start + CHUNK - 1) else minOf(e.toLong(), total - 1) }
            if (start > end || start >= total) return HttpResponse(416, "text/plain", ByteArray(0), mapOf("Content-Range" to "bytes */$total"))
            end = minOf(end, start + CHUNK - 1)
            status = 206
        }
        val bytes = ByteArray((end - start + 1).toInt())
        java.io.RandomAccessFile(f, "r").use { it.seek(start); it.readFully(bytes) }
        val headers = mutableMapOf("Accept-Ranges" to "bytes", "Cache-Control" to "private, max-age=31536000, immutable")
        if (status == 206) headers["Content-Range"] = "bytes $start-$end/$total"
        return HttpResponse(status, type, bytes, headers)
    }

    private fun videoThumb(request: HttpRequest): HttpResponse {
        val store = videos ?: return HttpResponse.text(404, "Not found")
        val p = request.query["p"].orEmpty()
        if (!store.isStoredThumb(p)) return HttpResponse.text(404, "Not found")
        return HttpResponse(200, "image/jpeg", store.file(p).readBytes(), mapOf("Cache-Control" to "private, max-age=31536000, immutable"))
    }

    private companion object {
        val UPLOAD_ID = Regex("[0-9a-fA-F-]{8,40}")
        const val PART = 8L * 1024 * 1024
        const val CHUNK = 4L * 1024 * 1024
        const val MAX_VIDEO = 500L * 1024 * 1024
    }

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())
}
