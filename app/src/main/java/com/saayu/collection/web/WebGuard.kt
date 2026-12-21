package com.saayu.collection.web

import java.net.InetAddress

/**
 * Keeps other websites and other networks away from the laptop view, without any login.
 *
 * - Only the home network may connect (private, link-local or loopback addresses).
 * - The page must be opened by the phone's address, never by a name: another website cannot point its own
 *   name at the phone's address and read from it (DNS rebinding).
 * - A request that carries an Origin must come from the page itself (same host).
 * - Anything that changes data must carry our own header. A browser lets other websites send a plain form
 *   but not a custom header without asking the phone first, and the phone never says yes (OPTIONS is refused).
 */
object WebGuard {
    const val ACTION_HEADER = "x-saayu-web"

    /** True for addresses on the home network or this phone itself. Names and public addresses are refused. */
    fun isHomeAddress(address: String): Boolean {
        val bytes = ipv4(address) ?: return address == "::1" || address == "0:0:0:0:0:0:0:1"
        val a = InetAddress.getByAddress(bytes)
        return a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress
    }

    /** Returns an answer to refuse the request with, or null if it may go on. */
    fun check(request: HttpRequest): HttpResponse? {
        val host = request.headers["host"] ?: return deny("Open this page by the phone's address")
        val hostName = host.substringBeforeLast(':', host).removePrefix("[").removeSuffix("]")
        if (hostName != "localhost" && !isHomeAddress(hostName)) return deny("Open this page by the phone's address, not a name")
        val origin = request.headers["origin"]
        if (origin != null && origin != "null" && origin.substringAfter("://", "") != host) return deny("Not from this page")
        if (origin == "null") return deny("Not from this page")
        val site = request.headers["sec-fetch-site"]
        if (site != null && site != "same-origin" && site != "none") return deny("Not from this page")
        if (request.method == "OPTIONS") return HttpResponse.text(405, "No")
        if (request.method != "GET") {
            if (request.headers[ACTION_HEADER] != "1") return deny("Missing header")
        }
        return null
    }

    private fun deny(message: String) = HttpResponse.text(403, message)

    private fun ipv4(text: String): ByteArray? {
        val p = text.split('.')
        if (p.size != 4) return null
        val out = ByteArray(4)
        for (i in 0..3) {
            if (p[i].isEmpty() || p[i].length > 3 || !p[i].all { it in '0'..'9' }) return null
            val v = p[i].toInt()
            if (v > 255) return null
            out[i] = v.toByte()
        }
        return out
    }
}
