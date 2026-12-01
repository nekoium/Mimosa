package dev.nekoium.mimosa

import android.content.Context
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

class VideoPreview(context: Context, val player: Player) : FrameLayout(context) {
    private var renderer = SubtitleRenderer(emptyList())
    private val captions = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            renderer.draw(canvas, player.currentPosition / 1000.0)
            if (player.isPlaying) postInvalidateDelayed(33)
        }
    }
    private val observer = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { captions.invalidate() }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) { captions.invalidate() }
    }
    private var segments: List<Segment> = emptyList()
    init {
        contentDescription = "Video preview"
        addView(PlayerView(context).apply {
            this.player = this@VideoPreview.player
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowNextButton(false); setShowPreviousButton(false)
            setShowRewindButton(false); setShowFastForwardButton(false)
            findViewById<View>(androidx.media3.ui.R.id.exo_settings)?.visibility = View.GONE
            setBackgroundColor(android.graphics.Color.BLACK)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(captions, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }
    fun update(value: List<Segment>) {
        if (segments != value) { segments = value; renderer = SubtitleRenderer(value) }
        captions.invalidate()
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); player.addListener(observer) }
    override fun onDetachedFromWindow() { player.removeListener(observer); super.onDetachedFromWindow() }
}
