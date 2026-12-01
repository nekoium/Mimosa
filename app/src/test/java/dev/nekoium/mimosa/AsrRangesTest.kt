package dev.nekoium.mimosa

import org.junit.Assert.*
import org.junit.Test

class AsrRangesTest {
    @Test fun tinyTailMergesIntoLastAudioSegment() {
        val samples = FloatArray((18.003 * 16000).toInt()) { 1f }
        for (i in 286400 until samples.size) samples[i] = 0f
        val ranges = Asr.ranges(samples)
        assertEquals(1, ranges.size)
        assertEquals(0, ranges.first().first)
        assertEquals(samples.size, ranges.last().second)
    }
    @Test fun fullAudioIsCoveredExactlyOnce() {
        val samples = FloatArray(61 * 16000)
        val ranges = Asr.ranges(samples)
        assertEquals(0, ranges.first().first)
        assertEquals(samples.size, ranges.last().second)
        ranges.zipWithNext().forEach { (a,b) -> assertEquals(a.second,b.first) }
        assertTrue(ranges.all { (a,b) -> b > a && b - a <= 19 * 16000 })
    }
}
