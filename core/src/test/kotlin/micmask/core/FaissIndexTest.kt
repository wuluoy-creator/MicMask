package micmask.core

import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FaissIndexTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun importRetainsEveryVectorWhenMergingLists() {
        val input = faiss(floatArrayOf(0f, 100_000f, 100_001f, 0f), listOf(
            FloatArray(9_000) { it + 1f }, floatArrayOf(100_000f, 100_001f),
            floatArrayOf(100_002f, 100_003f), FloatArray(3_000) { it + 9_001f },
        ))
        val out = files.newFile()
        val info = FaissImport.convert(input.inputStream(), out, maxLists = 2)
        val index = FaissIvfIndex.load(out, 1)
        assertEquals(12_004, info.ntotal)
        assertEquals(info.ntotal, index.ntotal)
        assertEquals(2, index.nlist)
        assertEquals(0f, index.search(floatArrayOf(11_999f), k = 1).distances[0], 0f)
        assertEquals(0f, index.search(floatArrayOf(100_003f), k = 1).distances[0], 0f)
    }

    @Test fun searchesAndMixesVectorsInLargeIndexFiles() {
        val d = 768
        val count = 12_000
        val metadata = ByteBuffer.allocate(20 + 3 * 4 + 2 * d * 4 + count * 4).order(LITTLE_ENDIAN)
        metadata.put("ATRIIDX1".toByteArray()).putInt(2).putInt(d).putInt(count)
        metadata.putInt(0).putInt(1).putInt(count)
        repeat(d) { metadata.putFloat(1f) }
        repeat(d) { metadata.putFloat(3f) }
        metadata.putInt(count - 1)
        repeat(count - 1) { metadata.putInt(it) }
        val row = ByteBuffer.allocate(d * 4).order(LITTLE_ENDIAN)
        repeat(d) { row.putFloat(1f) }
        val file = files.newFile()
        RandomAccessFile(file, "rw").use {
            it.write(metadata.array())
            it.seek(metadata.capacity() + (count - 1L) * d * 4)
            it.write(row.array())
        }
        val index = FaissIvfIndex.load(file, d)
        val query = FloatArray(d) { 0.75f }
        val closest = index.search(query)
        assertEquals(count - 1, closest.indices[0])
        assertEquals(d * 0.0625f, closest.distances[0], 0f)
        assertArrayEquals(FloatArray(d) { 0.875f }, index.mixFlat(query, 0.5f), 0f)
    }

    @Test fun importsSparseFp16ResidualCodes() {
        val input = faiss(floatArrayOf(-10f, 0f, 10f), listOf(floatArrayOf(), floatArrayOf(), floatArrayOf(0.25f, 1.5f)), fp16Residual = true)
        val out = files.newFile()
        FaissImport.convert(input.inputStream(), out)
        val index = FaissIvfIndex.load(out, 1)
        assertEquals(1, index.nlist)
        assertArrayEquals(floatArrayOf(0f, 1.5625f), index.search(floatArrayOf(11.5f), k = 2).distances, 0f)
    }

    @Test fun rejectsTruncatedFileEvenWhenTheMissingBytesAreSkipped() {
        val bytes = faiss(floatArrayOf(0f), listOf(floatArrayOf(0f, 1f, 2f, 3f)))
        val input = files.newFile().also { it.writeBytes(bytes.copyOf(bytes.size - 1)) }
        val out = files.newFile()
        assertThrows(IllegalArgumentException::class.java) {
            input.inputStream().use { FaissImport.convert(it, out) }
        }
    }

    @Test fun squaredDistancesDistinguishNearNeighborsWithLargeSharedComponents() {
        val d = 64
        val base = 4096f
        val data = ByteBuffer.allocate(36 + 3 * d * 4).order(LITTLE_ENDIAN)
        data.put("ATRIIDX1".toByteArray()).putInt(1).putInt(d).putInt(2)
        data.putInt(0).putInt(2)
        repeat(d) { data.putFloat(base) }
        data.putInt(0).putInt(1)
        repeat(d) { data.putFloat(if (it == d - 1) base + 0.125f else base) }
        repeat(d) { data.putFloat(if (it == d - 1) base + 0.0625f else base) }
        val out = files.newFile().also { it.writeBytes(data.array()) }
        val index = FaissIvfIndex.load(out, d)
        val neighbor = index.search(FloatArray(d) { base }, k = 1)
        assertEquals(1, neighbor.indices[0])
        assertEquals(0.0625f * 0.0625f, neighbor.distances[0], 0f)
    }

    private fun faiss(centers: FloatArray, lists: List<FloatArray>, fp16Residual: Boolean = false): ByteArray {
        val out = ByteBuffer.allocate(1024 + lists.sumOf { it.size } * 12).order(LITTLE_ENDIAN)
        fun tag(s: String) { out.put(s.toByteArray(Charsets.US_ASCII)) }
        fun header(rows: Int) {
            out.putInt(1).putLong(rows.toLong()).putLong(0).putLong(0).put(1).putInt(1)
        }
        val codeSize = if (fp16Residual) 2L else 4L
        tag(if (fp16Residual) "IwSq" else "IwFl")
        header(lists.sumOf { it.size })
        out.putLong(centers.size.toLong()).putLong(1)
        tag("IxF2")
        header(centers.size)
        out.putLong(centers.size.toLong())
        centers.forEach { out.putFloat(it) }
        out.put(0).putLong(0) // 无直接映射
        if (fp16Residual) {
            out.putInt(4).putInt(0).putFloat(0f).putLong(1).putLong(codeSize).putLong(0)
            out.putLong(codeSize).put(1)
        }
        tag("ilar")
        out.putLong(lists.size.toLong()).putLong(codeSize)
        val nonempty = lists.indices.filter { lists[it].isNotEmpty() }
        if (nonempty.size > lists.size / 2) {
            tag("full")
            out.putLong(lists.size.toLong())
            lists.forEach { out.putLong(it.size.toLong()) }
        } else {
            tag("sprs")
            out.putLong(nonempty.size * 2L)
            nonempty.forEach { out.putLong(it.toLong()).putLong(lists[it].size.toLong()) }
        }
        for (list in lists) {
            for (value in list) {
                if (fp16Residual) out.putShort(VocoderSplit.floatToHalf(value).toShort()) else out.putFloat(value)
            }
            repeat(list.size) { out.putLong(it.toLong()) }
        }
        return out.array().copyOf(out.position())
    }
}
