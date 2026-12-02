package dev.nekoium.mimosa

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class Session(application: Application) : AndroidViewModel(application) {
    var project by mutableStateOf<Project?>(null); private set
    var stage by mutableStateOf(""); private set
    var progress by mutableFloatStateOf(0f); private set
    var error by mutableStateOf<String?>(null); private set
    var output by mutableStateOf<Uri?>(null); private set
    var aspectRatio by mutableFloatStateOf(9f / 16f); private set
    var modelReady by mutableStateOf(false); private set
    private val context get() = getApplication<Application>()
    init {
        modelReady = BuildConfig.BUNDLED_MODEL || ModelImport.isReady(context.filesDir)
        runCatching { Projects.load(context) }.onSuccess { project = it }.onFailure { error = "Couldn't open the transcript" }
        project?.let { readAspect(it.source) }
    }
    private fun readAspect(source: String) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(source)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
            val r = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            val size = Subtitles.outputSize(w,h,r)
            aspectRatio = size.first.toFloat() / size.second
        } catch (_: Exception) { error = "Couldn't open the video" } finally { retriever.release() }
    }
    fun importModel(uri: Uri) {
        if (stage.isNotEmpty()) return
        stage = "Importing model…"; progress = 0f; error = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    var last = -1
                    val input = context.contentResolver.openInputStream(uri) ?: throw ModelImportException("Couldn't read the file")
                    input.use { ModelImport.install(it, context.filesDir) { value ->
                        val percent = (value * 100).toInt()
                        if (percent != last) { last = percent; viewModelScope.launch { progress = value } }
                    } }
                }
                modelReady = BuildConfig.BUNDLED_MODEL || ModelImport.isReady(context.filesDir)
            } catch (failure: Exception) {
                error = "Couldn't import the model. Choose the Qwen3-ASR 0.6B archive."
            } finally { stage = "" }
        }
    }
    fun report(message: String) { error = message }
    fun importVideo(uri: Uri) {
        if (stage.isNotEmpty()) return
        stage = "Importing"; error = null; output = null
        viewModelScope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    // shortcut: replaced imports remain in app storage; reclaim inactive copies when adding daily multi-video use.
                    val file = File(context.filesDir, "video-${System.currentTimeMillis()}.mp4")
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                            ?: throw IllegalStateException("Couldn't read the video")
                        file.path
                    } catch (error: Throwable) { file.delete(); throw error }
                }
                val imported = Project(source, emptyList())
                Projects.save(context, imported)
                project = imported
                readAspect(source)
                recognize()
            } catch (failure: Exception) { stage = ""; error = "Import failed. Try again." }
        }
    }
    fun recognize() {
        if (stage == "Transcribing" || stage == "Exporting") return
        val current = project ?: return
        stage = "Transcribing"; progress = 0f; error = null
        viewModelScope.launch {
            try {
                val segments = withContext(Dispatchers.Default) {
                    Asr.transcribe(context, Uri.fromFile(File(current.source))) { value ->
                        viewModelScope.launch { progress = value }
                    }
                }
                check(segments.isNotEmpty()) { "No speech was detected" }
                val updated = current.copy(segments = segments, revision = current.revision + 1)
                Projects.save(context, updated)
                project = updated
            } catch (failure: Exception) {
                File(context.getExternalFilesDir(null), "failure.txt").writeText(failure.stackTraceToString())
                error = "Transcription failed. Try again."
            } finally { stage = "" }
        }
    }
    fun edit(index: Int, text: String) {
        val current = project ?: return
        if (stage.isNotEmpty()) return
        val segments = current.segments.toMutableList().also { it[index] = it[index].copy(text = text) }
        val updated = current.copy(segments = segments, revision = current.revision + 1)
        try {
            Projects.save(context, updated)
            project = updated; output = null; error = null
        } catch (_: Exception) { error = "Couldn't save the transcript. Try again." }
    }
    fun export() {
        val current = project ?: return
        if (stage.isNotEmpty() || current.segments.isEmpty()) return
        stage = "Exporting"; progress = 0f; error = null; output = null
        try {
            VideoExport.export(context, current, { progress = it / 100f }) { result ->
                stage = ""
                result.onSuccess { output = it }.onFailure {
                    File(context.getExternalFilesDir(null), "export-failure.txt").writeText(it.stackTraceToString())
                    error = "Export failed. Try again."
                }
            }
        } catch (failure: Exception) { stage = ""; error = "Export failed. Try again." }
    }
}
