package dev.nekoium.mimosa

import org.junit.Assert.*
import org.junit.Test

class SubtitlesTest {
    private fun cues(text: String) = Subtitles.cues(listOf(Segment(3.0, 15.0, "original", text)), 16f) { it.length.toFloat() }
    @Test fun editsReplaceOriginalAndNeverReuseOldCues() {
        assertEquals("日程启动 MVP available", cues("日程启动 MVP available").flatMap { it.lines }.joinToString(" "))
        assertTrue(cues("修改后的文稿").single().lines.joinToString("").contains("修改"))
        assertTrue(cues("  ").isEmpty())
    }
    @Test fun phrasesStayInsideAudioAndDoNotOverlap() {
        val result = cues("今天的日程安排需要修改然后继续测试字幕和英文 available 在这里的显示")
        assertEquals(3.0, result.first().start, .00001)
        assertEquals(15.0, result.last().end, .00001)
        result.zipWithNext().forEach { (a, b) -> assertTrue(a.end <= b.start) }
        assertTrue(result.all { c -> c.end > c.start && c.lines.size <= 2 && c.lines.all { it.length <= 16 } })
        assertTrue(result.flatMap { it.lines }.any { it.contains("available") })
    }
    @Test fun deletingFillerChangesOnlyText() {
        assertEquals(3.0, cues("嗯今天结束").first().start, 0.0)
        assertEquals(15.0, cues("今天结束").last().end, 0.0)
    }
    @Test fun punctuationSeparatesPhrasesAndDomainsStayIntact() {
        val sentences = Subtitles.cues(listOf(Segment(0.0, 8.0, "", "第一句话测试。第二句话测试。")), 30f) { it.length.toFloat() }
        assertEquals(2, sentences.size)
        assertTrue(sentences.all { it.lines.last().endsWith("。") })
        val domain = cues("打开 example.com 然后检查 available")
        assertTrue(domain.flatMap { it.lines }.any { it.contains("example.com") })
    }
    @Test fun rotationAndNoUpscaling() {
        assertEquals(720 to 1280, Subtitles.outputSize(1280, 720, 90))
        assertEquals(720 to 1280, Subtitles.outputSize(1920, 1080, -90))
        assertEquals(640 to 480, Subtitles.outputSize(640, 480, 0))
        assertEquals(1280 to 720, Subtitles.outputSize(1920, 1080, 180))
    }
    @Test fun budgetReservesContainerAndAudio() {
        for (duration in listOf(1.0, 267.905056, 600.0, 1800.0)) {
            val bitrate = Subtitles.videoBitrate(duration)
            assertTrue((bitrate + 128_000) * duration / 8 < 100_000_000)
            assertTrue(Subtitles.videoBitrate(duration, true) < bitrate)
        }
    }
}
