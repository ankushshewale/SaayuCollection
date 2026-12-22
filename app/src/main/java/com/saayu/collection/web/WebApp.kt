package com.saayu.collection.web

import java.util.concurrent.atomic.AtomicLong

/** Where the page files come from (the app's assets; a map in tests). */
fun interface AssetSource {
    fun read(path: String): ByteArray?
}

/** A refusal with a message for the person, thrown inside an [ApiHandler]. */
class ApiError(val status: Int, message: String) : Exception(message)

/** Counts changes to the data, so the open page knows when to reload what it shows. */
object WebRev {
    private val counter = AtomicLong(1)
    val value: Long get() = counter.get()
    fun bump() { counter.incrementAndGet() }

    /** Set when the app starts. The counter restarts at 1 then, so the page also compares this to notice a restart. */
    val boot: Long = System.currentTimeMillis()

    /** Every table the pages show; a change to any of them bumps the counter. */
    val TABLES = arrayOf("wholesaler", "saree", "saree_photo", "saree_video", "status_post", "saree_color", "app_text", "customer", "customer_address", "orders", "cart_item", "order_item", "payment", "message_template", "inbox_draft", "inbox_item")
}

/** One group of API routes. Returns null for a request that is not its own. */
fun interface ApiHandler {
    suspend fun handle(request: HttpRequest): HttpResponse?
}

/** What the web server answers: the page files and the API. Every request passes [WebGuard] first. */
class WebApp(
    private val assets: AssetSource,
    private val onActivity: () -> Unit = {},
    private val rev: () -> Long = { WebRev.value },
    private val handlers: List<ApiHandler> = emptyList(),
) {
    /** The body size a request may have; only the photo upload is large. */
    fun maxBody(method: String, path: String): Int =
        if (method == "POST" && path == "/api/upload/video-part") 8 * 1024 * 1024 + 1024
        else if (method == "POST" && path.startsWith("/api/upload/")) MAX_UPLOAD
        else if (method == "POST" && path == "/api/restore/part") SettingsApi.MAX_PART
        else MAX_JSON

    suspend fun handle(request: HttpRequest): HttpResponse {
        WebGuard.check(request)?.let { return it }
        if (request.method != "GET" && request.method != "POST" && request.method != "PUT" && request.method != "DELETE") {
            return HttpResponse.text(405, "Method not allowed")
        }
        // Keeping the page open and refreshing it counts as use; the idle timer starts from the last request.
        onActivity()
        val path = request.path
        if (path.startsWith("/api/") || path == "/photo" || path == "/video" || path == "/video-thumb") return api(request)
        if (request.method != "GET") return HttpResponse.text(405, "Method not allowed")
        return file(if (path == "/") "index.html" else path.removePrefix("/"))
    }

    private suspend fun api(request: HttpRequest): HttpResponse {
        if (request.method == "GET" && request.path == "/api/ping") return HttpResponse.json(200, """{"app":"saayu","ok":true}""")
        if (request.method == "GET" && request.path == "/api/version") return HttpResponse.json(200, """{"rev":${rev()},"boot":${WebRev.boot}}""")
        for (h in handlers) {
            try {
                h.handle(request)?.let { return it }
            } catch (e: ApiError) {
                return HttpResponse.json(e.status, org.json.JSONObject().put("error", e.message).toString())
            } catch (e: org.json.JSONException) {
                return HttpResponse.json(400, """{"error":"Bad request"}""")
            }
        }
        return HttpResponse.json(404, """{"error":"Not found"}""")
    }

    private fun file(name: String): HttpResponse {
        if (!SAFE_PATH.matches(name) || ".." in name) return HttpResponse.text(404, "Not found")
        val bytes = assets.read(name) ?: return HttpResponse.text(404, "Not found")
        val type = contentType(name)
        // The page files are small and change with app updates: always ask the phone, never use an old copy.
        return HttpResponse(200, type, bytes, mapOf("Cache-Control" to if (name.endsWith(".woff2")) "max-age=86400" else "no-cache"))
    }

    private fun contentType(name: String) = when (name.substringAfterLast('.', "")) {
        "html" -> "text/html; charset=utf-8"
        "js" -> "text/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "woff2" -> "font/woff2"
        else -> "application/octet-stream"
    }

    companion object {
        const val MAX_JSON = 1024 * 1024
        const val MAX_UPLOAD = 20 * 1024 * 1024
        private val SAFE_PATH = Regex("[A-Za-z0-9_./-]+")
    }
}
