package com.taocrypt.micmask.inject

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.CRC32

class StreamModelCacheTest {
    @Test
    fun differentSynthesizersWithTheSameSampledCrc() = checkSwitch("atri48_stream_qdq.onnx")

    @Test
    fun differentIndexesWithTheSameSampledCrc() = checkSwitch("atri48_stream_index.bin")

    private fun checkSwitch(name: String) {
        val dir = Files.createTempDirectory("stream-model-cache").toFile()
        try {
            val root = File(dir, "cache")
            val a = ByteArray(512 * 1024) { (it % 251).toByte() }
            val b = a.copyOf().apply { this[0] = 42 }
            assertEquals(a.size, b.size)
            assertEquals(legacyCrc(a), legacyCrc(b))
            val aFile = File(dir, "A_$name").apply { writeBytes(a) }
            val bFile = File(dir, "B_$name").apply { writeBytes(b) }
            val legacy = File(File(root, "s_${java.lang.Long.toHexString(legacyCrc(a))}_${a.size}"), name)
            legacy.parentFile!!.mkdirs()
            legacy.writeBytes(a)

            fun select(source: File) = source.inputStream().use { StreamModelCache.store(root, name, it, source.length()) }
            fun verify(entry: StreamModelCache.Entry, bytes: ByteArray) {
                assertArrayEquals(bytes, entry.file.readBytes())
                val expected = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                assertEquals(expected, entry.sha256)
                assertEquals(expected, StreamModelCache.fingerprint(entry.file))
                assertNotEquals(legacy.absolutePath, entry.file.absolutePath)
            }

            val first = select(aFile)
            assertFalse(first.reused)
            verify(first, a)
            val timestamp = first.file.lastModified()

            val second = select(bFile)
            assertFalse(second.reused)
            assertNotEquals(first.file.absolutePath, second.file.absolutePath)
            verify(second, b)
            verify(first, a)

            val returned = select(aFile)
            assertTrue(returned.reused)
            assertNotEquals(second.file.absolutePath, returned.file.absolutePath)
            assertEquals(first.file.absolutePath, returned.file.absolutePath)
            assertEquals(timestamp, returned.file.lastModified())
            verify(returned, a)
            verify(second, b)
        } finally {
            dir.deleteRecursively()
        }
    }

    /** The previous cache sampled 64 KiB at these four offsets. */
    private fun legacyCrc(bytes: ByteArray): Long = CRC32().apply {
        val chunk = 64 * 1024
        for (offset in intArrayOf(bytes.size / 4, bytes.size / 2, bytes.size * 3 / 4, bytes.size - chunk)) {
            update(bytes, offset, chunk)
        }
    }.value
}
