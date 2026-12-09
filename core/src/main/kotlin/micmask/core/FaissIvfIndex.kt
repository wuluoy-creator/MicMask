package micmask.core

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
    private val vectors: FloatArray,
) {

    /** 预计算每个向量的 ||v||²，把距离改成一次点积 */
    private val vecNormSq: FloatArray = FloatArray(ntotal) { i ->
        var s = 0f
        val off = i * d
        for (k in 0 until d) { val v = vectors[off + k]; s += v * v }
        s
    }
    private val centNormSq: FloatArray = FloatArray(nlist) { i ->
        var s = 0f
        val off = i * d
        for (k in 0 until d) { val v = centroids[off + k]; s += v * v }
        s
    }

    class Result(val distances: FloatArray, val indices: IntArray)

    private class SearchBuffers(k: Int, probes: Int) {
        val lists = IntArray(probes)
        val listDistances = FloatArray(probes)
        val indices = IntArray(k)
        val distances = FloatArray(k)
    }

    private fun buffers(k: Int, probes: Int): SearchBuffers {
        require(k > 0 && probes > 0)
        return SearchBuffers(k, minOf(probes, nlist))
    }

    fun search(query: FloatArray, k: Int = 8, probes: Int = 1): Result {
        require(query.size == d)
        val scratch = buffers(k, probes)
        searchInto(query, 0, scratch)
        return Result(scratch.distances, scratch.indices)
    }

    private fun searchInto(query: FloatArray, offset: Int, scratch: SearchBuffers) {
        var qs = 0f
        for (j in 0 until d) { val v = query[offset + j]; qs += v * v }
        scratch.listDistances.fill(Float.MAX_VALUE)
        scratch.lists.fill(-1)
        for (li in 0 until nlist) {
            val cOff = li * d
            var dot = 0f
            for (j in 0 until d) dot += query[offset + j] * centroids[cOff + j]
            insert(scratch.listDistances, scratch.lists, qs - 2f * dot + centNormSq[li], li)
        }

        scratch.distances.fill(Float.MAX_VALUE)
        scratch.indices.fill(-1)
        for (li in scratch.lists) {
            if (li < 0) break
            for (slot in starts[li] until starts[li + 1]) {
                val vid = ids[slot]
                val vOff = vid * d
                var dot = 0f
                for (j in 0 until d) dot += query[offset + j] * vectors[vOff + j]
                insert(scratch.distances, scratch.indices, qs - 2f * dot + vecNormSq[vid], vid)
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
        var count = 0
        var weightSum = 0.0
        while (count < weights.size && scratch.indices[count] >= 0) {
            val inv = 1.0 / max(scratch.distances[count], 1e-12f).toDouble()
            weights[count] = (inv * inv).toFloat()
            weightSum += weights[count++]
        }
        if (count == 0) {
            src.copyInto(dst, to, from, from + d)
            return
        }
        for (i in 0 until count) {
            val weight = (weights[i] / weightSum).toFloat()
            val vOff = scratch.indices[i] * d
            for (j in 0 until d) dst[to + j] += vectors[vOff + j] * weight
        }
        for (j in 0 until d) dst[to + j] = dst[to + j] * indexRate + (1f - indexRate) * src[from + j]
    }

    companion object {
        private val MAGIC = "ATRIIDX1".toByteArray(Charsets.US_ASCII)

        /**
         * 分块读（alpha.27 起；PR #3 同样改为分块并加了长度/倒排表/编号校验）：不再把整个文件读进一个 ByteBuffer 再拷一遍
         * （峰值约 2× 文件大小，且文件 > 2 GB 时 size.toInt() 溢出）。[expectedDim] 非空时校验维度与模型一致。
         */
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
                    nlist.toLong() * d <= Int.MAX_VALUE && ntotal.toLong() * d <= Int.MAX_VALUE) { "索引文件长度不符" }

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
                val vectors = floats(ntotal * d)

                return FaissIvfIndex(nlist, d, ntotal, starts, centroids, ids, vectors)
            }
        }
    }
}
