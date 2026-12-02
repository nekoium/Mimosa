package dev.nekoium.mimosa

import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Opt-in acceptance test: needs an unconfigured app and a synthetic fixture in external app files. */
@RunWith(AndroidJUnit4::class)
class ModelSetupDeviceTest {
    @Test fun downloadPauseResumeAndSyntheticTranscriptionExport() {
        val proxyPort = InstrumentationRegistry.getArguments().getString("downloadProxyPort")?.toInt()
        val previousProxy = java.net.ProxySelector.getDefault()
        if (proxyPort != null) java.net.ProxySelector.setDefault(object : java.net.ProxySelector() {
            override fun select(uri: java.net.URI) = listOf(java.net.Proxy(java.net.Proxy.Type.HTTP,
                java.net.InetSocketAddress("127.0.0.1", proxyPort)))
            override fun connectFailed(uri: java.net.URI, address: java.net.SocketAddress, failure: java.io.IOException) = Unit
        })
        try {
            if (InstrumentationRegistry.getArguments().getString("syntheticOnly") == "true") {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                assertTrue("Install the model before running this test", ModelImport.isReady(context.filesDir))
                verifySyntheticTranscriptionExport(0, false)
            } else runSetupAcceptance()
        } finally {
            if (proxyPort != null) java.net.ProxySelector.setDefault(previousProxy)
        }
    }

    private fun runSetupAcceptance() {
        if (InstrumentationRegistry.getArguments().getString("headless") == "true") {
            sessionDownloadPauseResumeWithoutUi()
            return
        }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val evidence = context.getExternalFilesDir(null)!!
        val projectBefore = File(context.filesDir, "project.json").takeIf { it.exists() }?.readBytes()
        assertFalse("Run only before model setup", ModelImport.isReady(context.filesDir))
        context.startActivity(context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertNotNull(device.wait(Until.findObject(By.text("Download speech model")), 15000))
        assertTrue(device.hasObject(By.text("Import model from file")))
        assertTrue(device.hasObject(By.desc("Model file help")))
        assertFalse(device.hasObject(By.text("Download in browser")))
        assertTrue(device.takeScreenshot(File(evidence, "v003-setup.png")))
        device.findObject(By.desc("Model file help")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Download in browser")), 5000))
        assertTrue(device.hasObject(By.textContains("~879 MB")))
        assertTrue(device.takeScreenshot(File(evidence, "v003-model-help.png")))
        device.click(device.displayWidth / 2, 160)
        assertTrue(device.wait(Until.gone(By.text("Download in browser")), 5000))
        device.findObject(By.desc("Model file help")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Download in browser")), 5000))
        device.pressBack()
        assertTrue(device.wait(Until.gone(By.text("Download in browser")), 5000))
        device.findObject(By.text("Download speech model")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Downloading model…")), 10000))
        val part = ModelDownload.archive(context.filesDir)
        val deadline = SystemClock.elapsedRealtime() + 60000
        while (part.length() < 1_000_000 && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(250)
        assertTrue("Real model download did not start", part.length() > 0)
        assertTrue(device.takeScreenshot(File(evidence, "v003-downloading.png")))
        device.findObject(By.text("Pause")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Download speech model")), 20000))
        val pausedBytes = part.length()
        assertTrue(pausedBytes > 0)
        SystemClock.sleep(1000)
        assertEquals(pausedBytes, part.length())
        assertTrue(device.takeScreenshot(File(evidence, "v003-paused.png")))
        device.findObject(By.text("Download speech model")).click()
        assertTrue(device.wait(Until.hasObject(By.text("Downloading model…")), 10000))
        val installDeadline = SystemClock.elapsedRealtime() + 20 * 60_000
        var importingSeen = false
        while (!ModelImport.isReady(context.filesDir) && SystemClock.elapsedRealtime() < installDeadline) {
            if (!importingSeen && device.hasObject(By.text("Importing model…"))) {
                importingSeen = true
                device.takeScreenshot(File(evidence, "v003-importing.png"))
            }
            if (device.hasObject(By.text("Couldn't download the model. Tap Download speech model to retry.")))
                error("Download failed; inspect network and app state")
            SystemClock.sleep(1000)
        }
        assertTrue("Model install timed out", ModelImport.isReady(context.filesDir))
        SystemClock.sleep(2000)
        assertFalse(part.exists())
        assertFalse(device.hasObject(By.text("Download speech model")))
        assertTrue(device.takeScreenshot(File(evidence, "v003-ready.png")))
        assertArrayEquals(projectBefore, File(context.filesDir, "project.json").takeIf { it.exists() }?.readBytes())

        verifySyntheticTranscriptionExport(pausedBytes, importingSeen)
    }

    /** Explicit fallback for a locked display; does not replace the visual setup acceptance above. */
    private fun sessionDownloadPauseResumeWithoutUi() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val projectBefore = File(context.filesDir, "project.json").takeIf { it.exists() }?.readBytes()
        assertFalse("Run only before model setup", ModelImport.isReady(context.filesDir))
        lateinit var session: Session
        instrumentation.runOnMainSync {
            session = Session(context.applicationContext as android.app.Application)
            session.downloadModel()
        }
        val part = ModelDownload.archive(context.filesDir)
        val deadline = SystemClock.elapsedRealtime() + 60000
        while (part.length() < 1_000_000 && SystemClock.elapsedRealtime() < deadline && session.error == null) SystemClock.sleep(250)
        assertNull(session.error)
        assertTrue("Real model download did not start", part.length() > 0)
        instrumentation.runOnMainSync { session.pauseModel() }
        val pauseDeadline = SystemClock.elapsedRealtime() + 20000
        while (session.stage.isNotEmpty() && SystemClock.elapsedRealtime() < pauseDeadline) SystemClock.sleep(100)
        assertEquals("", session.stage)
        val pausedBytes = part.length()
        SystemClock.sleep(1000)
        assertEquals(pausedBytes, part.length())
        instrumentation.runOnMainSync { session.downloadModel() }
        val installDeadline = SystemClock.elapsedRealtime() + 20 * 60_000
        var importingSeen = false
        while (session.stage.isNotEmpty() && SystemClock.elapsedRealtime() < installDeadline) {
            importingSeen = importingSeen || session.stage == "Importing model…"
            SystemClock.sleep(1000)
        }
        assertNull(session.error)
        assertTrue(session.modelReady)
        assertFalse(part.exists())
        assertArrayEquals(projectBefore, File(context.filesDir, "project.json").takeIf { it.exists() }?.readBytes())
        verifySyntheticTranscriptionExport(pausedBytes, importingSeen)
    }

    private fun verifySyntheticTranscriptionExport(pausedBytes: Long, importingSeen: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val evidence = context.getExternalFilesDir(null)!!
        val part = ModelDownload.archive(context.filesDir)
        val fixture = File(evidence, "v003-synthetic.mp4")
        assertTrue("Push a synthetic spoken video before running", fixture.isFile)
        val segments = Asr.transcribe(context, Uri.fromFile(fixture)) { }
        assertTrue("No real speech recognized", segments.any { it.text.contains("speech", ignoreCase = true) })
        val finished = CountDownLatch(1)
        var result: Result<Uri>? = null
        instrumentation.runOnMainSync {
            VideoExport.export(context, Project(fixture.path, segments, 900003), {}) {
                result = it; finished.countDown()
            }
        }
        assertTrue("Export timed out", finished.await(240, TimeUnit.SECONDS))
        val output = result!!.getOrThrow()
        try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, output)
                assertTrue(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() > 1000)
                assertNotNull(retriever.getFrameAtTime(2_000_000))
            } finally { retriever.release() }
            context.contentResolver.openInputStream(output)!!.use { input ->
                File(evidence, "v003-export.mp4").outputStream().use { input.copyTo(it) }
            }
            File(evidence, "v003-acceptance.json").writeText(JSONObject()
                .put("status", "passed").put("pausedBytes", pausedBytes).put("importStageSeen", importingSeen)
                .put("archiveDeleted", !part.exists()).put("projectPreserved", true)
                .put("recognizedText", segments.joinToString(" ") { it.text }).put("exportDecoded", true).toString(2))
        } finally {
            context.contentResolver.delete(output, null, null)
            fixture.delete()
        }
    }
}
