package com.saayu.collection.web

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
import com.saayu.collection.data.WebUploads
import com.saayu.collection.domain.ColorChoice
import com.saayu.collection.domain.SareeColors
import com.saayu.collection.domain.WhatsAppParser
import org.json.JSONArray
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
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val path = request.path
        val m = request.method
        return when {
            m == "GET" && path == "/photo" -> photo(request)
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
        return json(JSONObject().put("sarees", arr))
    }

    private fun card(c: SareeCard): JSONObject = sareeJson(c.saree)
        .put("cover", c.coverPath ?: JSONObject.NULL)
        .put("photoCount", c.photoCount)
        .put("colors", JSONArray(c.colorNames))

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
            .put("photos", ph)
            .put("videoCount", f.videos.size)
            .put("colors", colors)
            .put("rev", f.rev)
            .put("message", service.customerMessage(f))
            .put("terms", service.terms())
            .put("caption", service.statusCaption(f))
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
            colors = (0 until colors.length()).map {
                val c = colors.getJSONObject(it)
                val typed = c.getString("name").trim()
                val known = SareeColors.byName(typed)
                ColorDraft(known?.name ?: typed, c.optString("hex", "").ifEmpty { known?.let { k -> SareeColors.hexString(k.hex) }.orEmpty() }, runCatching { ColorSource.valueOf(c.optString("source", "TYPED")) }.getOrDefault(ColorSource.TYPED), c.optString("photoPath", ""))
            }.filter { it.name.isNotEmpty() },
            videos = null,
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
        val (newId, error) = service.copyTo(id, b.optLong("wholesalerId", 0), b.optString("code", ""), b.optInt("price", 0), b.optInt("margin", 0))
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
        val out = ByteArrayOutputStream()
        val captions = StringBuilder()
        var files = 0
        ZipOutputStream(out).use { zip ->
            for (id in ids) {
                val f = service.full(id) ?: continue
                val base = (f.saree.code.ifBlank { f.saree.name }).replace(Regex("[^A-Za-z0-9_-]"), "_")
                captions.append(service.statusCaption(f)).append("\n\n----------\n\n")
                f.photos.forEachIndexed { i, p ->
                    if (files >= 60 || !photos.isStored(p.filePath)) return@forEachIndexed
                    zip.putNextEntry(ZipEntry("$base-${i + 1}.jpg"))
                    zip.write(photos.file(p.filePath).readBytes())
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

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())
}
