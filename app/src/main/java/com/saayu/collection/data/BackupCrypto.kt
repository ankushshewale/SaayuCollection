package com.saayu.collection.data

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * A password-protected backup: a short open header (marker, format, key settings, random salt) and then the usual
 * zip, encrypted by Tink as a stream of 1 MB AES-256-GCM blocks. A wrong password, a changed byte or a file cut
 * short fails while reading. The password is never stored.
 */
object BackupCrypto {
    const val MIN_PASSWORD = 8
    const val EXTENSION = ".saayu"
    const val ITERATIONS = 600_000
    private const val MAX_ITERATIONS = 2_000_000
    private const val FORMAT = 1
    private const val SALT_BYTES = 32
    private const val SEGMENT = 1 shl 20
    private val MAGIC = "SAAYUENC".toByteArray()

    private fun cipher(password: String, salt: ByteArray, iterations: Int): AesGcmHkdfStreaming {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return AesGcmHkdfStreaming(key, "HmacSha256", 32, SEGMENT, 0)
    }

    private fun header(salt: ByteArray, iterations: Int): ByteArray = java.io.ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).apply { write(MAGIC); writeByte(FORMAT); writeInt(iterations); write(salt); flush() }
    }.toByteArray()

    /** What is written to the returned stream reaches [out] encrypted. It must be closed to finish the file. */
    fun protect(out: OutputStream, password: String, iterations: Int = ITERATIONS): OutputStream {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val head = header(salt, iterations)
        out.write(head)
        // The header is bound to the content, so it cannot be changed either.
        return cipher(password, salt, iterations).newEncryptingStream(out, head)
    }

    /** Looks at the start of [input] without using it up. */
    fun isProtected(input: BufferedInputStream): Boolean {
        input.mark(MAGIC.size)
        val start = ByteArray(MAGIC.size)
        var read = 0
        while (read < start.size) {
            val n = input.read(start, read, start.size - read)
            if (n < 0) break
            read += n
        }
        input.reset()
        return read == start.size && start.contentEquals(MAGIC)
    }

    /** The zip inside a protected file. Reading it throws an IOException for a wrong password or a damaged file. */
    fun open(input: InputStream, password: String): InputStream {
        val data = DataInputStream(input)
        val magic = ByteArray(MAGIC.size).also { data.readFully(it) }
        require(magic.contentEquals(MAGIC)) { "This is not a protected backup" }
        require(data.readUnsignedByte() == FORMAT) { "This backup was made by a newer version of the app" }
        val iterations = data.readInt()
        require(iterations in 1..MAX_ITERATIONS) { "This protected backup is damaged" }
        val salt = ByteArray(SALT_BYTES).also { data.readFully(it) }
        return cipher(password, salt, iterations).newDecryptingStream(input, header(salt, iterations))
    }
}
