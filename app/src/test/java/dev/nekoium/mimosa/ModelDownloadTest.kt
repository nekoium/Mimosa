package dev.nekoium.mimosa

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CancellationException

class ModelDownloadTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer().apply { start() }
    private val url get() = server.url("/model").toString()
    private val part get() = ModelDownload.archive(tmp.root)
    private val bytes = ByteArray(200_000) { (it % 251).toByte() }
    @After fun stop() { server.shutdown() }
    private fun response(data: ByteArray = bytes) = MockResponse().setBody(Buffer().write(data))
    private fun range(start: Int) = response(bytes.copyOfRange(start, bytes.size)).setResponseCode(206)
        .setHeader("Content-Range", "bytes $start-${bytes.lastIndex}/${bytes.size}")

    @Test fun followsCrossHostRedirectsAndResumesWithRange() {
        part.writeBytes(bytes.copyOf(12345))
        server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/second"))
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://127.0.0.1:${server.port}/final"))
        server.enqueue(range(12345))
        ModelDownload.download(url, part)
        repeat(3) { assertEquals("bytes=12345-", server.takeRequest().getHeader("Range")) }
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun rangeIgnoredWith200ReplacesInsteadOfAppending() {
        part.writeBytes(bytes.copyOf(999))
        server.enqueue(response())
        ModelDownload.download(url, part)
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun wrongRangeResetsAndRequestsFreshCopy() {
        part.writeBytes(bytes.copyOf(999))
        server.enqueue(range(998)); server.enqueue(response())
        ModelDownload.download(url, part)
        assertEquals("bytes=999-", server.takeRequest().getHeader("Range"))
        assertNull(server.takeRequest().getHeader("Range"))
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun rangeSizeMismatchResets() {
        part.writeBytes(bytes.copyOf(999))
        server.enqueue(range(999).setHeader("Content-Range", "bytes 999-${bytes.lastIndex - 1}/${bytes.size}"))
        server.enqueue(response())
        ModelDownload.download(url, part)
        assertArrayEquals(bytes, part.readBytes())
        assertEquals(2, server.requestCount)
    }

    @Test fun oversizedPartialResetsOn416() {
        part.writeBytes(bytes + byteArrayOf(1))
        server.enqueue(MockResponse().setResponseCode(416).setHeader("Content-Range", "bytes */${bytes.size}"))
        server.enqueue(response())
        ModelDownload.download(url, part)
        assertEquals(2, server.requestCount)
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun completePartialIsReusedOn416() {
        part.writeBytes(bytes)
        server.enqueue(MockResponse().setResponseCode(416).setHeader("Content-Range", "bytes */${bytes.size}"))
        ModelDownload.download(url, part)
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun pauseKeepsPartialAndRetryResumes() {
        server.enqueue(response())
        var cancel = false
        assertThrows(CancellationException::class.java) {
            ModelDownload.download(url, part, { if (cancel) throw CancellationException() }) { if (it > 0) cancel = true }
        }
        assertTrue(part.length() in 1 until bytes.size.toLong())
        val prefix = part.length().toInt()
        server.enqueue(range(prefix))
        ModelDownload.download(url, part)
        server.takeRequest()
        assertEquals("bytes=$prefix-", server.takeRequest().getHeader("Range"))
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun interruptedResponseKeepsPrefixForRetry() {
        server.enqueue(response().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertThrows(IOException::class.java) { ModelDownload.download(url, part) }
        assertTrue(part.length() in 1 until bytes.size.toLong())
        server.enqueue(range(part.length().toInt()))
        ModelDownload.download(url, part)
        assertArrayEquals(bytes, part.readBytes())
    }

    private fun archive(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(out)).use { tar ->
            tar.putArchiveEntry(TarArchiveEntry("model/a.onnx").also { it.size = data.size.toLong() })
            tar.write(data); tar.closeArchiveEntry()
        }
        return out.toByteArray()
    }
    private val spec get() = listOf(ModelFile("a.onnx", bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }))

    @Test fun successfulInstallVerifiesAndDeletesArchiveAndStaging() {
        server.enqueue(response(archive(bytes)))
        val stages = mutableSetOf<String>()
        ModelDownload.install(tmp.root, url, spec, "model") { stage, _ -> stages += stage }
        assertTrue(ModelImport.isReady(tmp.root, spec, "model"))
        assertEquals(setOf("Downloading model…", "Importing model…"), stages)
        assertFalse(part.exists())
        assertFalse(java.io.File(tmp.root, "model.import").exists())
    }

    @Test fun checksumFailureDeletesCorruptArchiveAndStagingPreservesExistingModel() {
        val target = java.io.File(tmp.root, "model/a.onnx").apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        server.enqueue(response(archive(bytes.copyOf().also { it[0] = 99 })))
        assertThrows(ModelImportException::class.java) { ModelDownload.install(tmp.root, url, spec, "model") }
        assertArrayEquals(bytes, target.readBytes())
        assertFalse(part.exists())
        assertFalse(java.io.File(tmp.root, "model.import").exists())
    }

    @Test fun cancelledImportKeepsArchiveButCleansStaging() {
        server.enqueue(response(archive(bytes)))
        var cancel = false
        assertThrows(CancellationException::class.java) {
            ModelDownload.install(tmp.root, url, spec, "model",
                { if (cancel) throw CancellationException() }) { stage, value -> if (stage == "Importing model…" && value > 0) cancel = true }
        }
        assertTrue(part.exists())
        assertFalse(java.io.File(tmp.root, "model").exists())
        assertFalse(java.io.File(tmp.root, "model.import").exists())
    }

    @Test fun redirectLoopAndHttpErrorsKeepPartial() {
        part.writeBytes(bytes.copyOf(99))
        repeat(8) { server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/model")) }
        assertThrows(IOException::class.java) { ModelDownload.download(url, part) }
        assertEquals(99L, part.length())
        server.enqueue(MockResponse().setResponseCode(503))
        assertThrows(IOException::class.java) { ModelDownload.download(url, part) }
        assertEquals(99L, part.length())
    }
}
