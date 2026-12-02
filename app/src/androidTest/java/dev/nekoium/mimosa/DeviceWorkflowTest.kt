package dev.nekoium.mimosa

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Exercise actual accessibility edits, save/preview invalidation, hardware export, and reopening. */
@RunWith(AndroidJUnit4::class)
class DeviceWorkflowTest {
    @Test fun editsPreviewAndSuccessiveExports() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        assertEquals(PackageManager.PERMISSION_GRANTED, context.packageManager.checkPermission("android.permission.INTERNET", context.packageName))
        assertEquals("Mimosa",context.packageManager.getApplicationLabel(context.applicationInfo).toString())
        val original = Projects.load(context) ?: error("Import and transcribe the real vlog before this test")
        assertTrue(original.segments.any { it.text.contains("MVP") && it.text.contains("available") })
        val clean = original.segments.first().original.replace("感觉非常的不是", "感觉非常的不适")
        val paint = Paint().apply { textSize = 90f; typeface = Typeface.create("sans-serif",Typeface.NORMAL) }
        val rawSegment = original.segments.first().let { it.copy(text = it.original) }
        val cues = Subtitles.cues(listOf(rawSegment),740f,paint::measureText)
        assertTrue("Chinese word split across lines",cues.flatMap { it.lines }.any { it.contains("忧虑") })
        assertTrue(cues.first().lines.last().endsWith("。"))
        val evidence = context.getExternalFilesDir(null)!!
        evidence.listFiles { file -> file.name.matches(Regex("export-\\d+\\.json")) }?.forEach { file ->
            val previous = JSONObject(file.readText())
            if (previous.getString("editedText").startsWith("EDIT_A ") || previous.getString("editedText").startsWith("EDIT_B ")) {
                // MediaStore denies access to old test URIs once their rows have already been removed.
                try { context.contentResolver.delete(Uri.parse(previous.getString("uri")),null,null) } catch (_: SecurityException) { }
            }
        }
        val records = JSONArray()
        val temporaryUris = mutableListOf<Uri>()
        fun node(description: String? = null, text: String? = null): AccessibilityNodeInfo? {
            fun search(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
                if (description != null && root.contentDescription?.toString() == description || text != null && root.text?.toString() == text) return root
                for (i in 0 until root.childCount) root.getChild(i)?.let { child -> search(child)?.let { return it } }
                return null
            }
            return instrumentation.uiAutomation.rootInActiveWindow?.let(::search)
        }
        fun setText(text: String) {
            repeat(5) {
                val arguments = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text) }
                val changed = node(description = "Transcript segment 1")?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,arguments) == true
                instrumentation.waitForIdleSync()
                if (changed && Projects.load(context)!!.segments.first().text == text) return
                SystemClock.sleep(150)
            }
            error("Transcript accessibility edit was not saved")
        }
        fun launch() {
            context.startActivity(context.packageManager.getLaunchIntentForPackage(context.packageName)!!
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            assertNotNull(device.wait(Until.findObject(By.desc("Transcript segment 1")), 15000))
            device.waitForIdle(1000)
            assertTrue(device.hasObject(By.text("Mimosa")))
            assertTrue(device.hasObject(By.text("Transcript")))
            assertTrue(device.hasObject(By.text("Change video")))
        }
        fun editAndExport(name: String, text: String) {
            device.waitForIdle(1000)
            setText(text)
            assertTrue(device.wait(Until.gone(By.text("Video saved")),10000))
            assertEquals(text, Projects.load(context)!!.segments.first().text)
            assertEquals(original.segments.first().original, Projects.load(context)!!.segments.first().original)
            if (device.hasObject(By.desc("Play"))) {
                node(description = "Video preview")?.let { preview ->
                    val bounds = Rect().also(preview::getBoundsInScreen)
                    device.click(bounds.left + 20,bounds.top + 20)
                }
            }
            SystemClock.sleep(400)
            assertTrue(device.takeScreenshot(File(evidence,"test-edit-$name.png")))
            val revision = Projects.load(context)!!.revision
            val exportBounds = Rect().also { node(text = "Export video")!!.getBoundsInScreen(it) }
            device.click(exportBounds.centerX(),exportBounds.centerY())
            assertTrue(device.wait(Until.hasObject(By.text("Exporting")),10000))
            assertTrue(device.takeScreenshot(File(evidence,"test-exporting-$name.png")))
            assertTrue("Video export did not finish: $name", device.wait(Until.hasObject(By.text("Video saved")), 240000))
            val export = JSONObject(File(evidence,"export-$revision.json").readText())
            assertEquals(revision,export.getInt("revision"))
            assertTrue(export.getLong("bytes") < 100_000_000)
            assertTrue(export.getString("editedText").startsWith(text))
            val uri = Uri.parse(export.getString("uri"))
            context.contentResolver.openInputStream(uri)!!.use { input -> File(evidence,"sample-$name.mp4").outputStream().use { input.copyTo(it) } }
            records.put(export.put("sample","sample-$name.mp4"))
            assertTrue(device.takeScreenshot(File(evidence,"test-export-$name.png")))
            if (name != "final") temporaryUris += uri
        }
        launch()
        editAndExport("a", "EDIT_A $clean")
        editAndExport("b", "EDIT_B $clean")
        val reopened = Projects.load(context)!!
        launch()
        assertEquals(reopened, Projects.load(context))
        assertEquals("EDIT_B $clean", node(description = "Transcript segment 1")!!.text.toString())
        assertTrue(device.takeScreenshot(File(evidence,"test-reopen.png")))
        editAndExport("final", clean)
        val saved = Projects.load(context)!!
        temporaryUris.forEach { uri ->
            try { context.contentResolver.delete(uri,null,null) } catch (_: SecurityException) { }
        }
        File(evidence,"device-workflow.json").writeText(JSONObject().put("status","passed")
            .put("source",saved.source).put("revision",saved.revision).put("exports",records)
            .put("internetPermission","granted-model-download-only").put("reopenedText",clean).toString(2))
    }
}
