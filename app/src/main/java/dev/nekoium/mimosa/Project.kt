package dev.nekoium.mimosa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Segment(val start: Double, val end: Double, val original: String, val text: String)
data class Project(val source: String, val segments: List<Segment>, val revision: Int = 0)

object Projects {
    fun save(context: Context, project: Project) {
        val target = File(context.filesDir, "project.json")
        val json = JSONObject().put("source", project.source).put("revision", project.revision)
            .put("segments", JSONArray().also { array -> project.segments.forEach { segment ->
                array.put(JSONObject().put("start", segment.start).put("end", segment.end)
                    .put("original", segment.original).put("text", segment.text))
            } })
        val temp = File(context.filesDir, "project.tmp")
        temp.writeText(json.toString())
        check(temp.renameTo(target)) { "Couldn't save the transcript" }
    }
    fun load(context: Context): Project? {
        val file = File(context.filesDir, "project.json")
        if (!file.exists()) return null
        val json = JSONObject(file.readText())
        val array = json.getJSONArray("segments")
        return Project(json.getString("source"), (0 until array.length()).map {
            val s = array.getJSONObject(it)
            Segment(s.getDouble("start"), s.getDouble("end"), s.getString("original"), s.getString("text"))
        }, json.getInt("revision"))
    }
}
