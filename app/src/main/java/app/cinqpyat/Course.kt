package app.cinqpyat

import java.util.Locale

enum class Lang(val code: String, val title: String, val native: String, val locale: Locale) {
    FR("fr", "French", "Français", Locale.FRANCE),
    RU("ru", "Russian", "Русский", Locale.forLanguageTag("ru-RU"));

    companion object { fun of(code: String?) = entries.firstOrNull { it.code == code } }
}

enum class Skill(val title: String) { READ("Reading"), LISTEN("Listening"), SPEAK("Speaking"), WRITE("Writing") }

enum class Level { A1, A2, B1, B2, C1 }

/** Combining acute accent: how Russian stress is stored and shown. */
const val STRESS = '́'

/** Text with the part worth noticing marked. */
data class Rich(val parts: List<Part>) {
    data class Part(val text: String, val marked: Boolean)

    val text: String get() = parts.joinToString("") { it.text }
    val key: String get() = parts.firstOrNull { it.marked }?.text ?: text
}

data class Idea(val title: String, val body: String, val steps: List<Rich>, val gloss: String)
/** [rivals] are the forms people mix up with the key; without them, choices come from other phrases. */
data class Phrase(val id: String, val rich: Rich, val english: String, val rivals: List<String> = emptyList()) {
    val text get() = rich.text
    val key get() = rich.key
}
data class Line(val speaker: String, val text: String, val english: String)
/** Something to say or write freely, then compare with [model]. */
data class Task(val skill: Skill, val prompt: String, val model: String)
data class Question(val ask: String, val answer: String, val wrong: List<String>)

data class Chapter(
    val id: String,
    val level: Level,
    val picture: String,
    val title: String,
    val hook: String,
    val ideas: List<Idea>,
    val phrases: List<Phrase>,
    val talk: List<Line>,
    /** The first checks the gist; a second, if any, asks what was implied. */
    val questions: List<Question>,
    val tasks: List<Task>,
    /** Only for people who grew up with the language. */
    val home: Boolean,
    /** The text it was read from. */
    val source: String = "",
    /** Written by the AI from this learner's own mistakes. */
    val personal: Boolean = false,
)

class Course(val lang: Lang, val chapters: List<Chapter>) {
    private val byPhrase = chapters.flatMap { c -> c.phrases.map { it.id to (c to it) } }.toMap()
    fun find(phraseId: String): Pair<Chapter, Phrase>? = byPhrase[phraseId]
    fun at(level: Level) = chapters.filter { it.level == level }
    val top = chapters.maxOf { it.level }
    val hasHome = chapters.any { it.home }

    /** The same course with the learner's own chapters added. One that can't be read is left out rather than fatal. */
    fun with(own: Collection<String>) = Course(lang, (chapters + own.mapNotNull { text ->
        runCatching { read(lang, text, false).single().copy(personal = true) }.getOrNull()
    }).sortedBy { it.level })

    companion object {
        fun parse(lang: Lang, source: String, home: String = ""): Course =
            Course(lang, (read(lang, home, true) + read(lang, source, false)).sortedBy { it.level })

        private fun read(lang: Lang, source: String, home: Boolean): List<Chapter> {
            val blocks = source.lineSequence().map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("//") }
                .fold(mutableListOf<MutableList<String>>()) { acc, line ->
                    if (line.startsWith("## ")) acc.add(mutableListOf(line)) else acc.last().add(line)
                    acc
                }
            return blocks.map { chapter(lang, it, home) }
        }

        private fun chapter(lang: Lang, lines: List<String>, home: Boolean): Chapter {
            fun fields(line: String, n: Int): List<String> =
                line.split(" | ").map { it.trim() }.also {
                    require(it.size == n) { "${lang.code}: expected $n fields, found ${it.size}: $line" }
                }
            fun tagged(tag: String) = lines.filter { it.startsWith("$tag ") }.map { it.drop(tag.length + 1) }

            val (id, level, picture, title) = fields(lines.first().drop(3), 4)
            return Chapter(
                id = id,
                level = Level.valueOf(level),
                picture = picture,
                title = title,
                hook = tagged("?").single(),
                ideas = tagged("=").map { raw ->
                    val (t, body, steps, gloss) = fields(raw, 4)
                    Idea(t, body, steps.split(" > ").map { rich(lang, it) }, gloss)
                },
                phrases = tagged("-").mapIndexed { i, raw ->
                    val (target, english) = fields(raw, 2)
                    val choices = target.substringAfter('[').substringBefore(']').split('/')
                    val plain = target.replace(choices.joinToString("/"), choices.first())
                    Phrase("$id:$i", rich(lang, plain), english, choices.drop(1).map { clean(lang, it) })
                },
                talk = tagged("@").map { raw ->
                    val (target, english) = fields(raw, 2)
                    Line(target.substringBefore(": "), clean(lang, target.substringAfter(": ")), english)
                },
                questions = tagged("Q").map { raw -> fields(raw, 4).let { Question(it[0], it[1], it.drop(2)) } },
                tasks = tagged("!").map { raw ->
                    val (how, prompt, model) = fields(raw, 3)
                    Task(if (how == "write") Skill.WRITE else Skill.SPEAK, prompt, clean(lang, model))
                },
                home = home,
                source = lines.joinToString("\n"),
            )
        }

        private fun rich(lang: Lang, raw: String): Rich {
            val parts = mutableListOf<Rich.Part>()
            clean(lang, raw).split('[').forEachIndexed { i, piece ->
                if (i == 0) {
                    if (piece.isNotEmpty()) parts += Rich.Part(piece, false)
                } else {
                    parts += Rich.Part(piece.substringBefore(']'), true)
                    piece.substringAfter(']').takeIf { it.isNotEmpty() }?.let { parts += Rich.Part(it, false) }
                }
            }
            return Rich(parts)
        }

        private fun clean(lang: Lang, raw: String): String = when (lang) {
            Lang.RU -> raw.replace('\'', STRESS)
            // French spaces its high punctuation; keep it on the same line as its word.
            Lang.FR -> raw.replace(Regex(" (?=\\[?[?!:;»])"), " ").replace("« ", "« ")
        }
    }
}

/** What to show, given the learner's stress-mark setting. */
fun String.shown(marks: Boolean) = if (marks) this else replace(STRESS.toString(), "")

/** What to hand to a speech engine. */
fun String.spoken() = replace(STRESS.toString(), "")

/** Words without punctuation, so a full stop doesn't give away which one goes last. */
fun String.tiles(): List<String> = split(' ').map { w -> w.trim { !it.isLetterOrDigit() && it != STRESS } }.filter { it.isNotEmpty() }

private val latin = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "ye", 'ё' to "yo", 'ж' to "zh", 'з' to "z",
    'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
    'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
    'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
)

/** A reading aid for beginners. After a consonant, "е" reads as plain "e". */
fun String.latin(): String = buildString {
    var previous = ' '
    for (c in this@latin.lowercase()) {
        if (c == STRESS) { append(STRESS); continue }
        append(if (c == 'е' && previous in "бвгджзклмнпрстфхцчшщ") "e" else latin[c] ?: c.toString())
        previous = c
    }
}
