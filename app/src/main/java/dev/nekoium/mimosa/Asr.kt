package dev.nekoium.mimosa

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
        val bundled = BuildConfig.BUNDLED_MODEL
        // Bundled files are read straight from the APK's assets; imported files live in filesDir.
        val dir = if (bundled) null else File(context.filesDir, MODEL)
        require(bundled || ModelImport.isReady(context.filesDir)) { "Speech model files are missing" }
        fun model(path: String) = if (dir == null) "$MODEL/$path" else File(dir, path).path
        val config = OfflineRecognizerConfig(modelConfig = OfflineModelConfig(
            qwen3Asr = OfflineQwen3AsrModelConfig(
                convFrontend = model("conv_frontend.onnx"),
                encoder = model("encoder.int8.onnx"),
                decoder = model("decoder.int8.onnx"),
                tokenizer = model("tokenizer"),
                maxNewTokens = 256,
            ), numThreads = 3, debug = false, provider = "cpu"))
        val recognizer = if (bundled) OfflineRecognizer(assetManager = context.assets, config = config) else OfflineRecognizer(config = config)
        val loaded = SystemClock.elapsedRealtime()
        val loadedPssKb = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss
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
            .put("audioSeconds", samples.size / 16000.0).put("bundled", bundled).put("decodeAndLoadMs", loaded - clock).put("loadedPssKb", loadedPssKb)
            .put("privateFilesBytes", context.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() })
            .put("privateModelPresent", File(context.filesDir, MODEL).exists())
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
