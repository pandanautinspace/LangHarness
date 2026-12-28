package app.cinqpyat

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersonalTest {
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private val ru get() = app.course(Lang.RU)

    private val russian = """
        Here is your chapter:
        ## whatever | C1 | spaceship | Going or being there
        ? The same place, two endings.
        = Where you are going | Movement takes the accusative. | Я в Москв[е'] > Я еду в Москв[у'] | I'm in Moscow. I'm going to Moscow.
        = Where you are | Staying takes the prepositional. | в шко'л[у] > в шко'л[е] | to school, at school
        - Я иду' в [шко'лу/шко'ле] | I'm going to school.
        - Мы [живём/едем] в го'роде | We live in the city.
        - Она' рабо'тает в [больни'це/больни'цу] | She works at a hospital.
        - За'втра я [е'ду/иду'] в Москву' | Tomorrow I'm going to Moscow.
        - Где моя' [кни'га/кни'гу]? | Where is my book?
        @ Аня: Ты где? | Where are you?
        @ Борис: Я в шко'ле. | At school.
        @ Аня: А пото'м? | And later?
        @ Борис: Пото'м я иду' в теа'тр. | Later I'm going to the theatre.
        Q Where will he go later? | To the theatre | To school | Home
        ! speak | Say where you are and where you're going. | Я до'ма, а пото'м иду' в шко'лу.
    """.trimIndent()

    private fun read(text: String = russian) = Personal.read(text, "own-1-0", Level.A2, ru)
    private fun rejected(text: String): List<String> {
        try { read(text) } catch (e: Rejected) { return e.problems }
        throw AssertionError("accepted")
    }

    // ---- Reading what the AI wrote

    @Test fun `a chapter is cleaned up and usable`() {
        val c = read()
        assertEquals("own-1-0", c.id); assertEquals(Level.A2, c.level); assertEquals("book", c.picture)
        assertTrue(c.personal)
        assertEquals(listOf("A", "B", "A", "B"), c.talk.map { it.speaker })
        val course = ru.with(listOf(c.source))
        assertEquals(c.phrases, course.chapters.single { it.personal }.phrases)
        for (k in Kind.entries) for (p in c.phrases) assertTrue(DrillMaker(course, Random(1)).make(c, p, k.skill, k.tier, false).answer.isNotBlank())
    }

    @Test fun `the built-in chapters pass the same check`() {
        for (l in Lang.entries) for (c in app.course(l).chapters) {
            // Not every built-in chapter has a free task, and C1 ones ask two questions.
            val found = Personal.problems(c, l).filterNot { "! lines" in it || "one Q line" in it }
            assertEquals("${l.code}/${c.id}", emptyList<String>(), found)
        }
    }

    @Test fun `a stress mark stays only where the built-in course agrees`() {
        fun shown(w: String) = read(russian.replace("@ Аня: А пото'м?", "@ Аня: $w?")).talk[2].text.replace(STRESS, '\'')
        val word = ru.chapters.flatMap { c -> c.phrases.map { it.text } }
            .flatMap { Regex("[а-яё$STRESS]+").findAll(it).map { m -> m.value } }.first { it.length > 6 && STRESS in it }.replace(STRESS, '\'')
        val plain = word.replace("'", "")
        val wrong = plain.indices.first { plain[it] in "аеиоуыэюя" && it != word.indexOf('\'') - 1 }
        assertEquals("$word?", shown(word))
        assertEquals("$plain?", shown(plain.substring(0, wrong + 1) + "'" + plain.substring(wrong + 1)))
        assertEquals("$plain?", shown(plain))
        assertEquals("тарабарщина?", shown("тараба'рщина"))
    }

    @Test fun `bad chapters are refused with a reason`() {
        assertTrue(rejected("Sorry, I can't.").single().contains("## line"))
        assertTrue(rejected(russian.replace("- Где моя' [кни'га/кни'гу]? | Where is my book?", "")).any { "5 - lines" in it })
        assertTrue(rejected(russian.replace("[живём/едем]", "живём")).any { "exactly one word" in it })
        assertTrue(rejected(russian.replace("[живём/едем]", "[живём/живём]")).any { "differ" in it })
        assertTrue(rejected(russian.replace("в го'роде", "в gorode")).any { "Latin" in it })
        assertTrue(rejected(russian.replace(" | Home", "")).isNotEmpty())
        assertTrue(rejected(russian.replace("? The same place, two endings.", "")).isNotEmpty())
        assertTrue(rejected(russian.replace("Where is my book?", "We live in the city.")).any { "different English" in it })
    }

    // ---- When, and about what

    private fun learner() = LangState().apply { on = true; placed = true; lessons = 1; ability.fill(1f) }
    private fun LangState.fail(n: Int) = repeat(n) { missed(Miss("hello:$it", Skill.WRITE, "Я иду в школу", "школу", "школе")) }

    @Test fun `a chapter is wanted after three mistakes, one at a time`() {
        val s = learner()
        s.fail(2); assertFalse(Personal.wanted(s, ru))
        s.fail(1); assertTrue(Personal.wanted(s, ru))
        val c = read()
        val course = ru.with(listOf(c.source))
        assertFalse(Personal.wanted(s, course))
        s.done += c.id
        assertTrue(Personal.wanted(s, course))
        s.on = false
        assertFalse(Personal.wanted(s, course))
    }

    @Test fun `it takes every third lesson, and fills in when the course runs out`() {
        val course = ru.with(listOf(read().source))
        val s = learner()
        assertEquals(listOf(true, false, false, true), (1..4).map { s.lessons = it; Planner(course).nextChapter(s)!!.personal })
        s.lessons = 2
        s.done += ru.chapters.filter { it.level >= s.level }.map { it.id }
        assertTrue(Planner(course).nextChapter(s)!!.personal)
        val plan = Planner(course, Random(1)).plan(s, 5)
        assertEquals(4, plan.cards.filterIsInstance<Card.Drill>().map { it.kind.skill }.toSet().size)
    }

    @Test fun `placement never asks from a personal chapter`() {
        val course = ru.with(listOf(read().source))
        repeat(200) { seed ->
            val p = Placement(course, true, Random(seed))
            while (true) { val c = p.next() ?: break; assertFalse(c.chapter.personal); p.answer(c, seed % 2 == 0) }
        }
    }

    @Test fun `putting a mistake right clears it`() {
        val s = learner().apply { fail(1) }
        s.record("hello:0", Skill.READ, 1, Level.A1, true, 5); assertEquals(1, s.misses.size)
        s.record("hello:0", Skill.WRITE, 1, Level.A1, true, 5); assertEquals(0, s.misses.size)
        s.fail(60); assertEquals(40, s.misses.size)
    }

    @Test fun `the request carries the mistakes, the note and the interests`() {
        val s = learner().apply { fail(3); note = "You mix up where and where to." }
        val p = Personal.prompt(s, ru, "climbing", listOf("write exactly 5 - lines"))
        listOf("answered \"школе\", should be \"школу\"", s.note, "climbing", "write exactly 5 - lines", "level A2").forEach { assertTrue(it, it in p) }
    }

    // ---- Backing up

    private fun store(name: String) = Store(File(app.filesDir, name).apply { delete() })

    private fun studied() = store("a.json").also { st ->
        st.welcome()
        val c = read()
        st.edit {
            interests = "climbing, tea"
            st[Lang.RU].apply {
                on = true; placed = true; heritage = true; ability.fill(1.5f); note = "Mind the endings."
                personal[c.id] = c.source; done += listOf("hello", "home-tsya")
                listOf("hello:0", "home-tsya:1", "${c.id}:2").forEach { id ->
                    record(id, Skill.WRITE, 2, Level.A1, true, 20000)
                    record(id, Skill.WRITE, 2, Level.A1, true, mem.getValue(id).due)
                }
                lessons = 2; days += listOf(20000L, 20001L); scores[20000] = intArrayOf(20, 45); scores[20001] = intArrayOf(9, 10)
            }
        }
    }

    private fun save(st: Store): List<Map<String, Doc>> {
        val s = st[Lang.RU]
        val course = ru.with(s.personal.values)
        return listOf(Records.cards(Lang.RU, s, course), Records.lessons(Lang.RU, s, course, 20001), Records.days(Lang.RU, s))
    }

    @Test fun `a new phone gets everything back`() {
        val a = studied()
        val (cards, lessons, days) = save(a)
        val profile = Records.profile(a, null, 20001)
        val b = store("b.json")
        b.edit { Records.restore(this, profile, cards.values, lessons.values, days.values) }
        val x = a[Lang.RU]
        val y = b[Lang.RU]
        assertTrue(y.on && y.placed && y.heritage)
        assertEquals(x.done, y.done); assertEquals(x.days, y.days); assertEquals(x.personal, y.personal); assertEquals(x.note, y.note)
        assertEquals(2, y.lessons)
        assertArrayEquals(x.ability, y.ability, 0.01f)
        assertEquals(x.mem.mapValues { it.value.due }, y.mem.mapValues { it.value.due })
        x.mem.forEach { (id, m) -> assertArrayEquals(m.tally, y.mem.getValue(id).tally) }
        assertEquals("climbing, tea", b.interests)
        assertFalse(b[Lang.FR].on)
        // And there is nothing left to send.
        val nothing = emptyMap<String, Doc>() to emptyMap<String, Doc>()
        val again = save(b)
        assertEquals(nothing, Records.changes(cards, again[0], Records.CARD_CHANGES))
        assertEquals(nothing, Records.changes(lessons, again[1], Records.LESSON_CHANGES))
        assertEquals(nothing, Records.changes(days, again[2], emptySet()))
    }

    @Test fun `levels set in Slovo and Mot are used, and not overwritten`() {
        fun levels(vararg n: Long) = listOf("reading", "listening", "speaking", "writing", "grammar", "vocabulary").zip(n.toList()).toMap()
        val had = mapOf("russianLevels" to levels(330, 310, 220, 120, 150, 260), "frenchLevels" to levels(30, 30, 30, 30, 30, 30))
        fun signIn(st: Store) = st.edit { Records.restore(this, had, emptyList(), emptyList(), emptyList()); owner = "me" }

        val new = store("c.json").also(::signIn)
        assertTrue(new[Lang.RU].on && new[Lang.RU].placed)
        assertArrayEquals(floatArrayOf(3.3f, 3.1f, 2.2f, 1.2f), new[Lang.RU].ability, 0.001f)
        assertFalse(new[Lang.FR].placed)
        val saved = Records.profile(new, had, 20001)
        assertEquals(had["russianLevels"], saved["russianLevels"]); assertFalse("frenchLevels" in saved)

        // A phone that already took the level check uses them too, but only the first time it signs in.
        val tested = store("d.json").also { st -> st.edit { st[Lang.RU].apply { on = true; placed = true; ability.fill(1f) } }; signIn(st) }
        assertEquals(3.3f, tested[Lang.RU].ability[0], 0.001f)
        tested.edit { tested[Lang.RU].ability.fill(2f) }
        signIn(tested)
        assertEquals(2f, tested[Lang.RU].ability[0], 0.001f)
    }

    @Test fun `the later answer wins`() {
        val a = studied()
        val cards = save(a)[0]
        a[Lang.RU].record("hello:0", Skill.WRITE, 2, Level.A1, false, 20050) // a miss: a short gap, but the newer answer
        val due = a[Lang.RU].mem.getValue("hello:0").due
        a.edit { Records.restore(this, null, cards.values, emptyList(), emptyList()) }
        assertEquals(due, a[Lang.RU].mem.getValue("hello:0").due)
        val (new, changed) = Records.changes(cards, save(a)[0], Records.CARD_CHANGES)
        assertTrue(new.isEmpty()); assertEquals(setOf("cinq_ru_hello_0"), changed.keys)
    }

    @Test fun `mistakes, notes and chapters survive a restart`() {
        val a = studied()
        a.edit { a[Lang.RU].fail(2) }
        val b = Store(File(app.filesDir, "a.json"))
        assertEquals(a[Lang.RU].misses, b[Lang.RU].misses); assertEquals(a[Lang.RU].personal, b[Lang.RU].personal)
        assertEquals(a[Lang.RU].note, b[Lang.RU].note); assertEquals("climbing, tea", b.interests)
        assertArrayEquals(a[Lang.RU].scores[20000], b[Lang.RU].scores[20000])
    }
}
