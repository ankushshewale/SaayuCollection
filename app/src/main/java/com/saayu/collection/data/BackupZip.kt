package com.saayu.collection.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The size and SHA-256 of one file, used to prove that a copy is the same file. */
data class Digest(val size: Long, val sha256: String) {
    companion object {
        /** Streams [input] to [out] (or nowhere) and says what went through. Stops above [limit] bytes. */
        fun copy(input: InputStream, out: OutputStream?, limit: Long = Long.MAX_VALUE): Digest {
            val sha = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var size = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                size += n
                require(size <= limit) { "There is not enough free space for this backup" }
                sha.update(buffer, 0, n)
                out?.write(buffer, 0, n)
            }
            return Digest(size, sha.digest().joinToString("") { "%02x".format(it) })
        }

        fun of(file: File): Digest = file.inputStream().use { copy(it, null) }
    }
}

/** What a backup says it holds. [missing] are files the data names that did not exist when it was made. */
data class Manifest(val created: Long, val videosIncluded: Boolean, val missing: List<String>, val files: Map<String, Digest>) {
    fun toJson(): String = JSONObject().put("format", 2).put("created", created).put("videosIncluded", videosIncluded)
        .put("missing", JSONArray(missing))
        .put("files", JSONObject().also { all -> files.forEach { (path, d) -> all.put(path, JSONArray().put(d.size).put(d.sha256)) } })
        .toString()

    companion object {
        fun fromJson(text: String): Manifest {
            val o = JSONObject(text)
            val missing = o.getJSONArray("missing")
            val files = o.getJSONObject("files")
            return Manifest(
                o.getLong("created"), o.getBoolean("videosIncluded"),
                List(missing.length()) { missing.getString(it) },
                files.keys().asSequence().associateWith { files.getJSONArray(it).let { a -> Digest(a.getLong(0), a.getString(1)) } },
            )
        }
    }
}

/** The backup file: one zip holding the database, the photos (and videos) and the settings. */
object BackupZip {
    const val DB_ENTRY = "saayu.db"
    const val PHOTOS_DIR = "photos"
    const val VIDEOS_DIR = "videos"
    const val THUMBS_DIR = "video_thumbs"
    const val PARCELS_DIR = "parcels"
    const val SETTINGS_ENTRY = "settings.json"
    /** First entry of a backup that must also end with [MANIFEST_ENTRY]; without it the file was cut short. */
    const val FORMAT_ENTRY = "format.json"
    const val MANIFEST_ENTRY = "manifest.json"
    val MEDIA_DIRS = listOf(PHOTOS_DIR, THUMBS_DIR, PARCELS_DIR, VIDEOS_DIR)

    private val ROOT_ENTRIES = setOf(DB_ENTRY, SETTINGS_ENTRY, FORMAT_ENTRY, MANIFEST_ENTRY)
    private const val MAX_ENTRIES = 200_000

    /** True for the only names a backup may hold: the few files at the top, or one file inside a media folder. */
    fun isAllowed(name: String): Boolean {
        if (name in ROOT_ENTRIES) return true
        val parts = name.split('/')
        return parts.size == 2 && parts[0] in MEDIA_DIRS && parts[1].isNotEmpty() && parts[1] != "." && parts[1] != ".." && '\\' !in name
    }

    fun write(
        out: OutputStream, dbFile: File, photosDir: File, thumbsDir: File? = null, videosDir: File? = null, parcelsDir: File? = null,
        settings: String? = null, missing: List<String> = emptyList(), created: Long = System.currentTimeMillis(), onEntry: (Int) -> Unit = {},
    ): Manifest {
        val files = LinkedHashMap<String, Digest>()
        ZipOutputStream(out).use { zip ->
            fun add(name: String, input: InputStream) {
                zip.putNextEntry(ZipEntry(name))
                files[name] = input.use { Digest.copy(it, zip) }
                zip.closeEntry()
                onEntry(files.size)
            }
            fun folder(prefix: String, dir: File?) {
                dir?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { add("$prefix/${it.name}", it.inputStream()) }
            }
            add(FORMAT_ENTRY, """{"format":2}""".byteInputStream())
            add(DB_ENTRY, dbFile.inputStream())
            settings?.let { add(SETTINGS_ENTRY, it.byteInputStream()) }
            folder(PHOTOS_DIR, photosDir)
            // Thumbnails are small and always saved; the videos themselves only when asked for.
            folder(THUMBS_DIR, thumbsDir)
            folder(PARCELS_DIR, parcelsDir)
            folder(VIDEOS_DIR, videosDir)
            val manifest = Manifest(created, videosDir != null, missing, files.toMap())
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifest.toJson().toByteArray())
            zip.closeEntry()
            return manifest
        }
    }

    /** What reading a backup found: its files as they really are, and what it claimed (null for an older backup). */
    class Contents(val files: Map<String, Digest>, val manifest: Manifest?) {
        /** Why this backup cannot be trusted, or null. */
        fun damage(): String? {
            if (manifest == null) return if (FORMAT_ENTRY in files) "The backup file is incomplete" else null
            val real = files - MANIFEST_ENTRY
            return if (real != manifest.files) "The backup file is damaged: its contents do not match its list" else null
        }
    }

    /**
     * Reads a whole backup, unpacking into [target] (or only checking it when null; the database is still written to
     * [dbCopy] if given). Throws on a name that is not allowed, a repeated name, or more than [maxBytes].
     */
    fun read(input: InputStream, target: File?, dbCopy: File? = null, maxBytes: Long = Long.MAX_VALUE, onEntry: (Int) -> Unit = {}): Contents {
        val root = target?.canonicalFile
        val files = LinkedHashMap<String, Digest>()
        var manifest: Manifest? = null
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                require(!entry.isDirectory && isAllowed(entry.name)) { "Unsafe file in backup" }
                require(entry.name !in files) { "The backup lists a file twice" }
                require(files.size < MAX_ENTRIES) { "The backup holds too many files" }
                val dest = root?.let { File(it, entry.name) } ?: dbCopy?.takeIf { entry.name == DB_ENTRY }
                dest?.parentFile?.mkdirs()
                val digest = if (entry.name == MANIFEST_ENTRY) {
                    val bytes = java.io.ByteArrayOutputStream()
                    Digest.copy(zip, bytes, 64L * 1024 * 1024).also {
                        manifest = Manifest.fromJson(bytes.toString("UTF-8"))
                        dest?.writeBytes(bytes.toByteArray())
                    }
                } else if (dest != null) {
                    dest.outputStream().use { Digest.copy(zip, it, maxBytes - total) }
                } else {
                    Digest.copy(zip, null, maxBytes - total)
                }
                total += digest.size
                files[entry.name] = digest
                onEntry(files.size)
            }
            // Read to the very end: a protected file only shows that it was cut or changed once all of it is read.
            val rest = ByteArray(8 * 1024)
            while (input.read(rest) >= 0) Unit
        }
        return Contents(files, manifest)
    }

    /** Unpacks into [target]. Throws if an entry is not one a backup may hold. */
    fun extract(input: InputStream, target: File) {
        read(input, target)
    }
}
