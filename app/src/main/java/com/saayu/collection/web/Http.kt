package com.saayu.collection.web

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
import javax.net.ssl.SSLSocket

/** A request as the server read it. Header names are lower case. */
class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
    /** The address the request came from, for example "192.168.1.8". */
    val remote: String = "",
    /** True only when the request arrived over TLS. */
    val secure: Boolean = false,
) {
    fun cookie(name: String): String? = headers["cookie"]?.split(';')
        ?.map { it.trim() }
        ?.firstOrNull { it.startsWith("$name=") }
        ?.substringAfter('=')
}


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
 * A very small HTTPS (HTTP/1.1 over TLS) server for the laptop view; it has no unencrypted mode: one request per connection, a short read timeout,
 * and hard limits on what it reads, so a stuck or hostile client cannot tie it up.
 * [allowRemote] decides by the caller's address (the guard keeps everything outside the home network out),
 * [maxBody] gives the body limit for a request line, so only the photo upload may be large.
 */
class LocalHttpServer(
    private val tls: javax.net.ssl.SSLContext,
    private val allowRemote: (String) -> Boolean,
    private val maxBody: (method: String, path: String) -> Int,
    private val handle: suspend (HttpRequest) -> HttpResponse,
) {
    /** How long a caller has for the handshake, the headers and a small body; a large (signed in) upload; and reading the answer. */
    var requestDeadlineMillis = 15_000L
    var uploadDeadlineMillis = 5L * 60_000
    var answerDeadlineMillis = 5L * 60_000

    /** Open connections and the address each came from, so one address cannot take them all and [stop] can end them. */
    private val clients = java.util.concurrent.ConcurrentHashMap<Socket, String>()
    /** Whether this caller may send a large body (an upload). Asked before the body is read. */
    var mayUpload: (headers: Map<String, String>, remote: String) -> Boolean = { _, _ -> true }

    private var socket: ServerSocket? = null
    private var scope: CoroutineScope? = null

    /** Listens on [port] on every network the phone is on (0 picks a free port). Returns the port. Throws if the port is busy. */
    fun start(port: Int): Int {
        // Plain underneath, TLS laid over each connection at once: closing the plain socket is the one thing that
        // ends a read or write stuck in another thread.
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
                val from = client.inetAddress?.hostAddress.orEmpty()
                if (clients.size >= MAX_OPEN || clients.values.count { it == from } >= MAX_PER_ADDRESS) {
                    // Just closed: saying "busy" would mean a TLS handshake on the thread that accepts everyone.
                    runCatching { client.close() }
                    continue
                }
                clients[client] = from
                launch { try { serve(client) } finally { clients.remove(client) } }
            }
        }
        return server.localPort
    }

    fun stop() {
        socket?.close()
        socket = null
        scope?.cancel()
        scope = null
        clients.keys.forEach { runCatching { it.close() } }
    }

    /** Closes [client] after [millis] unless cancelled: the read timeout alone lets a byte now and then hold it for ever. */
    private fun deadline(client: Socket, millis: Long) = scope?.launch(Dispatchers.Default) {
        delay(millis)
        runCatching { client.close() }
    }

    private suspend fun serve(client: Socket) {
        client.use { raw ->
            var guard = deadline(raw, requestDeadlineMillis)
            var secured: SSLSocket? = null
            try {
                raw.soTimeout = READ_TIMEOUT_MILLIS
                val remote = raw.inetAddress?.hostAddress.orEmpty()
                if (!allowRemote(remote)) return // closed without a handshake
                val it = (tls.socketFactory.createSocket(raw, remote, raw.port, true) as SSLSocket).apply {
                    useClientMode = false
                    enabledProtocols = supportedProtocols.filter { p -> p == "TLSv1.3" || p == "TLSv1.2" }.toTypedArray()
                }
                secured = it
                val request = read(BufferedInputStream(it.getInputStream()), remote) {
                    guard?.cancel()
                    guard = deadline(raw, uploadDeadlineMillis)
                }
                guard?.cancel()
                val response = if (request == null) HttpResponse.text(400, "Bad request") else handle(request)
                guard = deadline(raw, answerDeadlineMillis)
                write(it, response)
            } catch (e: NotSignedInException) {
                runCatching { secured?.let { s -> write(s, HttpResponse.json(401, """{"error":"login"}""")) } }
            } catch (e: TooLargeException) {
                runCatching { secured?.let { s -> write(s, HttpResponse.text(413, "Too large")) } }
            } catch (e: IOException) {
                // The browser went away or timed out; nothing to answer.
            } catch (e: Exception) {
                runCatching { secured?.let { s -> write(s, HttpResponse.text(500, "Something went wrong")) } }
            } finally {
                // The TLS goodbye comes first, still under a deadline, then the plain socket is closed.
                runCatching { secured?.close() }
                guard?.cancel()
            }
        }
    }

    private fun read(input: InputStream, remote: String, largeBody: () -> Unit): HttpRequest? {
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
        if (length > SMALL_BODY) {
            // Said as "sign in" so a page whose session ran out shows its code, not "too large".
            if (!mayUpload(headers, remote)) throw NotSignedInException()
            largeBody()
        }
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
        return HttpRequest(method, path, query, headers, body, remote, secure = true)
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
        401 -> "Unauthorized"
        403 -> "Forbidden"
        429 -> "Too Many Requests"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        409 -> "Conflict"
        503 -> "Service Unavailable"
        413 -> "Payload Too Large"
        else -> "Error"
    }

    private class TooLargeException : IOException("Too large")
    private class NotSignedInException : IOException("Not signed in")

    private companion object {
        const val END = "\r\n\r\n"
        const val BACKLOG = 16
        const val MAX_OPEN = 48
        /** A browser opens about six at once. */
        const val MAX_PER_ADDRESS = 16
        const val READ_TIMEOUT_MILLIS = 15_000
        const val MAX_HEAD = 16 * 1024
        /** What anyone may send, signed in or not: enough for pairing. */
        const val SMALL_BODY = 4 * 1024
    }
}
