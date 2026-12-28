package app.cinqpyat

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import kotlin.math.roundToInt

/** What the AI wrote can't be used, and why, in words it can act on. */
class Rejected(val problems: List<String>, val draft: String = "") : Exception(problems.joinToString("; "))

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it).trim() }.filter { it.isNotEmpty() }
private fun JSONObject.text(key: String) = optString(key).trim()

// ---------------------------------------------------------------- Exercises and what they leave behind

/** How an exercise is answered, and the skill it counts towards. */
enum class Way(val skill: Skill, val ask: String) {
    CHOOSE(Skill.READ, "Choose"), FILL(Skill.WRITE, "Fill the gap"), BUILD(Skill.WRITE, "Put it together"),
    REWRITE(Skill.WRITE, "Write it"), HEAR(Skill.LISTEN, "Write what you hear"), SAY(Skill.SPEAK, "Say it aloud");
}

enum class Sort(val card: String) { GRAMMAR("grammar"), WORD("vocab"), PHRASE("phrase") }

/** The word, phrase or grammar point an exercise is really about. */
data class Point(val sort: Sort, val text: String, val english: String) {
    val key get() = text.spoken().lowercase().trim()

    companion object {
        fun of(o: JSONObject?): Point? {
            val text = o?.text("text").orEmpty().ifEmpty { return null }
            val sort = when (o!!.text("kind").lowercase()) { "grammar" -> Sort.GRAMMAR; "word" -> Sort.WORD; else -> Sort.PHRASE }
            return Point(sort, text.take(240), o.text("en").ifEmpty { return null }.take(400))
        }
    }
}

data class Exercise(
    val way: Way, val prompt: String, val answer: String, val options: List<String> = emptyList(),
    val why: String = "", val hint: String = "", val point: Point? = null,
) {
    fun json(): JSONObject = JSONObject().put("type", way.name.lowercase()).put("prompt", prompt).put("answer", answer)
        .put("options", JSONArray(options)).put("why", why).put("hint", hint)
        .apply { point?.let { put("tests", JSONObject().put("kind", it.sort.name.lowercase()).put("text", it.text).put("en", it.english)) } }

    companion object {
        fun of(o: JSONObject): Exercise? {
            val way = Way.entries.firstOrNull { it.name.equals(o.text("type"), true) } ?: return null
            return Exercise(way, o.text("prompt"), o.text("answer"), o.optJSONArray("options").strings(), o.text("why"), o.text("hint"), Point.of(o.optJSONObject("tests")))
        }

        /** For something met outside an exercise, such as a word looked up in an article. */
        fun recall(p: Point, lang: Lang) = Exercise(Way.REWRITE, "Write in ${lang.title}: ${p.english}", p.text, hint = "It starts with “${p.text.take(2)}”.", point = p)
    }
}

/** Something the learner found hard. It comes back until it lasts, in a new sentence whenever one has been written. */
class Hard(val point: Point, val first: Exercise, val turns: MutableList<Exercise> = mutableListOf(), var strength: Float = 1f, var due: Long = 0, var times: Int = 0) {
    val next get() = turns.firstOrNull() ?: first
    val last get() = due - strength.roundToInt().coerceAtLeast(1)

    fun answer(right: Boolean, today: Long) {
        times++
        strength = if (!right) maxOf(1f, strength * 0.3f) else if (today >= due) minOf(180f, strength * 2.3f) else strength
        due = today + strength.roundToInt().coerceAtLeast(1)
        if (turns.isNotEmpty()) turns.removeAt(0)
    }

    companion object { const val LASTING = 45f }
}

// ---------------------------------------------------------------- A lesson

data class Said(val who: String, val text: String, val english: String)
data class Pattern(val name: String, val explain: String, val quotes: List<String>, val trap: String)
data class Finish(val skill: Skill, val task: String, val must: List<String>, val hints: List<String>, val model: String, val modelEnglish: String)

/** A lesson the AI wrote: something happens, one pattern in it is noticed and practised, then the learner uses it. */
class Written(
    val title: String, val english: String, val canDo: String, val picture: String, val setup: String, val piece: List<Said>,
    val question: Question, val pattern: Pattern, val phrases: List<Point>, val exercises: List<Exercise>, val finish: Finish,
) {
    companion object {
        fun parse(o: JSONObject): Written = Written(
            o.text("title"), o.text("title_en"), o.text("can_do"), o.text("picture").takeIf { it in pictureNames } ?: "book", o.text("setup"),
            o.optJSONArray("piece").objects().map { Said(it.text("who"), it.text("text"), it.text("en")) },
            (o.optJSONObject("question") ?: JSONObject()).let { Question(it.text("q"), it.text("right"), it.optJSONArray("wrong").strings()) },
            (o.optJSONObject("pattern") ?: JSONObject()).let { Pattern(it.text("name"), it.text("explain"), it.optJSONArray("from_piece").strings(), it.text("trap")) },
            o.optJSONArray("phrases").objects().map { Point(Sort.PHRASE, it.text("text"), it.text("en")) },
            o.optJSONArray("exercises").objects().mapNotNull(Exercise::of),
            (o.optJSONObject("finish") ?: JSONObject()).let {
                Finish(if (it.text("mode") == "speak") Skill.SPEAK else Skill.WRITE, it.text("task"), it.optJSONArray("must").strings(), it.optJSONArray("hints").strings(), it.text("model"), it.text("model_en"))
            },
        )
    }
}

/** What the next lesson should be. The app decides this; the AI only writes it. */
class Brief(
    val lang: Lang, val form: String, val input: Skill, val output: Skill, val level: Level, val outputLevel: Level,
    /** The checklist item to teach, or null to deepen what's known. */
    val focus: Chapter?, val back: List<Hard>, val recent: List<String>,
)

object Path {
    const val AHEAD = 3
    val FORMS = listOf("situation", "story", "topic")

    /** How far behind a skill is: lower than the others, or left out this week. Lessons already waiting count as practice. */
    fun need(s: LangState, today: Long): Map<Skill, Float> {
        val week = IntArray(4)
        s.used.filterKeys { it > today - 7 }.values.forEach { n -> n.forEachIndexed { i, c -> week[i] += c } }
        s.waiting.forEach { e -> e.skills.forEach { week[it.ordinal] += 3 } }
        val all = week.sum().coerceAtLeast(1)
        return Skill.entries.associateWith { (s.overall - s.ability[it.ordinal]).coerceIn(-1f, 1f) + 2f * (0.25f - week[it.ordinal] / all.toFloat()) }
    }

    fun brief(s: LangState, course: Course, today: Long, canListen: Boolean = true): Brief {
        val need = need(s, today)
        val made = s.written.size
        val input = if (canListen && need.getValue(Skill.LISTEN) > need.getValue(Skill.READ)) Skill.LISTEN else Skill.READ
        val output = if (need.getValue(Skill.SPEAK) > need.getValue(Skill.WRITE)) Skill.SPEAK else Skill.WRITE
        val taken = s.waiting.mapNotNull { it.focus }
        val open = course.chapters.filter { it.id !in s.done && it.id !in taken && (s.heritage || !it.home) }
        return Brief(
            course.lang, FORMS[made % FORMS.size], input, output, levelOf(s.ability[input.ordinal]), levelOf(s.ability[output.ordinal]),
            open.firstOrNull { it.level >= s.level } ?: open.lastOrNull(),
            s.hard.values.filter { it.strength < 21 && it.turns.size < 2 }.sortedBy { it.due }.take(6),
            s.written.values.toList().takeLast(12).map { it.english },
        )
    }

    /** Real texts come up more often as the level rises, and not before A2. */
    fun wantsReal(s: LangState): Boolean {
        val every = when (s.level) { Level.A1 -> return false; Level.A2 -> 6; Level.B1 -> 4; else -> 3 }
        return s.written.values.toList().takeLast(every - 1).let { it.size == every - 1 && it.none { e -> e.form == REAL } }
    }
    const val REAL = "real"
}

object Writer {
    private const val UNKNOWN = "is not in the dictionary"

    fun prompt(b: Brief, s: LangState, interests: String, wishes: String, last: Rejected? = null): String {
        val lang = b.lang.title
        val listen = b.input == Skill.LISTEN
        val focus = b.focus?.let { c -> "\"${c.title}\": " + c.ideas.joinToString(" ") { i -> "${i.title}: ${i.body} (${i.steps.joinToString(" > ") { it.text }})" } }
        return """
You write lessons for one adult who is learning $lang. Their first language is English.

THE LEARNER
They understand ${b.level} and can produce ${b.outputLevel}. By skill: ${Skill.entries.joinToString { "${it.title} ${levelOf(s.ability[it.ordinal])}" }}, Grammar ${levelOf(s.know[0])}, Vocabulary ${levelOf(s.know[1])}.
${if (s.heritage) "They grew up speaking $lang: they understand and speak well, but need spelling and written grammar." else ""}
Interests: ${interests.ifBlank { "not given" }}
Your plan for them, from last time: ${s.plan.ifBlank { "none yet" }}
Recent mistakes:
${s.misses.takeLast(15).joinToString("\n") { "- \"${it.expected.spoken()}\": they answered \"${it.got.spoken()}\"" }.ifBlank { "none recorded" }}
Lessons they already had, don't repeat these subjects: ${b.recent.joinToString("; ").ifBlank { "none" }}
${if (wishes.isBlank()) "" else "THEIR OWN INSTRUCTIONS. These win over your plan and over everything below except the JSON format:\n$wishes"}

WRITE ONE LESSON. It is a ${b.form}. ${when (b.form) {
            "story" -> "Choose a small true-to-life story with a turn in it."
            "topic" -> "Choose a question people really see differently, or a surprising fact of life where $lang is spoken, and let two people talk about it."
            else -> "Choose an everyday problem that has to be sorted out with somebody."
        }} You pick the subject.
${if (focus != null) "The pattern to teach comes from this checklist item: $focus" else "Teach a useful pattern at their level that the mistakes above show they need."}

HOW A LESSON WORKS
1. The learner ${if (listen) "HEARS" else "reads"} a piece in natural $lang, in which something happens. It has a point: a problem, a surprise, a decision. No tourist-phrasebook filler.
2. They notice one pattern in it that they will need at the end.
3. They do a FEW short exercises, all using the piece's situation.
4. The finish is the main part: they ${if (b.output == Skill.WRITE) "write a short text" else "say something aloud"} in a situation that follows on from the piece, but is not a copy of it: a different person, problem or outcome. Reusing the model answer or lines from the piece must NOT be enough; the learner has to choose what to say.
Everything before the finish has to help with the finish.

Return JSON:
{"title": "$lang title", "title_en": "", "can_do": "After this you can ... (one concrete sentence)",
"picture": "one of: ${pictureNames.joinToString()}",
"setup": "one or two English sentences setting the scene",
"piece": [{"who": "speaker's name, or empty for narration", "text": "", "en": ""}],
"question": {"q": "one English question about what is meant, not only what is said", "right": "", "wrong": ["", ""]},
"pattern": {"name": "short English name", "explain": "at most 60 plain English words", "from_piece": ["2 or 3 exact quotations from the piece that show it"], "trap": "the mistake English speakers make here: wrong form, then right form"},
"phrases": [{"text": "useful chunk from the piece", "en": ""}],
"exercises": [EXERCISE],
"comeback": [{"item": number, "exercise": EXERCISE}],
"finish": {"mode": "${if (b.output == Skill.WRITE) "write" else "speak"}", "task": "English task: who you are, who you are addressing, what must come across", "must": ["3 things the answer has to do"], "hints": ["what to think about, with no $lang in it", "which phrase or pattern from the lesson helps, by its English name only", "the first two or three words in $lang"], "model": "a natural answer in $lang at ${b.outputLevel}", "model_en": ""},
"plan": "at most 400 characters, for yourself: what they get wrong most, what to do about it next"}

EXERCISE is {"type": "", "prompt": "", "options": [], "answer": "", "why": "one short English sentence", "hint": "an English nudge that doesn't give the answer", "tests": {"kind": "grammar, word or phrase", "text": "the $lang form it is really about", "en": "its meaning"}}. The types:
- choose: prompt is an English question or a $lang sentence with ___; options are 3, one of them the answer.
- fill: prompt is a $lang sentence with exactly one ___, then its English meaning in (brackets); answer is only the missing words.
- build: prompt is an English sentence; answer is the $lang sentence, 4 to 9 words. The app shuffles the words itself.
- rewrite: prompt is an English instruction with a $lang sentence to change; answer is the whole new sentence. Say exactly what to change so that only one answer is possible.
- hear: prompt is the English meaning; answer is a $lang sentence of 3 to 7 words. The app reads it aloud and they type it.
- say: prompt is an English sentence; answer is how to say it in $lang, 3 to 9 words.

LENGTHS: piece ${if (b.level <= Level.A2) "6 to 8" else "7 to 10"} items; 3 or 4 phrases; 4 or 5 exercises of at least 3 types${if (listen) ", one of them hear" else ""}.
${if (b.back.isEmpty()) "comeback: an empty list." else "comeback: for each item below, one exercise of any type that tests it in a NEW sentence.\n" + b.back.mapIndexed { i, h -> "$i. ${h.point.text.spoken()} (${h.point.english})" }.joinToString("\n")}

CHECK BEFORE ANSWERING: every sentence is what a native speaker would really say; every word exists; every exercise has exactly one right answer, or the prompt says what makes it unique; wrong options are really wrong, even in casual speech (if a native speaker could say it here, it is not a wrong option and not a trap either); the pattern is needed for the finish; speakers' roles and words suit the place; quotations match the piece exactly; grammar rules are stated correctly. Vocabulary fits the level.
${if (b.lang == Lang.RU) "Use normal Russian spelling with ё where it belongs. Don't mark stress. Never put Latin letters in Russian words." else "Use correct French accents and punctuation."}
${if (last == null) "" else "\nYOUR DRAFT BELOW WAS SENT BACK. Return the whole of it again as JSON, with these fixed:\n" + last.problems.take(15).joinToString("\n") { "- $it" } + "\nDRAFT:\n" + last.draft}
""".trim()
    }

    /**
     * Checks a lesson and returns it ready to store, with verified stress marks, or throws [Rejected].
     * [last] is why the draft before was sent back: a word it questioned that is still there is taken to be real.
     */
    fun check(reply: String, lang: Lang, words: Words?, last: Rejected? = null): JSONObject {
        val o = try { JSONObject(reply) } catch (_: Exception) { throw Rejected(listOf("the reply wasn't a JSON object")) }
        if (lang == Lang.RU) clean(o)
        val w = Written.parse(o)
        val found = problems(w, lang, words) - last?.problems.orEmpty().filter { UNKNOWN in it }.toSet()
        if (found.isNotEmpty()) throw Rejected(found, reply)
        // Exercises for review are a bonus: a bad one is dropped rather than costing the lesson.
        val back = JSONArray()
        o.optJSONArray("comeback").objects().forEach { c -> c.optJSONObject("exercise")?.let(Exercise::of)?.takeIf { flaws(it, lang, words).isEmpty() }?.let { back.put(c) } }
        o.put("comeback", back)
        if (words != null) stress(o, words)
        return o
    }

    fun problems(w: Written, lang: Lang, words: Words?): List<String> = buildList {
        fun need(ok: Boolean, what: String) { if (!ok) add(what) }
        need(listOf(w.title, w.english, w.canDo, w.setup).none { it.isBlank() }, "title, title_en, can_do and setup are all needed")
        need(w.piece.size in 5..12 && w.piece.none { it.text.isBlank() || it.english.isBlank() }, "piece needs 6 to 10 items, each with text and en")
        need(w.question.wrong.size == 2 && (w.question.wrong + w.question.answer).toSet().size == 3 && w.question.answer.isNotBlank(), "question needs one right and two different wrong answers")
        need(w.pattern.name.isNotBlank() && w.pattern.explain.isNotBlank(), "pattern needs a name and an explanation")
        val body = Grader.words(w.piece.joinToString(" ") { it.text }, lang).joinToString(" ", " ", " ")
        w.pattern.quotes.forEach { q -> need(Grader.words(q, lang).joinToString(" ", " ", " ") in body, "\"$q\" is not an exact quotation from the piece") }
        need(w.phrases.size in 2..5 && w.phrases.none { it.text.isBlank() || it.english.isBlank() }, "write 3 or 4 phrases, each with text and en")
        need(w.exercises.size in 3..6, "write 4 or 5 exercises of the types listed")
        w.exercises.forEach { addAll(flaws(it, lang, words)) }
        need(w.finish.task.isNotBlank() && w.finish.model.isNotBlank() && w.finish.must.isNotEmpty() && w.finish.hints.size >= 2, "finish needs a task, must, 3 hints and a model")
        (listOf(w.title, w.finish.model) + w.piece.map { it.text } + w.phrases.map { it.text }).forEach { addAll(script(it, lang, words)) }
    }.distinct()

    fun flaws(e: Exercise, lang: Lang, words: Words?): List<String> = buildList {
        fun need(ok: Boolean, what: String) { if (!ok) add("exercise \"${e.prompt.take(60)}\": $what") }
        need(e.prompt.isNotBlank() && e.answer.isNotBlank(), "prompt and answer are both needed")
        val size = e.answer.tiles().size
        when (e.way) {
            Way.CHOOSE -> {
                need(e.answer in e.options, "the answer must be one of the options, letter for letter")
                need(e.options.size in 2..4 && e.options.map { it.lowercase() }.toSet().size == e.options.size, "options must be 3 different things")
            }
            Way.FILL -> need(Regex("_{2,}").findAll(e.prompt).count() == 1, "the prompt needs exactly one ___")
            Way.BUILD -> need(size in 3..11, "the answer must be 4 to 9 words")
            Way.HEAR, Way.SAY -> need(size in 1..11, "the answer is too long")
            Way.REWRITE -> {}
        }
        if (e.way != Way.CHOOSE) addAll(script(e.answer, lang, words))
    }

    /** Wrong alphabet, or a Russian word no dictionary has. Models do invent words. */
    private fun script(t: String, lang: Lang, words: Words?): List<String> = buildList {
        if (lang == Lang.FR) { if (t.any { it in 'А'..'я' }) add("Russian letters in \"$t\"") }
        else {
            Regex("[\\p{L}]+").findAll(t).map { it.value }.filter { w -> w.any { it in 'a'..'z' || it in 'A'..'Z' } && w.any { it in 'а'..'я' } }
                .forEach { add("\"$it\" mixes Latin and Russian letters") }
            words?.unknown(t).orEmpty().forEach { add("\"$it\" $UNKNOWN. If it isn't a real word, correct it; if it is rare, use a common one") }
        }
    }

    /** Whatever stress marks the model added are dropped: ours come from a dictionary. */
    private fun clean(o: JSONObject) = each(o) { it.replace(STRESS.toString(), "").replace(Regex("(?<=[а-яё])'(?=[а-яё])"), "") }

    private fun stress(o: JSONObject, words: Words) = each(o) { words.mark(it) }

    /** Applies [change] to every string inside [o]. English has no Cyrillic, so marking stress leaves it alone. */
    private fun each(o: JSONObject, change: (String) -> String) {
        fun walk(v: Any?): Any? = when (v) {
            is String -> change(v)
            is JSONObject -> v.also { x -> x.keys().asSequence().toList().forEach { k -> x.put(k, walk(x.get(k))) } }
            is JSONArray -> v.also { x -> for (i in 0 until x.length()) x.put(i, walk(x.get(i))) }
            else -> v
        }
        walk(o)
    }
}

// ---------------------------------------------------------------- Russian words and their stress

/**
 * Half a million Russian word forms from OpenRussian.org, for two jobs: showing stress only where it is
 * known, and catching words that don't exist. [taught] are the built-in course's words, which win.
 */
class Words(file: InputStream, private val taught: Map<String, String>) {
    private val bytes = file.use { it.readBytes() }
    private val charset = charset("windows-1251")

    /** The form with ' after its stressed vowel, the bare form if the stress is unclear, or null if there's no such word. */
    fun find(word: String): String? {
        val w = word.lowercase()
        taught[w]?.let { return it }
        val key = w.toByteArray(charset)
        var low = 0
        var high = bytes.size
        while (low < high) {
            var start = (low + high) / 2
            while (start > low && bytes[start - 1] != NEWLINE) start--
            var end = start
            while (end < bytes.size && bytes[end] != NEWLINE) end++
            val c = compare(start, end, key)
            if (c == 0) return String(bytes, start, end - start, charset)
            if (c < 0) low = end + 1 else high = start
        }
        return null
    }

    private fun compare(start: Int, end: Int, key: ByteArray): Int {
        var i = start
        var k = 0
        while (true) {
            if (i < end && bytes[i] == MARK) { i++; continue }
            if (i >= end || k >= key.size) return (if (i >= end) 0 else 1) - (if (k >= key.size) 0 else 1)
            val d = (bytes[i].toInt() and 255) - (key[k].toInt() and 255)
            if (d != 0) return d
            i++; k++
        }
    }

    fun mark(text: String): String = WORD.replace(text) { m ->
        val at = find(m.value)?.indexOf('\'') ?: -1
        if (at < 1) m.value else m.value.substring(0, at) + STRESS + m.value.substring(at)
    }

    /** Lower-case words nobody has heard of. Names are left alone, and so are participles, which the list lacks. */
    fun unknown(text: String): List<String> = WORD.findAll(text.replace(STRESS.toString(), "")).map { it.value }
        .filter { it.length > 2 && it[0].isLowerCase() && !PARTICIPLE.containsMatchIn(it) && find(it) == null }.distinct().toList()

    companion object {
        private const val NEWLINE = '\n'.code.toByte()
        private const val MARK = '\''.code.toByte()
        private val WORD = Regex("[а-яёА-ЯЁ]+")
        private val PARTICIPLE = Regex("(нн|т|щ|вш|ем|им)(ый|ий|ая|яя|ое|ее|ые|ие|ого|его|ому|ему|ым|им|ом|ем|ыми|ими|ых|их|ой|ей|ую|юю)(ся)?$|[аеяё]н[аоы]?$|[аяиеуы]в(ши|шись)?$|[ая]ясь$|[аеуия]я$")

        /** The words of the built-in course, as this class writes them. A word it stresses two ways is left unmarked. */
        fun taught(course: Course): Map<String, String> = course.chapters.filter { !it.home }.flatMap { c ->
            c.phrases.map { it.text } + c.talk.map { it.text } + c.tasks.map { it.model }
        }.flatMap { t -> Regex("[А-Яа-яЁё$STRESS]+").findAll(t).map { it.value.lowercase().replace(STRESS, '\'') } }
            .groupBy { it.replace("'", "") }.mapValues { (bare, seen) -> seen.distinct().singleOrNull() ?: bare }
    }
}
