package com.taocrypt.micmask

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import micmask.core.CoverMix
import micmask.core.CoverPcm
import micmask.core.CoverResampler
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decode to stereo on disk and keep the original gain. Only the RVC branch is downmixed. */
internal object CoverAudioIo {
    private const val RATE = CoverMix.RATE

    fun decode(context: Context, uri: Uri, destination: File, check: () -> Unit): CoverPcm {
        val rawFile = File(destination.path + ".raw")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error(tr("文件里没有音频轨道"))
            val format = extractor.getTrackFormat(track)
            if (format.containsKey(MediaFormat.KEY_DURATION)) {
                require(format.getLong(MediaFormat.KEY_DURATION) <= MainViewModel.MAX_FILE_SEC * 1_000_000L) { tooLong() }
            }
            extractor.selectTrack(track)
            val formatMime = format.getString(MediaFormat.KEY_MIME)!!
            val raw = if (formatMime == MediaFormat.MIMETYPE_AUDIO_RAW) {
                val buffer = ByteBuffer.allocateDirect(256 * 1024)
                writePcm(rawFile, format) { consume ->
                    while (true) {
                        check()
                        buffer.clear()
                        val count = extractor.readSampleData(buffer, 0)
                        if (count < 0) break
                        consume(buffer, 0, count)
                        extractor.advance()
                    }
                }
            } else {
                decodeCodec(extractor, format, rawFile, check)
            }
            require(raw.frames > 0) { tr("文件里没有音频轨道") }
            val output = CoverPcm(destination, RATE, 2)
            if (raw.rate == RATE) {
                check()
                check(rawFile.renameTo(destination))
            } else {
                val resampler = CoverResampler(raw.rate, RATE)
                val frames = resampler.frames(raw.frames)
                raw.reader().use { input -> output.writer().use { writer ->
                    for (start in 0 until frames step CoverMix.BLOCK) {
                        check()
                        writer.write(resampler.read(start, minOf(CoverMix.BLOCK, frames - start), input::read))
                    }
                } }
            }
            return output
        } finally {
            extractor.release()
            rawFile.delete()
        }
    }

    private fun decodeCodec(extractor: MediaExtractor, format: MediaFormat, destination: File,
                            check: () -> Unit): CoverPcm {
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var sink: PcmSink? = null
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            try {
                while (true) {
                    check()
                    if (!inputEnded) {
                        val slot = codec.dequeueInputBuffer(10_000)
                        if (slot >= 0) {
                            val buffer = codec.getInputBuffer(slot)!!
                            buffer.clear()
                            val size = extractor.readSampleData(buffer, 0)
                            inputEnded = size < 0
                            codec.queueInputBuffer(slot, 0, size.coerceAtLeast(0),
                                if (inputEnded) 0 else extractor.sampleTime,
                                if (inputEnded) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            if (!inputEnded) extractor.advance()
                        }
                    }
                    val slot = codec.dequeueOutputBuffer(info, 10_000)
                    if (slot < 0) continue
                    if (info.size > 0) {
                        if (sink == null) sink = PcmSink(destination, codec.getOutputFormat(slot))
                        sink.write(codec.getOutputBuffer(slot)!!, info.offset, info.size)
                    }
                    codec.releaseOutputBuffer(slot, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                return sink?.track ?: error(tr("文件里没有音频轨道"))
            } finally {
                sink?.close()
            }
        } finally {
            codec.release()
        }
    }

    private fun writePcm(file: File, format: MediaFormat,
                         read: ((ByteBuffer, Int, Int) -> Unit) -> Unit): CoverPcm =
        PcmSink(file, format).use { sink -> read(sink::write); sink.track }

    private class PcmSink(file: File, format: MediaFormat) : java.io.Closeable {
        private val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        private val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        private val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING))
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
        private val bytesPerSample = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> error(tr("不支持的 PCM 编码"))
        }
        init { require(rate in 8000..192000 && channels in 1..32) }
        val track = CoverPcm(file, rate, 2)
        private val writer = track.writer()
        private var frames = 0

        fun write(buffer: ByteBuffer, offset: Int, size: Int) {
            val data = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            data.limit(offset + size)
            data.position(offset)
            val count = size / (bytesPerSample * channels)
            frames += count
            require(frames <= MainViewModel.MAX_FILE_SEC * rate) { tooLong() }
            val out = Array(2) { FloatArray(count) }
            for (i in 0 until count) {
                val first = sample(data)
                out[0][i] = first
                out[1][i] = if (channels == 1) first else sample(data)
                for (ch in 2 until channels) {
                    val value = sample(data) / channels
                    out[0][i] += value
                    out[1][i] += value
                }
            }
            writer.write(out)
        }

        private fun sample(buffer: ByteBuffer): Float = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 255) - 128) / 128f
            AudioFormat.ENCODING_PCM_16BIT -> buffer.short / 32768f
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                val low = buffer.get().toInt() and 255
                val mid = buffer.get().toInt() and 255
                ((buffer.get().toInt() shl 16) or (mid shl 8) or low) / 8388608f
            }
            AudioFormat.ENCODING_PCM_32BIT -> buffer.int / 2147483648f
            else -> buffer.float.takeIf(Float::isFinite)?.coerceIn(-1f, 1f) ?: 0f
        }

        override fun close() = writer.close()
    }

    private fun tooLong() = tr("翻唱音频最长 {0} 分钟", MainViewModel.MAX_FILE_SEC / 60)

    /** The stereo cover WAV is PCM16 at 44.1 kHz. Feed its interleaved frames directly to AAC-LC. */
    fun encodeM4a(wav: File, destination: File, bitrateKbps: Int, progress: (Float) -> Unit) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val mux = MediaMuxer(destination.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            try {
                RandomAccessFile(wav, "r").use { pcm ->
                    pcm.seek(44)
                    val total = pcm.length() - 44
                    val bytes = ByteArray(16384)
                    val info = MediaCodec.BufferInfo()
                    var remaining = total
                    var inputEnded = false
                    while (true) {
                        progress((total - remaining).toFloat() / total)
                        if (!inputEnded) {
                            val slot = codec.dequeueInputBuffer(10_000)
                            if (slot >= 0) {
                                val buffer = codec.getInputBuffer(slot)!!.apply { clear() }
                                val count = (minOf(remaining, buffer.remaining().toLong(), bytes.size.toLong()) / 4 * 4).toInt()
                                val pts = (total - remaining) / 4 * 1_000_000L / RATE
                                pcm.readFully(bytes, 0, count)
                                buffer.put(bytes, 0, count)
                                remaining -= count
                                inputEnded = remaining == 0L
                                codec.queueInputBuffer(slot, 0, count, pts,
                                    if (inputEnded) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            }
                        }
                        val slot = codec.dequeueOutputBuffer(info, 10_000)
                        if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            track = mux.addTrack(codec.outputFormat)
                            mux.start()
                        } else if (slot >= 0) {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                val buffer = codec.getOutputBuffer(slot)!!
                                buffer.position(info.offset)
                                buffer.limit(info.offset + info.size)
                                mux.writeSampleData(track, buffer, info)
                            }
                            codec.releaseOutputBuffer(slot, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
                mux.stop()
            } finally {
                mux.release()
            }
        } finally {
            codec.release()
        }
    }
}
