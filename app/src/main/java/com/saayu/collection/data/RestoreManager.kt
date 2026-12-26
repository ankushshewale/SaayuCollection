package com.saayu.collection.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/** What restoring a backup would do, worked out before anything is touched. */
data class RestorePreview(
    val created: Long,
    val videosInBackup: Boolean,
    val photosInFile: Int,
    /** Files the restored data names that neither the backup nor this phone has. */
    val missingAfter: Int,
    /** Videos not in the backup that are on this phone under the same name and size. */
    val videosMatched: Int,
    val videosMissing: Int,
    /** Files with the same name but different contents in the backup and on the phone; the backup's is used. */
    val conflicting: Int,
    val backup: Counts,
    val phone: Counts,
    val ordersOnlyHere: Int,
    val paymentsOnlyHere: Int,
    val sareesOnlyHere: Int,
    /** Records on both sides that differ: the phone's would go back to the backup's values. */
    val changed: Int,
    val hasSettings: Boolean,
    /** Files already missing on this phone now. They have to be confirmed before the safety backup. */
    val missingNow: List<MissingFile>,
    /** The file was opened with a password. */
    val protected: Boolean = false,
)

sealed interface RestoreState {
    data object Idle : RestoreState
    data class Working(val message: String) : RestoreState
    /** [awaitingPhone]: the laptop asked for the safety backup, which only the phone can make. */
    data class Preview(val preview: RestorePreview, val fromLaptop: Boolean, val awaitingPhone: Boolean = false, val missingConfirmed: Boolean = false, val error: String? = null) : RestoreState
    data class SafetyReady(val preview: RestorePreview, val fromLaptop: Boolean, val fileName: String, val files: Int) : RestoreState
    /** The data is prepared; the app must now restart to put it in place. */
    data object Restarting : RestoreState
    data class Failed(val message: String, val fromLaptop: Boolean) : RestoreState
    /** The chosen file is protected; [error] says why the last password did not open it. */
    data class Password(val error: String?) : RestoreState
}

/**
 * The one way data is replaced, for the phone screen and the laptop page alike: [inspect] unpacks and checks a
 * backup, [safety] makes and proves a backup of what is here now, [commit] prepares the swap that happens at the
 * next start ([RestoreStartup]). Nothing here moves or changes live data.
 */
class RestoreManager(
    private val context: Context,
    private val db: AppDatabase,
    private val freeBytes: () -> Long = { context.filesDir.usableSpace },
    /** Told of each safety copy once it has been made and proved, so it is listed (and never counted as a backup). */
    private val onSafetyCopy: (BackupRecord) -> Unit = {},
) {
    private val dbFile: File get() = context.getDatabasePath(BackupManager.DB_NAME)
    private val filesDir: File get() = context.filesDir
    private val swap get() = RestoreStartup.swap(context)
    private val staging: File get() = File(swap.work, "staging")
    private val prefs get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val state: StateFlow<RestoreState> = _state.asStateFlow()

    /** True while other changes should wait, so the safety backup stays a true copy. */
    val frozen: Boolean
        get() = _state.value.let { it is RestoreState.SafetyReady || it is RestoreState.Restarting || (it is RestoreState.Preview && it.awaitingPhone) || it is RestoreState.Working }

    private var backupFiles: Map<String, Digest> = emptyMap()
    private var settingsInBackup: String? = null
    private var target: SafetyTarget? = null
    private var safetyFiles: Map<String, Digest> = emptyMap()

    private class Stop(message: String) : Exception(message)

    private fun current(sql: String) = db.openHelper.writableDatabase.query(sql)

    /** The protected file waiting for its password. */
    private var locked: (() -> InputStream?)? = null

    /** Tries [password] on the protected file that was chosen. */
    suspend fun unlock(password: String): RestoreState {
        val source = locked ?: return _state.value
        return inspect(false, password, source)
    }

    fun cancel() {
        if (_state.value is RestoreState.Restarting) return
        locked = null
        if (swap.journal() == null) swap.work.deleteRecursively()
        target = null
        _state.value = RestoreState.Idle
    }

    /** Unpacks and checks the backup from [open] and works out the preview. Live data is only read. */
    suspend fun inspect(fromLaptop: Boolean, password: String? = null, open: () -> InputStream?): RestoreState = MediaCleaner.lock.withLock {
        withContext(Dispatchers.IO) {
            if (swap.journal() != null) return@withContext fail("A restore is already waiting. Close the app and open it again.", fromLaptop)
            _state.value = RestoreState.Working("Checking the backup...")
            locked = null
            var protected = false
            try {
                swap.work.deleteRecursively()
                check(staging.mkdirs()) { "No room to check the backup" }
                val contents = (open() ?: throw Stop("Could not read the file")).buffered().use { raw ->
                    protected = BackupCrypto.isProtected(raw)
                    if (protected && password == null) {
                        if (fromLaptop) throw Stop("This backup is protected with a password. Open it on the phone.")
                        locked = open
                        swap.work.deleteRecursively()
                        return@withContext RestoreState.Password(null).also { _state.value = it }
                    }
                    BackupZip.read(if (protected) BackupCrypto.open(raw, password!!) else raw, staging, maxBytes = freeBytes() - SPARE)
                }
                contents.damage()?.let { throw Stop(it) }
                val staged = File(staging, BackupZip.DB_ENTRY)
                if (!staged.isFile) throw Stop(NOT_A_BACKUP)
                File(staging, BackupZip.MANIFEST_ENTRY).delete()
                File(staging, BackupZip.FORMAT_ENTRY).delete()
                settingsInBackup = File(staging, BackupZip.SETTINGS_ENTRY).takeIf { it.isFile }?.let { f ->
                    f.readText().also { text -> runCatching { BackupSettings.parse(text) }.getOrElse { throw Stop("The settings in this backup cannot be read") } }.also { f.delete() }
                }
                prepareDatabase(staged)
                backupFiles = contents.files.filterKeys { it.substringBefore('/') in BackupZip.MEDIA_DIRS && '/' in it }
                val preview = preview(staged, contents.manifest).copy(protected = protected)
                RestoreState.Preview(preview, fromLaptop).also { _state.value = it }
            } catch (e: Stop) {
                fail(e.message!!, fromLaptop)
            } catch (e: java.io.IOException) {
                if (protected) {
                    swap.work.deleteRecursively()
                    locked = open
                    RestoreState.Password("Wrong password, or the file is damaged. Nothing was changed.").also { _state.value = it }
                } else fail("This backup cannot be restored: ${e.message ?: "it could not be read"}", fromLaptop)
            } catch (e: Exception) {
                fail("This backup cannot be restored: ${e.message ?: "it could not be read"}", fromLaptop)
            }
        }
    }

    private fun fail(message: String, fromLaptop: Boolean): RestoreState {
        if (runCatching { swap.journal() }.getOrNull() == null) swap.work.deleteRecursively()
        target = null
        return RestoreState.Failed(message, fromLaptop).also { _state.value = it }
    }

    /** Checks the unpacked database and brings it to today's version, all on the copy. */
    private fun prepareDatabase(file: File) {
        try {
            RestoreData.open(file).use { sql ->
                val q = { text: String -> sql.rawQuery(text, null) }
                if (sql.version > BackupManager.DB_VERSION) throw Stop("This backup was made by a newer version of the app")
                if (sql.version < 1 || !RestoreData.passes(q) || !RestoreData.linksHold(q)) throw Stop("The database in this backup is damaged")
                q("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('wholesaler', 'saree')").use { if (it.count != 2) throw Stop(NOT_A_BACKUP) }
            }
        } catch (e: android.database.sqlite.SQLiteException) {
            throw Stop(NOT_A_BACKUP)
        }
        val copy = Room.databaseBuilder(context, AppDatabase::class.java, file.absolutePath)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
        try {
            copy.openHelper.writableDatabase
        } finally {
            copy.close()
        }
        if (!RestoreData.check(file)) throw Stop("The database in this backup is damaged")
    }

    private fun preview(staged: File, manifest: Manifest?): RestorePreview = RestoreData.open(staged).use { sql ->
        val incoming = { text: String -> sql.rawQuery(text, null) }
        val named = RestoreData.references(incoming)
        var videosMatched = 0
        var videosMissing = 0
        var missingAfter = 0
        named.forEach { (path, size) ->
            if (path in backupFiles) return@forEach
            val here = usable(path, size)
            if (path.startsWith(BackupZip.VIDEOS_DIR + "/")) if (here) videosMatched++ else videosMissing++
            if (!here) missingAfter++
        }
        val conflicting = backupFiles.count { (path, digest) -> File(filesDir, path).let { it.isFile && (it.length() != digest.size || Digest.of(it) != digest) } }
        fun compare(table: String, made: String): Pair<Int, Int> {
            val there = RestoreData.rows(incoming, table, made)
            val here = RestoreData.rows(::current, table, made)
            return here.keys.count { it !in there } to here.count { (key, row) -> there[key]?.let { it != row } == true }
        }
        val orders = compare("orders", "orderedAt")
        val payments = compare("payment", "paidAt")
        val sarees = compare("saree", "createdAt")
        RestorePreview(
            created = manifest?.created ?: 0,
            videosInBackup = manifest?.videosIncluded ?: backupFiles.keys.any { it.startsWith(BackupZip.VIDEOS_DIR + "/") },
            photosInFile = backupFiles.keys.count { it.startsWith(BackupZip.PHOTOS_DIR + "/") },
            missingAfter = missingAfter, videosMatched = videosMatched, videosMissing = videosMissing, conflicting = conflicting,
            backup = RestoreData.counts(incoming), phone = RestoreData.counts(::current),
            ordersOnlyHere = orders.first, paymentsOnlyHere = payments.first, sareesOnlyHere = sarees.first,
            changed = orders.second + payments.second + sarees.second,
            hasSettings = settingsInBackup != null,
            missingNow = RestoreData.missing(::current, filesDir),
        )
    }

    /** True if this phone's file of that name may stand in for one the backup does not hold. */
    private fun usable(path: String, size: Long): Boolean = File(filesDir, path).let { it.isFile && (size <= 0 || it.length() == size) }

    /** The laptop asks: the phone now has to choose where the safety backup goes. */
    fun askPhone(missingConfirmed: Boolean) {
        val s = _state.value as? RestoreState.Preview ?: return
        if (s.preview.missingNow.isNotEmpty() && !missingConfirmed) return
        _state.value = s.copy(awaitingPhone = true, missingConfirmed = missingConfirmed, error = null)
    }

    /** The person ticked (or unticked) that the listed missing files cannot be saved. */
    fun confirmMissing(confirmed: Boolean) {
        val s = _state.value as? RestoreState.Preview ?: return
        _state.value = s.copy(missingConfirmed = confirmed)
    }

    /**
     * Writes everything that is here now to [destination], reads it back and checks it. Nothing is replaced. Any
     * trouble leaves the restore at its preview with the reason; the unfinished file is left where it is.
     */
    suspend fun safety(destination: SafetyTarget): RestoreState = MediaCleaner.lock.withLock {
        withContext(Dispatchers.IO) {
            val s = _state.value as? RestoreState.Preview ?: return@withContext _state.value
            val preview = s.preview
            fun stop(reason: String) = s.copy(error = reason).also { _state.value = it }
            if (!destination.isLocal) return@withContext stop("This location is not allowed. Choose this phone or an attached drive.")
            if (preview.missingNow.isNotEmpty() && !s.missingConfirmed) return@withContext stop("Confirm the missing files first.")
            _state.value = RestoreState.Working("Making the safety backup...")
            try {
                if (destination.size() != 0L) throw Stop("That file already has something in it. Choose a new name.")
                if (!RestoreData.passes(::current)) throw Stop("The data on this phone did not pass its check.")
                current("PRAGMA wal_checkpoint(TRUNCATE)").use { if (it.moveToFirst() && it.getInt(0) != 0) throw Stop("The data is busy. Try again in a moment.") }
                val missing = RestoreData.missing(::current, filesDir).map { it.path }.toSet()
                if (missing != preview.missingNow.map { it.path }.toSet()) throw Stop("The missing files have changed. Start the restore again.")
                val before = fingerprint()
                val written = destination.write().use { out ->
                    BackupZip.write(
                        out, dbFile, File(filesDir, BackupZip.PHOTOS_DIR), File(filesDir, BackupZip.THUMBS_DIR), File(filesDir, BackupZip.VIDEOS_DIR),
                        File(filesDir, BackupZip.PARCELS_DIR), BackupSettings.export(prefs), missing.sorted(),
                    )
                }
                _state.value = RestoreState.Working("Reading the safety backup back...")
                verify(destination, written.files)
                val lost = RestoreData.references(::current).keys.filter { it !in missing && it !in written.files }
                if (lost.isNotEmpty()) throw Stop("The safety backup is not complete.")
                if (fingerprint() != before) throw Stop("The data changed while it was being saved. Try again.")
                runCatching { listSafety(destination, written.files, preview) }
                target = destination
                safetyFiles = written.files
                fingerprintAtSafety = before
                RestoreState.SafetyReady(preview, s.fromLaptop, destination.name, written.files.keys.count { '/' in it }).also { _state.value = it }
            } catch (e: Stop) {
                stop(e.message!!)
            } catch (e: Exception) {
                stop("The safety backup could not be made and checked: ${e.message ?: "unknown error"}")
            }
        }
    }

    private var fingerprintAtSafety = ""

    private fun listSafety(destination: SafetyTarget, files: Map<String, Digest>, preview: RestorePreview) {
        val sha = BackupVerifier.fingerprint(destination.read())
        val c = preview.phone
        fun under(dir: String) = files.keys.count { it.startsWith("$dir/") }
        onSafetyCopy(
            BackupRecord(
                System.currentTimeMillis(), destination.name, destination.id, destination.size(),
                c.sarees, c.photos, c.suppliers, c.customers, c.orders, c.payments, under(BackupZip.VIDEOS_DIR), under(BackupZip.PARCELS_DIR),
                verifiedAt = System.currentTimeMillis(), sha256 = sha, media = files.filterKeys { '/' in it }, safety = true,
            ),
        )
    }

    private fun verify(destination: SafetyTarget, expected: Map<String, Digest>) {
        val dbCopy = File(swap.work, "readback.db")
        try {
            val back = destination.read().use { BackupZip.read(it, null, dbCopy) }
            if (back.damage() != null || back.files - BackupZip.MANIFEST_ENTRY != expected) throw Stop("The safety backup does not read back the same.")
            if (!RestoreData.check(dbCopy)) throw Stop("The database in the safety backup did not pass its check.")
        } finally {
            listOf("", "-wal", "-shm").forEach { File(dbCopy.path + it).delete() }
        }
    }

    /** Changes whenever the data or a media file changes. */
    private fun fingerprint(): String {
        val parts = mutableListOf(Digest.of(dbFile).sha256)
        File(dbFile.path + "-wal").takeIf { it.length() > 0 }?.let { parts += Digest.of(it).sha256 }
        BackupZip.MEDIA_DIRS.forEach { dir ->
            File(filesDir, dir).listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { parts += "$dir/${it.name}:${it.length()}:${it.lastModified()}" }
        }
        return parts.joinToString("|")
    }

    /**
     * Prepares the swap: the backup's data, plus this phone's files the restored data still needs and files nothing
     * here uses. The app must restart straight after [RestoreState.Restarting].
     */
    suspend fun commit(restoreSettings: Boolean): RestoreState = MediaCleaner.lock.withLock {
        withContext(Dispatchers.IO) {
            val s = _state.value as? RestoreState.SafetyReady ?: return@withContext _state.value
            val destination = target ?: return@withContext fail("Make the safety backup first.", s.fromLaptop)
            _state.value = RestoreState.Working("Preparing the restore...")
            try {
                verify(destination, safetyFiles)
                if (fingerprint() != fingerprintAtSafety) throw Stop("The data changed after the safety backup. Start the restore again.")
                val incoming = build()
                val previous = safetyFiles.filterKeys { it == BackupZip.DB_ENTRY || '/' in it }
                swap.ready(previous, incoming, BackupSettings.export(prefs), settingsInBackup?.takeIf { restoreSettings }, destination.id)
                File(filesDir, MediaCleaner.RESTORE_MARKER).createNewFile()
                RestoreState.Restarting.also { _state.value = it }
            } catch (e: Stop) {
                fail(e.message!!, s.fromLaptop)
            } catch (e: Exception) {
                fail("The restore could not be prepared: ${e.message ?: "unknown error"}. Nothing was replaced.", s.fromLaptop)
            }
        }
    }

    /** Puts the new data together in the swap's folder and lists it. */
    private fun build(): Map<String, Digest> {
        val out = swap.newDir
        out.deleteRecursively()
        check(out.mkdirs()) { "No room to prepare the restore" }
        val files = LinkedHashMap<String, Digest>()
        val dbNew = File(out, BackupZip.DB_ENTRY)
        check(File(staging, BackupZip.DB_ENTRY).renameTo(dbNew)) { "The database could not be prepared" }
        files[BackupZip.DB_ENTRY] = Digest.of(dbNew)
        BackupZip.MEDIA_DIRS.forEach { dir ->
            val to = File(out, dir).apply { mkdirs() }
            File(staging, dir).listFiles()?.forEach { f ->
                check(f.renameTo(File(to, f.name))) { "A file could not be prepared" }
                files["$dir/${f.name}"] = backupFiles.getValue("$dir/${f.name}")
            }
        }
        // Taken from this phone: what the restored data needs and the backup lacks, and what nothing here uses.
        val named = RestoreData.open(dbNew).use { sql -> RestoreData.references({ sql.rawQuery(it, null) }) }
        val usedNow = RestoreData.references(::current).keys
        val keep = named.filter { (path, size) -> path !in files && usable(path, size) }.keys +
            safetyFiles.keys.filter { '/' in it && it !in files && it !in usedNow && it !in named }
        keep.forEach { path ->
            if (freeBytes() < File(filesDir, path).length() + SPARE) throw Stop("There is not enough free space to restore.")
            val to = File(out, path)
            File(filesDir, path).copyTo(to)
            files[path] = Digest.of(to)
        }
        listOf("-wal", "-shm", "-journal").forEach { File(dbNew.path + it).delete() }
        staging.deleteRecursively()
        return files
    }

    private companion object {
        const val SPARE = 50L * 1024 * 1024
        const val NOT_A_BACKUP = "This is not a Saayu's Collection backup"
    }
}
