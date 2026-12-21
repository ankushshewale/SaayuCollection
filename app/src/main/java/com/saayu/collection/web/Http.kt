package com.saayu.collection.web

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder

/** A request as the server read it. Header names are lower case. */
class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
    /** The address the request came from, for example "192.168.1.8". */
    val remote: String = "",
)

class HttpResponse(
    val status: Int,
    val contentType: String,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    companion object {
        fun text(status: Int, text: String) = HttpResponse(status, "text/plain; charset=utf-8", text.toByteArray())
        fun json(status: Int, json: String) = HttpResponse(status, "application/json; charset=utf-8", json.toByteArray())
    }
}

/**
 * A very small HTTP/1.1 server for the laptop view: one request per connection, a short read timeout,
 * and hard limits on what it reads, so a stuck or hostile client cannot tie it up.
 * [allowRemote] decides by the caller's address (the guard keeps everything outside the home network out),
 * [maxBody] gives the body limit for a request line, so only the photo upload may be large.
 */
class LocalHttpServer(
    private val allowRemote: (String) -> Boolean,
    private val maxBody: (method: String, path: String) -> Int,
    private val handle: suspend (HttpRequest) -> HttpResponse,
) {
    private var socket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private val open = java.util.concurrent.atomic.AtomicInteger()

    /** Listens on [port] on every network the phone is on (0 picks a free port). Returns the port. Throws if the port is busy. */
    fun start(port: Int): Int {
        val server = ServerSocket().apply {
            reuseAddress = true
            bind(InetSocketAddress(port), BACKLOG)
        }
        socket = server
        val work = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
        work.launch {
            while (isActive) {
                val client = try {
                    server.accept()
                } catch (e: SocketException) {
                    break // stopped
                }
                // Too many open connections at once (a stuck browser, a scan): turn the extra ones away quickly.
                if (open.incrementAndGet() > MAX_OPEN) {
                    open.decrementAndGet()
                    runCatching { client.use { write(it, HttpResponse.text(503, "Busy")) } }
                    continue
                }
                launch { try { serve(client) } finally { open.decrementAndGet() } }
            }
        }
        return server.localPort
    }

    fun stop() {
        socket?.close()
        socket = null
        scope?.cancel()
        scope = null
    }

    private suspend fun serve(client: Socket) {
        client.use {
            try {
                it.soTimeout = READ_TIMEOUT_MILLIS
                val remote = it.inetAddress?.hostAddress.orEmpty()
                if (!allowRemote(remote)) {
                    write(it, HttpResponse.text(403, "Not allowed"))
                    return
                }
                val request = read(BufferedInputStream(it.getInputStream()), remote)
                write(it, if (request == null) HttpResponse.text(400, "Bad request") else handle(request))
            } catch (e: TooLargeException) {
                runCatching { write(it, HttpResponse.text(413, "Too large")) }
            } catch (e: IOException) {
                // The browser went away or timed out; nothing to answer.
            } catch (e: Exception) {
                runCatching { write(it, HttpResponse.text(500, "Something went wrong")) }
            }
        }
    }

    private fun read(input: InputStream, remote: String): HttpRequest? {
        val head = readHead(input) ?: return null
        val lines = head.split("\r\n")
        val parts = lines.first().split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
        val headers = lines.drop(1).filter { ':' in it }.associate { line ->
            line.substringBefore(':').trim().lowercase() to line.substringAfter(':').trim()
        }
        val target = parts[1]
        val path = decode(target.substringBefore('?'))
        val method = parts[0].uppercase()
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length < 0) return null
        if (length > maxBody(method, path)) throw TooLargeException()
        val body = ByteArray(length)
        var done = 0
        while (done < length) {
            val n = input.read(body, done, length - done)
            if (n < 0) return null
            done += n
        }
        val query = target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate { pair ->
            decode(pair.substringBefore('=')) to decode(pair.substringAfter('=', ""))
        }
        return HttpRequest(method, path, query, headers, body, remote)
    }

    /** The request line and headers, up to the blank line. */
    private fun readHead(input: InputStream): String? {
        val head = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            if (head.size() > MAX_HEAD) throw TooLargeException()
            matched = if (b == END[matched].code) matched + 1 else if (b == END[0].code) 1 else 0
            if (matched == END.length) return head.toString(Charsets.ISO_8859_1.name()).removeSuffix(END)
        }
    }

    private fun write(client: Socket, response: HttpResponse) {
        val head = buildString {
            append("HTTP/1.1 ${response.status} ${reason(response.status)}\r\n")
            append("Content-Type: ${response.contentType}\r\n")
            append("Content-Length: ${response.body.size}\r\n")
            append("Connection: close\r\n")
            if (response.headers.keys.none { it.equals("Cache-Control", ignoreCase = true) }) append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Cross-Origin-Resource-Policy: same-origin\r\n")
            response.headers.forEach { (name, value) -> append("$name: $value\r\n") }
            append("\r\n")
        }
        val out = client.getOutputStream()
        out.write(head.toByteArray(Charsets.ISO_8859_1))
        out.write(response.body)
        out.flush()
    }

    private fun decode(text: String): String = runCatching { URLDecoder.decode(text, "UTF-8") }.getOrDefault(text)

    private fun reason(status: Int) = when (status) {
        200 -> "OK"
        206 -> "Partial Content"
        416 -> "Range Not Satisfiable"
        400 -> "Bad Request"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        409 -> "Conflict"
        503 -> "Service Unavailable"
        413 -> "Payload Too Large"
        else -> "Error"
    }

    private class TooLargeException : IOException("Too large")

    private companion object {
        const val END = "\r\n\r\n"
        const val BACKLOG = 16
        const val MAX_OPEN = 48
        const val READ_TIMEOUT_MILLIS = 15_000
        const val MAX_HEAD = 16 * 1024
    }
}
