package micmask.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import kotlin.math.max

/**
 * 把 faiss IndexIVFFlat 导出成移动端可直接加载的结构，并在 Kotlin 侧复现
 * 默认检索最近的 1 个倒排表，取距离最小的 8 个向量。
 *
 * 文件格式（小端）：
 *   char[8]  "ATRIIDX1"
 *   int32    nlist, d, ntotal
 *   int32    starts[nlist+1]        倒排表 CSR 偏移
 *   float32  centroids[nlist*d]
 *   int32    ids[ntotal]            每个槽位对应的原始向量下标
 *   float32  vectors[ntotal*d]
 *
 * 距离口径是 faiss 的 L2²（metric_type=1）。
 */
class FaissIvfIndex private constructor(
    val nlist: Int,
    val d: Int,
    val ntotal: Int,
    private val starts: IntArray,
    private val centroids: FloatArray,
    private val ids: IntArray,
    private val vectors: FloatArray?,
    private val vectorMaps: List<FloatBuffer>,
    private val rowsPerMap: Int,
) {

    class Result(val distances: FloatArray, val indices: IntArray)

    private class SearchBuffers(k: Int, probes: Int, val views: List<FloatBuffer>, d: Int) {
        val lists = IntArray(probes)
        val listDistances = FloatArray(probes)
        val indices = IntArray(k)
        val distances = FloatArray(k)
        val row = FloatArray(if (views.isEmpty()) 0 else d)
    }

    private fun buffers(k: Int, probes: Int): SearchBuffers {
        require(k > 0 && probes > 0)
        return SearchBuffers(k, minOf(probes, nlist), vectorMaps.map { it.duplicate() }, d)
    }

    private fun vector(id: Int, scratch: SearchBuffers): FloatArray {
        if (vectors != null) return vectors
        val view = scratch.views[id / rowsPerMap]
        view.position((id % rowsPerMap) * d)
        view.get(scratch.row)
        return scratch.row
    }

    private fun vectorOffset(id: Int): Int = if (vectors == null) 0 else id * d

    fun search(query: FloatArray, k: Int = 8, probes: Int = 1): Result {
        require(query.size == d)
        val scratch = buffers(k, probes)
        searchInto(query, 0, scratch)
        return Result(scratch.distances, scratch.indices)
    }

    private fun searchInto(query: FloatArray, offset: Int, scratch: SearchBuffers) {
        scratch.listDistances.fill(Float.MAX_VALUE)
        scratch.lists.fill(-1)
        for (li in 0 until nlist) {
            val distance = squaredL2(query, offset, centroids, li * d, d, scratch.listDistances.last())
            insert(scratch.listDistances, scratch.lists, distance, li)
        }

        scratch.distances.fill(Float.MAX_VALUE)
        scratch.indices.fill(-1)
        for (li in scratch.lists) {
            if (li < 0) break
            for (slot in starts[li] until starts[li + 1]) {
                val id = ids[slot]
                val row = vector(id, scratch)
                val distance = squaredL2(query, offset, row, vectorOffset(id), d, scratch.distances.last())
                insert(scratch.distances, scratch.indices, distance, id)
            }
        }
    }

    private fun insert(distances: FloatArray, indices: IntArray, distance: Float, id: Int) {
        var i = distances.lastIndex
        if (!(distance < distances[i])) return
        while (i > 0 && distance < distances[i - 1]) {
            distances[i] = distances[i - 1]
            indices[i] = indices[i - 1]
            i--
        }
        distances[i] = distance
        indices[i] = id
    }

    /** L2² inverse-square weighted average, blended with the original HuBERT row. */
    fun mix(feats: Array<FloatArray>, indexRate: Float, k: Int = 8, probes: Int = 1): Array<FloatArray> {
        if (indexRate == 0f) return feats
        val scratch = buffers(k, probes)
        val weights = FloatArray(k)
        return Array(feats.size) { i ->
            val src = feats[i]
            require(src.size == d)
            FloatArray(d).also { dst -> mixFrame(src, 0, dst, 0, indexRate, scratch, weights) }
        }
    }

    /** Search contiguous HuBERT output without constructing a separate array for each row. */
    fun mixFlat(feats: FloatArray, indexRate: Float): FloatArray {
        require(feats.size % d == 0)
        if (indexRate == 0f) return feats
        val scratch = buffers(k = 8, probes = 1)
        val weights = FloatArray(8)
        val out = FloatArray(feats.size)
        for (offset in feats.indices step d) mixFrame(feats, offset, out, offset, indexRate, scratch, weights)
        return out
    }

    private fun mixFrame(src: FloatArray, from: Int, dst: FloatArray, to: Int, indexRate: Float,
                         scratch: SearchBuffers, weights: FloatArray) {
        searchInto(src, from, scratch)
        if (scratch.indices[0] < 0) {
            src.copyInto(dst, to, from, from + d)
            return
        }
        val closest = max(scratch.distances[0], 1e-12f).toDouble()
        var count = 0
        var weightSum = 0.0
        while (count < weights.size && scratch.indices[count] >= 0) {
            // Scaling every weight by the same factor keeps the average and avoids underflow.
            val ratio = closest / max(scratch.distances[count], 1e-12f).toDouble()
            val weight = (ratio * ratio).toFloat()
            weights[count++] = weight
            weightSum += weight
        }
        for (i in 0 until count) {
            val weight = (weights[i] / weightSum).toFloat()
            val id = scratch.indices[i]
            val row = vector(id, scratch)
            val vOff = vectorOffset(id)
            for (j in 0 until d) dst[to + j] += row[vOff + j] * weight
        }
        for (j in 0 until d) dst[to + j] = dst[to + j] * indexRate + (1f - indexRate) * src[from + j]
    }

    companion object {
        private val MAGIC = "ATRIIDX1".toByteArray(Charsets.US_ASCII)
        private const val HEAP_VECTOR_BYTES = 32L * 1024 * 1024
        private const val MAP_BYTES = 1024 * 1024 * 1024

        /** 分块读取元数据，大索引的向量按块做只读文件映射。[expectedDim] 非空时校验维度与模型一致。 */
        @JvmOverloads
        fun load(file: File, expectedDim: Int? = null): FaissIvfIndex {
            FileChannel.open(file.toPath(), StandardOpenOption.READ).use { ch ->
                fun fill(buffer: ByteBuffer) {
                    while (buffer.hasRemaining()) {
                        if (ch.read(buffer) < 0) throw java.io.EOFException("索引数据不完整")
                    }
                    buffer.flip()
                }
                val header = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
                fill(header)
                val magic = ByteArray(8)
                header.get(magic)
                require(magic.contentEquals(MAGIC)) { "不是 ATRIIDX1 格式: ${file.name}" }

                val nlist = header.int
                val d = header.int
                val ntotal = header.int
                require(expectedDim == null || d == expectedDim) { "检索索引维度 $d 与模型 $expectedDim 不符" }
                require(nlist > 0 && d > 0 && ntotal > 0) { "索引维度或向量数无效" }
                val words = (nlist.toLong() + ntotal) * (d + 1L) + 1L
                val bytes = ch.size() - 20
                require(bytes % 4 == 0L && bytes / 4 == words && nlist < Int.MAX_VALUE &&
                    nlist.toLong() * d <= (Int.MAX_VALUE - 8L) && d <= Int.MAX_VALUE / 4) { "索引文件长度不符" }

                // Keep one small transfer buffer even for indices with tens of megabytes of vectors.
                val buf = ByteBuffer.allocate(minOf(64 * 1024L, bytes).toInt()).order(ByteOrder.LITTLE_ENDIAN)
                fun readWords(count: Int, copy: (Int, Int) -> Unit) {
                    var offset = 0
                    while (offset < count) {
                        val n = minOf(count - offset, buf.capacity() / 4)
                        buf.clear().limit(n * 4)
                        fill(buf)
                        copy(offset, n)
                        offset += n
                    }
                }
                fun ints(n: Int) = IntArray(n).also { a -> readWords(n) { at, size -> buf.asIntBuffer().get(a, at, size) } }
                fun floats(n: Int) = FloatArray(n).also { a -> readWords(n) { at, size -> buf.asFloatBuffer().get(a, at, size) } }
                val starts = ints(nlist + 1)
                require(starts.first() == 0 && starts.last() == ntotal && (1..nlist).all { starts[it] >= starts[it - 1] }) { "索引倒排表无效" }
                val centroids = floats(nlist * d)
                val ids = ints(ntotal)
                require(ids.all { it in 0 until ntotal }) { "索引向量编号无效" }
                val rowBytes = d * 4L
                val rowsPerMap = maxOf(1L, MAP_BYTES / rowBytes).toInt()
                val vectors = if (ntotal * rowBytes <= HEAP_VECTOR_BYTES) floats(ntotal * d) else null
                val vectorStart = ch.position()
                val maps = if (vectors != null) emptyList() else List((ntotal - 1) / rowsPerMap + 1) { block ->
                    val firstRow = block * rowsPerMap
                    val count = minOf(rowsPerMap, ntotal - firstRow)
                    ch.map(FileChannel.MapMode.READ_ONLY, vectorStart + firstRow * rowBytes, count * rowBytes)
                        .order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                }
                return FaissIvfIndex(nlist, d, ntotal, starts, centroids, ids, vectors, maps, rowsPerMap)
            }
        }
    }
}

/** Returns the L2² distance, or a partial sum >= [limit] when the candidate cannot win. */
internal fun squaredL2(a: FloatArray, aOffset: Int, b: FloatArray, bOffset: Int, dim: Int, limit: Float): Float {
    var sum = 0f
    var i = 0
    while (i < dim) {
        val end = minOf(i + 32, dim)
        while (i < end) {
            val delta = a[aOffset + i] - b[bOffset + i]
            sum += delta * delta
            i++
        }
        if (sum >= limit) break
    }
    return sum
}
