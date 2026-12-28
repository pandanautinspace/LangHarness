package app.cinqpyat

import java.time.LocalDate

typealias Doc = Map<String, Any?>

private const val DAY = 86_400_000L

/**
 * Fits progress into the database's existing collections, whose rules accept only certain fields:
 * phrases are reviewCards, chapters are lessons, study days are reviewSessions, and the rest is the profile.
 * Every id here starts with "cinq_", so anything Slovo & Mot saved is left alone.
 */
object Records {
    const val PREFIX = "cinq_"
    /** All that the rules let us change once a document exists. */
    val CARD_CHANGES = setOf("intervalDays", "repetitions", "dueAtMillis", "lastRating", "grammarNote")
    val LESSON_CHANGES = setOf("status")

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
    }.toMap()

    fun lessons(lang: Lang, s: LangState, course: Course, today: Long): Map<String, Doc> =
        course.chapters.filter { it.id in s.done || it.personal }.associate { c ->
            "$PREFIX${lang.code}_${c.id}" to buildMap {
                put("language", lang.code); put("dateKey", LocalDate.ofEpochDay(today).toString())
                put("topicTitle", c.title.take(160)); put("topicSummary", c.hook.take(600)); put("targetCefrSummary", c.level.name)
                put("status", if (c.id in s.done) "completed" else "generated")
                put("readingPassage", if (c.personal) mapOf("id" to c.id, "chapter" to c.source) else mapOf("id" to c.id))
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
        if (had == null) put("dailyGoalMinutes", 5L)
        for (lang in Lang.entries) {
            val field = if (lang == Lang.RU) "russianLevels" else "frenchLevels"
            if (lang in placed || had == null) put(field, store[lang].ability.let { a ->
                fun of(n: Float) = (n * 100).toLong().coerceIn(0, 600)
                // Not measured on their own here, so what the account has stays.
                fun kept(k: String, n: Float) = ((had?.get(field) as? Map<*, *>)?.get(k) as? Number)?.toLong() ?: of(n)
                mapOf(
                    "reading" to of(a[0]), "listening" to of(a[1]), "speaking" to of(a[2]), "writing" to of(a[3]),
                    "grammar" to kept("grammar", a[3]), "vocabulary" to kept("vocabulary", a[0]),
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
        val notes = Lang.entries.filter { store[it].note.isNotBlank() }
        if (notes.isNotEmpty()) put("aiPromptDirectives", notes.joinToString("\n\n") { "${it.title}:\n${store[it].note.take(Personal.NOTE_LENGTH)}" })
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
        for (lang in Lang.entries) {
            val s = store[lang]
            fun Collection<Doc>.mine() = filter { it["language"] == lang.code }
            cards.mine().forEach { d ->
                val id = d["sourceLessonId"] as? String ?: return@forEach
                val gap = (d["intervalDays"] as? Number)?.toFloat() ?: return@forEach
                val due = (d["dueAtMillis"] as? Number)?.toLong() ?: return@forEach
                val tally = Regex("\\d+").findAll(d["grammarNote"] as? String ?: "").map { it.value.toInt() }.toList()
                val saved = Mem(gap.coerceAtLeast(1f), due / DAY, IntArray(4) { tally.getOrElse(it) { 0 } })
                val here = s.mem[id]
                if (here == null || saved.last > here.last) s.mem[id] = saved
            }
            lessons.mine().forEach { d ->
                val passage = d["readingPassage"] as? Map<*, *> ?: return@forEach
                val id = passage["id"] as? String ?: return@forEach
                (passage["chapter"] as? String)?.let { s.personal.putIfAbsent(id, it) }
                if (d["status"] == "completed") s.done += id
            }
            val studied = days.mine().mapNotNull { d -> runCatching { LocalDate.parse(d["dateKey"] as String).toEpochDay() }.getOrNull() }
            s.days += studied
            s.lessons = maxOf(s.lessons, studied.size)
            val levels = profile?.get(if (lang == Lang.RU) "russianLevels" else "frenchLevels") as? Map<*, *>
            val marked = levels.orEmpty().values.any { it is Number && it.toInt() != 0 && it.toInt() != UNSET }
            val firstTime = store.owner.isEmpty() && studied.isEmpty()
            if (if (s.placed) marked && firstTime else marked || studied.isNotEmpty()) {
                listOf("reading", "listening", "speaking", "writing").forEachIndexed { i, k ->
                    s.ability[i] = ((levels?.get(k) as? Number)?.toFloat() ?: 0f).div(100f).coerceIn(0f, 5f)
                }
                // Only people who grew up with the language are ever given these chapters.
                s.heritage = s.heritage || (s.done + s.mem.keys).any { it.startsWith("home-") }
                s.on = true; s.placed = true
            }
        }
        if (store.interests.isBlank()) store.interests = (profile?.get("interests") as? List<*>)?.joinToString(", ").orEmpty()
        val saved = (profile?.get("aiPromptDirectives") as? String).orEmpty()
        for (lang in Lang.entries) if (store[lang].note.isBlank()) store[lang].note = note(saved, lang)
    }

    private fun note(saved: String, lang: Lang): String {
        val titles = Lang.entries.map { "${it.title}:\n" }
        // Slovo & Mot kept one note for both languages.
        if (titles.none { it in saved }) return saved.take(Personal.NOTE_LENGTH)
        val rest = saved.substringAfter("${lang.title}:\n", "")
        return titles.fold(rest) { t, next -> t.substringBefore("\n\n$next") }.trim()
    }
}
