package app.cinqpyat

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.LocalDate

class App : Application() {
    val store by lazy { Store(File(filesDir, "progress.json")) }
    val speech: Speech by lazy { DeviceSpeech(this) }
    val courses by lazy {
        Lang.entries.associateWith { l -> Course.parse(l, text(l.code), if (l == Lang.RU) text("ru-home") else "") }
    }
    private fun text(name: String) = assets.open("courses/$name.txt").bufferedReader().use { it.readText() }
    fun course(lang: Lang) = courses.getValue(lang)
}

fun today(): Long = LocalDate.now().toEpochDay()

/** Marks a finished lesson: the day counts, and the chapter (or half of it) is done. */
fun LangState.complete(lesson: Lesson, today: Long, measuredPace: Float = pace) {
    lessons++
    days += today
    pace = (pace * 0.75f + measuredPace * 0.25f).coerceIn(0.6f, 2f)
    val c = lesson.chapter ?: return
    if (lesson.finishesChapter) { done += c.id; if (half == c.id) half = null } else half = c.id
}

/** All progress, in one small JSON file on the phone. */
class Store(private val file: File) {
    val langs = Lang.entries.associateWith { LangState().apply { if (it == Lang.RU) { hour = 18; minute = 30 } } }
    var welcomed = false
        private set
    var stressMarks = true
        private set

    /** Read this in a composable to redraw when progress changes. */
    var version by mutableIntStateOf(0)
        private set

    init {
        if (file.exists()) try {
            read(JSONObject(file.readText()))
        } catch (e: Exception) {
            // Keep the unreadable file so nothing is lost for good, and start clean.
            Log.e("Store", "progress unreadable", e)
            file.copyTo(File(file.path + ".broken"), overwrite = true)
        }
    }

    operator fun get(lang: Lang) = langs.getValue(lang)

    fun edit(change: Store.() -> Unit) {
        change()
        // Write beside the real file, then swap: a crash mid-write can't cost anyone their streak.
        val draft = File(file.path + ".new")
        try {
            draft.outputStream().use { it.write(json().toString().toByteArray()); it.fd.sync() }
            Files.move(draft.toPath(), file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
        } catch (e: IOException) {
            Log.e("Store", "progress not saved", e)
        }
        version++
    }

    fun welcome() = edit { welcomed = true }
    fun showStress(on: Boolean) = edit { stressMarks = on }

    private fun json() = JSONObject().put("welcomed", welcomed).put("stress", stressMarks).apply {
        langs.forEach { (lang, s) ->
            put(lang.code, JSONObject()
                .put("on", s.on).put("placed", s.placed).put("heritage", s.heritage).put("hour", s.hour).put("minute", s.minute)
                .put("ability", JSONArray(s.ability.map { it.toDouble() }))
                .put("done", JSONArray(s.done)).put("half", s.half ?: "").put("lessons", s.lessons)
                .put("pace", s.pace.toDouble()).put("days", JSONArray(s.days))
                .put("mem", JSONObject().apply {
                    s.mem.forEach { (id, m) ->
                        put(id, JSONArray().put(m.strength.toDouble()).put(m.due).apply { m.tally.forEach { put(it) } })
                    }
                }))
        }
    }

    private fun read(o: JSONObject) {
        welcomed = o.optBoolean("welcomed")
        stressMarks = o.optBoolean("stress", true)
        langs.forEach { (lang, s) ->
            val j = o.optJSONObject(lang.code) ?: return@forEach
            s.on = j.optBoolean("on"); s.placed = j.optBoolean("placed"); s.heritage = j.optBoolean("heritage")
            s.hour = j.optInt("hour", s.hour); s.minute = j.optInt("minute", s.minute)
            j.optJSONArray("ability")?.let { a -> repeat(4) { i -> s.ability[i] = a.getDouble(i).toFloat() } }
            j.optJSONArray("done")?.let { a -> repeat(a.length()) { s.done += a.getString(it) } }
            s.half = j.optString("half").ifEmpty { null }
            s.lessons = j.optInt("lessons"); s.pace = j.optDouble("pace", 1.0).toFloat()
            j.optJSONArray("days")?.let { a -> repeat(a.length()) { s.days += a.getLong(it) } }
            j.optJSONObject("mem")?.let { m ->
                m.keys().forEach { id ->
                    val a = m.getJSONArray(id)
                    s.mem[id] = Mem(a.getDouble(0).toFloat(), a.getLong(1), IntArray(4) { a.getInt(it + 2) })
                }
            }
        }
    }
}
