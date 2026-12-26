package com.saayu.collection.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Saves what another app shared, before asking where it should go. It runs outside any screen, so leaving
 * a screen does not stop the copy. The other app's links only work for a short while, which is why the
 * files are copied straight away.
 */
class ShareIntake(context: Context, private val inbox: InboxService) {
    private val resolver = context.contentResolver
    private val videos = VideoStore(context)
    private val originals = ParcelStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()

    private val _busy = MutableStateFlow<Set<Long>>(emptySet())
    /** Shares still being copied. */
    val busy: StateFlow<Set<Long>> = _busy.asStateFlow()

    private val _later = MutableStateFlow<Set<Long>>(emptySet())
    /** Shares the person put off choosing for, until the app restarts or they open them from the inbox. */
    val later: StateFlow<Set<Long>> = _later.asStateFlow()

    fun putOff(id: Long) = _later.update { it + id }
    fun askAgain(id: Long) = _later.update { it - id }

    fun accept(text: String, photos: List<Uri>, videoUris: List<Uri>) {
        scope.launch { save(text, photos, videoUris) }
    }

    /** Returns the id of the saved share. */
    suspend fun save(text: String, photos: List<Uri>, videoUris: List<Uri>): Long = oneAtATime.withLock {
        val id = inbox.startShare(photos.size + videoUris.size)
        _busy.update { it + id }
        try {
            inbox.addText(id, text)
            // A file that fails stays counted as missing, so the person is told.
            photos.forEach { uri ->
                runCatching {
                    read(uri)?.let { bytes ->
                        // Kept unchanged until the share is sorted, in case it turns out to be a parcel label.
                        originals.keepShareOriginal(id, bytes)
                        inbox.addPhoto(id, bytes)
                    }
                }
            }
            videoUris.forEach { uri -> runCatching { videos.import(uri)?.let { inbox.addVideo(id, it) } } }
        } finally {
            _busy.update { it - id }
        }
        id
    }

    /** Photos and videos picked inside the app for a draft. Returns a note for the person when some were left out. */
    suspend fun addPicked(draftId: Long, uris: List<Uri>): String? = scope.async {
        var repeats = 0
        var failed = 0
        uris.forEach { uri ->
            val outcome = runCatching {
                if (resolver.getType(uri)?.startsWith("video/") == true) videos.import(uri)?.let { inbox.addVideo(draftId, it, fromShare = false) }
                else read(uri)?.let { inbox.addPhoto(draftId, it, fromShare = false) }
            }.getOrNull()
            if (outcome == AddOutcome.REPEAT) repeats++ else if (outcome != AddOutcome.ADDED) failed++
        }
        listOfNotNull(
            "$repeats already on this draft".takeIf { repeats > 0 },
            "$failed could not be added".takeIf { failed > 0 },
        ).joinToString(", ").ifEmpty { null }
    }.await()

    private fun read(uri: Uri): ByteArray? = resolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > MAX_PHOTO) return null
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }

    private companion object {
        const val MAX_PHOTO = 40 * 1024 * 1024
    }
}
