package dev.nekoium.mimosa

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

class ModelImportTest {
    @get:Rule val tmp = TemporaryFolder()
    private val name = "model"
    private val a = "alpha".toByteArray()
    private val b = "beta-token".toByteArray()
    private fun spec(path: String, data: ByteArray) =
        ModelFile(path, data.size.toLong(), MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) })
    private val specs = listOf(spec("a.onnx", a), spec("tokenizer/b.txt", b))

    private fun archive(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(out)).use { tar ->
            for ((path, data) in entries) {
                tar.putArchiveEntry(TarArchiveEntry(path).also { it.size = data.size.toLong() })
                tar.write(data); tar.closeArchiveEntry()
            }
        }
        return out.toByteArray()
    }
    private val good get() = listOf("$name/a.onnx" to a, "$name/README.md" to "x".toByteArray(), "$name/tokenizer/b.txt" to b)
    private fun install(data: ByteArray, dir: File = tmp.root) = ModelImport.install(data.inputStream(), dir, specs, name)
    private fun assertNoStaging() = assertFalse(File(tmp.root, "$name.import").exists())

    @Test fun extractsAndStripsTopLevel() {
        val progress = mutableListOf<Float>()
        ModelImport.install(archive(good).inputStream(), tmp.root, specs, name) { progress += it }
        assertArrayEquals(a, File(tmp.root, "$name/a.onnx").readBytes())
        assertArrayEquals(b, File(tmp.root, "$name/tokenizer/b.txt").readBytes())
        assertFalse(File(tmp.root, "$name/README.md").exists())
        assertEquals(1f, progress.last(), 0f)
        assertTrue(ModelImport.isReady(tmp.root, specs, name))
        assertNoStaging()
    }

    @Test fun rejectsPathTraversal() {
        val bad = archive(good + ("$name/../../evil.txt" to "x".toByteArray()))
        assertThrows(ModelImportException::class.java) { install(bad, tmp.newFolder("files")) }
        assertFalse(File(tmp.root, "evil.txt").exists())
        assertFalse(ModelImport.isReady(File(tmp.root, "files"), specs, name))
    }

    @Test fun rejectsChecksumMismatch() {
        val bad = archive(listOf("$name/a.onnx" to "alphA".toByteArray(), "$name/tokenizer/b.txt" to b))
        assertThrows(ModelImportException::class.java) { install(bad) }
        assertFalse(File(tmp.root, name).exists()); assertNoStaging()
    }

    @Test fun rejectsSizeMismatch() {
        val bad = archive(listOf("$name/a.onnx" to a + 1, "$name/tokenizer/b.txt" to b))
        assertThrows(ModelImportException::class.java) { install(bad) }
        assertFalse(File(tmp.root, name).exists()); assertNoStaging()
    }

    @Test fun rejectsMissingFileAndLeavesExistingModelUntouchedOnFailureToStage() {
        assertThrows(ModelImportException::class.java) { install(archive(listOf("$name/a.onnx" to a))) }
        assertFalse(File(tmp.root, name).exists()); assertNoStaging()
    }

    @Test fun rejectsNonArchive() {
        assertThrows(ModelImportException::class.java) { install("not an archive".toByteArray()) }
        assertNoStaging()
    }

    @Test fun readyDetection() {
        assertFalse(ModelImport.isReady(tmp.root, specs, name))
        install(archive(good))
        assertTrue(ModelImport.isReady(tmp.root, specs, name))
        File(tmp.root, "$name/a.onnx").writeBytes("sh".toByteArray())
        assertFalse(ModelImport.isReady(tmp.root, specs, name))
        File(tmp.root, "$name/a.onnx").delete()
        assertFalse(ModelImport.isReady(tmp.root, specs, name))
    }

    @Test fun manifestMatchesDocs() {
        val json = File("../docs/model-manifest.json").readText()
        for (f in ModelImport.FILES) { assertTrue(f.path, json.contains("\"${f.path}\"")); assertTrue(json.contains(f.sha256)); assertTrue(json.contains(f.bytes.toString())) }
        assertEquals(6, ModelImport.FILES.size)
    }
}
