package app.cinqpyat

/** The chapter can't be used, and why, in words the model can act on. */
class Rejected(val problems: List<String>) : Exception(problems.joinToString("; "))

/**
 * Chapters written by the AI for one learner. It uses the same file format as the built-in course, so every
 * drill, review and screen works on them. Nothing it writes is shown until it passes [problems].
 */
object Personal {
    const val NOTE_LENGTH = 700

    /** One waiting chapter at a time, and only when there is something to write about. */
    fun wanted(s: LangState, course: Course): Boolean {
        if (!s.on || !s.placed || s.lessons == 0) return false
        val open = course.chapters.filter { it.id !in s.done && (s.heritage || !it.home) }
        return open.none { it.personal } && (s.misses.size >= 3 || open.none { it.level >= s.level })
    }

    fun id(s: LangState, today: Long) = "own-$today-${s.personal.size}"

    // ---------------------------------------------------------------- Asking

    fun prompt(s: LangState, course: Course, interests: String, problems: List<String> = emptyList()): String {
        val lang = course.lang
        val level = minOf(s.level, course.top)
        val example = course.at(level).filter { !it.personal && !it.home }.let { l -> l.firstOrNull { it.id !in s.done } ?: l.first() }
        val seen = course.chapters.filter { it.personal || it.id in s.done }.takeLast(20).joinToString("; ") { it.title }
        val misses = s.misses.takeLast(25).joinToString("\n") {
            "- ${it.skill.title}, in \"${it.text.spoken()}\": answered \"${it.got.spoken()}\", should be \"${it.expected.spoken()}\""
        }
        return """
You write short ${lang.title} chapters for one adult learner whose first language is English.

THE LEARNER
Overall level: $level. By skill: ${Skill.entries.joinToString { "${it.title} ${levelOf(s.ability[it.ordinal])}" }}.
${if (s.heritage) "They grew up speaking ${lang.title}: they understand and speak well, but need spelling and written grammar." else ""}
Interests: ${interests.ifBlank { "not given; use everyday life" }}
Chapters they have already done: ${seen.ifBlank { "none" }}
Mistakes they have made and not yet put right:
${misses.ifBlank { "none recorded" }}
Your note about them from last time (they may have edited it, and what they say goes):
${s.note.ifBlank { "none yet" }}

WRITE TWO THINGS
1. note: at most 500 characters of plain text, addressed to the learner as "you". Name the two or three patterns behind the mistakes above, most useful first, with an example of each. Drop anything from the old note that the mistakes no longer show, unless the learner added it. Don't praise or pad.
2. chapter: one chapter at level $level that teaches the most useful of those patterns, set in a situation that suits their interests. If there are no mistakes, teach something useful at this level that isn't in the list of chapters done.

CHAPTER FORMAT, one item per line, fields separated by " | ":
## id | $level | picture | Title
? One-line hook in English
= Idea title | Short explanation in English | Example before > [Example] after | English meaning
- A ${lang.title} phrase with its [key] word | English
@ A: A line of ${lang.title} dialogue | English
Q Question in English about the dialogue? | Right answer | Wrong answer | Wrong answer
! write | Prompt in English | Model answer in ${lang.title}

RULES
- Exactly 1 "##", 1 "?", 2 or 3 "=", 5 "-", 4 to 6 "@" (speakers A and B taking turns), 1 "Q", and 1 or 2 "!" ("write" or "speak").
- picture is one of: ${pictureNames.joinToString()}.
- In every "-" line exactly one single word is in [brackets]: the one the learner has to produce. Where people confuse forms, give the right one first and then one or two wrong ones: [right/wrong/wrong]. A wrong one must be clearly wrong in that sentence.
- In every "=" line, mark what changes with [brackets].
- The five phrases have five different English meanings, and are natural things to say, at most 12 words.
- No "|" or "/" or brackets anywhere else.
${if (lang == Lang.RU) "- Put an apostrophe after the stressed vowel of every Russian word of two or more syllables, except on ё: приве'т. Don't put Latin letters in Russian text." else "- Use correct French accents."}

AN EXAMPLE OF THE FORMAT AND TONE (don't reuse its content)
${example.source}
${if (problems.isEmpty()) "" else "\nYOUR LAST ATTEMPT WAS REJECTED. Fix these:\n" + problems.joinToString("\n") { "- $it" }}
""".trim()
    }

    // ---------------------------------------------------------------- Reading what came back

    /** Turns what the model wrote into a chapter, or throws [Rejected]. The id and level are ours, not the model's. */
    fun read(written: String, id: String, level: Level, course: Course): Chapter {
        val lang = course.lang
        val lines = written.lines().map { it.trim() }.filter { l -> Regex("(##|[?=@Q!-]) .+").matches(l) }
        val head = lines.filter { it.startsWith("## ") }
        if (head.size != 1) throw Rejected(listOf("there must be exactly one ## line, found ${head.size}"))
        val fields = head.single().drop(3).split(" | ").map { it.trim() }
        if (fields.size != 4) throw Rejected(listOf("the ## line needs 4 fields"))
        val picture = fields[2].takeIf { it in pictureNames } ?: "book"
        val speakers = lines.filter { it.startsWith("@ ") }.map { it.drop(2).substringBefore(":").trim() }.distinct()
        if (speakers.size != 2) throw Rejected(listOf("the dialogue needs exactly two speakers, A and B"))

        val known = stresses(course)
        val source = (listOf("## $id | $level | $picture | ${fields[3]}") + lines.filter { !it.startsWith("## ") }.map { line ->
            var l = line
            if (l.startsWith("@ ")) l = "@ ${"AB"[speakers.indexOf(l.drop(2).substringBefore(":").trim())]}: ${l.substringAfter(":").trim()}"
            val at = when (l[0]) { '-', '@' -> 0; '=', '!' -> 2; else -> return@map l }
            l.split(" | ").mapIndexed { i, f ->
                if (i != at) f else if (lang == Lang.RU) agreed(f, known) else f.replace('’', '\'')
            }.joinToString(" | ")
        }).joinToString("\n")

        val chapter = try {
            Course.parse(lang, source).chapters.single().copy(personal = true)
        } catch (e: RuntimeException) {
            throw Rejected(listOf(e.message ?: "the format is wrong"))
        }
        val problems = problems(chapter, lang)
        if (problems.isNotEmpty()) throw Rejected(problems)
        return chapter
    }

    fun problems(c: Chapter, lang: Lang): List<String> = buildList {
        fun need(ok: Boolean, what: String) { if (!ok) add(what) }
        need(c.ideas.size in 2..3, "write 2 or 3 = lines, not ${c.ideas.size}")
        need(c.phrases.size == 5, "write exactly 5 - lines, not ${c.phrases.size}")
        need(c.talk.size in 4..6, "write 4 to 6 @ lines, not ${c.talk.size}")
        need(c.questions.size == 1, "write exactly one Q line")
        need(c.questions.all { (it.wrong + it.answer).toSet().size == 3 }, "the three answers to Q must differ")
        need(c.tasks.size in 1..2, "write 1 or 2 ! lines")
        need(c.ideas.all { i -> i.steps.any { s -> s.parts.any { it.marked } } }, "mark what changes in every = line with [brackets]")
        need(c.phrases.map { it.english.lowercase() }.toSet().size == c.phrases.size, "the five phrases need different English meanings")
        c.phrases.forEach { p ->
            need(p.rich.parts.count { it.marked } == 1 && p.key.isNotBlank(), "mark exactly one word in \"${p.text}\"")
            need(' ' !in p.key.trim(), "the marked key in \"${p.text}\" must be a single word")
            need('/' !in p.text, "no / outside the brackets in \"${p.text}\"")
            need(p.rivals.none { it.isBlank() || Grader.words(it, lang) == Grader.words(p.key, lang) }, "the wrong forms in \"${p.text}\" must differ from the right one")
            need(p.rivals.map { Grader.words(it, lang) }.toSet().size == p.rivals.size, "the wrong forms in \"${p.text}\" must differ from each other")
            need(p.text.tiles().size <= 14, "\"${p.text}\" is too long")
        }
        need(listOf(c.title, c.hook).none { t -> t.any { it in "[]|" } }, "no brackets in the title or hook")
        val target = c.phrases.map { it.text } + c.phrases.flatMap { it.rivals } + c.talk.map { it.text } + c.tasks.map { it.model } + c.ideas.flatMap { i -> i.steps.map { it.text } }
        target.forEach { t ->
            need(t.none { it in "[]" }, "stray bracket in \"$t\"")
            if (lang == Lang.RU) need(t.none { it in 'a'..'z' || it in 'A'..'Z' }, "Latin letters in \"$t\"")
            else need(t.none { it in 'А'..'я' }, "Russian letters in \"$t\"")
        }
    }

    // ---------------------------------------------------------------- Russian stress

    private const val VOWELS = "аеиоуыэюя"

    /** Where the stress falls in each word of the built-in course; words with two possible stresses are left out. */
    private fun stresses(course: Course): Map<String, Int> {
        if (course.lang != Lang.RU) return emptyMap()
        val texts = course.chapters.filter { !it.personal }.flatMap { c ->
            c.phrases.map { it.text } + c.phrases.flatMap { it.rivals } + c.talk.map { it.text } + c.tasks.map { it.model } + c.ideas.flatMap { i -> i.steps.map { it.text } }
        }
        return texts.flatMap { Regex("[А-Яа-яЁё$STRESS]+").findAll(it).map { m -> m.value.lowercase() } }
            .filter { w -> w.count { it == STRESS } == 1 }
            .groupBy({ it.replace(STRESS.toString(), "") }, { it.indexOf(STRESS) - 1 })
            .filterValues { it.toSet().size == 1 }.mapValues { it.value.first() }
    }

    /** A wrong stress mark teaches a wrong word, so one stays only if the built-in course has the word and agrees. */
    private fun agreed(text: String, known: Map<String, Int>) = Regex("[А-Яа-яЁё'’$STRESS\\[\\]]+").replace(text) { m ->
        val word = StringBuilder()
        val marks = mutableListOf<Int>()
        m.value.forEach { ch -> if (ch in "'’$STRESS") marks += word.length - 1 else if (ch !in "[]") word.append(ch) }
        val plain = word.toString().lowercase()
        val at = marks.singleOrNull()?.takeIf { it >= 0 && plain[it] in VOWELS && known[plain] == it }
        buildString {
            var n = 0
            m.value.forEach { ch ->
                if (ch in "'’$STRESS") return@forEach
                append(ch)
                if (ch !in "[]" && n++ == at) append('\'')
            }
        }
    }
}
