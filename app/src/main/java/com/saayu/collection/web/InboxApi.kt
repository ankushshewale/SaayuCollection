package com.saayu.collection.web

import com.saayu.collection.data.SareeDao
import com.saayu.collection.data.AddedPhotos
import com.saayu.collection.data.InboxDao
import com.saayu.collection.data.InboxDraft
import com.saayu.collection.data.InboxFields
import com.saayu.collection.data.InboxItem
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxResult
import com.saayu.collection.data.InboxService
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.SareePhotoDao
import org.json.JSONArray
import org.json.JSONObject

/**
 * The laptop's side of the Saree Inbox: list, review and add to the catalogue. The supplier's messages are
 * handed over as they came; they are only ever shown, never acted on. Saving here is a review, so a Ready
 * draft stays Ready. Shares that have not been sorted on the phone are not shown.
 */
class InboxApi(
    private val service: InboxService,
    private val dao: InboxDao,
    private val sareePhotos: SareePhotoDao,
    private val sarees: SareeDao,
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val path = request.path
        if (path == "/api/inbox" && request.method == "GET") return list()
        if (!path.startsWith("/api/inbox/")) return null
        val parts = path.removePrefix("/api/inbox/").split('/')
        val id = parts[0].toLongOrNull() ?: return null
        dao.draft(id)?.takeIf { it.state != InboxState.UNSORTED } ?: throw ApiError(404, "Draft not found")
        return when {
            parts.size == 1 && request.method == "GET" -> detail(id)
            parts.size == 1 && request.method == "PUT" -> save(id, body(request))
            parts.size == 2 && parts[1] == "convert" && request.method == "POST" -> convert(id, body(request))
            parts.size == 3 && parts[1] == "items" && request.method == "DELETE" -> {
                val item = parts[2].toLongOrNull() ?: throw ApiError(400, "Bad entry")
                val rev = request.query["rev"]?.toIntOrNull() ?: throw missingRev()
                answer(service.removeItem(id, item, rev, review = true)) { detail(id) }
            }
            else -> null
        }
    }

    private suspend fun list(): HttpResponse {
        val items = dao.allItems().groupBy { it.draftId }
        val drafts = JSONArray()
        dao.drafts().filter { it.state != InboxState.UNSORTED }.forEach { d ->
            val mine = items[d.id].orEmpty()
            val photos = mine.filter { it.type == InboxItemType.PHOTO }
            val added = if (d.state == InboxState.ADDED) AddedPhotos.of(d.sareeId, d.sareeId?.let { sareePhotos.get(it) }.orEmpty()) else null
            val cover = if (added != null) added.cover else photos.firstOrNull { it.filePath.isNotEmpty() }?.filePath
            drafts.put(
                summary(d)
                    .put("title", title(d, mine))
                    .put("photoCount", added?.count ?: photos.size)
                    .put("videoCount", if (added != null) d.sareeId?.let { service.sareeVideos(it).size } ?: 0 else mine.count { it.type == InboxItemType.VIDEO })
                    .put(
                        "videoThumb",
                        (if (added != null) d.sareeId?.let { id -> service.sareeVideos(id).map { it.thumbPath } }.orEmpty() else mine.filter { it.type == InboxItemType.VIDEO }.map { it.thumbPath })
                            .firstOrNull { it.isNotEmpty() } ?: JSONObject.NULL,
                    )
                    .put("cover", cover ?: JSONObject.NULL)
                    .put("sareeDeleted", added?.sareeDeleted == true)
                    // The date the page files it under; no date once an added saree is gone.
                    .put("at", (if (d.state == InboxState.ADDED) d.sareeId?.let { sarees.get(it)?.createdAt } else d.createdAt) ?: JSONObject.NULL),
            )
        }
        return json(JSONObject().put("drafts", drafts))
    }

    private fun title(d: InboxDraft, items: List<InboxItem>) = d.name.ifBlank {
        items.firstOrNull { it.type == InboxItemType.TEXT }?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(50) ?: "Draft ${d.id}"
    }

    private fun summary(d: InboxDraft) = JSONObject()
        .put("id", d.id).put("state", d.state.name).put("rev", d.rev).put("updatedAt", d.updatedAt)

    private suspend fun detail(id: Long): HttpResponse {
        val d = dao.draft(id) ?: throw ApiError(404, "Draft not found")
        val items = dao.items(id)
        val warnings = service.warnings(id)
        val messages = JSONArray()
        items.filter { it.type == InboxItemType.TEXT }.forEach { messages.put(JSONObject().put("id", it.id).put("text", it.text)) }
        val photos = JSONArray()
        items.filter { it.type == InboxItemType.PHOTO && it.filePath.isNotEmpty() }.forEach {
            photos.put(
                JSONObject().put("id", it.id).put("path", it.filePath).put("label", it.label)
                    .put("alsoIn", JSONArray(warnings.samePhotoElsewhere[it.id].orEmpty())),
            )
        }
        val videos = JSONArray()
        items.filter { it.type == InboxItemType.VIDEO && it.filePath.isNotEmpty() }.forEach {
            videos.put(JSONObject().put("id", it.id).put("path", it.filePath).put("thumbPath", it.thumbPath).put("durationMs", it.durationMs).put("sizeBytes", it.sizeBytes))
        }
        return json(
            summary(d)
                .put("videos", videos)
                .put("title", title(d, items))
                .put("wholesalerId", d.wholesalerId).put("name", d.name).put("code", d.code).put("notes", d.notes)
                .put("price", d.wholesalePrice ?: JSONObject.NULL).put("margin", d.margin ?: JSONObject.NULL)
                .put("missingCount", d.missingCount).put("sareeId", d.sareeId ?: JSONObject.NULL)
                .put("messages", messages).put("photos", photos)
                .put("sameName", warnings.sameName).put("sameCode", warnings.sameCode),
        )
    }

    private suspend fun save(id: Long, b: JSONObject): HttpResponse {
        val labels = b.optJSONObject("labels")
        val fields = InboxFields(
            wholesalerId = b.optLong("wholesalerId", 0),
            name = b.optString("name", ""),
            code = b.optString("code", ""),
            notes = b.optString("notes", ""),
            wholesalePrice = amount(b, "price"),
            margin = amount(b, "margin"),
            labels = labels?.keys()?.asSequence()?.mapNotNull { k -> k.toLongOrNull()?.let { it to labels.getString(k) } }?.toMap().orEmpty(),
        )
        return answer(service.saveFields(id, fields, rev(b), review = true)) { detail(id) }
    }

    private suspend fun convert(id: Long, b: JSONObject): HttpResponse =
        answer(service.convert(id, rev(b))) { json(JSONObject().put("sareeId", it)) }

    /** Empty means "not entered". Anything that is not a whole number is refused, never read as zero. */
    private fun amount(b: JSONObject, key: String): Int? {
        if (!b.has(key) || b.isNull(key)) return null
        val v = b.get(key)
        if (v !is Int && v !is Long) throw ApiError(400, "Enter whole rupees")
        val n = (v as Number).toLong()
        if (n !in 0..9_999_999) throw ApiError(400, if (key == "margin") "The selling price cannot be below the wholesale price" else "Check the price")
        return n.toInt()
    }

    private fun rev(b: JSONObject): Int = b.optInt("rev", -1).takeIf { it >= 0 } ?: throw missingRev()
    private fun missingRev() = ApiError(400, "Missing version. Reload the page.")

    private suspend fun answer(r: InboxResult, ok: suspend (Long) -> HttpResponse): HttpResponse = when (r) {
        is InboxResult.Ok -> ok(r.id)
        is InboxResult.Invalid -> throw ApiError(400, r.message)
        InboxResult.Conflict -> throw ApiError(409, "This draft was changed on the phone or another laptop. Reload to see the latest.")
        InboxResult.Gone -> throw ApiError(404, "Draft not found")
    }

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
}
