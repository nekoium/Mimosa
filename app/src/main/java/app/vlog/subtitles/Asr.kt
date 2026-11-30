package app.vlog.subtitles

import android.content.Context
import android.net.Uri
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Asr {
    const val MODEL = "sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25"
    fun transcribe(context: Context, uri: Uri, progress: (Float) -> Unit): List<Segment> {
        val clock = SystemClock.elapsedRealtime()
        val samples = Audio.decode(context, uri)
        val dir = File(context.filesDir, MODEL)
        require(File(dir, "decoder.int8.onnx").exists()) { "Speech model files are missing" }
        val config = OfflineRecognizerConfig(modelConfig = OfflineModelConfig(
            qwen3Asr = OfflineQwen3AsrModelConfig(
                convFrontend = File(dir, "conv_frontend.onnx").path,
                encoder = File(dir, "encoder.int8.onnx").path,
                decoder = File(dir, "decoder.int8.onnx").path,
                tokenizer = File(dir, "tokenizer").path,
                maxNewTokens = 256,
            ), numThreads = 3, debug = false, provider = "cpu"))
        val recognizer = OfflineRecognizer(config = config)
        val loaded = SystemClock.elapsedRealtime()
        val segments = mutableListOf<Segment>()
        val measurements = JSONArray()
        try {
            for ((start, end) in ranges(samples)) {
                val stream = recognizer.createStream()
                val begin = SystemClock.elapsedRealtime()
                try {
                    stream.acceptWaveform(samples.copyOfRange(start, end), 16000)
                    recognizer.decode(stream)
                    val result = recognizer.getResult(stream)
                    val text = result.text.trim()
                    if (text.isNotBlank()) segments += Segment(start / 16000.0, end / 16000.0, text, text)
                    val memory = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
                    measurements.put(JSONObject().put("start", start / 16000.0).put("end", end / 16000.0)
                        .put("elapsedMs", SystemClock.elapsedRealtime() - begin).put("pssKb", memory.totalPss)
                        .put("text", text).put("timestamps", JSONArray(result.timestamps.toList())))
                    Log.i("VlogASR", "segment ${start / 16000.0}-${end / 16000.0}: $text")
                } finally { stream.release() }
                progress(end.toFloat() / samples.size)
            }
        } finally { recognizer.release() }
        File(context.getExternalFilesDir(null), "asr-evidence.json").writeText(JSONObject()
            .put("model", MODEL).put("runtime", "sherpa-onnx 1.12.34 / ONNX Runtime CPU arm64")
            .put("audioSeconds", samples.size / 16000.0).put("decodeAndLoadMs", loaded - clock)
            .put("totalMs", SystemClock.elapsedRealtime() - clock).put("segments", measurements).toString(2))
        return segments
    }

    // Energy segmentation supplies real audio boundaries; phrase timings inside them are interpolation, not forced alignment.
    internal fun ranges(samples: FloatArray): List<Pair<Int, Int>> {
        val result = mutableListOf<Pair<Int, Int>>()
        var start = 0
        while (start < samples.size) {
            val maximum = (start + 18 * 16000).coerceAtMost(samples.size)
            var end = maximum
            if (maximum < samples.size) {
                var quietest = Double.MAX_VALUE
                for (candidate in start + 10 * 16000 until maximum step 1600) {
                    var energy = 0.0
                    for (i in candidate until (candidate + 1600).coerceAtMost(samples.size)) energy += samples[i] * samples[i]
                    if (energy < quietest) { quietest = energy; end = candidate + 800 }
                }
            }
            if (samples.size - end < 16000) end = samples.size
            result += start to end
            start = end
        }
        return result
    }
}
