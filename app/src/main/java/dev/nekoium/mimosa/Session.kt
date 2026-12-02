package dev.nekoium.mimosa

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
    private var modelJob: Job? = null
    private val context get() = getApplication<Application>()
    init {
        modelReady = ModelImport.isReady(context.filesDir)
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
    fun downloadModel() = prepareModel(null)
    fun importModel(uri: Uri) = prepareModel(uri)
    fun pauseModel() { modelJob?.cancel() }

    private fun prepareModel(uri: Uri?) {
        if (stage.isNotEmpty()) return
        stage = if (uri == null) "Downloading model…" else "Importing model…"
        progress = 0f; error = null
        modelJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val worker = coroutineContext
                    var lastStage = ""
                    var lastPercent = -1
                    val update: (String, Float) -> Unit = { label, value ->
                        worker.ensureActive()
                        val percent = (value * 100).toInt()
                        if (label != lastStage || percent != lastPercent) {
                            lastStage = label; lastPercent = percent
                            viewModelScope.launch { stage = label; progress = value }
                        }
                    }
                    if (uri == null) ModelDownload.install(context.filesDir,
                        checkCancelled = { worker.ensureActive() }, progress = update)
                    else {
                        val input = context.contentResolver.openInputStream(uri) ?: throw ModelImportException("Couldn't read the file")
                        input.use { ModelImport.install(it, context.filesDir) { value -> update("Importing model…", value) } }
                        ModelDownload.archive(context.filesDir).delete()
                    }
                }
                modelReady = ModelImport.isReady(context.filesDir)
            } catch (_: CancellationException) {
                // Keep the archive for the next Download tap; extraction cleans its own staging folder.
            } catch (failure: Exception) {
                error = if (uri == null) "Couldn't download the model. Tap Download speech model to retry."
                    else "Couldn't import the model. Choose the Qwen3-ASR 0.6B archive."
            } finally {
                modelReady = ModelImport.isReady(context.filesDir)
                stage = ""; modelJob = null
            }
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
