package com.saayu.collection.data

import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/** What reading a whole backup proved: the fingerprint of the file and the media it really holds. */
data class Verified(val sha256: String, val media: Map<String, Digest>, val videosIncluded: Boolean, val protected: Boolean)

/** A backup that cannot be trusted, with words for the person. */
class BackupProblem(message: String) : Exception(message)

object BackupVerifier {
    fun fingerprint(input: InputStream): String = input.use { Digest.copy(it, null).sha256 }

    /**
     * Reads every entry of a backup, checks each against its list, checks the database and that the media it names
     * is there. Throws [BackupProblem]; nothing but a scratch copy of the database in [work] is written.
     */
    fun verify(input: InputStream, password: String?, work: File, onEntry: (Int) -> Unit = {}): Verified {
        work.mkdirs()
        val dbCopy = File(work, "verify.db")
        val sha = MessageDigest.getInstance("SHA-256")
        try {
            val raw = DigestInputStream(input.buffered(), sha)
            val open = object : FilterInputStream(raw) {
                override fun close() = Unit
            }.buffered()
            var protected = false
            var tail: Tail? = null
            val contents = try {
                protected = BackupCrypto.isProtected(open)
                if (protected && password == null) throw BackupProblem("This backup is protected with a password.")
                val zip = Tail(if (protected) BackupCrypto.open(open, password!!) else open).also { tail = it }
                BackupZip.read(zip, null, dbCopy, onEntry = onEntry)
            } catch (e: BackupProblem) {
                throw e
            } catch (e: Exception) {
                throw BackupProblem(if (protected) "Wrong password, or the file is damaged." else "The file could not be read in full.")
            }
            // The fingerprint covers the whole file, past the last entry too.
            val rest = ByteArray(64 * 1024)
            while (raw.read(rest) >= 0) Unit
            contents.damage()?.let { throw BackupProblem(it) }
            // A zip ends with its index. Cut off there, the entries still read but the file is not whole.
            if (tail?.endsAsAZip() != true) throw BackupProblem("The backup file is incomplete.")
            if (BackupZip.DB_ENTRY !in contents.files) throw BackupProblem("There is no database in the file.")
            val videos = contents.manifest?.videosIncluded ?: contents.files.keys.any { it.startsWith(BackupZip.VIDEOS_DIR + "/") }
            checkDatabase(dbCopy, contents, videos)
            val media = contents.files.filterKeys { '/' in it }
            return Verified(sha.digest().joinToString("") { "%02x".format(it) }, media, videos, protected)
        } finally {
            input.close()
            listOf("", "-wal", "-shm", "-journal").forEach { File(dbCopy.path + it).delete() }
        }
    }

    /** Remembers the last bytes that went through. */
    private class Tail(input: InputStream) : FilterInputStream(input) {
        private val last = ByteArray(END)
        private var seen = 0L

        private fun keep(b: ByteArray, off: Int, n: Int) {
            for (i in maxOf(0, n - END) until n) last[((seen + i) % END).toInt()] = b[off + i]
            seen += n
        }

        override fun read(): Int = super.read().also { if (it >= 0) keep(byteArrayOf(it.toByte()), 0, 1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = `in`.read(b, off, len).also { if (it > 0) keep(b, off, it) }

        /** The end record of a zip without a comment, as this app writes it. */
        fun endsAsAZip(): Boolean = seen >= END && byteArrayOf(0x50, 0x4b, 5, 6).indices.all { last[((seen + it) % END).toInt()] == byteArrayOf(0x50, 0x4b, 5, 6)[it] }

        private companion object {
            const val END = 22
        }
    }

    private fun checkDatabase(dbCopy: File, contents: BackupZip.Contents, videos: Boolean) {
        val named = try {
            RestoreData.open(dbCopy).use { sql ->
                val q = { text: String -> sql.rawQuery(text, null) }
                if (!RestoreData.passes(q) || !RestoreData.linksHold(q)) throw BackupProblem("The database in the file is damaged.")
                RestoreData.references(q, sql.version < BackupManager.DB_VERSION).keys
            }
        } catch (e: android.database.sqlite.SQLiteException) {
            throw BackupProblem("The database in the file is damaged.")
        }
        // A file from before backups listed their contents cannot say what was already missing.
        val manifest = contents.manifest ?: return
        val absent = named.filter { it !in contents.files && it !in manifest.missing && (videos || !it.startsWith(BackupZip.VIDEOS_DIR + "/")) }
        if (absent.isNotEmpty()) throw BackupProblem("${absent.size} photos or videos the data names are not in the file.")
    }
}
