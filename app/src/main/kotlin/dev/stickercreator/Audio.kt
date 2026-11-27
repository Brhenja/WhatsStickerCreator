package dev.stickercreator

import android.annotation.TargetApi
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import dev.stickercreator.engine.Pcm
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

object Audio {
    class Clip(val mono: ShortArray, val rate: Int)

    private const val TIMEOUT_US = 10_000L

    /** Decodifica solo el fragmento pedido (video o audio) y lo mezcla a mono. */
    fun decode(file: File, startMs: Int, durationMs: Int): Clip {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("El archivo no tiene audio")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val startUs = startMs * 1000L
            val endUs = startUs + durationMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floating = false
            var samples = ShortArray(RATE_GUESS)
            var count = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var idle = 0
            while (idle < 500) {
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val size = extractor.readSampleData(decoder.getInputBuffer(index)!!, 0)
                        if (size < 0 || extractor.sampleTime > endUs) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = decoder.outputFormat
                    rate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floating = actual.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        actual.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (index >= 0) {
                    idle = 0
                    val buffer = decoder.getOutputBuffer(index)!!.order(ByteOrder.nativeOrder())
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val frames = info.size / (channels * if (floating) 4 else 2)
                    for (frame in 0 until frames) {
                        var sum = 0f
                        for (c in 0 until channels) {
                            sum += if (floating) buffer.float * 32767f else buffer.short.toFloat()
                        }
                        val time = info.presentationTimeUs + frame * 1_000_000L / rate
                        if (time < startUs || time >= endUs) continue
                        if (count == samples.size) samples = samples.copyOf(count * 2)
                        samples[count++] = (sum / channels).coerceIn(-32768f, 32767f).toInt().toShort()
                    }
                    decoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (inputDone) {
                    idle++
                }
            }
            if (count == 0) throw IOException("El fragmento de audio está vacío")
            return Clip(samples.copyOf(count), rate)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private const val RATE_GUESS = 48_000

    /** Codifica mono 48 kHz a Opus en OGG con los códecs del sistema. */
    @TargetApi(29)
    fun encodeOgg(pcm: ShortArray, output: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, Pcm.RATE, 1)
        format.setInteger(MediaFormat.KEY_BIT_RATE, 32_000)
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 960 * 2)
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
        var muxer: MediaMuxer? = null
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val writer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
            muxer = writer
            var track = -1
            var sent = 0
            var inputDone = false
            var idle = 0
            val info = MediaCodec.BufferInfo()
            while (true) {
                if (!inputDone) {
                    val index = encoder.dequeueInputBuffer(TIMEOUT_US)
                    if (index >= 0) {
                        val buffer = encoder.getInputBuffer(index)!!.order(ByteOrder.nativeOrder())
                        buffer.clear()
                        val count = minOf(960, pcm.size - sent, buffer.remaining() / 2)
                        buffer.asShortBuffer().put(pcm, sent, count)
                        val time = sent * 1_000_000L / Pcm.RATE
                        sent += count
                        inputDone = sent >= pcm.size
                        val flags = if (inputDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                        encoder.queueInputBuffer(index, 0, count * 2, time, flags)
                    }
                }
                val index = encoder.dequeueOutputBuffer(info, TIMEOUT_US)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = writer.addTrack(encoder.outputFormat)
                    writer.start()
                } else if (index >= 0) {
                    idle = 0
                    val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (!config && info.size > 0 && track >= 0) {
                        writer.writeSampleData(track, encoder.getOutputBuffer(index)!!, info)
                    }
                    encoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (inputDone && ++idle > 500) {
                    throw IOException("El codificador de audio no respondió")
                }
            }
            writer.stop()
        } finally {
            encoder.release()
            muxer?.release()
        }
    }
}
