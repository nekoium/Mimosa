package dev.nekoium.mimosa

import java.text.BreakIterator
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min

/** Timing is proportional inside real audio segments, not acoustic forced alignment. */
data class Cue(val start: Double, val end: Double, val lines: List<String>)
object Subtitles {
    fun cues(segments: List<Segment>, maxWidth: Float, measure: (String) -> Float): List<Cue> = segments.flatMap { segment ->
        if (segment.text.isBlank()) return@flatMap emptyList()
        val breaker = BreakIterator.getWordInstance(Locale.CHINA)
        val words = mutableListOf<String>()
        Regex("[A-Za-z0-9]+(?:[.://_'’-][A-Za-z0-9]+)*|\\p{IsHan}+|\\s+|[^A-Za-z0-9\\s]")
            .findAll(segment.text.trim()).forEach { match ->
                val token = match.value
                val parts = if (token.first().code < 128) listOf(token) else {
                    breaker.setText(token)
                    buildList {
                        var start = breaker.first()
                        var end = breaker.next()
                        while (end != BreakIterator.DONE) {
                            add(token.substring(start,end)); start = end; end = breaker.next()
                        }
                    }
                }
                parts.forEach { part ->
                    if (part in listOf("，","。","！","？","；","：","、",",",".","!","?",";",":","》","）","”") && words.isNotEmpty())
                        words[words.lastIndex] += part
                    else words += part
                }
            }
        val groups = mutableListOf<List<String>>()
        val lines = mutableListOf<String>()
        var line = ""
        fun finishLine() {
            if (line.isNotBlank()) lines += line.trim()
            line = ""
            if (lines.size == 2) { groups += lines.toList(); lines.clear() }
        }
        fun finishCue() {
            finishLine()
            if (lines.isNotEmpty()) { groups += lines.toList(); lines.clear() }
        }
        for (word in words) {
            if (measure(line + word) > maxWidth && line.isNotBlank()) finishLine()
            if (measure(word.trim()) > maxWidth) {
                for (point in word.codePoints().toArray()) {
                    val character = String(Character.toChars(point))
                    if (measure(line + character) > maxWidth && line.isNotBlank()) finishLine()
                    line += character
                }
            } else line += word
            val length = lines.sumOf { it.length } + line.trim().length
            if (length >= 4 && word.last() in "。！？.!?；;" || length >= 12 && word.last() in "，,") finishCue()
        }
        finishCue()
        val weights = groups.map { group -> group.sumOf { it.length }.coerceAtLeast(1) }
        val total = weights.sum().toDouble()
        var consumed = 0
        groups.mapIndexed { index, group ->
            val start = segment.start + (segment.end - segment.start) * consumed / total
            consumed += weights[index]
            val end = segment.start + (segment.end - segment.start) * consumed / total
            Cue(start, end, group)
        }
    }

    fun videoBitrate(durationSeconds: Double, retry: Boolean = false): Int {
        require(durationSeconds.isFinite() && durationSeconds > 0)
        val total = 100_000_000.0 * 8 * (if (retry) .72 else .88) / durationSeconds
        require(total > 160_000) { "The video is too long to export under 100 MB" }
        return min(if (retry) 1_500_000.0 else 2_000_000.0, total - 128_000).toInt()
    }

    fun outputSize(width: Int, height: Int, rotation: Int): Pair<Int, Int> {
        require(width > 0 && height > 0)
        val portraitRotation = ((rotation % 180) + 180) % 180 == 90
        val w = if (portraitRotation) height else width
        val h = if (portraitRotation) width else height
        val scale = min(1.0, 720.0 / min(w, h))
        return (floor(w * scale / 2).toInt() * 2).coerceAtLeast(2) to
            (floor(h * scale / 2).toInt() * 2).coerceAtLeast(2)
    }
}
