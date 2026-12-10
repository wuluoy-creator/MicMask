package micmask.core

import java.io.BufferedInputStream
import java.io.RandomAccessFile
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 手机上把 RVC 训练出的 faiss `.index`（IndexIVFFlat 文件头 IwFl；round7 起也支持 IndexIVFScalarQuantizer 文件头 IwSq，反量化导入）转成 [FaissIvfIndex] 的 ATRIIDX1 格式。
 * 保留全部向量。非空表过多时只合并聚类，向量分块写入，避免把整份索引留在堆上。
 */
object FaissImport {

    class Info(val d: Int, val nlist: Int, val ntotal: Int, val lists: Int)

    private class Rd(input: InputStream) {
        private val stream = BufferedInputStream(input, 1 shl 20)
        private val word = ByteArray(8)
        private val littleEndian = ByteBuffer.wrap(word).order(ByteOrder.LITTLE_ENDIAN)

        fun read(out: ByteArray, count: Int = out.size) {
            var offset = 0
            while (offset < count) {
                val n = stream.read(out, offset, count - offset)
                require(n > 0) { "index 文件不完整" }
                offset += n
            }
        }

        fun skip(count: Long) {
            require(count >= 0) { "index 文件长度无效" }
            if (count == 0L) return
            var left = count - 1
            while (left > 0) {
                val n = stream.skip(left)
                if (n > 0) left -= n else { u8(); left-- }
            }
            // FileInputStream.skip can seek past EOF. Read one byte to verify the skipped range exists.
            u8()
        }

        fun u8() = stream.read().also { require(it >= 0) { "index 文件不完整" } }
        fun i32(): Int { read(word, 4); return littleEndian.getInt(0) }
        fun i64(): Long { read(word, 8); return littleEndian.getLong(0) }
        fun f32(): Float { read(word, 4); return littleEndian.getFloat(0) }
        fun fourcc(): String { read(word, 4); return String(word, 0, 4, Charsets.US_ASCII) }
    }

    private class Hdr(val d: Int, val ntotal: Long, val metric: Int)
    private fun header(r: Rd): Hdr {
        val d = r.i32(); val nt = r.i64(); r.i64(); r.i64(); r.u8()
        val metric = r.i32(); if (metric > 1) r.f32()
        return Hdr(d, nt, metric)
    }

    /** [out] is a staging file. Publish it only after this method returns. */
    fun convert(input: InputStream, out: File, maxLists: Int = 128): Info {
        val r = Rd(input)
        val h = r.fourcc()
        if (h == "IvSQ") throw IllegalArgumentException("这个索引是旧版 IVF-SQ 格式（IvSQ），暂不支持，可以不导入索引")
        if (h != "IwFl" && h != "IvFl" && h != "IwSq") throw IllegalArgumentException("不支持的 index 类型 $h（只支持 RVC 的 IVF-Flat / IVF-SQ），可以不导入索引")
        val hd = header(r)
        if (hd.metric != 1) throw IllegalArgumentException("只支持 L2 距离的 index")
        val d = hd.d
        val listCount = r.i64(); r.i64() // nlist, nprobe
        require(d > 0 && listCount in 1..Int.MAX_VALUE.toLong() && maxLists > 0) { "索引维度或倒排表数量无效" }
        val nlist = listCount.toInt()
        val qh = r.fourcc()
        if (qh != "IxF2" && qh != "IxFl") throw IllegalArgumentException("不支持的量化器 $qh")
        val qhd = header(r)
        val qn = r.i64() // 向量元素个数（float）
        require(qn == listCount * d && qhd.d == d) { "聚类中心大小不符" }
        require(qn <= (Int.MAX_VALUE - 64L) / 4) { "聚类中心太大（nlist=$nlist, d=$d），可以不导入索引" }
        val c0 = FloatArray(qn.toInt())
        run {
            val bytes = ByteArray(c0.size * 4)
            r.read(bytes)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(c0)
        }
        val dm = r.u8()
        r.skip(Math.multiplyExact(r.i64(), 8L))
        if (h != "IvFl" && dm == 2) r.skip(Math.multiplyExact(r.i64(), 16L))
        // IVF-SQ 的码本与残差在读入时还原为 float，后续使用同一份索引结构。
        val sq = if (h == "IwSq") Sq.read(r, d) else null
        // IwSq：ScalarQuantizer 之后是 code_size（size_t）再 by_residual（faiss write_index 顺序）
        if (sq != null && r.i64() != sq.codeSize.toLong()) throw IllegalArgumentException("IVF-SQ 编码长度不符，可以不导入索引")
        val byResidual = sq != null && r.u8() != 0
        val il = r.fourcc()
        require(il == "ilar") { "不支持的倒排表 $il" }
        require(r.i64() == listCount) { "倒排表数量不符" }
        val codeSize = sq?.codeSize ?: (d * 4)
        val actualCodeSize = r.i64()
        require(actualCodeSize == codeSize.toLong()) { "索引编码长度不符（$actualCodeSize ≠ $codeSize）" }
        val sizes = LongArray(nlist)
        when (val kind = r.fourcc()) {
            "full" -> {
                require(r.i64() == listCount) { "倒排表数量不符" }
                for (i in sizes.indices) sizes[i] = r.i64()
            }
            "sprs" -> {
                val n = r.i64()
                require(n in 0..listCount * 2 && n % 2 == 0L) { "稀疏倒排表大小无效" }
                repeat((n / 2).toInt()) {
                    val li = r.i64()
                    require(li in 0 until listCount && sizes[li.toInt()] == 0L) { "稀疏倒排表编号无效" }
                    sizes[li.toInt()] = r.i64()
                }
            }
            else -> throw IllegalArgumentException("不支持的倒排表格式 $kind")
        }
        require(sizes.all { it in 0..Int.MAX_VALUE.toLong() }) { "倒排表大小异常，可以不导入索引" }
        val total = sizes.sum()
        require(total > 0) { "索引没有可检索的向量" }
        require(total <= Int.MAX_VALUE - 64L) { "索引向量数量超出 ATRIIDX1 格式可加载的范围" }
        val ntotal = total.toInt()

        val active = sizes.indices.filter { sizes[it] > 0 }.toIntArray()
        val merge = active.size > maxLists
        val groups = if (merge) regroup(c0, sizes, active, d, maxLists) else IntArray(active.size) { it }
        val groupSizes = IntArray(minOf(active.size, maxLists))
        for (i in active.indices) groupSizes[groups[i]] += sizes[active[i]].toInt()
        val nl = groupSizes.count { it > 0 }
        val starts = IntArray(nl + 1)
        val groupToList = IntArray(groupSizes.size)
        var list = 0
        for (group in groupSizes.indices) {
            val count = groupSizes[group]
            if (count == 0) continue
            groupToList[group] = list
            starts[list + 1] = starts[list] + count
            list++
        }
        val nextRow = starts.copyOf(nl)
        val newCent = FloatArray(nl * d)
        val rowBytes = d * 4
        val rowsPerChunk = maxOf(1, (1 shl 20) / rowBytes)
        val data = ByteArray(rowsPerChunk * rowBytes)
        val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val floats = buffer.asFloatBuffer()
        val code = if (sq == null) null else ByteArray(codeSize)
        val decoded = if (sq == null) null else FloatArray(d)
        RandomAccessFile(out, "rw").use { file ->
            file.setLength(0)
            val header = ByteBuffer.allocate(20 + starts.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            header.put("ATRIIDX1".toByteArray(Charsets.US_ASCII)).putInt(nl).putInt(d).putInt(ntotal)
            starts.forEach { header.putInt(it) }
            file.write(header.array())
            val centStart = file.filePointer
            val idsStart = centStart + newCent.size * 4L
            val vectorsStart = idsStart + ntotal * 4L

            // Each original list writes into its assigned vector slots in the merged list.
            for (i in active.indices) {
                val source = active[i]
                val target = groupToList[groups[i]]
                val count = sizes[source].toInt()
                val sourceCent = source * d
                val targetCent = target * d
                if (!merge) c0.copyInto(newCent, targetCent, sourceCent, sourceCent + d)
                file.seek(vectorsStart + nextRow[target].toLong() * rowBytes)
                nextRow[target] += count
                var remaining = count
                while (remaining > 0) {
                    val rows = minOf(remaining, rowsPerChunk)
                    val length = rows * rowBytes
                    if (sq == null) {
                        r.read(data, length)
                    } else {
                        val vector = checkNotNull(decoded)
                        val codeBytes = checkNotNull(code)
                        floats.position(0)
                        repeat(rows) {
                            r.read(codeBytes)
                            sq.decode(codeBytes, vector, 0)
                            if (byResidual) for (j in 0 until d) vector[j] += c0[sourceCent + j]
                            floats.put(vector)
                        }
                    }
                    if (merge) {
                        for (row in 0 until rows) {
                            val base = row * d
                            for (j in 0 until d) newCent[targetCent + j] += floats.get(base + j)
                        }
                    }
                    file.write(data, 0, length)
                    remaining -= rows
                }
                r.skip(count * 8L) // 原始向量 IDs。转换后按写出位置重新编号。
            }
            if (merge) for (g in 0 until nl) {
                val count = starts[g + 1] - starts[g]
                for (j in 0 until d) newCent[g * d + j] /= count
            }

            file.seek(centStart)
            var written = 0
            while (written < newCent.size) {
                val n = minOf(newCent.size - written, floats.capacity())
                floats.position(0)
                floats.put(newCent, written, n)
                file.write(data, 0, n * 4)
                written += n
            }
            val ids = buffer.asIntBuffer()
            written = 0
            while (written < ntotal) {
                val n = minOf(ntotal - written, ids.capacity())
                ids.position(0)
                for (i in 0 until n) ids.put(written + i)
                file.write(data, 0, n * 4)
                written += n
            }
        }
        return Info(d, nlist, ntotal, nl)
    }

    /** faiss ScalarQuantizer（qtype: 0=8bit 1=4bit 2=8bit_uniform 3=4bit_uniform 4=fp16 5=8bit_direct 7=bf16；6bit 等不支持） */
    private class Sq(val qtype: Int, val d: Int, val codeSize: Int, val trained: FloatArray) {
        fun decode(c: ByteArray, v: FloatArray, off: Int) {
            for (i in 0 until d) {
                v[off + i] = when (qtype) {
                    0, 2 -> { val x = (c[i].toInt() and 0xff); lin(i, (x + 0.5f) / 255f) }
                    1, 3 -> { val x = (c[i / 2].toInt() and 0xff) shr ((i and 1) * 4) and 0xf; lin(i, (x + 0.5f) / 15f) }
                    4 -> VocoderSplit.halfToFloat(((c[2 * i].toInt() and 0xff) or ((c[2 * i + 1].toInt() and 0xff) shl 8)))
                    5 -> (c[i].toInt() and 0xff).toFloat()
                    7 -> java.lang.Float.intBitsToFloat(((c[2 * i].toInt() and 0xff) or ((c[2 * i + 1].toInt() and 0xff) shl 8)) shl 16)
                    else -> 0f
                }
            }
        }
        /** 非 uniform：trained = vmin[d] + vdiff[d]；uniform：trained = [vmin, vdiff] */
        private fun lin(i: Int, t: Float): Float =
            if (qtype == 0 || qtype == 1) trained[i] + t * trained[d + i] else trained[0] + t * trained[1]
        companion object {
            private val NAMES = mapOf(6 to "6bit", 8 to "8bit_direct_signed")
            fun read(r: Rd, d: Int): Sq {
                val qtype = r.i32(); r.i32(); r.f32()   // qtype, rangestat, rangestat_arg
                val sd = r.i64().toInt(); val cs = r.i64().toInt()
                val n = r.i64()
                if (n < 0 || n > 1_000_000) throw IllegalArgumentException("IVF-SQ 码本大小异常（$n），可以不导入索引")
                val tr = FloatArray(n.toInt()) { r.f32() }
                if (sd != d) throw IllegalArgumentException("IVF-SQ 维度不符（$sd ≠ $d）")
                val need = when (qtype) { 0, 1 -> 2 * d; 2, 3 -> 2; 4, 5, 7 -> 0; else -> -1 }
                if (need < 0) throw IllegalArgumentException("这个索引是 IVF-SQ（${NAMES[qtype] ?: "qtype=$qtype"}）格式，暂不支持，可以不导入索引")
                if (tr.size < need) throw IllegalArgumentException("IVF-SQ 码本不完整（${tr.size} < $need）")
                val expect = when (qtype) { 1, 3 -> (d + 1) / 2; 4, 7 -> 2 * d; else -> d }
                if (cs != expect) throw IllegalArgumentException("IVF-SQ 编码长度不符（$cs ≠ $expect）")
                return Sq(qtype, d, cs, tr)
            }
        }
    }

    /** 加权 k-means（权重为各表的向量数），返回非空表对应的分组。 */
    private fun regroup(c: FloatArray, sizes: LongArray, active: IntArray, d: Int, k: Int): IntArray {
        val centers = FloatArray(k * d)
        for (g in 0 until k) {
            val offset = active[(g.toLong() * active.size / k).toInt()] * d
            c.copyInto(centers, g * d, offset, offset + d)
        }
        val groups = IntArray(active.size) { -1 }
        val sum = DoubleArray(k * d)
        val counts = DoubleArray(k)
        repeat(10) {
            var changed = false
            for (i in active.indices) {
                val offset = active[i] * d
                var best = 0
                var nearest = Float.MAX_VALUE
                for (g in 0 until k) {
                    val distance = squaredL2(c, offset, centers, g * d, d, nearest)
                    if (distance < nearest) {
                        nearest = distance
                        best = g
                    }
                }
                if (groups[i] != best) {
                    groups[i] = best
                    changed = true
                }
            }
            if (!changed) return groups
            sum.fill(0.0)
            counts.fill(0.0)
            for (i in active.indices) {
                val li = active[i]
                val weight = sizes[li].toDouble()
                val group = groups[i]
                counts[group] += weight
                for (j in 0 until d) sum[group * d + j] += c[li * d + j] * weight
            }
            for (g in 0 until k) {
                val count = counts[g]
                if (count > 0) for (j in 0 until d) centers[g * d + j] = (sum[g * d + j] / count).toFloat()
            }
        }
        return groups
    }
}
