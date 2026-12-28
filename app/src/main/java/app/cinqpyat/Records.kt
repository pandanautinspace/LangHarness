package app.cinqpyat

import org.json.JSONObject
import java.time.LocalDate

typealias Doc = Map<String, Any?>

private const val DAY = 86_400_000L

/**
 * Fits progress into the database's existing collections, whose rules accept only certain fields:
 * phrases and hard items are reviewCards, lessons and finished chapters are lessons, study days are
 * reviewSessions, and the rest is the profile. Real texts are left out: they belong to their publishers.
 * Every id here starts with "cinq_", so anything Slovo & Mot saved is left alone.
 */
object Records {
    const val PREFIX = "cinq_"
    /** All that the rules let us change once a document exists. */
    val CARD_CHANGES = setOf("intervalDays", "repetitions", "dueAtMillis", "lastRating", "grammarNote", "exampleSentence")
    val LESSON_CHANGES = setOf("status", "overallScore", "userWritingSubmission")
    private const val HARD = "hard"
    private const val WISHES = "My instructions:\n"

    // ---------------------------------------------------------------- Saving

    fun cards(lang: Lang, s: LangState, course: Course): Map<String, Doc> = s.mem.entries.mapNotNull { (id, m) ->
        val (chapter, phrase) = course.find(id) ?: return@mapNotNull null
        "$PREFIX${lang.code}_${id.replace(':', '_')}" to mapOf(
            "language" to lang.code, "cardType" to "phrase", "skillType" to "vocabulary",
            "term" to phrase.text.take(240), "meaning" to phrase.english.take(400),
            "sourceLessonId" to id, "sourceTopic" to chapter.title.take(160),
            "easeFactor" to 2.5, "lapses" to 0L,
            "intervalDays" to m.due - m.last, "repetitions" to m.tally.sum().coerceAtMost(1000).toLong(), "dueAtMillis" to m.due * DAY,
            "lastRating" to if (m.tally.sum() == 0) "again" else "good",
            "grammarNote" to Skill.entries.joinToString { "${it.title} ${m.tally[it.ordinal]}" },
        )
    }.toMap() + s.hard.values.associate { h ->
        "$PREFIX${lang.code}_h_${id(h.point.key)}" to buildMap<String, Any?> {
            put("language", lang.code); put("cardType", h.point.sort.card); put("skillType", if (h.point.sort == Sort.GRAMMAR) "grammar" else "vocabulary")
            put("term", h.point.text.take(240)); put("meaning", h.point.english.take(400)); put("sourceLessonId", HARD)
            put("easeFactor", 2.5); put("lapses", 0L)
            put("intervalDays", h.due - h.last); put("repetitions", h.times.coerceAtMost(1000).toLong()); put("dueAtMillis", h.due * DAY)
            put("lastRating", if (h.strength > 1f) "good" else "again")
            h.next.json().toString().takeIf { it.length <= 500 }?.let { put("exampleSentence", it) }
        }
    }

    private fun id(key: String) = java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    /** [content] finds what a lesson says. */
    fun lessons(lang: Lang, s: LangState, course: Course, today: Long, content: (String) -> JSONObject?): Map<String, Doc> =
        s.written.values.filter { it.form != Path.REAL }.mapNotNull { e ->
            val text = content(e.id) ?: return@mapNotNull null
            "$PREFIX${e.id}" to buildMap<String, Any?> {
                put("language", lang.code); put("dateKey", LocalDate.ofEpochDay(e.done ?: today).toString())
                put("topicTitle", e.title.ifBlank { "Lesson" }.take(160)); put("topicSummary", e.english.ifBlank { "Lesson" }.take(600)); put("targetCefrSummary", e.level.name)
                put("focusSkills", e.skills.map { it.title.lowercase() })
                put("status", if (e.done != null) "completed" else "generated")
                put("readingPassage", mapOf("id" to e.id, "form" to e.form, "focus" to e.focus.orEmpty(), "lesson" to text.toString()))
                e.score?.let { put("overallScore", it.toLong()) }
                if (e.mine.isNotBlank()) put("userWritingSubmission", e.mine.take(2000))
            }
        }.toMap() + course.chapters.filter { it.id in s.done }.associate { c ->
            "$PREFIX${lang.code}_${c.id}" to buildMap<String, Any?> {
                put("language", lang.code); put("dateKey", LocalDate.ofEpochDay(today).toString())
                put("topicTitle", c.title.take(160)); put("topicSummary", c.hook.take(600)); put("targetCefrSummary", c.level.name)
                put("status", "completed")
                put("readingPassage", mapOf("id" to c.id))
            }
        }

    fun days(lang: Lang, s: LangState): Map<String, Doc> = s.scores.filterValues { it[1] > 0 }.entries.associate { (day, n) ->
        // The rules allow at most 30 answers a day, so a longer day keeps its proportion.
        val total = n[1].coerceAtMost(30)
        val right = n[0] * total / n[1]
        val date = LocalDate.ofEpochDay(day).toString()
        "$PREFIX${lang.code}_$date" to mapOf(
            "language" to lang.code, "dateKey" to date,
            "totalQuestions" to total.toLong(), "correctCount" to right.toLong(), "accuracyPercent" to right * 100L / total,
        )
    }

    /** [had] is the profile as saved now, or null if there isn't one. */
    fun profile(store: Store, had: Doc?, today: Long): Doc = buildMap {
        val placed = Lang.entries.filter { store[it].placed }
        put("activeLanguage", (Lang.entries.firstOrNull { store[it].on } ?: Lang.FR).code)
        put("showStressMarks", store.stressMarks)
        put("onboardingDone", true)
        put("dailyGoalMinutes", store.goal.coerceIn(5, 60).toLong())
        for (lang in Lang.entries) {
            val field = if (lang == Lang.RU) "russianLevels" else "frenchLevels"
            if (lang in placed || had == null) put(field, store[lang].ability.let { a ->
                fun of(n: Float) = (n * 100).toLong().coerceIn(0, 600)
                mapOf(
                    "reading" to of(a[0]), "listening" to of(a[1]), "speaking" to of(a[2]), "writing" to of(a[3]),
                    "grammar" to of(store[lang].know[0]), "vocabulary" to of(store[lang].know[1]),
                )
            })
        }
        if (store.interests.isNotBlank()) put("interests", store.interests.split(',').map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(12))
        val streak = Lang.entries.maxOf { store[it].streak(today) }.toLong().coerceAtMost(10_000)
        put("streakCount", streak)
        put("longestStreak", maxOf(streak, (had?.get("longestStreak") as? Number)?.toLong() ?: 0))
        put("totalLessonsCompleted", maxOf(Lang.entries.sumOf { store[it].lessons }.toLong(), (had?.get("totalLessonsCompleted") as? Number)?.toLong() ?: 0))
        val days = Lang.entries.flatMap { store[it].days }.distinct().sorted().takeLast(30).map { LocalDate.ofEpochDay(it).toString() }
        if (days.isNotEmpty()) { put("activeDateKeys", days); put("lastCompletedDateKey", days.last()) }
        val plans = Lang.entries.filter { store[it].plan.isNotBlank() }
        if (plans.isNotEmpty()) put("aiStrategySummary", plans.joinToString("\n\n") { "${it.title}:\n${store[it].plan.take(450)}" })
        // Only ever the learner's own words. What Slovo & Mot's AI wrote here stays until they write some.
        if (store.wishes.isNotBlank() || (had?.get("aiPromptDirectives") as? String).orEmpty().startsWith(WISHES)) put("aiPromptDirectives", WISHES + store.wishes.take(1000))
    }

    /** What to add, and which fields to change in what's there. */
    fun changes(have: Map<String, Doc>, want: Map<String, Doc>, changeable: Set<String>): Pair<Map<String, Doc>, Map<String, Doc>> {
        val new = want.filterKeys { it !in have }
        val changed = want.filterKeys { it in have }.mapValues { (id, doc) ->
            doc.filter { (k, v) -> k in changeable && v != have.getValue(id)[k] }
        }.filterValues { it.isNotEmpty() }
        return new to changed
    }

    // ---------------------------------------------------------------- Restoring

    /** The level every skill has in Slovo & Mot until someone sets it. */
    private const val UNSET = 30

    /**
     * Adds whatever the account knows and this phone doesn't. For a phrase known to both, the later answer wins.
     * Levels set in Slovo & Mot replace the level check the first time a phone signs in, even if it was already taken.
     */
    fun restore(store: Store, profile: Doc?, cards: Collection<Doc>, lessons: Collection<Doc>, days: Collection<Doc>) {
        if (store.owner.isEmpty()) (profile?.get("dailyGoalMinutes") as? Number)?.let { store.goal = it.toInt().coerceIn(5, 60) }
        for (lang in Lang.entries) {
            val s = store[lang]
            fun Collection<Doc>.mine() = filter { it["language"] == lang.code }
            cards.mine().forEach { d ->
                val id = d["sourceLessonId"] as? String ?: return@forEach
                val gap = (d["intervalDays"] as? Number)?.toFloat() ?: return@forEach
                val due = (d["dueAtMillis"] as? Number)?.toLong() ?: return@forEach
                if (id == HARD) {
                    val sort = Sort.entries.firstOrNull { it.card == d["cardType"] } ?: return@forEach
                    val p = Point(sort, d["term"] as? String ?: return@forEach, d["meaning"] as? String ?: return@forEach)
                    val e = (d["exampleSentence"] as? String)?.let { runCatching { Exercise.of(JSONObject(it)) }.getOrNull() } ?: Exercise.recall(p, lang)
                    val saved = Hard(p, e, strength = gap.coerceAtLeast(1f), due = due / DAY, times = (d["repetitions"] as? Number)?.toInt() ?: 0)
                    val here = s.hard[p.key]
                    if (here == null) s.hard[p.key] = saved
                    else if (saved.last > here.last) { here.strength = saved.strength; here.due = saved.due; here.times = saved.times }
                    return@forEach
                }
                val tally = Regex("\\d+").findAll(d["grammarNote"] as? String ?: "").map { it.value.toInt() }.toList()
                val saved = Mem(gap.coerceAtLeast(1f), due / DAY, IntArray(4) { tally.getOrElse(it) { 0 } })
                val here = s.mem[id]
                if (here == null || saved.last > here.last) s.mem[id] = saved
            }
            lessons.mine().forEach { d ->
                val passage = d["readingPassage"] as? Map<*, *> ?: return@forEach
                val id = passage["id"] as? String ?: return@forEach
                val text = passage["lesson"] as? String
                if (text == null) { if (d["status"] == "completed") s.done += id; return@forEach }
                val finished = d["status"] == "completed"
                val here = s.written[id]
                if (here == null) {
                    store.put(id, runCatching { JSONObject(text) }.getOrNull() ?: return@forEach)
                    s.written[id] = Entry(
                        id, d["topicTitle"] as? String ?: "", d["topicSummary"] as? String ?: "", Level.entries.firstOrNull { it.name == d["targetCefrSummary"] } ?: Level.A1,
                        passage["form"] as? String ?: Path.FORMS[0], (passage["focus"] as? String)?.ifEmpty { null },
                        (d["focusSkills"] as? List<*>).orEmpty().mapNotNull { n -> Skill.entries.firstOrNull { it.title.lowercase() == n } },
                        if (finished) day(d) else null, (d["overallScore"] as? Number)?.toInt(), d["userWritingSubmission"] as? String ?: "",
                    )
                } else if (finished && here.done == null) { here.done = day(d); here.score = (d["overallScore"] as? Number)?.toInt() }
            }
            val studied = days.mine().mapNotNull(::day)
            s.days += studied
            s.lessons = maxOf(s.lessons, studied.size)
            val levels = profile?.get(if (lang == Lang.RU) "russianLevels" else "frenchLevels") as? Map<*, *>
            val marked = levels.orEmpty().values.any { it is Number && it.toInt() != 0 && it.toInt() != UNSET }
            val firstTime = store.owner.isEmpty() && studied.isEmpty()
            if (if (s.placed) marked && firstTime else marked || studied.isNotEmpty()) {
                listOf("reading", "listening", "speaking", "writing").forEachIndexed { i, k ->
                    s.ability[i] = ((levels?.get(k) as? Number)?.toFloat() ?: 0f).div(100f).coerceIn(0f, 5f)
                }
                fun known(k: String, i: Int) = (levels?.get(k) as? Number)?.toFloat()?.div(100f)?.coerceIn(0f, 5f) ?: s.ability[i]
                s.know[0] = known("grammar", 3); s.know[1] = known("vocabulary", 0)
                // Only people who grew up with the language are ever given these chapters.
                s.heritage = s.heritage || (s.done + s.mem.keys).any { it.startsWith("home-") }
                s.on = true; s.placed = true
            }
        }
        if (store.interests.isBlank()) store.interests = (profile?.get("interests") as? List<*>)?.joinToString(", ").orEmpty()
        val directives = (profile?.get("aiPromptDirectives") as? String).orEmpty()
        if (store.wishes.isBlank() && directives.startsWith(WISHES)) store.wishes = directives.removePrefix(WISHES)
        // What Slovo & Mot's AI had learned about them becomes the first plan.
        val saved = (profile?.get("aiStrategySummary") as? String).orEmpty()
        val plan = if (directives.startsWith(WISHES) || Lang.entries.any { "${it.title}:\n" in saved }) saved else directives.ifBlank { saved }
        for (lang in Lang.entries) if (store[lang].plan.isBlank()) store[lang].plan = plan(plan, lang)
    }

    private fun day(d: Doc): Long? = runCatching { LocalDate.parse(d["dateKey"] as String).toEpochDay() }.getOrNull()

    private fun plan(saved: String, lang: Lang): String {
        val titles = Lang.entries.map { "${it.title}:\n" }
        // Slovo & Mot kept one for both languages.
        if (titles.none { it in saved }) return saved.take(450)
        val rest = saved.substringAfter("${lang.title}:\n", "")
        return titles.fold(rest) { t, next -> t.substringBefore("\n\n$next") }.trim()
    }
}
