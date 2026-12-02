package dev.nekoium.mimosa

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Only model bytes use the network. Partial archives survive pauses, process death and network errors. */
object ModelDownload {
    fun archive(filesDir: File) = File(filesDir, "speech-model.tar.bz2.part")

    fun install(
        filesDir: File, url: String = ModelImport.DOWNLOAD_URL,
        files: List<ModelFile> = ModelImport.FILES, name: String = Asr.MODEL,
        checkCancelled: () -> Unit = {}, progress: (String, Float) -> Unit = { _, _ -> },
    ) {
        val part = archive(filesDir)
        download(url, part, checkCancelled) { progress("Downloading model…", it) }
        checkCancelled()
        progress("Importing model…", 0f)
        try {
            part.inputStream().use { input ->
                ModelImport.install(input, filesDir, files, name) {
                    checkCancelled()
                    progress("Importing model…", it)
                }
            }
        } catch (failure: ModelImportException) {
            // A complete but invalid archive cannot become valid by appending more bytes.
            part.delete()
            throw failure
        }
        part.delete()
    }

    internal fun download(url: String, part: File, checkCancelled: () -> Unit = {}, progress: (Float) -> Unit = {}) {
        var reset = false
        while (true) {
            checkCancelled()
            val existing = part.length()
            val connection = connect(URL(url), existing)
            try {
                val code = connection.responseCode
                if (code == 416) {
                    val total = connection.getHeaderField("Content-Range")?.removePrefix("bytes */")?.toLongOrNull()
                    if (existing > 0 && total == existing) { progress(1f); return }
                    if (reset) throw IOException("Invalid model range")
                    part.delete(); reset = true; continue
                }
                if (code != 200 && code != 206) throw IOException("Model download returned HTTP $code")
                val range = connection.getHeaderField("Content-Range")?.let {
                    Regex("bytes (\\d+)-(\\d+)/(\\d+)").matchEntire(it)
                }?.groupValues?.drop(1)?.map { it.toLongOrNull() }
                val start = if (code == 206) range?.get(0) else 0L
                val end = range?.get(1)
                val total = if (code == 206) range?.get(2) ?: -1L else connection.contentLengthLong
                val length = connection.contentLengthLong
                if (code == 206 && (start != existing || end == null || end < existing || total <= end ||
                        (length >= 0 && length != end - existing + 1))) {
                    if (reset) throw IOException("Invalid model range")
                    part.delete(); reset = true; continue
                }
                // A server that ignores Range must replace the old prefix, never append to it.
                var written = if (code == 206) existing else 0L
                connection.inputStream.use { input ->
                    java.io.FileOutputStream(part, code == 206).use { output ->
                        progress(if (total > 0) written.toFloat() / total else 0f)
                        val buffer = ByteArray(1 shl 16)
                        while (true) {
                            checkCancelled()
                            val count = input.read(buffer)
                            if (count < 0) break
                            checkCancelled()
                            if (total >= 0 && written + count > total) {
                                part.delete()
                                throw IOException("Model download size mismatch")
                            }
                            output.write(buffer, 0, count)
                            written += count
                            progress(if (total > 0) written.toFloat() / total else 0f)
                        }
                    }
                }
                if (total >= 0 && written != total) throw EOFException("Model download interrupted")
                progress(1f)
                return
            } finally { connection.disconnect() }
        }
    }

    private fun connect(source: URL, existing: Long): HttpURLConnection {
        var url = source
        repeat(8) {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 10_000
                setRequestProperty("Accept-Encoding", "identity")
                if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
            }
            try {
                if (connection.responseCode !in listOf(301, 302, 303, 307, 308)) return connection
                val location = connection.getHeaderField("Location") ?: throw IOException("Missing model redirect")
                val next = URL(url, location)
                if (next.protocol !in listOf("http", "https") || (source.protocol == "https" && next.protocol != "https"))
                    throw IOException("Unsafe model redirect")
                url = next
            } catch (failure: Exception) { connection.disconnect(); throw failure }
            connection.disconnect()
        }
        throw IOException("Too many model redirects")
    }
}
