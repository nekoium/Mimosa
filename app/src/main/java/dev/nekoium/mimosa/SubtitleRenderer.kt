package dev.nekoium.mimosa

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface

/** One renderer for the live preview and encoded frames. Android supplies its licensed CJK fallback. */
class SubtitleRenderer(private val segments: List<Segment>) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    private var cachedWidth = 0
    private var cachedCues = emptyList<Cue>()
    fun draw(canvas: Canvas, timeSeconds: Double) {
        val w = canvas.width
        val h = canvas.height
        paint.textSize = w * 90f / 1080f
        if (w != cachedWidth) {
            cachedCues = Subtitles.cues(segments, w * 740f / 1080f) { paint.measureText(it) }
            cachedWidth = w
        }
        val cue = cachedCues.firstOrNull { timeSeconds >= it.start && timeSeconds < it.end } ?: return
        val top = h * 1450f / 1920f
        paint.textAlign = Paint.Align.CENTER
        cue.lines.forEachIndexed { i, line ->
            val baseline = top - paint.fontMetrics.top + i * paint.textSize * 1.2f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = w * 8f / 1080f
            paint.color = Color.BLACK
            paint.setShadowLayer(w / 1080f, w / 1080f, w / 1080f, Color.BLACK)
            canvas.drawText(line, w * 535f / 1080f, baseline, paint)
            paint.clearShadowLayer()
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawText(line, w * 535f / 1080f, baseline, paint)
        }
    }
}
