package app.vlog.subtitles

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** MediaCodec decoding stays on the phone; no desktop PCM is used by the app. */
object Audio {
    fun decode(context: Context, uri: Uri): FloatArray {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("The video has no audio track")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        var output = FloatArray(16000 * 60)
        var outputSize = 0
        var sourceIndex = 0L
        var nextOutput = 0.0
        var previous = 0f
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var pcmFloat = false
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            var inputDone = false
            val info = MediaCodec.BufferInfo()
            var done = false
            while (!done) {
                if (!inputDone) {
                    val index = codec.dequeueInputBuffer(10000)
                    if (index >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = codec.dequeueOutputBuffer(info, 10000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val actual = codec.outputFormat
                    rate = actual.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    pcmFloat = actual.containsKey(MediaFormat.KEY_PCM_ENCODING) && actual.getInteger(MediaFormat.KEY_PCM_ENCODING) == 4
                } else if (index >= 0) {
                    val buffer = codec.getOutputBuffer(index)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buffer.position(info.offset); buffer.limit(info.offset + info.size)
                    val frameBytes = channels * if (pcmFloat) 4 else 2
                    while (buffer.remaining() >= frameBytes) {
                        var sum = 0f
                        repeat(channels) { sum += if (pcmFloat) buffer.float else buffer.short / 32768f }
                        val mono = sum / channels
                        while (nextOutput <= sourceIndex) {
                            if (outputSize == output.size) output = output.copyOf(output.size * 2)
                            val fraction = (nextOutput - (sourceIndex - 1)).coerceIn(0.0, 1.0).toFloat()
                            output[outputSize++] = previous + (mono - previous) * fraction
                            nextOutput += rate / 16000.0
                        }
                        previous = mono
                        sourceIndex++
                    }
                    done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                }
            }
        } finally { codec.stop(); codec.release(); extractor.release() }
        require(outputSize > 0) { "The audio track is empty" }
        return output.copyOf(outputSize)
    }
}
