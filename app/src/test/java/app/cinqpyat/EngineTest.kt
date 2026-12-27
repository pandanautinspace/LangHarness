package app.cinqpyat

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class EngineTest {
    private val courses = Lang.entries.associateWith { Course.parse(it, text(it.code), if (it == Lang.RU) text("ru-home") else "") }
    private fun text(name: String) = File("src/main/assets/courses/$name.txt").readText()
    private val fr = courses.getValue(Lang.FR)
    private val ru = courses.getValue(Lang.RU)

    // ---- Content

    @Test fun `every chapter is complete`() = courses.forEach { (lang, course) ->
        assertTrue(course.chapters.size >= 24)
        assertEquals(course.chapters.size, course.chapters.map { it.id }.toSet().size)
        assertEquals(course.chapters.sortedBy { it.level }, course.chapters)
        course.chapters.forEach { c ->
            val where = "${lang.code}/${c.id}"
            assertTrue(where, c.ideas.size in 2..3 && c.phrases.size == 5 && c.talk.size in 4..6 && c.questions.isNotEmpty())
            if (c.level == Level.C1) assertTrue(where, c.questions.size == 2 && c.tasks.map { it.skill } == listOf(Skill.WRITE, Skill.SPEAK))
            if (c.home) assertTrue(where, c.phrases.all { p -> p.rivals.isNotEmpty() && p.rivals.none { Grader.words(it, lang) == Grader.words(p.key, lang) } })
            assertTrue(where, c.phrases.none { '/' in it.text })
            c.phrases.forEach { p ->
                assertEquals("$where: one marked key in ${p.text}", 1, p.rich.parts.count { it.marked })
                assertFalse(where, p.key.contains(' '))
            }
            c.ideas.forEach { i -> assertTrue("$where ${i.title}", i.steps.any { s -> s.parts.any { it.marked } }) }
            assertTrue(where, listOf(c.hook, c.title).none { '[' in it || '|' in it })
        }
    }

    @Test fun `every Russian word shows its stress exactly once`() {
        val vowels = "аеиоуыэюя"
        val bad = ru.chapters.flatMap { c ->
            (c.phrases.map { it.text } + c.phrases.flatMap { it.rivals } + c.talk.map { it.text } + c.ideas.flatMap { i -> i.steps.map { it.text } }).flatMap { text ->
                Regex("[А-Яа-яЁё$STRESS]+").findAll(text).map { it.value.lowercase() }
                    // In "на́ уши" and "не́ было" the little word takes the stress and the next has none.
                    .filterNot { it == "уши" || it == "было" }.filter { w ->
                    val marks = w.count { it == STRESS }
                    val misplaced = w.withIndex().any { (i, ch) -> ch == STRESS && (i == 0 || w[i - 1] !in vowels) }
                    misplaced || marks > 1 || ('ё' in w && marks > 0) || (marks == 0 && 'ё' !in w && w.count { it in vowels } > 1)
                }.map { "${c.id}: $it in \"$text\"" }
            }
        }
        assertEquals("", bad.joinToString("\n"))
    }

    @Test fun `no Latin letters hide in Russian text`() {
        val bad = ru.chapters.flatMap { c -> c.phrases.map { it.text } + c.talk.map { it.text } }.filter { Regex("[A-Za-z]").containsMatchIn(it) }
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun `every option set has one right answer`() = courses.forEach { (lang, course) ->
        val maker = DrillMaker(course, Random(1))
        for (c in course.chapters) for (p in c.phrases) for (k in Kind.entries) {
            val d = maker.make(c, p, k.skill, k.tier, false)
            if (d.kind in listOf(Kind.MEANING, Kind.HEAR_MEANING, Kind.GAP_PICK, Kind.HEAR_PICK)) {
                assertEquals("${p.text} $k", if (d.kind == Kind.GAP_PICK && p.rivals.isNotEmpty()) p.rivals.size + 1 else 3, d.options.toSet().size)
                assertEquals(1, d.options.count { Grader.words(it, lang) == Grader.words(d.answer, lang) })
            }
            if (d.kind == Kind.BUILD) assertTrue(d.options.containsAll(p.text.tiles()))
        }
    }

    // ---- Lessons

    private fun learner(level: Float, pace: Float = 1f) = LangState().apply {
        placed = true; ability.fill(level); this.pace = pace
    }

    @Test fun `lessons last about five minutes and touch all four skills`() {
        for ((_, course) in courses) for (pace in listOf(0.7f, 1f, 1.4f, 1.8f)) for (start in listOf(0f, 2f, 4f)) for (home in listOf(false, true)) {
            val s = learner(start, pace).apply { heritage = home }
            val planner = Planner(course, Random(3))
            repeat(40) { day ->
                val plan = planner.plan(s, day.toLong())
                val seconds = plan.cards.sumOf { it.seconds } * pace
                assertTrue("day $day pace $pace: $seconds s", seconds in 240f..375f)
                assertEquals("day $day pace $pace", 4, plan.cards.filterIsInstance<Card.Drill>().map { it.kind.skill }.toSet().size)
                val met = s.mem.keys.toMutableSet()
                plan.cards.forEach { c ->
                    if (c is Card.Meet) met += c.phrase.id
                    if (c is Card.Drill) assertTrue("drilled before it was taught", c.phrase.id in met || s.half != null || c.review)
                }
                finish(s, plan, day.toLong()) { true }
            }
        }
    }

    private fun finish(s: LangState, plan: Lesson, day: Long, right: (Card.Drill) -> Boolean) {
        plan.cards.filterIsInstance<Card.Drill>().forEach { s.record(it.phrase.id, it.kind.skill, it.kind.tier, it.chapter.level, right(it), day) }
        s.complete(plan, day)
    }

    @Test fun `two months of lessons cover the course without a review pile-up`() {
        val s = learner(0f)
        val rng = Random(5)
        repeat(60) { day -> finish(s, Planner(fr, rng).plan(s, day.toLong()), day.toLong()) { rng.nextFloat() < 0.85f } }
        assertEquals(60, s.streak(59))
        assertTrue("${s.done.size}", s.done.size >= 24)
        assertTrue("due: ${s.due(60)}", s.due(60) < 45)
    }

    @Test fun `the weakest skill gets the most practice`() {
        val s = learner(2f).apply { ability[Skill.LISTEN.ordinal] = 0.8f }
        val counts = Planner(fr, Random(2)).plan(s, 0).cards.filterIsInstance<Card.Drill>().groupingBy { it.kind.skill }.eachCount()
        assertEquals(counts.values.max(), counts[Skill.LISTEN])
        assertTrue(counts.getValue(Skill.LISTEN) > counts.getValue(Skill.READ))
    }

    @Test fun `a missed drill returns once, easier, and slow lessons are trimmed`() {
        val s = learner(1f)
        val session = Session(Planner(fr, Random(4)).plan(s, 0), fr, 1f, Random(4))
        while (session.card !is Card.Drill) session.next(8f)
        val missed = session.card as Card.Drill
        session.next(10f, false)
        val again = session.queue.drop(session.at).filterIsInstance<Card.Drill>().single { it.retry }
        assertEquals(missed.phrase, again.phrase)
        assertTrue(again.kind.tier <= missed.kind.tier)
        while (!session.done) session.next(session.card!!.seconds * 1.5f, if (session.card is Card.Drill) true else null)
        assertTrue("took ${session.elapsed}", session.elapsed < 420)
        assertEquals(4, session.results.map { it.first }.toSet().size)
    }

    @Test fun `quiet mode removes speaking or listening`() {
        val session = Session(Planner(ru, Random(4)).plan(learner(0f), 0), ru, 1f)
        session.without(Skill.SPEAK); session.without(Skill.LISTEN)
        assertTrue(session.queue.none { it is Card.Drill && it.kind.skill in listOf(Skill.SPEAK, Skill.LISTEN) || it is Card.Talk && it.listen })
    }

    @Test fun `new phrases come back the next day`() {
        val s = learner(1f)
        repeat(3) { s.record("past:0", Skill.READ, 3, Level.A2, true, 100) }
        assertEquals(101, s.mem.getValue("past:0").due)
        s.record("past:0", Skill.READ, 2, Level.A2, true, 101)
        assertTrue(s.mem.getValue("past:0").due > 102)
    }

    @Test fun `someone who knows the basics starts above them`() {
        val s = learner(2f) // B1
        assertEquals(Level.B1, Planner(ru).nextChapter(s)!!.level)
        val b1 = ru.at(Level.B1).filter { !it.home }
        s.done += b1.first().id // "I know this. Skip it"
        assertEquals(b1[1], Planner(ru).nextChapter(s))
    }

    @Test fun `forgetting shortens the gap, remembering stretches it`() {
        val m = Mem(due = 0)
        val gaps = (1..5).map { m.answer(Skill.READ, true, 2, m.due); m.strength }
        assertEquals(gaps.sorted(), gaps)
        assertTrue(gaps.last() > 20)
        val day = m.due
        m.answer(Skill.READ, false, 2, day)
        assertTrue(m.due - day < gaps.last() / 2)
        val held = m.strength
        m.answer(Skill.READ, true, 1, day) // same day: not due, so no credit
        assertEquals(held, m.strength)
    }

    // ---- Placement

    @Test fun `placement finds the right level`() {
        for ((_, course) in courses) for (known in -1..course.top.ordinal) {
            val hits = (1..200).count { seed ->
                val rng = Random(seed)
                val p = Placement(course, true, rng)
                while (true) {
                    val card = p.next() ?: break
                    val knows = card.chapter.level.ordinal <= known
                    p.answer(card, rng.nextFloat() < if (knows) 0.93f else if (card.options.isEmpty()) 0.02f else 0.2f)
                }
                kotlin.math.abs(levelOf(p.result().average().toFloat()).ordinal - (known + 1).coerceAtMost(course.top.ordinal)) == 0
            }
            println("placement ${course.lang} $known $hits")
            assertTrue("knows up to $known: $hits/200", hits >= 150)
        }
    }

    @Test fun `heritage placement separates the ear from the pen`() {
        val hits = (1..200).count { seed ->
            val rng = Random(seed)
            val p = Placement(ru, true, rng, heritage = true)
            while (true) {
                val c = p.next() ?: break
                p.answer(c, rng.nextFloat() < if (c.chapter.level <= Level.A1) 0.93f else if (c.options.isEmpty()) 0.1f else 0.4f)
            }
            val r = p.result()
            assertTrue(levelOf(r[Skill.SPEAK.ordinal]) >= Level.B2)
            levelOf(r[Skill.WRITE.ordinal]) == Level.A2
        }
        assertTrue("$hits/200", hits >= 120)
    }

    @Test fun `heritage lessons follow grammar and start with home chapters`() {
        val s = learner(3.2f).apply { heritage = true; ability[Skill.WRITE.ordinal] = 1f; ability[Skill.READ.ordinal] = 1f }
        val plan = Planner(ru, Random(1)).plan(s, 0)
        assertEquals("home-vowels", plan.chapter!!.id)
        val drills = plan.cards.filterIsInstance<Card.Drill>()
        assertTrue(drills.none { it.kind in listOf(Kind.MEANING, Kind.BUILD, Kind.HEAR_PICK, Kind.HEAR_MEANING) })
        assertTrue(drills.count { it.kind.skill == Skill.WRITE } > drills.count { it.kind.skill == Skill.SPEAK })
        s.heritage = false
        assertFalse(Planner(ru).nextChapter(s)!!.home)
    }

    @Test fun `a C1 learner gets C1 chapters, then the hardest of what's left`() {
        val s = learner(4f)
        assertEquals(Level.C1, Planner(fr).nextChapter(s)!!.level)
        s.done += fr.at(Level.C1).map { it.id }
        assertEquals(Level.B2, Planner(fr).nextChapter(s)!!.level)
    }

    // ---- Grading

    @Test fun `typing slips pass, grammar mistakes do not`() {
        fun fr(g: String, t: String) = Grader.typed(g, t, Lang.FR)
        fun ru(g: String, t: String) = Grader.typed(g, t, Lang.RU)
        assertEquals(Verdict.RIGHT, fr("je m’appelle camille", "Je m'appelle Camille."))
        assertEquals(Verdict.RIGHT, fr("allez vous", "allez-vous"))
        assertEquals(Verdict.CLOSE, fr("enchante", "Enchanté"))
        assertEquals(Verdict.CLOSE, fr("je vuodrais", "je voudrais"))
        assertEquals(Verdict.WRONG, fr("partir", "partie"))
        assertEquals(Verdict.WRONG, fr("", "du"))
        assertEquals(Verdict.RIGHT, ru("счет", "Счёт"))
        assertEquals(Verdict.RIGHT, ru("воду", "во${STRESS}ду"))
        assertEquals(Verdict.CLOSE, ru("здраствуйте", "Здра${STRESS}вствуйте"))
        assertEquals(Verdict.WRONG, ru("книга", "кни${STRESS}гу"))
        assertEquals(Verdict.WRONG, ru("мои", "мой"))
        assertEquals(Verdict.WRONG, ru("учится", "учи${STRESS}ться"))
        assertEquals(Verdict.WRONG, Grader.typed("малоко", "молоко${STRESS}", Lang.RU, strict = true))
    }

    @Test fun `speech is scored by the words that came through`() {
        val t = "Мне ну${STRESS}жно купи${STRESS}ть хлеб."
        assertEquals(1f, Grader.spoken(listOf("мне нужно купить хлеб"), t, Lang.RU).score)
        assertEquals(listOf(true, true, true, false), Grader.spoken(listOf("мне нужно купить"), t, Lang.RU).hits)
        assertEquals(0f, Grader.spoken(emptyList(), t, Lang.RU).score)
        assertTrue(Grader.spoken(listOf("elle a 30 ans"), "Elle a trente ans.", Lang.FR).score == 1f)
        assertTrue(Grader.spoken(listOf("bonjour"), "C'est trop cher pour moi.", Lang.FR).score < 0.5f)
    }

    @Test fun `next reminder is always in the future`() {
        val now = java.time.ZonedDateTime.parse("2026-03-28T08:30:00+01:00[Europe/Paris]")
        assertEquals(29, nextReminder(now, 8, 30).dayOfMonth)
        assertEquals(28, nextReminder(now, 8, 31).dayOfMonth)
        assertEquals(8, nextReminder(now, 8, 0).hour) // clocks change that night
    }
}
