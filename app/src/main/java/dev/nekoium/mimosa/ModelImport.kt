package dev.nekoium.mimosa

import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class ModelFile(val path: String, val bytes: Long, val sha256: String)

class ModelImportException(message: String) : Exception(message)

object ModelImport {
    const val DOWNLOAD_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2"

    // Mirrors docs/model-manifest.json.
    val FILES = listOf(
        ModelFile("conv_frontend.onnx", 44148281, "d22dc4423e0940e49884e903d2ea2f7e5567c14fc1aed97e4e26d6b8f208ef9e"),
        ModelFile("decoder.int8.onnx", 755914231, "4f6885be5959ae26af3089d38ee7972c5fafbeeb1cf8d5e76eab6d8b61ca5771"),
        ModelFile("encoder.int8.onnx", 182491662, "60748d3e6744a57c9c91e1b17424a6c2990567e8adceb0783940c03ed98fa9d9"),
        ModelFile("tokenizer/merges.txt", 1671853, "8831e4f1a044471340f7c0a83d7bd71306a5b867e95fd870f74d0c5308a904d5"),
        ModelFile("tokenizer/tokenizer_config.json", 12487, "4942d005604266809309cabc9f4e9cb89ce855d59b14681fdc0e1cc62ea26c4c"),
        ModelFile("tokenizer/vocab.json", 2776833, "ca10d7e9fb3ed18575dd1e277a2579c16d108e32f27439684afa0e10b1440910"),
    )

    fun directory(filesDir: File) = File(filesDir, Asr.MODEL)

    /** Cheap check run on every start: all files exist with the exact size. Hashes are verified at import. */
    fun isReady(filesDir: File, files: List<ModelFile> = FILES, name: String = Asr.MODEL): Boolean {
        val dir = File(filesDir, name)
        return files.all { File(dir, it.path).let { f -> f.isFile && f.length() == it.bytes } }
    }

    /**
     * Streams a .tar.bz2 into a staging folder, checks every file, then renames the folder into place.
     * The staging folder is removed on success and failure.
     */
    fun install(
        archive: InputStream, filesDir: File, files: List<ModelFile> = FILES, name: String = Asr.MODEL,
        progress: (Float) -> Unit = {},
    ) {
        val staging = File(filesDir, "$name.import")
        staging.deleteRecursively()
        try {
            if (!staging.mkdirs()) throw ModelImportException("Couldn't prepare storage")
            extract(archive, staging, files, progress)
            val target = File(filesDir, name)
            target.deleteRecursively()
            if (!staging.renameTo(target)) throw ModelImportException("Couldn't install the model")
        } finally { staging.deleteRecursively() }
    }

    private fun extract(archive: InputStream, staging: File, files: List<ModelFile>, progress: (Float) -> Unit) {
        val expected = files.associateBy { it.path }
        val done = HashSet<String>()
        val total = files.sumOf { it.bytes }.toFloat()
        var written = 0L
        val root = staging.canonicalFile
        try {
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(archive, 1 shl 16), true)).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    val parts = entry.name.split('/').filter { it.isNotEmpty() && it != "." }
                    if (entry.name.startsWith("/") || entry.name.contains(92.toChar()) || ".." in parts)
                        throw ModelImportException("Unsafe path in archive")
                    if (!entry.isFile || parts.size < 2) continue
                    val relative = parts.drop(1).joinToString("/")
                    val spec = expected[relative] ?: continue
                    if (!done.add(relative)) throw ModelImportException("Duplicate file in archive")
                    val out = File(root, relative).canonicalFile
                    if (!out.path.startsWith(root.path + File.separator)) throw ModelImportException("Unsafe path in archive")
                    out.parentFile!!.mkdirs()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var size = 0L
                    out.outputStream().use { sink ->
                        val buffer = ByteArray(1 shl 16)
                        while (true) {
                            val n = tar.read(buffer)
                            if (n < 0) break
                            size += n
                            if (size > spec.bytes) throw ModelImportException("File size mismatch")
                            digest.update(buffer, 0, n); sink.write(buffer, 0, n)
                            written += n
                            progress(written / total)
                        }
                    }
                    if (size != spec.bytes) throw ModelImportException("File size mismatch")
                    if (digest.digest().joinToString("") { "%02x".format(it) } != spec.sha256) throw ModelImportException("Checksum mismatch")
                }
            }
        } catch (e: ModelImportException) { throw e
        } catch (e: java.io.IOException) { throw ModelImportException("Couldn't read the archive") }
        if (done.size != files.size) throw ModelImportException("Archive is missing model files")
    }
}
