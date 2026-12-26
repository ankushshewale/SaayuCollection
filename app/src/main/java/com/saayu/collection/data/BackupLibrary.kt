package com.saayu.collection.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What deleting one listed file would mean, worked out before anything is touched. */
sealed interface DeletePlan {
    data class Refused(val reason: String) : DeletePlan
    /** A protected file has to be opened; [fileName] says which. */
    data class NeedsPassword(val fileName: String, val forOther: Boolean, val wrong: Boolean) : DeletePlan
    /** Media on this phone that the other verified backup does not hold; both counts 0 means nothing to warn of. */
    data class Ready(val videos: Int, val photos: Int, val otherName: String) : DeletePlan {
        val warns: Boolean get() = videos > 0 || photos > 0
    }
}

/**
 * The list of backups: keeps it true to the files, says which one counts as the last backup, and deletes one file
 * only when another verified copy has just been read in full.
 */
class BackupLibrary(
    private val files: BackupFiles,
    private val history: () -> List<BackupRecord>,
    private val save: (List<BackupRecord>) -> Unit,
    private val lastBackup: (Long) -> Unit,
    private val folder: () -> String,
    private val filesDir: File,
    private val workDir: File,
    /** True while a restore is checking, waiting or about to run. */
    private val restoreBusy: () -> Boolean = { false },
    /** True while a restore has kept the previous data, so safety copies may still be needed. */
    private val safetyNeeded: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
    /** Shared with backup making, so nothing is deleted while one is written or restored. */
    private val lock: Mutex = MediaCleaner.lock,
) {
    private var fingerprinted = 0L

    private fun publish(list: List<BackupRecord>) {
        save(list)
        lastBackup(list.filter { it.counts }.maxOfOrNull { it.time } ?: 0L)
    }

    fun add(record: BackupRecord) = publish(BackupRecord.addTo(history(), record))

    fun removeFromList(uri: String) = publish(history().filter { it.uri != uri })

    /** The cheap look on opening the page: found, same size and time. Any difference means reading the bytes. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val daily = now() - fingerprinted > DAY
        val newest = history().firstOrNull { it.verified && !it.safety }?.uri
        publish(history().map { look(it, daily && it.uri == newest) })
        if (daily) fingerprinted = now()
    }

    private fun look(r: BackupRecord, always: Boolean): BackupRecord {
        if (!r.verified) return r
        val stat = files.stat(r.uri) ?: return r.copy(seen = "missing")
        val same = stat.size == r.sizeBytes && stat.modified == r.modified && stat.modified != 0L
        // A change once seen stays until the file is read again.
        if (same && !always) return r.copy(seen = if (r.seen == "changed") "changed" else "")
        val sha = runCatching { BackupVerifier.fingerprint(files.open(r.uri)) }.getOrNull() ?: return r.copy(seen = "missing")
        return if (sha == r.sha256) r.copy(seen = "", modified = stat.modified, sizeBytes = stat.size) else r.copy(seen = "changed")
    }

    /** Reads one listed file in full. Returns null, or why it did not pass. A wrong password changes nothing. */
    suspend fun check(uri: String, password: String?): String? = lock.withLock {
        withContext(Dispatchers.IO) {
            val r = history().firstOrNull { it.uri == uri } ?: return@withContext "That backup is no longer listed."
            val stat = files.stat(uri) ?: run {
                publish(history().map { if (it.uri == uri && it.verified) it.copy(seen = "missing") else it })
                return@withContext "File not found. It may have been moved or deleted."
            }
            val read = runCatching { BackupVerifier.verify(files.open(uri), password, workDir) }
            val verified = read.getOrNull()
            val problem = read.exceptionOrNull()?.message
            val updated = if (verified != null) {
                record(r, stat, verified)
            } else {
                if (problem?.contains("password") == true) return@withContext problem
                r.copy(failed = problem ?: "It could not be read.", verifiedAt = 0, seen = "")
            }
            publish(history().map { if (it.uri == uri) updated else it })
            problem
        }
    }

    private fun record(r: BackupRecord, stat: BackupFiles.Stat, v: Verified) = r.copy(
        verifiedAt = now(), sha256 = v.sha256, sizeBytes = stat.size, modified = stat.modified, media = v.media, failed = "", seen = "",
        protected = v.protected, videos = v.media.keys.count { it.startsWith(BackupZip.VIDEOS_DIR + "/") },
    )

    /** A file can be deleted from here only when it is inside the chosen folder. */
    fun canDelete(r: BackupRecord): Boolean = folder().isNotEmpty() && files.inFolder(r.uri, folder())

    suspend fun plan(uri: String, otherPassword: String? = null, password: String? = null): DeletePlan = lock.withLock {
        withContext(Dispatchers.IO) { work(uri, otherPassword, password) }
    }

    private fun work(uri: String, otherPassword: String?, password: String?): DeletePlan {
        if (restoreBusy()) return DeletePlan.Refused("A restore is in progress. Try again after it.")
        val r = history().firstOrNull { it.uri == uri } ?: return DeletePlan.Refused("That backup is no longer listed.")
        if (!canDelete(r)) return DeletePlan.Refused("This file is outside the backup folder. It can only be removed from the list.")
        if (r.safety && safetyNeeded()) return DeletePlan.Refused("This safety copy is still needed: your previous data is kept until it reads back.")
        // 2. Another verified backup, read in full now.
        var other: Pair<BackupRecord, Verified>? = null
        var locked: BackupRecord? = null
        var wrong = false
        for (candidate in history().filter { it.uri != uri && it.counts }) {
            val read = runCatching { BackupVerifier.verify(files.open(candidate.uri), otherPassword, workDir) }
            val verified = read.getOrNull()
            if (verified != null && verified.sha256 != r.sha256) {
                other = candidate to verified
                break
            }
            if (read.exceptionOrNull()?.message?.contains("assword") == true && locked == null) {
                locked = candidate
                wrong = otherPassword != null
            }
        }
        val (otherRecord, alternative) = other ?: locked?.let { return DeletePlan.NeedsPassword(it.fileName, forOther = true, wrong = wrong) }
            ?: return DeletePlan.Refused("This is your only verified copy that could be read just now. Make another backup first.")
        // 3. The file to go is still what was recorded, or is read now.
        if (files.stat(uri) == null) return DeletePlan.Refused("File not found. Remove it from the list instead.")
        val media = if (r.verified) {
            val sha = runCatching { BackupVerifier.fingerprint(files.open(uri)) }.getOrNull()
            if (sha != r.sha256) return DeletePlan.Refused("This file changed since it was checked. Check it again first.")
            r.media
        } else {
            val read = runCatching { BackupVerifier.verify(files.open(uri), password, workDir) }
            read.getOrNull()?.media ?: return if (read.exceptionOrNull()?.message?.contains("assword") == true) {
                DeletePlan.NeedsPassword(r.fileName, forOther = false, wrong = password != null)
            } else DeletePlan.Refused("Its contents cannot be read, so it may hold photos or videos found nowhere else. It is kept.")
        }
        // 4. By content: what the other backup lacks, and whether the phone still has it.
        val held = alternative.media.values.map { it.sha256 }.toHashSet()
        val absent = media.filterValues { it.sha256 !in held }
        val here = phoneContents(absent.values.map { it.size }.toHashSet())
        val lost = absent.filterValues { it.sha256 !in here }
        if (lost.isNotEmpty()) {
            return DeletePlan.Refused("${lost.size} photos or videos are only in this file: not on the phone and not in your other backup. It is kept.")
        }
        val videos = absent.keys.count { it.startsWith(BackupZip.VIDEOS_DIR + "/") }
        val pictures = absent.keys.count { !it.startsWith(BackupZip.VIDEOS_DIR + "/") && !it.startsWith(BackupZip.THUMBS_DIR + "/") }
        return DeletePlan.Ready(videos, pictures, otherRecord.fileName)
    }

    /** The fingerprints of the media on the phone, not counting the Trash, for files of the given sizes. */
    private fun phoneContents(sizes: Set<Long>): Set<String> = BackupZip.MEDIA_DIRS
        .flatMap { File(filesDir, it).listFiles()?.toList().orEmpty() }
        .filter { it.isFile && it.length() in sizes }
        .mapTo(HashSet()) { Digest.of(it).sha256 }

    /**
     * Deletes that one file. The checks are made again first; [accepted] is the warning the person ticked. Returns
     * null when it is gone, else why it was kept (and stays listed).
     */
    suspend fun delete(uri: String, accepted: DeletePlan.Ready, otherPassword: String? = null, password: String? = null): String? = lock.withLock {
        withContext(Dispatchers.IO) {
            when (val again = work(uri, otherPassword, password)) {
                is DeletePlan.Refused -> again.reason
                is DeletePlan.NeedsPassword -> "Enter the password again."
                is DeletePlan.Ready -> {
                    if (again.videos > accepted.videos || again.photos > accepted.photos) "Something changed. Check the warning again."
                    else if (!files.delete(uri) || files.stat(uri) != null) "The file could not be deleted. It is still listed."
                    else {
                        removeFromList(uri)
                        null
                    }
                }
            }
        }
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
