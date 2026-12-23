package com.saayu.collection.web

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Who may use the laptop view. There is nothing to type and no password: the page asks for a pairing and shows it
 * as a QR code, the phone scans it and the owner approves, and only the browser that asked (it alone holds
 * [Pairing.poll]) is then given a session. A pairing works once and for two minutes. Everything is kept in memory,
 * so turning the laptop view off (or restarting the app) signs every browser out.
 *
 * [now] is a clock that only moves forward (for expiry); [wallClock] is only for showing times on the phone.
 */
class WebAuth(
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) {
    /** A signed-in browser, as the phone lists it. [id] is not the secret the browser holds. */
    data class Session(val id: Int, val name: String, val since: Long)

    /** What the asking browser gets: [code] goes into the QR; [poll] stays with that browser. */
    class Pairing(val id: String, val code: String, val poll: String, val seconds: Int)

    sealed interface Check {
        data object Waiting : Check
        /** Expired, refused on the phone, already used, or not this browser's pairing. */
        data object Gone : Check
        data class Approved(val token: String) : Check
    }

    private class Waiting(val id: String, val nonce: String, val poll: String, val remote: String, val name: String, val expires: Long, var approved: Boolean = false)
    private class Live(val session: Session, val token: String, val started: Long, var used: Long)

    private val waiting = LinkedHashMap<String, Waiting>()
    private val asked = HashMap<String, ArrayDeque<Long>>()
    private val live = ArrayList<Live>()
    private var nextId = 1

    /** A new pairing for the browser called [name] at [remote]; null when that address asks too often. */
    @Synchronized fun startPairing(remote: String, name: String): Pairing? {
        dropExpired()
        val time = now()
        if (asked.size > MAX_TRACKED) asked.clear()
        val recent = asked.getOrPut(remote) { ArrayDeque() }
        while (recent.isNotEmpty() && time - recent.first() >= 60_000) recent.removeFirst()
        if (recent.size >= STARTS_PER_MINUTE) return null
        recent.addLast(time)
        // An address that keeps asking pushes out its own codes first, not another laptop's.
        val own = waiting.values.filter { it.remote == remote }
        if (own.size >= MAX_WAITING_PER_ADDRESS) waiting.remove(own.first().id)
        while (waiting.size >= MAX_WAITING) waiting.remove(waiting.keys.first())
        val entry = Waiting(hex(8), hex(16), hex(16), remote, name, time + PAIR_MILLIS)
        waiting[entry.id] = entry
        return Pairing(entry.id, "$PREFIX${entry.id}:${entry.nonce}", entry.poll, (PAIR_MILLIS / 1000).toInt())
    }

    /** The name of the browser behind a scanned [code]; null when the code is not ours, used up or too old. */
    @Synchronized fun nameBehind(code: String): String? = find(code)?.name

    /** The phone's Approve. True once, for a code that is waiting. */
    @Synchronized fun approve(code: String): Boolean {
        val entry = find(code) ?: return false
        entry.approved = true
        return true
    }

    /** The phone's Cancel: the code is dropped. */
    @Synchronized fun refuse(code: String) {
        find(code)?.let { waiting.remove(it.id) }
    }

    /** What the page asks while it shows the QR. An approved pairing is used up by this answer. */
    @Synchronized fun check(id: String, poll: String): Check {
        dropExpired()
        val entry = waiting[id]
        if (entry == null || !same(entry.poll, poll)) return Check.Gone
        if (!entry.approved) return Check.Waiting
        waiting.remove(id)
        while (live.size >= MAX_SESSIONS) live.removeAt(0)
        val time = now()
        val token = hex(24)
        live.add(Live(Session(nextId++, entry.name, wallClock()), token, time, time))
        return Check.Approved(token)
    }

    /** True while [token] is signed in. [use] counts this as activity, which puts off the idle sign-out. */
    @Synchronized fun allows(token: String?, use: Boolean = true): Boolean {
        dropExpired()
        val found = live.firstOrNull { token != null && same(it.token, token) } ?: return false
        if (use) found.used = now()
        return true
    }

    @Synchronized fun signOut(token: String?) {
        live.removeAll { token != null && same(it.token, token) }
    }

    @Synchronized fun end(sessionId: Int) {
        live.removeAll { it.session.id == sessionId }
    }

    /** Signs every browser out and drops every code. */
    @Synchronized fun endAll() {
        live.clear()
        waiting.clear()
        asked.clear()
    }

    @Synchronized fun sessions(): List<Session> {
        dropExpired()
        return live.map { it.session }
    }

    private fun find(code: String): Waiting? {
        dropExpired()
        if (!code.startsWith(PREFIX)) return null
        val parts = code.removePrefix(PREFIX).split(':')
        if (parts.size != 2) return null
        val entry = waiting[parts[0]] ?: return null
        return entry.takeIf { !it.approved && same(it.nonce, parts[1]) }
    }

    private fun dropExpired() {
        val time = now()
        waiting.values.removeAll { time >= it.expires }
        live.removeAll { time - it.used >= IDLE_MILLIS || time - it.started >= MAX_MILLIS }
    }

    private fun hex(bytes: Int) = ByteArray(bytes).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    companion object {
        /** "__Host-" makes the browser refuse it unless it is Secure, for every path and this address only. */
        const val COOKIE = "__Host-saayu_session"
        const val PREFIX = "saayu-pair:"
        const val PAIR_MILLIS = 2L * 60 * 1000
        const val IDLE_MILLIS = 30L * 60 * 1000
        const val MAX_MILLIS = 8L * 60 * 60 * 1000
        const val MAX_SESSIONS = 3
        const val MAX_WAITING = 5
        const val MAX_WAITING_PER_ADDRESS = 2
        const val STARTS_PER_MINUTE = 10
        private const val MAX_TRACKED = 500
    }
}
