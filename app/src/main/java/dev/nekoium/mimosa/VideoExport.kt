package dev.nekoium.mimosa

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import androidx.media3.effect.TextureOverlay
import org.json.JSONObject
import java.io.File

object VideoExport {
    fun export(context: Context, project: Project, progress: (Int) -> Unit, complete: (Result<Uri>) -> Unit) {
        val uri = Uri.fromFile(File(project.source))
        val metadata = MediaMetadataRetriever()
        val duration: Double
        val size: Pair<Int, Int>
        try {
            metadata.setDataSource(context, uri)
            duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble() / 1000
            size = Subtitles.outputSize(
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt(),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt(),
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0)
        } finally { metadata.release() }
        val handler = Handler(Looper.getMainLooper())
        val started = System.currentTimeMillis()
        fun attempt(retry: Boolean) {
            val output = File(context.getExternalFilesDir(null), "export-${project.revision}-${System.currentTimeMillis()}.mp4")
            val renderer = SubtitleRenderer(project.segments)
            val overlay = object : CanvasOverlay(true) {
                override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
                    canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    renderer.draw(canvas, presentationTimeUs / 1_000_000.0)
                }
            }
            val gain = ChannelMixingAudioProcessor().apply {
                for (channels in 1..2) putChannelMixingMatrix(ChannelMixingMatrix.create(channels,channels).scaleBy(1.5f))
            }
            val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setEffects(Effects(listOf(gain), listOf(
                    Presentation.createForWidthAndHeight(size.first, size.second, Presentation.LAYOUT_SCALE_TO_FIT),
                    OverlayEffect(listOf<TextureOverlay>(overlay))
                ))).build()
            var finished = false
            val bitrate = Subtitles.videoBitrate(duration, retry)
            val encoder = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(bitrate).build())
                .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(128_000).build())
                .build()
            val transformer = Transformer.Builder(context)
                .setAudioMimeType(MimeTypes.AUDIO_AAC).setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoder).setPortraitEncodingEnabled(true)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        finished = true
                        if (output.length() >= 100_000_000) {
                            output.delete()
                            if (!retry) {
                                try { attempt(true) } catch (error: Throwable) { complete(Result.failure(error)) }
                            } else complete(Result.failure(IllegalStateException("Export exceeds 100 MB")))
                            return
                        }
                        try {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(output.path)
                                val actual = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble() / 1000
                                check(kotlin.math.abs(actual - duration) < .1) { "Export duration is incomplete" }
                                check(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") { "The export has no audio track" }
                            } finally { retriever.release() }
                            val fileName = "Vlog-${System.currentTimeMillis()}.mp4"
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/VlogSubtitles")
                                put(MediaStore.Video.Media.IS_PENDING, 1)
                            }
                            val destination = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
                            try {
                                context.contentResolver.openOutputStream(destination)!!.use { out -> output.inputStream().use { it.copyTo(out) } }
                                context.contentResolver.update(destination, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                            } catch (error: Throwable) {
                                context.contentResolver.delete(destination, null, null)
                                throw error
                            }
                            File(context.getExternalFilesDir(null), "export-${project.revision}.json").writeText(JSONObject()
                                .put("revision", project.revision).put("fileName", fileName).put("uri", destination.toString())
                                .put("bytes", output.length()).put("duration", duration).put("width", size.first).put("height", size.second)
                                .put("bitrate", bitrate).put("elapsedMs", System.currentTimeMillis() - started)
                                .put("editedText", project.segments.joinToString("\n") { it.text }).toString(2))
                            output.delete()
                            complete(Result.success(destination))
                        } catch (error: Throwable) { output.delete(); complete(Result.failure(error)) }
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        finished = true; output.delete(); complete(Result.failure(exportException))
                    }
                }).build()
            transformer.start(item, output.path)
            handler.post(object : Runnable {
                override fun run() {
                    if (finished) return
                    val holder = ProgressHolder()
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress(holder.progress)
                    handler.postDelayed(this, 500)
                }
            })
        }
        try { attempt(false) } catch (error: Throwable) { complete(Result.failure(error)) }
    }
}
