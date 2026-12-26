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
    val TABLES = arrayOf("wholesaler", "saree", "saree_photo", "saree_video", "status_post", "saree_color", "app_text", "customer", "customer_address", "orders", "cart_item", "order_item", "payment", "message_template", "inbox_draft", "inbox_item", "parcel", "parcel_photo", "parcel_order", "shipment_event")
}

/** One group of API routes. Returns null for a request that is not its own. */
fun interface ApiHandler {
    suspend fun handle(request: HttpRequest): HttpResponse?
}

/**
 * What the web server answers: the page files and the API. Every request passes [WebGuard] first.
 *
 * Nothing but the page files (which hold no data) and the two pairing calls is answered without a session, and nothing at
 * all is answered to a request that did not come over TLS.
 */
class WebApp(
    private val assets: AssetSource,
    private val onActivity: () -> Unit = {},
    private val rev: () -> Long = { WebRev.value },
    private val handlers: List<ApiHandler> = emptyList(),
    val auth: WebAuth = WebAuth(),
    /** True while a restore is under way: nothing else may change the data. */
    private val frozen: () -> Boolean = { false },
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
        val path = request.path
        if (!request.secure) return HttpResponse.text(403, "A secure connection is needed")
        val data = path.startsWith("/api/") || path == "/photo" || path == "/video" || path == "/video-thumb"
        if (!data) {
            if (request.method != "GET") return HttpResponse.text(405, "Method not allowed")
            return file(if (path == "/") "index.html" else path.removePrefix("/"))
        }
        if (path == "/api/pair/start" || path == "/api/pair/check") return pair(request)
        val token = request.cookie(WebAuth.COOKIE)
        // The page asks for the version every few seconds by itself; that alone must not keep a session alive.
        // Nor must the reload it does by itself when something changes on the phone.
        val used = path != "/api/version" && request.headers[IDLE_HEADER] != "1"
        if (!auth.allows(token, used)) return HttpResponse.json(401, """{"error":"login"}""")
        if (path == "/api/logout") {
            if (request.method != "POST") return HttpResponse.text(405, "Method not allowed")
            auth.signOut(token)
            return HttpResponse(200, JSON, "{}".toByteArray(), mapOf("Set-Cookie" to cookie("") + "; Max-Age=0"))
        }
        // Using the page counts for the laptop view's idle timer, which starts from the last request.
        if (used) onActivity()
        if (request.method != "GET" && !path.startsWith("/api/restore") && frozen()) {
            return HttpResponse.json(409, """{"error":"A restore is under way. Finish or cancel it first."}""")
        }
        return api(request)
    }

    /** Whether a large body may be read from this caller (see [LocalHttpServer.mayUpload]). */
    fun mayUpload(headers: Map<String, String>, remote: String): Boolean {
        val probe = HttpRequest("POST", "", emptyMap(), headers, ByteArray(0), remote)
        return auth.allows(probe.cookie(WebAuth.COOKIE), use = false)
    }

    private fun cookie(value: String) = "${WebAuth.COOKIE}=$value; HttpOnly; Secure; SameSite=Strict; Path=/"

    /** The page asks for a QR to show, or whether the phone has approved it. Neither has a session yet: this is how it gets one. */
    private fun pair(request: HttpRequest): HttpResponse {
        if (request.method != "POST") return HttpResponse.text(405, "Method not allowed")
        if (request.path == "/api/pair/start") {
            val pairing = auth.startPairing(request.remote, browserName(request.headers["user-agent"].orEmpty()))
                ?: return HttpResponse.json(429, """{"error":"wait"}""")
            val body = org.json.JSONObject().put("id", pairing.id).put("code", pairing.code).put("seconds", pairing.seconds)
            // The half that proves "this is the browser that asked" never appears in the page, the QR or an address.
            val held = "${pairCookie(pairing.id)}=${pairing.poll}; HttpOnly; Secure; SameSite=Strict; Path=/api/pair; Max-Age=${pairing.seconds}"
            return HttpResponse(200, JSON, body.toString().toByteArray(), mapOf("Set-Cookie" to held))
        }
        val id = runCatching { org.json.JSONObject(String(request.body)).optString("id") }.getOrDefault("")
        return when (val result = auth.check(id, request.cookie(pairCookie(id)).orEmpty())) {
            WebAuth.Check.Waiting -> HttpResponse.json(200, """{"state":"waiting"}""")
            WebAuth.Check.Gone -> HttpResponse.json(200, """{"state":"gone"}""")
            is WebAuth.Check.Approved -> {
                onActivity()
                HttpResponse(200, JSON, """{"state":"approved"}""".toByteArray(), mapOf("Set-Cookie" to cookie(result.token)))
            }
        }
    }

    private fun pairCookie(id: String) = "saayu_pair_" + id.filter { it in "0123456789abcdef" }.take(16)

    private fun browserName(agent: String): String {
        val browser = when { "Edg/" in agent -> "Edge"; "Chrome/" in agent -> "Chrome"; "Firefox/" in agent -> "Firefox"; "Safari/" in agent -> "Safari"; else -> "A browser" }
        val system = when { "Mac OS X" in agent -> " on a Mac"; "Windows" in agent -> " on Windows"; "Linux" in agent -> " on Linux"; else -> "" }
        return browser + system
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
        const val IDLE_HEADER = "x-saayu-idle"
        const val MAX_JSON = 1024 * 1024
        const val MAX_UPLOAD = 20 * 1024 * 1024
        private const val JSON = "application/json; charset=utf-8"
        private val SAFE_PATH = Regex("[A-Za-z0-9_./-]+")
    }
}
