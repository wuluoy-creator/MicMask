package com.taocrypt.micmask.inject

import com.taocrypt.micmask.writeAtomic
import java.io.File
import java.io.FileInputStream
import java.security.DigestInputStream
import java.security.MessageDigest

/** 实时合成器和检索索引按完整内容寻址，各自保留派生的 ORT / 声码器缓存。 */
internal object StreamModelCache {
    private const val PREFIX = "s_sha256_"
    private const val BUFFER_SIZE = 1 shl 20

    data class Entry(val file: File, val sha256: String, val reused: Boolean)

    fun store(root: File, name: String, input: FileInputStream, size: Long): Entry {
        input.channel.position(0)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
            total += n
        }
        check(total == size) { "模型 $name 读取不完整" }
        val sha256 = hex(digest.digest())
        val dir = File(root, PREFIX + sha256)
        val dst = File(dir, name)
        // 新目录只通过下方的完整校验和原子写发布，旧抽样 CRC 缓存不会命中。
        val reused = dst.isFile && dst.length() == size
        if (!reused) {
            input.channel.position(0)
            writeAtomic(dst) { tmp ->
                val copiedDigest = MessageDigest.getInstance("SHA-256")
                val copied = tmp.outputStream().use { output ->
                    DigestInputStream(input, copiedDigest).copyTo(output, BUFFER_SIZE)
                }
                check(copied == size && hex(copiedDigest.digest()) == sha256) { "模型 $name 复制时内容发生变化" }
            }
        }
        dir.setLastModified(System.currentTimeMillis())
        return Entry(dst, sha256, reused)
    }

    /** 已加载的模型位于内容目录中，相位锁定等派生模型也保留原始模型的指纹。 */
    fun fingerprint(file: File?): String? = file?.parentFile?.name
        ?.takeIf { it.startsWith(PREFIX) && it.length == PREFIX.length + 64 }
        ?.removePrefix(PREFIX)

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
